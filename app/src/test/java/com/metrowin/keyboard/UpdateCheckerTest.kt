package com.metrowin.keyboard

import com.metrowin.keyboard.update.Changelog
import com.metrowin.keyboard.update.Integrity
import com.metrowin.keyboard.update.Release
import com.metrowin.keyboard.update.Repo
import com.metrowin.keyboard.update.UpdateChecker
import com.metrowin.keyboard.update.Versions
import org.junit.Assert.*
import org.junit.Test

class UpdateCheckerTest {
    private val base = "${Repo.DOWNLOADS}v26.2S/"

    private fun release(tag: String = "v26.2S", apkUrl: String = "${Repo.DOWNLOADS}$tag/MetroWinKeyboard-26.2S.apk", extra: String = "", draft: Boolean = false) = """
        {"tag_name":"$tag","draft":$draft,"prerelease":false,"published_at":"2026-12-01T10:00:00Z","body":"Auto notes",
         "assets":[{"name":"MetroWinKeyboard-26.2S.apk","browser_download_url":"$apkUrl","size":3500000},
                   {"name":"SHA256SUMS","browser_download_url":"${Repo.DOWNLOADS}$tag/SHA256SUMS","size":100}$extra]}
    """.trimIndent()

    @Test fun versionsAreComparedNumberByNumber() {
        assertTrue(Versions.isNewer("26.2S", "26.1S"))
        assertTrue(Versions.isNewer("v26.7.2S", "26.7S"))
        assertTrue(Versions.isNewer("26.1S", "0.3.0"))
        assertFalse(Versions.isNewer("26.1S", "26.1S"))
        assertFalse(Versions.isNewer("v26.1S", "26.1S"))
        assertFalse(Versions.isNewer("26.0.9S", "26.1S"))
        assertFalse("a name without numbers is never an update", Versions.isNewer("nightly", "26.1S"))
        assertTrue(Versions.isNewer("26.10S", "26.9S"))
        assertTrue("a new monthly stable release supersedes the old LightCircle date version", Versions.isNewer("26.12S", "26.12.10-lc.1"))
        assertTrue(Versions.isNewer("26.12.2S", "26.12S"))
        assertTrue(Versions.isNewer("27.1S", "26.12.31-lc.1"))
        assertTrue(Versions.isNewer("26.12.10-lc.2", "26.12.10-lc.1"))
    }

    @Test fun theLatestReleaseIsReadFromItsFiles() {
        val r = UpdateChecker { release() }.latest()!!
        assertEquals("26.2S", r.version); assertEquals("2026-12-01", r.date); assertEquals(3_500_000L, r.apkSize)
        assertEquals("MetroWinKeyboard-26.2S.apk", r.apkName); assertEquals("${base}SHA256SUMS", r.sumsUrl)
        assertEquals(r, Release.fromJson(r.toJson()))
    }

    @Test fun aReleaseThatPointsAnywhereElseIsIgnored() {
        assertNull(UpdateChecker { release(apkUrl = "https://evil.example/MetroWinKeyboard-26.2S.apk") }.latest())
        assertNull(UpdateChecker { release(apkUrl = "https://github.com/someone-else/MetroWin-Keyboard/releases/download/v26.2S/MetroWinKeyboard-26.2S.apk") }.latest())
        assertNull("a file of another release", UpdateChecker { release(apkUrl = "${Repo.DOWNLOADS}v1.0S/MetroWinKeyboard-26.2S.apk") }.latest())
        assertNull(UpdateChecker { release(tag = "v26.2S/../../x") }.latest())
        assertNull(UpdateChecker { release(draft = true) }.latest())
        assertNull(Release.fromJson(Release("v1", "1", "", "", "https://evil.example/a.apk", "a.apk", 1, null).toJson()))
    }

    @Test fun theUpdaterTargetsTheRenamedRepository() {
        assertEquals("Zwielicht-Keyboard", Repo.NAME)
        assertEquals("https://api.github.com/repos/Licht-Kreis/Zwielicht-Keyboard/releases/latest", Repo.LATEST)
    }

