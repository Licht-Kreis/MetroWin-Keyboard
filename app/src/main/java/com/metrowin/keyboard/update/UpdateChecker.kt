package com.metrowin.keyboard.update

import org.json.JSONArray
import org.json.JSONObject

/**
 * The one place the keyboard looks for updates: the releases of its own repository, and nothing else. Every address that is fetched is
 * built from these constants or checked against them (see [UpdateNet]); a release that points anywhere else is ignored.
 */
object Repo {
    const val OWNER = "Licht-Kreis"
    const val NAME = "Zwielicht-Keyboard"
    const val LATEST = "https://api.github.com/repos/$OWNER/$NAME/releases/latest"

    /**
     * The list of releases. The updater reads this one and picks the highest version itself: what GitHub calls the "latest" release is the
     * one whose commit is the most recent, so two tags on one commit (or a release made out of order) can hide a newer version.
     */
    const val RELEASES = "https://api.github.com/repos/$OWNER/$NAME/releases?per_page=30"
    const val DOWNLOADS = "https://github.com/$OWNER/$NAME/releases/download/"
    const val RAW = "https://raw.githubusercontent.com/$OWNER/$NAME/"
    const val PAGE = "https://github.com/$OWNER/$NAME"

    /** Hosts a download may be sent on to by GitHub itself (the release files are served from its own storage). */
    val REDIRECT_HOSTS = setOf("github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")
    val FIRST_HOSTS = setOf("api.github.com", "github.com", "raw.githubusercontent.com")

    /** Is [url] one the updater may ask for first: this repository's release list, its release files or its raw files. */
    fun isOurs(url: String) =
        (url == LATEST || url == RELEASES || url.startsWith(DOWNLOADS) || url.startsWith(RAW)) &&
            // Nothing that could walk out of the repository's path or carry a login or a second address.
            !url.contains("..") && !url.contains("%2e", ignoreCase = true) && !url.contains('\\') && !url.contains('@') && url.none { it.isWhitespace() }
}

/** A release of the keyboard: what to show, and the file to download. */
data class Release(
    val tag: String,
    val version: String,
    val date: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSize: Long,
    val sumsUrl: String?,
    /** The SHA-256 of the file as GitHub states it for the asset (lower case hex), when it does. */
    val sha256: String? = null,
) {
    fun toJson(): String = JSONObject().put("tag", tag).put("version", version).put("date", date).put("notes", notes)
        .put("apkUrl", apkUrl).put("apkName", apkName).put("apkSize", apkSize).put("sumsUrl", sumsUrl ?: "").put("sha256", sha256 ?: "").toString()

    companion object {
        fun fromJson(s: String): Release? = runCatching {
            val j = JSONObject(s)
            Release(j.getString("tag"), j.getString("version"), j.optString("date"), j.optString("notes"), j.getString("apkUrl"), j.getString("apkName"), j.optLong("apkSize"), j.optString("sumsUrl").ifEmpty { null }, j.optString("sha256").ifEmpty { null })
        }.getOrNull()?.takeIf { it.apkUrl.startsWith(Repo.DOWNLOADS) }
    }
}

/** Stable monthly versions (YY.M[.N]S) and legacy LightCircle versions, ordered across the transition. */
object Versions {
    private data class ReleaseKey(
        val year: Int,
        val month: Int,
        /** Stable monthly releases sort after legacy LightCircle releases in the same month. */
        val channel: Int,
        val sequenceOrDay: Int,
        val legacySequence: Int,
    )

    private val stable = Regex("""^v?(\d{2})\.(1[0-2]|[1-9])(?:\.(\d+))?S$""")
    private val legacyLightCircle = Regex("""^v?(\d{2})\.(\d{2})\.(\d{2})-lc\.(\d+)$""")

    fun parts(v: String): List<Int> = Regex("\\d+").findAll(v).map { it.value.toIntOrNull() ?: 0 }.toList()

