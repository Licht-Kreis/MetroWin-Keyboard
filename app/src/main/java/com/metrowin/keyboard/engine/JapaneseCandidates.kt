package com.metrowin.keyboard.engine

/**
 * What the bar offers for rōmaji that is being typed when there is no dictionary to convert it with (it is still loading, is not
 * installed, or conversion is switched off): the hiragana and the katakana, and, first, what was typed if it did not become kana
 * (English typed on the Japanese keyboard). A span of 0 means all of what is being composed.
 */
object JapaneseCandidates {
    fun fallback(buffer: RomajiBuffer): List<JaCandidate> {
        val hira = buffer.hiragana()
        val out = LinkedHashMap<String, JaCandidate>()
        fun put(text: String) { out.putIfAbsent(text, JaCandidate(text, 0)) }
        if (hira.any { it in 'a'..'z' }) { put(buffer.raw()); put(hira); put(buffer.katakana()) }
        else { put(hira); put(buffer.katakana()) }
        return out.values.toList()
    }
}
