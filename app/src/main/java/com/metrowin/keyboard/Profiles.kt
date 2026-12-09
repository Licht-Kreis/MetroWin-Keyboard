package com.metrowin.keyboard

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Named sets of settings (work, home, game...): a profile is a copy of the settings that describe how the keyboard looks and behaves.
 * Keys, the languages' learned words, the clipboard, the touch calibration and anything personal or tied to this phone are not part of it.
 */
class Profiles(private val prefs: Prefs, private val file: File) {
    private val skip = setOf(
        K.TRANSLATE_KEY, K.TRANSLATE_URL, K.GIF_API_KEY, K.GIF_FOLDER, K.GIF_CUSTOM_URL, K.ONBOARDING_DONE, K.CURRENT_LANGUAGE, K.TUTORIAL_SEEN,
        K.UPDATE_LAST, K.UPDATE_RELEASE, K.BG_IMAGE_SET, K.SOUND_FILE, K.APP_RULES, K.PROPER_WORDS, K.SNIPPETS, K.CUSTOM_BLOCKED, K.EMOJI_RECENT,
        K.EMOJI_COUNTS, K.EMOJI_FAVORITES, K.GIF_FAVORITES, K.GIF_RECENT, K.TRANSLATE_HISTORY, K.TRANSLATE_RECENT, K.STATS, K.BACKUP_FOLDER,
        K.CALIB_BIAS, K.CALIB_BIAS_LAND, K.CALIB_SIGMA, K.CALIB_LAST, K.CALIB_LIVE, K.CALIB_LIVE_LAND, K.INCOGNITO, K.TYPING_TESTS, K.PICTURE_ACCENT, K.CUSTOM_EMOTICONS, CURRENT, "emoji_tones", K.CONTACTS_SUGGEST,
    )

    companion object { const val CURRENT = "profile_current" }

    private fun read(): JSONObject = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())
    private fun write(o: JSONObject) { runCatching { file.parentFile?.mkdirs(); file.writeText(o.toString()) } }

    fun names(): List<String> = read().keys().asSequence().toList().sorted()
    val current: String? get() = prefs.string(CURRENT).ifEmpty { null }

    fun save(name: String) {
        val snap = JSONObject()
        for ((k, v) in prefs.sp.all) {
            if (k in skip || v == null) continue
            snap.put(k, when (v) {
                is Boolean -> JSONArray(listOf("b", v)); is Int -> JSONArray(listOf("i", v)); is Long -> JSONArray(listOf("l", v))
                is Float -> JSONArray(listOf("f", v.toDouble())); is String -> JSONArray(listOf("s", v))
                is Set<*> -> JSONArray(listOf("t", JSONArray(v.map { it.toString() }))); else -> continue
            })
        }
        write(read().put(name, snap))
        prefs.putString(CURRENT, name)
    }

    fun apply(name: String): Boolean {
        val snap = read().optJSONObject(name) ?: return false
        val e = prefs.sp.edit()
        for (k in snap.keys()) {
            if (k in skip) continue
            val a = snap.optJSONArray(k) ?: continue
            when (a.optString(0)) {
                "b" -> e.putBoolean(k, a.optBoolean(1)); "i" -> e.putInt(k, a.optInt(1)); "l" -> e.putLong(k, a.optLong(1))
                "f" -> e.putFloat(k, a.optDouble(1).toFloat()); "s" -> e.putString(k, a.optString(1))
                "t" -> e.putStringSet(k, a.optJSONArray(1)?.let { s -> (0 until s.length()).map { s.getString(it) }.toSet() } ?: emptySet())
            }
        }
        e.putString(CURRENT, name).apply()
        return true
    }

    fun delete(name: String) {
        write(read().apply { remove(name) })
        if (current == name) prefs.putString(CURRENT, "")
    }

    /** The profile after the current one, for the Quick page of the keyboard. */
    fun next(): String? {
        val all = names()
        if (all.isEmpty()) return null
        return all[(all.indexOf(current) + 1) % all.size]
    }
}