    @Test fun onlyAddressesOfThisRepositoryAreAsked() {
        assertTrue(Repo.isOurs(Repo.LATEST)); assertTrue(Repo.isOurs(Repo.RELEASES)); assertTrue(Repo.isOurs(Repo.DOWNLOADS + "v1/a.apk")); assertTrue(Repo.isOurs(Repo.RAW + "v1/CHANGELOG.md"))
        for (bad in listOf(
            "https://api.github.com/repos/someone-else/other/releases/latest", "http://api.github.com/repos/${Repo.OWNER}/${Repo.NAME}/releases/latest",
            "https://evil.example/", Repo.RAW + "../../evil/x/main/a", Repo.DOWNLOADS + "v1/%2e%2e/x", "https://github.com/${Repo.OWNER}/${Repo.NAME}-fork/releases/download/v1/a.apk",
            Repo.DOWNLOADS + "v1/a.apk@evil.example", Repo.LATEST + "?x=1 ", Repo.RELEASES + "&x=1", "https://api.github.com/repos/someone-else/other/releases?per_page=30",
        )) assertFalse(bad, Repo.isOurs(bad))
    }

    private val md = """
        # Changelog

        ## Unreleased

        - not a version

        ## 26.2S

        - **Updates:** the keyboard looks for a new version. *Settings → Updates*, see [the page](https://example.org).
        - Second line with `code`.

        ## 26.1S

        - **Calibration:** the first one.

        ## 0.3.0

        - Old.
    """.trimIndent()

    @Test fun theChangelogShowsWhatIsNewerThanTheInstalledVersion() {
        val s = Changelog.since(md, "26.1S", "26.2S")
        assertTrue(s.startsWith("26.2S"))
        assertTrue(s.contains("• Updates: the keyboard looks for a new version. Settings → Updates, see the page."))
        assertTrue(s.contains("• Second line with code."))
        assertFalse(s.contains("Calibration")); assertFalse(s.contains("not a version")); assertFalse(s.contains("**")); assertFalse(s.contains("http"))
        val both = Changelog.since(md, "0.3.0", "26.2S")
        assertTrue(both.indexOf("26.2S") < both.indexOf("26.1S")); assertFalse(both.contains("Old."))
    }

    @Test fun theNewMonthlyStableVersionUpdatesAnInstalledLightCircleBuild() {
        val release = UpdateChecker { list(fork("26.12S")) }.newerThan("26.12.10-lc.1")
        assertEquals("26.12S", release!!.version)
        val notes = Changelog.since("## 26.12S\n- The first Zwielicht stable release.\n\n## 26.12.10-lc.1\n- Previous LightCircle release.", "26.12.10-lc.1", "26.12S")
        assertTrue(notes.startsWith("26.12S"))
        assertFalse(notes.contains("Previous LightCircle"))
    }

    @Test fun anUpdateCarriesTheChangelogOrFallsBackToTheReleaseText() {
        val withLog = UpdateChecker { if (it == Repo.RELEASES) release() else md }.newerThan("26.1S")!!
        assertTrue(withLog.notes.startsWith("26.2S"))
        val without = UpdateChecker { if (it == Repo.RELEASES) release() else throw java.io.IOException("404") }.newerThan("26.1S")!!
        assertEquals("Auto notes", without.notes)
        assertNull(UpdateChecker { release() }.newerThan("26.2S"))
    }

    @Test fun theChecksumIsFoundByFileName() {
        val sums = "ABCDEF0123  MetroWinKeyboard-26.2S.apk\n9999  other.apk\n"
        assertEquals("abcdef0123", UpdateChecker.checksumOf(sums, "MetroWinKeyboard-26.2S.apk"))
        assertNull(UpdateChecker.checksumOf(sums, "MetroWinKeyboard-26.3S.apk"))
        assertEquals("aa", UpdateChecker.checksumOf("aa *file.apk", "file.apk"))
    }

    // --- the releases as this fork publishes them -------------------------------------------------------------------------

    private val digest = "15c1c23ecc5d74eb8e81eb7de5873750c1e511483a4c88345ab0885b7e9eb526"