    private fun releaseKey(version: String): ReleaseKey? {
        stable.matchEntire(version.trim())?.let { m ->
            val sequence = m.groupValues[3].ifBlank { "1" }.toIntOrNull() ?: return null
            if (sequence !in 1..99_999) return null
            val month = m.groupValues[2].toIntOrNull() ?: return null
            return ReleaseKey(m.groupValues[1].toInt(), month, 1, sequence, 0)
        }
        legacyLightCircle.matchEntire(version.trim())?.let { m ->
            val day = m.groupValues[3].toIntOrNull() ?: return null
            val sequence = m.groupValues[4].toIntOrNull() ?: return null
            val month = m.groupValues[2].toIntOrNull() ?: return null
            if (month !in 1..12 || day !in 1..31 || sequence < 1) return null
            return ReleaseKey(m.groupValues[1].toInt(), month, 0, day, sequence)
        }
        return null
    }

    fun compare(a: String, b: String): Int {
        val releaseA = releaseKey(a)
        val releaseB = releaseKey(b)
        if (releaseA != null && releaseB != null) {
            return compareValuesBy(
                releaseA,
                releaseB,
                ReleaseKey::year,
                ReleaseKey::month,
                ReleaseKey::channel,
                ReleaseKey::sequenceOrDay,
                ReleaseKey::legacySequence,
            )
        }

        // Preserve the numeric comparison for historical upstream formats and unknown numeric versions.
        val x = parts(a); val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    fun isNewer(candidate: String, installed: String) = parts(candidate).isNotEmpty() && compare(candidate, installed) > 0
}

/** The notes shown with an update: the sections of the repository's CHANGELOG.md newer than the installed version, as plain text. */
object Changelog {
    /** The sections "## 26.2S" of [markdown] after [installed] and up to [latest], newest first, cleaned for reading. */
    fun since(markdown: String, installed: String, latest: String): String {
        val out = ArrayList<String>()
        var heading: String? = null
        val body = StringBuilder()
        fun flush() {
            val h = heading ?: return
            if (Versions.parts(h).isNotEmpty() && Versions.isNewer(h, installed) && Versions.compare(h, latest) <= 0) out += h + "\n" + body.toString().trim()
        }
        for (line in markdown.lineSequence()) {
            if (line.startsWith("## ")) { flush(); heading = line.removePrefix("## ").trim(); body.setLength(0) } else body.appendLine(line)
        }
        flush()
        return clean(out.joinToString("\n\n"))
    }

