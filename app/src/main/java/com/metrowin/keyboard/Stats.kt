package com.metrowin.keyboard

import org.json.JSONObject

/**
 * Typing statistics, only when the user turns them on and only on the phone: how many words and keys, how many automatic corrections
 * (and how many were taken back), how many characters were deleted, how fast, and which letters are most often deleted right after they
 * were typed (the keys that are missed). Counts only: no text is kept.
 */
class Stats(private val prefs: Prefs, private val now: () -> Long = System::currentTimeMillis) {
    private var data: JSONObject? = null
    private var pending = 0
    private var lastKeyAt = 0L
    private var lastChar: String? = null

    private fun load(): JSONObject = data ?: runCatching { JSONObject(prefs.string(K.STATS, "{}")) }.getOrDefault(JSONObject()).also { data = it }

    val on get() = prefs.statsOn

    private fun add(key: String, by: Long = 1) { val d = load(); d.put(key, d.optLong(key) + by); touch() }

    private fun touch() { if (++pending >= 25) save() }

    fun save() { val d = data ?: return; if (pending > 0) { prefs.putString(K.STATS, d.toString()); pending = 0 } }

    /** A key was typed ([ch] is the letter, or null for space and the like). Time between keys under two seconds counts as typing time. */
    fun key(ch: String?) {
        if (!on) return
        val t = now()
        if (lastKeyAt != 0L && t - lastKeyAt < 2000) add("ms", t - lastKeyAt)
        lastKeyAt = t
        lastChar = ch
        add("keys")
    }

    fun word() { if (on) add("words") }
    fun corrected() { if (on) add("corrected") }
    fun undone() { if (on) add("undone") }

    /** Backspace: a character was deleted; if it came right after a letter, that letter counts as missed. */
    fun deleted() {
        if (!on) return
        add("deleted")
        val ch = lastChar
        if (ch != null && now() - lastKeyAt < 1500) {
            val m = load().optJSONObject("miss") ?: JSONObject().also { load().put("miss", it) }
            m.put(ch, m.optInt(ch) + 1)
            lastChar = null
        }
    }

    fun get(key: String) = load().optLong(key)

    /** The letters deleted most often right after being typed, with how many times. */
    fun misses(limit: Int): List<Pair<String, Int>> {
        val m = load().optJSONObject("miss") ?: return emptyList()
        return m.keys().asSequence().map { it to m.optInt(it) }.sortedByDescending { it.second }.take(limit).toList()
    }

    /** About how many words a minute; 0 until there is enough typing to say. */
    fun wordsPerMinute(): Int { val ms = get("ms"); return if (ms < 30_000) 0 else (get("words") * 60_000.0 / ms).toInt() }

    /** A share of the keys that were deleted: when it is high, a new calibration may help. */
    fun deleteShare(): Int { val k = get("keys"); return if (k < 200) 0 else (get("deleted") * 100 / k).toInt() }

    fun reset() { data = JSONObject(); pending = 1; save() }
}
