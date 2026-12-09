package com.metrowin.keyboard

import com.metrowin.keyboard.engine.*
import com.metrowin.keyboard.layout.LanguageLayout
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import java.util.Random
import kotlin.math.exp

/**
 * Measures the whole prediction engine on the word lists and bigrams that ship with the app: how many keystrokes the bar saves
 * (completion with the word before known), how often the next word is among the three shown, how a thumb's typos are fixed (right,
 * wrong, left alone) and how long one answer takes. Contexts are drawn as people write them (by the counts of the shipped bigrams).
 * Prints a BENCH line per language; the asserts only guard against a regression.
 */
class PredictionBenchmarkTest {
    private class Lang(val id: String, val locale: Locale) {
        val dict = File("src/main/assets/dictionaries/$id.txt").bufferedReader().use { WordDictionary.parse(it, locale) }
        val seed = File("src/main/assets/bigrams/$id.txt").bufferedReader().use { NextWordSeed.parse(it) }
        val layout = LanguageLayout.parse(File("src/main/assets/layouts/$id.mwl").readText(), true)!!
        val grid = KeyGrid.of(layout)
        val keys = layout.rows.flatten().filter { it.length == 1 }.map { it[0] }
        val suggester = Suggester(dict, UserModel(), Blocklist(), locale, seed, Corrector(grid))
        val pairs: List<Triple<String, String, Int>> = seed.followers.flatMap { (p, l) -> if (p == NextWordSeed.START) emptyList() else l.map { Triple(p, it.first, it.second) } }
            .filter { dict.contains(it.first) && dict.contains(it.second) }
    }

    private fun sample(l: Lang, rnd: Random, n: Int, ok: (Triple<String, String, Int>) -> Boolean): List<Triple<String, String, Int>> {
        val pool = l.pairs.filter(ok)
        val cum = LongArray(pool.size); var acc = 0L
        pool.forEachIndexed { i, t -> acc += t.third; cum[i] = acc }
        return List(n) {
            val r = (rnd.nextDouble() * acc).toLong()
            var lo = 0; var hi = cum.size - 1
            while (lo < hi) { val m = (lo + hi) / 2; if (cum[m] < r) lo = m + 1 else hi = m }
            pool[lo]
        }
    }

    private fun pct(a: Int, b: Int) = if (b == 0) 0.0 else 1000 * a / b / 10.0

    /** Typos from a simulated thumb, the word before known: how often the first choice is right, and what the automatic fix does. */
    private fun typos(l: Lang, suggester: Suggester): String {
        val o = SuggestOptions()
        val rnd = Random(23)
        val sigma = 0.3f
        val pool = sample(l, rnd, 6000) { it.second.length in 4..10 && it.second.all { c -> c in l.keys } }
        var total = 0; var first = 0; var auto = 0; var autoRight = 0
        var nanos = 0L
        for ((p, w, _) in pool) {
            if (total >= 2000) break
            val typed = StringBuilder(); val touch = ArrayList<Touch?>()
            for (c in w) {
                val (cx, cy) = l.grid.position(c)!!
                val x = cx + rnd.nextGaussian().toFloat() * sigma; val y = cy + rnd.nextGaussian().toFloat() * sigma * KeyGrid.ROW_PITCH
                val near = l.keys.mapNotNull { k -> l.grid.position(k)?.let { (kx, ky) -> k to (x - kx) * (x - kx) + ((y - ky) / KeyGrid.ROW_PITCH) * ((y - ky) / KeyGrid.ROW_PITCH) } }
                typed.append(near.minByOrNull { it.second }!!.first)
                touch += near.mapNotNull { (k, d2) -> exp(-d2 / (2 * sigma * sigma)).takeIf { it > 0.05f }?.let { k to it } }.toMap()
            }
            val t = typed.toString()
            if (t == w || l.dict.contains(t)) continue
            total++
            val t0 = System.nanoTime()
            val r = suggester.forTyped(t, p, o, touch)
            nanos += System.nanoTime() - t0
            if (r.candidates.firstOrNull()?.lowercase() == w) first++
            if (r.autocorrect != null) { auto++; if (r.autocorrect!!.lowercase() == w) autoRight++ }
        }
        return "typos($total): top1 ${pct(first, total)}% auto ${pct(auto, total)}% right ${pct(autoRight, total)}% wrong ${pct(auto - autoRight, total)}% (${"%.2f".format(nanos / 1e6 / total.coerceAtLeast(1))} ms/call)"
    }

    private fun run(id: String, locale: Locale) {
        val l = Lang(id, locale)
        val o = SuggestOptions()
        val rnd = Random(11)

        // 1. Completion: the letters typed before the word is among the three shown, with the word before known.
        val comp = sample(l, rnd, 1500) { it.second.length >= 3 }
        var saved = 0.0
        val t0 = System.nanoTime()
        for ((p, w, _) in comp) {
            var k = w.length
            for (i in 1 until w.length) if (l.suggester.forTyped(w.substring(0, i), p, o).candidates.take(3).any { it.equals(w, true) }) { k = i; break }
            saved += (w.length - k).toDouble() / w.length
        }
        val msPerCall = (System.nanoTime() - t0) / 1e6 / comp.size / 3.0

        // 2. Next word: the word is among the first three offered after the word before it.
        val next = sample(l, rnd, 3000) { true }
        var top1 = 0; var top3 = 0
        for ((p, w, _) in next) {
            val r = l.suggester.nextWords(p, null, 3, o)
            if (r.firstOrNull() == w) top1++
            if (w in r) top3++
        }
        println("BENCH $id: saved ${"%.1f".format(100 * saved / comp.size)}% of keystrokes (${"%.2f".format(msPerCall)} ms/call), next top1 ${pct(top1, next.size)}% top3 ${pct(top3, next.size)}%, ${typos(l, l.suggester)}")
        assertTrue("$id: nothing saved", saved > 0)
    }

    /** What the share of probability a fix must hold to be applied by itself buys: right fixes against wrong ones. */
    @Test fun confidenceSweep() {
        for ((id, loc) in listOf("it" to Locale.ITALIAN, "en" to Locale.ENGLISH)) {
            val l = Lang(id, loc)
            for (c in listOf(0.5, 0.6, 0.7, 0.8, 0.9)) println("BENCH conf $c $id " + typos(l, Suggester(l.dict, UserModel(), Blocklist(), loc, l.seed, Corrector(l.grid), c)))
        }
    }

    @Test fun italian() = run("it", Locale.ITALIAN)
    @Test fun english() = run("en", Locale.ENGLISH)
}
