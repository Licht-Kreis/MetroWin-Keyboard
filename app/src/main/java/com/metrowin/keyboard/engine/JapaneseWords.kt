package com.metrowin.keyboard.engine

import android.content.Context

/**
 * A small list of common Japanese words: the kana they are read in and the way they are usually written, so that "にほん" can be offered
 * as 日本. It is not a conversion of whole sentences (that needs a real dictionary): a word is found only when everything typed is its
 * reading, and the longer words that begin with it are offered as completions.
 */
class JapaneseWords private constructor(private val byReading: Map<String, List<String>>) {
    /** The writings of [reading], likeliest first; none if it is not in the list. */
    fun exact(reading: String): List<String> = byReading[reading].orEmpty()

    /** Words that begin with [prefix] (and are longer), shortest first: what could be meant, as their usual writing. */
    fun completions(prefix: String, limit: Int): List<String> =
        byReading.entries.asSequence().filter { it.key.length > prefix.length && it.key.startsWith(prefix) }
            .sortedBy { it.key.length }.map { it.value.first() }.distinct().take(limit).toList()

    companion object {
        fun parse(text: String): JapaneseWords {
            val map = LinkedHashMap<String, List<String>>()
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val tab = line.indexOf('\t')
                if (tab <= 0) continue
                val writings = line.substring(tab + 1).split(' ').filter { it.isNotEmpty() }
                if (writings.isNotEmpty()) map[line.substring(0, tab)] = writings
            }
            return JapaneseWords(map)
        }

        @Volatile private var cache: JapaneseWords? = null

        /** The list that comes with the app, read once. */
        fun load(context: Context): JapaneseWords = cache ?: synchronized(this) {
            cache ?: runCatching { context.assets.open("ja/words.tsv").bufferedReader().use { parse(it.readText()) } }
                .getOrElse { parse("") }.also { cache = it }
        }
    }
}

/** What the bar offers for the rōmaji being typed, the one that space writes first. */
object JapaneseCandidates {
    /**
     * Hiragana first; then the words written in kanji that it reads as, then katakana, then longer words that begin with it. Letters that
     * did not become kana (English typed on the Japanese keyboard) put what was typed first instead. At most [max].
     */
    fun build(buffer: RomajiBuffer, words: JapaneseWords?, max: Int): List<String> {
        val hira = buffer.hiragana()
        val out = LinkedHashSet<String>()
        val latin = hira.any { it in 'a'..'z' }
        if (latin) { out += buffer.raw(); out += hira; out += buffer.katakana() }
        else {
            out += hira
            words?.exact(hira)?.let { out += it }
            out += buffer.katakana()
            if (words != null && hira.length >= 2) out += words.completions(hira, 4)
        }
        return out.take(max)
    }
}
