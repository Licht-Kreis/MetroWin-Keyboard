package com.metrowin.keyboard.engine

import java.io.BufferedReader
import kotlin.math.ln

/**
 * Which words usually follow which, shipped with the app so the next-word bar helps from the first day. Read only; what the user
 * types is learned in [UserModel] and wins over this. File lines: "previous<TAB>word<TAB>count<TAB>word<TAB>count...", "^" is the
 * start of a sentence.
 */
class NextWordSeed(val followers: Map<String, List<Pair<String, Int>>>) {
    private val index: Map<String, Map<String, Int>> by lazy { followers.mapValues { it.value.toMap() } }

    /** The words that follow [previous] (null: the start of a sentence), most common first. */
    fun after(previous: String?): List<Pair<String, Int>> = followers[previous ?: START].orEmpty()

    /** How often [word] follows [previous] in the shipped text; 0 if it is not among the common followers. */
    fun count(previous: String?, word: String): Int = index[previous ?: START]?.get(word) ?: 0

    /** Total of the listed counts after [previous] and how many different words are listed: what turns a count into a probability. */
    fun stats(previous: String?): Pair<Int, Int> = after(previous).let { l -> l.sumOf { it.second } to l.size }

    /**
     * How much more (or less) likely a word that ends like [word] is after a word that ends like [previous], in log units, from the
     * shipped text. It is what carries "una" -> "casa" (feminine after feminine) to words that were never seen together.
     */
    fun classBonus(previous: String, word: String): Double {
        val t = classes
        if (t.total == 0) return 0.0
        val pc = ending(previous); val wc = ending(word)
        val row = t.row[pc] ?: return 0.0
        val pair = t.pair["$pc|$wc"] ?: 0
        val col = t.col[wc] ?: 0
        val lift = ln((pair + 1.0) / (row + CLASS_SMOOTH)) - ln((col + 1.0) / (t.total + CLASS_SMOOTH))
        return lift.coerceIn(-1.0, 1.5)
    }

    private class Classes(val pair: Map<String, Int>, val row: Map<String, Int>, val col: Map<String, Int>, val total: Int)

    private val classes: Classes by lazy {
        val pair = HashMap<String, Int>(); val row = HashMap<String, Int>(); val col = HashMap<String, Int>()
        var total = 0
        for ((p, list) in followers) {
            if (p == START) continue
            val pc = ending(p)
            for ((w, n) in list) {
                val wc = ending(w)
                pair.merge("$pc|$wc", n, Int::plus); row.merge(pc, n, Int::plus); col.merge(wc, n, Int::plus); total += n
            }
        }
        Classes(pair, row, col, total)
    }

    companion object {
        const val START = "^"
        private const val CLASS_SMOOTH = 200.0
        val EMPTY = NextWordSeed(emptyMap())

        /** The last two letters, without accents: the cheap stand-in for gender, number and verb form. */
        private fun ending(w: String): String = Text.fold(w).takeLast(2)

        fun parse(reader: BufferedReader): NextWordSeed {
            val map = HashMap<String, List<Pair<String, Int>>>()
            reader.forEachLine { line ->
                val f = line.split('\t')
                if (f.size < 3) return@forEachLine
                val pairs = (1 until f.size - 1 step 2).mapNotNull { i -> f[i + 1].toIntOrNull()?.let { f[i] to it } }
                if (pairs.isNotEmpty()) map[f[0]] = pairs
            }
            return NextWordSeed(map)
        }
    }
}
