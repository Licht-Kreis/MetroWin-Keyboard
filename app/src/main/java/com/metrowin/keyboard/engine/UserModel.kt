package com.metrowin.keyboard.engine

import java.io.BufferedReader
import java.io.Writer

/**
 * What the keyboard has learned from this user, kept only on the phone: how often each word was typed, and which word
 * followed which. It is the whole "machine learning" of the keyboard: counts, with the oldest and rarest dropped when the
 * model grows past its limits. One model per language.
 */
class UserModel(private val maxWords: Int = 20_000, private val maxPairs: Int = 60_000) {
    private companion object {
        const val MAX_REJECTED = 2_000
        const val RECENT_WINDOW = 300     // a word typed within the last 300 learned words counts as "recent", the newer the more
    }

    private val unigrams = java.util.TreeMap<String, Int>()      // sorted, so "what starts with" is a range, not a scan
    private val seenAt = HashMap<String, Long>()                // when each word was last typed (not saved: it is about this stretch of writing)
    private var tick = 0L
    private val bigrams = HashMap<String, HashMap<String, Int>>()
    private var pairCount = 0
    private val rejected = LinkedHashSet<String>()      // "typed<TAB>correction" pairs the user undid

    @Volatile var dirty = false
        private set

    @Synchronized fun count(word: String): Int = unigrams[word] ?: 0

    /** The user took back the automatic correction of [typed] to [fix]: it is not made again. */
    @Synchronized fun reject(typed: String, fix: String) {
        if (rejected.add("$typed\t$fix")) {
            if (rejected.size > MAX_REJECTED) rejected.remove(rejected.first())
            dirty = true
        }
    }

    /** Forgets every correction of [typed] that was undone, so the word can be corrected again (or kept, once added). */
    @Synchronized fun clearRejected(typed: String) { if (rejected.removeAll { it.startsWith(typed + "	") }) dirty = true }

    @Synchronized fun isRejected(typed: String, fix: String) = rejected.contains("$typed\t$fix")

    @Synchronized fun learn(previous: String?, word: String) = learn(null, previous, word)

    /** Also remembers the three words in a row: they are kept like a pair whose first part is "[before] [previous]". */
    @Synchronized fun learn(before: String?, previous: String?, word: String) {
        if (word.isEmpty()) return
        unigrams[word] = (unigrams[word] ?: 0) + 1
        seenAt[word] = ++tick
        if (seenAt.size > 2 * RECENT_WINDOW) seenAt.values.removeAll { tick - it > RECENT_WINDOW }
        if (!previous.isNullOrEmpty()) {
            addPair(previous, word)
            if (!before.isNullOrEmpty()) addPair("$before $previous", word)
        }
        dirty = true
        if (unigrams.size > maxWords * 5 / 4 || pairCount > maxPairs * 5 / 4) prune()
    }

    private fun addPair(previous: String, word: String) {
        val next = bigrams.getOrPut(previous) { HashMap() }
        val c = next[word]
        if (c == null) pairCount++
        next[word] = (c ?: 0) + 1
    }

    /** Words that followed [previous] (most often first). */
    @Synchronized fun followers(previous: String, limit: Int): List<Pair<String, Int>> =
        bigrams[previous]?.entries?.sortedByDescending { it.value }?.take(limit)?.map { it.key to it.value } ?: emptyList()

    @Synchronized fun followerCount(previous: String, word: String) = bigrams[previous]?.get(word) ?: 0

    /** How many times anything followed [previous] and how many different words did: what turns a count into a probability. */
    @Synchronized fun followerStats(previous: String): Pair<Int, Int> =
        bigrams[previous]?.let { m -> m.values.sum() to m.size } ?: (0 to 0)

    /** 1 for a word just typed, falling to 0 over the last [RECENT_WINDOW] words learned; 0 for one not typed lately. */
    @Synchronized fun recency(word: String): Double =
        seenAt[word]?.let { (1.0 - (tick - it).toDouble() / RECENT_WINDOW).coerceAtLeast(0.0) } ?: 0.0