    /** Markdown as plain text: no emphasis marks, links as their text, list items as bullets. */
    fun clean(md: String): String = md.lines().joinToString("\n") { raw ->
        var l = raw.trimEnd()
        l = l.replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1").replace("**", "").replace("__", "").replace("`", "")
        l = l.replace(Regex("(?<![A-Za-z0-9])\\*([^*\\n]+)\\*(?![A-Za-z0-9])"), "$1")
        l = l.replace(Regex("^#+\\s*"), "")
        if (l.startsWith("- ")) l = "• " + l.removePrefix("- ")
        l
    }.replace(Regex("\n{3,}"), "\n\n").trim()
}

/** What a look at the releases found. */
data class Check(
    /** The highest version published, with or without a keyboard file; null when nothing is published. */
    val newest: String?,
    /** The release to install: the highest version that has a keyboard file, when it is newer than the installed one. */
    val newer: Release?,
    /** A version newer than the installed one that is published without a keyboard file: there is nothing to install from it yet. */
    val withoutFile: String?,
)

/** How a downloaded file is verified: against the digest GitHub states for the asset and against the release's SHA256SUMS, whichever there are. */
object Integrity {
    /** True when [actual] (hex) agrees with every check there is: [expected] (the asset's digest) and the line of [sums] for [name]. No check at all is also fine here: Android still checks the signature. */
    fun matches(actual: String, expected: String?, sums: String?, name: String): Boolean {
        val a = actual.lowercase()
        if (expected != null && expected.lowercase() != a) return false
        if (sums != null) { val fromSums = UpdateChecker.checksumOf(sums, name); if (fromSums == null || fromSums != a) return false }
        return true
    }
}

/**
 * Finds the newest release of the repository. [get] fetches a text from an address and is the only thing that touches the network.
 * The releases are listed and the highest *version* wins; the order the list comes in does not matter.
 */
class UpdateChecker(private val get: (String) -> String) {
    private class Scan(val newest: String?, val installable: List<Release>)

    /** The releases that can be installed, the highest version first. */
    fun releases(): List<Release> = scan(get(Repo.RELEASES)).installable

    /** The highest release that can be installed, or null when none has a keyboard file that comes from this repository. */
    fun latest(): Release? = releases().firstOrNull()

    /** One release as GitHub describes it; null for a draft, a pre-release, a tag that is not a plain name, or no keyboard file. */
    fun parse(json: String): Release? = parse(JSONObject(json))

    private fun validTag(tag: String) = Regex("[A-Za-z0-9._-]{1,40}").matches(tag) && !tag.contains("..")

    private fun parse(j: JSONObject): Release? {
        if (j.optBoolean("draft") || j.optBoolean("prerelease")) return null
        val tag = j.optString("tag_name")
        if (!validTag(tag)) return null
        val assets = j.optJSONArray("assets") ?: return null
        var apk: JSONObject? = null; var best = Int.MIN_VALUE; var sums: String? = null
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name"); val url = a.optString("browser_download_url")
            if (!url.startsWith(Repo.DOWNLOADS + tag + "/")) continue      // only files of this very release of this repository
            apkScore(name)?.let { if (it > best) { best = it; apk = a } }
            if (name.equals("SHA256SUMS", ignoreCase = true) && sums == null) sums = url
        }
        val file = apk ?: return null
        val digest = file.optString("digest").removePrefix("sha256:").lowercase().takeIf { Regex("[0-9a-f]{64}").matches(it) }
        return Release(
            tag, tag.removePrefix("v"), j.optString("published_at").take(10), j.optString("body"),
            file.getString("browser_download_url"), file.getString("name"), file.optLong("size"), sums, digest,
        )
    }

    private fun scan(json: String): Scan {
        // The list, or (as the "latest" address gives it) one release.
        val objects = if (json.trimStart().startsWith("[")) JSONArray(json).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } } else listOf(JSONObject(json))
        var newest: String? = null
        val ok = ArrayList<Release>()
        for (o in objects) {
            if (o.optBoolean("draft") || o.optBoolean("prerelease")) continue
            val tag = o.optString("tag_name")
            if (!validTag(tag)) continue
            val version = tag.removePrefix("v")
            if (Versions.parts(version).isEmpty()) continue
            if (newest == null || Versions.compare(version, newest) > 0) newest = version
            parse(o)?.let { ok += it }
        }
        return Scan(newest, ok.sortedWith { x, y -> Versions.compare(y.version, x.version).let { if (it != 0) it else y.date.compareTo(x.date) } })
    }

    /** What the releases say about [installed]: a newer release to install, or why there is none. */
    fun inspect(installed: String): Check {
        val scan = scan(get(Repo.RELEASES))
        val best = scan.installable.firstOrNull()
        val newer = best?.takeIf { Versions.isNewer(it.version, installed) }?.let { r ->
            // The notes: the sections of the changelog newer than the installed version (or the release text when there is none).
            val notes = runCatching { Changelog.since(get(Repo.RAW + r.tag + "/CHANGELOG.md"), installed, r.version) }.getOrDefault("").ifBlank { Changelog.clean(r.notes) }
            r.copy(notes = notes)
        }
        val without = scan.newest?.takeIf { Versions.isNewer(it, installed) && (best == null || Versions.compare(best.version, it) < 0) }
        return Check(scan.newest, newer, without)
    }

    /** [latest] if it is newer than [installed], with the notes of the changelog (or the release text when there are none). */
    fun newerThan(installed: String): Release? = inspect(installed).newer

    companion object {
        /**
         * How well a file name is a keyboard to install, or null when it is not one: any .apk but a debug, unsigned or test build.
         * The exact Zwielicht release name wins; previous Zwielicht/MetroWin names remain recognised for older releases.
         */
        fun apkScore(name: String): Int? {
            val n = name.lowercase()
            if (!n.endsWith(".apk")) return null
            if (n.contains("debug") || n.contains("unsigned") || n.contains("androidtest")) return null
            return when {
                n.startsWith("zwielicht-keyboard-") && !n.contains("lightcircle") && !n.contains("-release") -> 10
                n.startsWith("zwielicht-keyboard-") -> 8
                n.startsWith("zwielicht") -> 6
                n.startsWith("metrowin") -> 4
                else -> 0
            }
        }

        /** The checksum of [file] in a SHA256SUMS text ("hash  name" lines), or null. */
        fun checksumOf(sums: String, file: String): String? = sums.lineSequence().map { it.trim().split(Regex("\\s+"), 2) }
            .firstOrNull { it.size == 2 && it[1].removePrefix("*") == file }?.get(0)?.lowercase()
    }
}
