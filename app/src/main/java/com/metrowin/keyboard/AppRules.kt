package com.metrowin.keyboard

import org.json.JSONObject

/**
 * Settings that differ per app being typed in (the package name is the key): no suggestions, no autocorrect, private typing, no clipboard
 * history, GIFs as links, a different key height, the translation pair. Stored as JSON in one preference; only what differs from the
 * normal settings is kept, so an app with no rule costs nothing.
 */
class AppRules(private val prefs: Prefs) {
    companion object {
        const val NO_SUGGEST = "noSuggest"
        const val NO_AUTOCORRECT = "noAutocorrect"
        const val PRIVATE = "private"
        const val NO_CLIP = "noClip"
        const val GIF_LINK = "gifLink"
        const val HEIGHT = "height"
        const val TR_SRC = "trSrc"
        const val TR_TGT = "trTgt"
    }

    private fun all() = runCatching { JSONObject(prefs.appRules) }.getOrDefault(JSONObject())

    fun bool(pkg: String?, key: String): Boolean = pkg != null && all().optJSONObject(pkg)?.optBoolean(key, false) == true
    fun int(pkg: String?, key: String): Int = if (pkg == null) 0 else all().optJSONObject(pkg)?.optInt(key, 0) ?: 0
    fun str(pkg: String?, key: String): String? = if (pkg == null) null else all().optJSONObject(pkg)?.optString(key, "")?.ifEmpty { null }

    fun set(pkg: String, key: String, value: Any?) {
        val a = all()
        val o = a.optJSONObject(pkg) ?: JSONObject()
        if (value == null || value == false || value == 0 || value == "") o.remove(key) else o.put(key, value)
        if (o.length() == 0) a.remove(pkg) else a.put(pkg, o)
        prefs.appRules = a.toString()
    }

    fun toggle(pkg: String, key: String): Boolean { val now = !bool(pkg, key); set(pkg, key, now); return now }

    /** Packages that have a rule, with a short description of each, for the settings screen. */
    fun listed(): List<String> = all().keys().asSequence().toList().sorted()
    fun forget(pkg: String) { val a = all(); a.remove(pkg); prefs.appRules = a.toString() }
    fun describe(pkg: String): String = all().optJSONObject(pkg)?.let { o -> o.keys().asSequence().joinToString(", ") } ?: ""
}