    /** A release as GitHub lists it: the current asset uses the exact app/version name; legacy releases retain their old asset names. */
    private fun fork(version: String, date: String = "2026-12-10", prerelease: Boolean = false, draft: Boolean = false, assets: List<String>? = null): String {
        val tag = "v$version"
        val defaultAsset = if (version.contains("-lc.")) "Zwielicht-Keyboard-LightCircle-$version-release.apk" else "Zwielicht-Keyboard-$version.apk"
        val files = (assets ?: listOf(defaultAsset)).joinToString(",") {
            """{"name":"$it","browser_download_url":"${Repo.DOWNLOADS}$tag/$it","size":9876543,"digest":"sha256:$digest"}"""
        }
        val title = if (version.contains("-lc.")) "Zwielicht Keyboard LightCircle $version" else "Zwielicht Keyboard $version"
        return """{"tag_name":"$tag","name":"$title","draft":$draft,"prerelease":$prerelease,"published_at":"${date}T10:00:00Z","body":"notes of $version","assets":[$files]}"""
    }

    private fun list(vararg releases: String) = releases.joinToString(",", "[", "]")

    @Test fun theForksCurrentFileNameIsRecognised() {
        val r = UpdateChecker { list(fork("26.12S")) }.latest()!!
        assertEquals("26.12S", r.version); assertEquals("v26.12S", r.tag)
        assertEquals("Zwielicht-Keyboard-26.12S.apk", r.apkName)
        assertNull("this fork publishes no SHA256SUMS", r.sumsUrl)
        assertEquals("GitHub's digest of the file is kept", digest, r.sha256)
        assertEquals(r, Release.fromJson(r.toJson()))
    }

    @Test fun oldZwielichtAndMetroWinReleaseAssetNamesRemainRecognised() {
        val zwielichtOld = "Zwielicht-Keyboard-LightCircle-26.12.10-lc.1-release.apk"
        val metrowinOld = "MetroWin-Keyboard-LightCircle-26.12.10-lc.1-release.apk"
        assertEquals(zwielichtOld, UpdateChecker { list(fork("26.12.10-lc.1", assets = listOf(zwielichtOld))) }.latest()!!.apkName)
        assertEquals(metrowinOld, UpdateChecker { list(fork("26.12.10-lc.1", assets = listOf(metrowinOld))) }.latest()!!.apkName)
    }

    @Test fun twoTagsOnOneCommitCannotHideTheNewerOne() {
        // GitHub's "latest" can be the older of the two (same commit, same date); the list has both, in either order.
        val older = fork("26.12.09-lc.1", "2026-12-09"); val newer = fork("26.12.10-lc.1")
        for (order in listOf(list(newer, older), list(older, newer))) {
            val c = UpdateChecker { order }.inspect("26.12.09-lc.1")
            assertEquals("26.12.10-lc.1", c.newer!!.version); assertEquals("26.12.10-lc.1", c.newest); assertNull(c.withoutFile)
        }
        assertNull("nothing newer than the newest", UpdateChecker { list(fork("26.12.10-lc.1"), fork("26.12.09-lc.1")) }.inspect("26.12.10-lc.1").newer)
    }

    @Test fun theHighestVersionWinsNotTheOrderOrTheDate() {
        val c = UpdateChecker { list(fork("26.12.06-lc.1", "2026-12-11"), fork("26.12.10-lc.2", "2026-12-01"), fork("26.12.10-lc.1")) }.inspect("26.12.05-lc.1")
        assertEquals("26.12.10-lc.2", c.newer!!.version)
        assertEquals("a second release of the same day is newer than the first", listOf("26.12.10-lc.2", "26.12.10-lc.1", "26.12.06-lc.1"), UpdateChecker { list(fork("26.12.06-lc.1"), fork("26.12.10-lc.1"), fork("26.12.10-lc.2")) }.releases().map { it.version })
    }

    @Test fun draftsAndPreReleasesAreNeverOffered() {
        val c = UpdateChecker { list(fork("26.12.11-lc.1", prerelease = true), fork("26.12.12-lc.1", draft = true), fork("26.12.10-lc.1")) }.inspect("26.12.09-lc.1")
        assertEquals("26.12.10-lc.1", c.newer!!.version); assertEquals("26.12.10-lc.1", c.newest)
    }

