package com.metrowin.keyboard.engine

import java.util.Locale

/** Options the suggester reads at each call, so a settings change applies at once. */
data class SuggestOptions(
    val autocorrect: Boolean = true,
    val nextWord: Boolean = true,
    val phrases: Boolean = true,
    val blockOffensive: Boolean = true,
    val usePersonal: Boolean = true,
    /** Rank corrections by where the finger landed, the words around and what the user undid before (needs a [Corrector]). */
    val smart: Boolean = true,
)

/** What the bar shows while a word is being typed. [autocorrect] is the word that replaces [typed] when the user ends it. */
data class WordSuggestions(
    val typed: String, val candidates: List<String>, val autocorrect: String?, val typedIsKnown: Boolean,
    /** The best words with their scores (as in the dictionary, no case), the score of the automatic fix and whether two fixes were too alike: what [Polyglot] needs to put languages side by side. */
    val scored: List<Pair<String, Double>> = emptyList(), val autoScore: Double? = null, val ambiguous: Boolean = false,
)

/**
 * Turns a dictionary, the user's own model and a blocklist into suggestions: completions of the word being typed, typo
 * corrections, the likely next word, and a short phrase that continues the sentence. Everything on the phone.
 */
class Suggester(
    private val dictionary: WordDictionary,
    private val user: UserModel,
    private val blocklist: Blocklist,
    private val locale: Locale,
    private val seed: NextWordSeed = NextWordSeed.EMPTY,
    private val corrector: Corrector? = null,
    /** How much of the probability among the possible fixes the best one must hold to be applied by itself (the rest is only offered). */
    private val confidence: Double = CONFIDENCE,
) {
    private fun blocked(w: String, o: SuggestOptions) = o.blockOffensive && blocklist.contains(w)

    /** Is [word] something the user would not want "corrected": a dictionary word or one they have typed before. */
    fun isKnown(word: String): Boolean {
        val w = word.lowercase(locale)
        return dictionary.contains(w) || user.count(w) > 0 || w.any { it.isDigit() }
    }

    /** [touch]: for each letter of [typed], how likely each key near the tap was meant (null where not known). */
    /** [before] is the word two back, [after] the word that follows the one being typed (when it is typed in the middle of a text). */
    fun forTyped(typed: String, previous: String?, o: SuggestOptions, touch: List<Touch?>? = null, before: String? = null, after: String? = null): WordSuggestions {
        val lower = typed.lowercase(locale)
        // "l'amicho": the word is what follows the apostrophe; "l'" stays as it is and is put back on each suggestion.
        val cut = typed.indexOfFirst { Text.isApostrophe(it) }
        if (cut > 0 && cut < typed.length - 1 && !dictionary.contains(lower)) {
            val head = typed.substring(0, cut + 1)
            val r = forTyped(typed.substring(cut + 1), previous, o, touch?.drop(cut + 1), before, after)
            return WordSuggestions(typed, r.candidates.map { head + it }, r.autocorrect?.let { head + it }, r.typedIsKnown)
        }
        val known = isKnown(typed)
        val skip: (String) -> Boolean = { blocked(it, o) }
        val scores = LinkedHashMap<String, Double>()

        // Completions from the dictionary, lifted by what the user has typed and by the word that came before.
        for (c in dictionary.complete(lower, 12, skip)) scores[c.word] = c.score
        if (o.usePersonal) for ((w, n) in user.complete(lower, 6)) if (!blocked(w, o)) scores[w] = (scores[w] ?: 0.0) + 2.0 + Math.log1p(n.toDouble())
        // The words that usually follow the one before and start with these letters join the list even when they are too rare to be
        // among the first completions: the context may be what makes them the answer.
        val folded = Text.fold(lower)
        fun follower(w: String) { if (w != lower && w !in scores && !blocked(w, o) && Text.fold(w).startsWith(folded)) scores[w] = prefixScore(w, lower) }
        for ((w, _) in seed.after(previous)) follower(w)
        if (o.usePersonal) for ((w, _) in user.followers(previous ?: NextWordSeed.START, 20)) follower(w)
        for (w in scores.keys.toList()) scores[w] = scores[w]!! + contextBonus(w, previous, before, o)

        // The same word with an apostrophe ("cose" -> "cos'è"): offered even when the typed word is a real one.
        if (cut < 0) for (c in dictionary.withApostrophe(lower)) if (!blocked(c.word, o)) scores[c.word] = maxOf(scores[c.word] ?: 0.0, c.score + 1.0)

        // Typos: only when the word is not known, so a valid word is never "corrected" to a more common one.
        var fix: Candidate? = null
        var ambiguous = false
        if (!known && lower.length >= 2) {
            val maxD = if (lower.length <= 4) 1 else 2
            if (o.smart && corrector != null) {
                // Each neighbour is priced by how likely the slip was (the finger, the keyboard map) against how likely the word is
                // (its frequency, the word before it): the best one is not the nearest by spelling but the likeliest overall.
                // The first letter may have been a tap on a neighbouring key: where the finger says so, those keys' words are looked at too.
                val alt = touch?.getOrNull(0)?.filter { (k, p) -> p >= 0.05f && k != lower[0] }?.keys ?: corrector.neighbours(lower[0])
                val ranked = dictionary.similar(lower, maxD, 12, skip, alt)
                    .map { c -> Candidate(c.word, rescore(typed, c, previous, before, after, o, touch, corrector), c.distance) }
                    .sortedByDescending { it.score }
                for (c in ranked) scores[c.word] = maxOf(scores[c.word] ?: Double.NEGATIVE_INFINITY, c.score)
                fix = ranked.firstOrNull()
                // The readings share the probability by their scores: when the best does not hold enough of it, the user is shown the
                // candidates and nothing is changed on their behalf.
                ambiguous = ranked.size > 1 && 1.0 / ranked.sumOf { Math.exp(it.score - ranked[0].score) } < confidence
                if (cut < 0) split(lower, o)?.let { (pair, s) -> scores[pair] = s }
            } else {
                val near = dictionary.similar(lower, maxD, MAX_CANDIDATES, skip)
                for (c in near) scores[c.word] = maxOf(scores[c.word] ?: Double.NEGATIVE_INFINITY, c.score)
                fix = near.firstOrNull()?.let { best ->
                    var s = best.score
                    if (o.usePersonal && previous != null) s += user.followerCount(previous, best.word).coerceAtMost(3)
                    Candidate(best.word, s, best.distance)
                }
            }
        }

        val ordered = scores.entries.sortedByDescending { it.value }.map { it.key }.filter { it != lower }
        val auto = if (o.autocorrect && !known && fix != null && !ambiguous && lower.length >= 2 && isSafeFix(lower, fix) && !(o.usePersonal && user.isRejected(lower, fix.word))) fix.word else null
        val list = ArrayList<String>()
        if (auto != null) list += auto
        for (w in ordered) if (w != auto && list.size < MAX_CANDIDATES) list += w
        return WordSuggestions(
            typed, list.map { Text.matchCase(typed, it, locale) }, auto?.let { Text.matchCase(typed, it, locale) }, known,
            ordered.take(12).map { it to (scores[it] ?: 0.0) }, if (auto != null) fix?.score else null, ambiguous,
        )
    }

    private fun rescore(typed: String, c: Candidate, previous: String?, before: String?, after: String?, o: SuggestOptions, touch: List<Touch?>?, corrector: Corrector): Double {
        var s = Math.log1p(dictionary.frequency(c.word).toDouble()) - corrector.cost(typed, c.word, touch)
        if (c.distance == 0) s += ACCENT_BONUS
        s += contextBonus(c.word, previous, before, o)
        // The word that comes after, when the text is edited in the middle: the candidate must also lead to it.
        if (after != null) {
            if (o.usePersonal) user.followerCount(c.word, after).let { if (it > 0) s += 2.0 + Math.log1p(it.toDouble()) }
            seed.count(c.word, after).let { if (it > 0) s += 0.6 * Math.log1p(it.toDouble()) }
        }
        return s
    }

    /** The score of a completion as the dictionary gives it, for a word that is not among the first the dictionary offered. */
    private fun prefixScore(w: String, lower: String) =
        Math.log1p(dictionary.frequency(w).toDouble()) + (if (w.startsWith(lower)) 0.5 else 0.0) - 0.05 * (w.length - lower.length)

    /**
     * What the words around add to a word's score, the same for completions and for typo fixes: what is recent, what the user wrote
     * after the word before (two words of habit beat one: "ho una" makes "casa" likelier than "cosa"), what people write after it in
     * the shipped text, and whether the ending fits the one before (gender, number). No word before means the start of a sentence.
     */
    private fun contextBonus(w: String, previous: String?, before: String?, o: SuggestOptions): Double {
        var s = 0.0
        if (o.usePersonal) {
            s += RECENT * user.recency(w)
            user.followerCount(previous ?: NextWordSeed.START, w).let { if (it > 0) s += 2.5 + Math.log1p(it.toDouble()) }
            if (previous != null && before != null) user.followerCount("$before $previous", w).let { if (it > 0) s += 3.0 + Math.log1p(it.toDouble()) }
        }
        seed.count(previous, w).let { if (it > 0) s += 0.8 * Math.log1p(it.toDouble()) }
        if (previous != null) s += CLASS * seed.classBonus(previous, w)
        return s
    }

    /** "thankyou" -> "thank you": a missing space, offered but never applied by itself. */
    private fun split(lower: String, o: SuggestOptions): Pair<String, Double>? {
        if (lower.length < 5) return null
        var best: Pair<String, Double>? = null
        for (i in 2..lower.length - 2) {
            val l = lower.substring(0, i); val r = lower.substring(i)
            if (!dictionary.contains(l) || !dictionary.contains(r) || blocked(l, o) || blocked(r, o)) continue
            val s = minOf(Math.log1p(dictionary.frequency(l).toDouble()), Math.log1p(dictionary.frequency(r).toDouble()))
            // A short part ("il", "to") must be a very common word, or half the dictionary would split.
            if (s < (if (minOf(i, lower.length - i) <= 2) 11.0 else 6.0)) continue
            if (best == null || s > best.second) best = "$l $r" to s
        }
        return best?.let { it.first to it.second - 1.0 }
    }

    /** A fix must be a real step up: one edit on a short word, an accent only, or a clearly more common neighbour. */
    private fun isSafeFix(typed: String, fix: Candidate): Boolean {
        if (typed.any { it.isDigit() }) return false
        if (fix.distance == 0) return true
        if (typed.length <= 2) return false
        return fix.distance <= (if (typed.length <= 4) 1 else 2)
    }

    /** Words likely to come after [previous] (and [before], the word before that), best first. */
    fun nextWords(previous: String?, before: String?, limit: Int, o: SuggestOptions): List<String> = nextWordsScored(previous, before, limit, o).map { it.first }

    fun nextWordsScored(previous: String?, before: String?, limit: Int, o: SuggestOptions): List<Pair<String, Double>> {
        if (!o.nextWord) return emptyList()
        val ctx = previous ?: NextWordSeed.START
        val pair = if (o.usePersonal) user.followers(ctx, 8) else emptyList()
        val triple = if (o.usePersonal && previous != null && before != null) user.followers("$before $previous", 8) else emptyList()
        val shipped = seed.after(previous)
        val candidates = LinkedHashSet<String>()
        for (l in listOf(triple, pair, shipped)) for ((w, _) in l) if (!blocked(w, o)) candidates += w
        // Nothing known: the most common words of the language are a fair guess, so the bar is never empty.
        if (candidates.size < limit) for (c in dictionary.top(limit * 2) { blocked(it, o) }) candidates += c.word

        // Each word's probability is built up from the plain frequency of the word, through what people write after the word before
        // (the shipped text), to what this user wrote after it, to what they wrote after the two words before. Every step trusts its
        // counts as much as it has seen (Witten-Bell: n / (n + kinds)), so one habit seen once beats the crowd a little, ten times a lot.
        val (nSeed, kSeed) = seed.stats(previous)
        val (nPair, kPair) = if (pair.isEmpty()) 0 to 0 else user.followerStats(ctx)
        val tripleKey = "$before $previous"
        val (nTriple, kTriple) = if (triple.isEmpty()) 0 to 0 else user.followerStats(tripleKey)
        val all = (dictionary.totalFrequency + dictionary.size).toDouble().coerceAtLeast(1.0)
        return candidates.map { w ->
            var p = (dictionary.frequency(w) + 1.0) / all
            if (nSeed > 0) { val l = nSeed.toDouble() / (nSeed + kSeed); p = l * seed.count(previous, w) / nSeed + (1 - l) * p }
            if (nPair > 0) { val l = nPair.toDouble() / (nPair + kPair); p = l * user.followerCount(ctx, w) / nPair + (1 - l) * p }
            if (nTriple > 0) { val l = nTriple.toDouble() / (nTriple + kTriple); p = l * user.followerCount(tripleKey, w) / nTriple + (1 - l) * p }
            w to Math.log(p)
        }.sortedByDescending { it.second }.take(limit)
    }

    /** A short phrase (2 or 3 words) that continues from [previous], built from the user's own habits, or null. */
    fun phrase(previous: String?, o: SuggestOptions): String? {
        if (!o.phrases || !o.usePersonal || previous == null) return null
        val words = ArrayList<String>()
        var cur = previous
        val used = HashSet<String>().apply { add(previous) }
        repeat(3) {
            val top = user.followers(cur!!, 1).firstOrNull() ?: return@repeat
            // Only follow habits that are strong enough to be worth a tap.
            if (top.second < 2 || top.first in used || blocked(top.first, o)) return@repeat
            words += top.first; used += top.first; cur = top.first
        }
        return if (words.size >= 2) words.joinToString(" ") else null
    }

    internal companion object {
        /** The most words offered for one typed word: the bar shows three and the finger slides the rest in (twelve with the typed word itself). */
        const val MAX_CANDIDATES = 11
        const val CONFIDENCE = 0.8      // a fix must hold this share of the probability among the fixes to be applied without asking
        const val RECENT = 0.8          // a word typed a moment ago is likelier to be typed again (names, the topic of the talk)
        const val CLASS = 0.5           // weight of the "does the ending fit the word before" signal
        const val ACCENT_BONUS = 4.0    // the same word with its accents is nearly always what was meant
    }
}