    /** Learned words that start with [prefix], most used first. */
    @Synchronized fun complete(prefix: String, limit: Int): List<Pair<String, Int>> {
        val out = ArrayList<Pair<String, Int>>(limit + 1)
        for ((w, n) in unigrams.subMap(prefix, false, prefix + Character.MAX_VALUE, true)) {
            if (out.size == limit && n <= out.last().second) continue
            var pos = out.size
            while (pos > 0 && out[pos - 1].second < n) pos--
            out.add(pos, w to n)
            if (out.size > limit) out.removeAt(out.size - 1)
        }
        return out
    }

    /** The learned words that contain [filter] (all when empty), most used first, with how many times each was typed. */
    @Synchronized fun words(filter: String, limit: Int): List<Pair<String, Int>> =
        unigrams.entries.filter { filter.isEmpty() || it.key.contains(filter) }.sortedByDescending { it.value }.take(limit).map { it.key to it.value }

    /** Forgets one word (the user rejected it). */
    @Synchronized fun forget(word: String) {
        seenAt.remove(word)
        if (unigrams.remove(word) != null) dirty = true
        bigrams.remove(word)?.let { pairCount -= it.size }
        for (m in bigrams.values) if (m.remove(word) != null) pairCount--
    }

    @Synchronized fun clear() {
        unigrams.clear(); bigrams.clear(); pairCount = 0; rejected.clear(); seenAt.clear(); dirty = true
    }

    @Synchronized fun isEmpty() = unigrams.isEmpty()

    /** Halves every count and drops what falls to zero: recent habits win, one-off words disappear. */
    private fun prune() {
        val u = unigrams.entries.iterator()
        while (u.hasNext()) { val e = u.next(); e.setValue(e.value / 2); if (e.value == 0) u.remove() }
        pairCount = 0
        val b = bigrams.entries.iterator()
        while (b.hasNext()) {
            val m = b.next()
            val it = m.value.entries.iterator()
            while (it.hasNext()) { val e = it.next(); e.setValue(e.value / 2); if (e.value == 0) it.remove() }
            if (m.value.isEmpty()) b.remove() else pairCount += m.value.size
        }
        while (unigrams.size > maxWords) {
            unigrams.entries.minByOrNull { it.value }?.let { unigrams.remove(it.key) } ?: break
        }
    }

    /** Text format: "U\tword\tcount", "B\tprevious\tword\tcount" and "X\ttyped\tcorrection" (undone corrections), one per line. */
    @Synchronized fun write(out: Writer) {
        for ((w, c) in unigrams) out.append("U\t").append(w).append('\t').append(c.toString()).append('\n')
        for ((p, m) in bigrams) for ((w, c) in m) out.append("B\t").append(p).append('\t').append(w).append('\t').append(c.toString()).append('\n')
        for (r in rejected) out.append("X\t").append(r).append('\n')
        dirty = false
    }

    @Synchronized fun read(reader: BufferedReader) {
        unigrams.clear(); bigrams.clear(); pairCount = 0; rejected.clear(); seenAt.clear()
        reader.forEachLine { line ->
            val f = line.split('\t')
            when {
                f.size == 3 && f[0] == "U" -> f[2].toIntOrNull()?.let { unigrams[f[1]] = it }
                f.size == 3 && f[0] == "X" -> rejected.add(f[1] + "\t" + f[2])
                f.size == 4 && f[0] == "B" -> f[3].toIntOrNull()?.let { bigrams.getOrPut(f[1]) { HashMap() }[f[2]] = it; pairCount++ }
            }
        }
        dirty = false
    }
}

/** (hello)Words the keyboard never suggests, never corrects to and never learns: a list per language plus the user's own. */
class Blocklist {
    private val words = HashSet<String>()

    fun add(list: Collection<String>) { list.forEach { val w = it.trim().lowercase(); if (w.isNotEmpty() && !w.startsWith("#")) words += w } }
    fun contains(word: String) = words.contains(word.lowercase()) || words.contains(Text.fold(word))
    fun clear() = words.clear()
    val size get() = words.size

    companion object {
        fun parse(text: String): List<String> = text.split('\n', ',', ';').map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    }
}