    @Test fun aNewerReleaseWithoutAKeyboardFileIsReportedAndNotMistakenForUpToDate() {
        val c = UpdateChecker { list(fork("26.12.11-lc.1", assets = listOf("notes.txt", "source.zip")), fork("26.12.09-lc.1", "2026-12-09")) }.inspect("26.12.09-lc.1")
        assertNull(c.newer); assertEquals("26.12.11-lc.1", c.withoutFile); assertEquals("26.12.11-lc.1", c.newest)
        // ... while an older file is not offered as an update to a newer install.
        assertNull(UpdateChecker { list(fork("26.12.09-lc.1")) }.inspect("26.12.10-lc.1").withoutFile)
        // And the older release that does have a file is offered when it is newer than the install.
        val older = UpdateChecker { list(fork("26.12.11-lc.1", assets = listOf("x.zip")), fork("26.12.10-lc.1")) }.inspect("26.12.09-lc.1")
        assertEquals("26.12.10-lc.1", older.newer!!.version); assertEquals("26.12.11-lc.1", older.withoutFile)
    }

    @Test fun debugUnsignedAndTestBuildsAreNotKeyboardsToInstall() {
        val names = listOf("Zwielicht-Keyboard-26.12S-debug.apk", "app-release-unsigned.apk", "app-debug-androidTest.apk")
        assertNull(UpdateChecker { list(fork("26.12S", assets = names)) }.latest())
        val oldZwielicht = "Zwielicht-Keyboard-LightCircle-26.12.10-lc.1-release.apk"
        val newZwielicht = "Zwielicht-Keyboard-26.12S.apk"
        val r = UpdateChecker { list(fork("26.12S", assets = names + listOf("other.apk", oldZwielicht, newZwielicht))) }.latest()!!
        assertEquals("the exact current filename wins", newZwielicht, r.apkName)
        assertEquals("an apk of another name is still taken when it is the only one", "x.apk", UpdateChecker { list(fork("26.12S", assets = listOf("x.apk"))) }.latest()!!.apkName)
        assertEquals("the inherited upstream naming still works", "MetroWinKeyboard-26.2S.apk", UpdateChecker { release() }.latest()!!.apkName)
    }

    @Test fun theZwielichtAssetNameOutranksLegacyMetroWinAssets() {
        val oldName = "MetroWin-Keyboard-LightCircle-26.12.10-lc.1-release.apk"
        val newName = "Zwielicht-Keyboard-LightCircle-26.12.10-lc.1-release.apk"
        val assets = list(fork("26.12.10-lc.1", assets = listOf(oldName, newName)))
        assertEquals(newName, UpdateChecker { assets }.latest()!!.apkName)
    }

    @Test fun aBadDigestIsIgnoredAndAMissingOneIsFine() {
        val noDigest = """[{"tag_name":"v1.2","draft":false,"prerelease":false,"assets":[{"name":"a.apk","browser_download_url":"${Repo.DOWNLOADS}v1.2/a.apk","size":5}]}]"""
        assertNull(UpdateChecker { noDigest }.latest()!!.sha256)
        val bad = noDigest.replace("\"size\":5", "\"size\":5,\"digest\":\"sha256:zzzz\"")
        assertNull(UpdateChecker { bad }.latest()!!.sha256)
    }

    @Test fun anErrorBodyOrAnEmptyListIsNothingAndNotACrash() {
        assertNull(UpdateChecker { """{"message":"API rate limit exceeded","documentation_url":"x"}""" }.latest())
        assertNull(UpdateChecker { "[]" }.latest())
        val c = UpdateChecker { "[]" }.inspect("26.12.09-lc.1")
        assertNull(c.newest); assertNull(c.newer); assertNull(c.withoutFile)
    }

    @Test fun aDownloadIsCheckedAgainstTheDigestAndTheSumsWhicheverThereAre() {
        assertTrue("no check at all is left to Android's signature", Integrity.matches("ab12", null, null, "a.apk"))
        assertTrue(Integrity.matches("AB12", "ab12", null, "a.apk"))
        assertFalse(Integrity.matches("ab12", "cd34", null, "a.apk"))
        assertTrue(Integrity.matches("ab12", null, "ab12  a.apk\n", "a.apk"))
        assertFalse(Integrity.matches("ab12", null, "ab12  other.apk\n", "a.apk"))
        assertFalse("both must agree", Integrity.matches("ab12", "ab12", "cd34  a.apk", "a.apk"))
        assertTrue(Integrity.matches("ab12", "ab12", "ab12  a.apk", "a.apk"))
    }
}
