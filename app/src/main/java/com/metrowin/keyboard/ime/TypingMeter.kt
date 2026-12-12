package com.metrowin.keyboard.ime

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Speed and counts for the text the person is typing *now*, in the field they are in: it starts again in every field, and it is not the
 * statistics of the settings (those keep the whole history). No Android in here, so it can be tested.
 *
 *  - **Speed** is read from key presses: the usual measure, five key presses make a word. While typing it is the speed over the last few
 *    seconds, and only the time spent typing counts (a long thought does not lower it); after a pause it is the average of the session.
 *  - **Words and letters** are counted as each word is written (typed, corrected, taken from the bar, swiped) and never go down when
 *    something is deleted: it is what was typed, not what is left. The word still being typed is added by the caller.
 */
class TypingMeter(private val clock: () -> Long = System::currentTimeMillis) {
    var words = 0; private set
    var letters = 0; private set

    private class Entry(val at: Long, val count: Int, val extra: Long)
    private val recent = ArrayDeque<Entry>()
    private var totalKeys = 0
    private var activeMs = 0L
    private var lastKeyAt = 0L

    fun reset() { words = 0; letters = 0; recent.clear(); totalKeys = 0; activeMs = 0L; lastKeyAt = 0L }

    /** [count] key presses now. [extraMs] is time they took on top of the pause before them (a swiped word takes time to draw). */
    fun key(count: Int = 1, extraMs: Long = 0L) {
        if (count <= 0) return
        val now = clock()
        activeMs += (if (lastKeyAt == 0L) ACTIVE_FIRST else min(now - lastKeyAt, GAP_CAP)) + extraMs
        lastKeyAt = now
        totalKeys += count
        recent.addLast(Entry(now, count, extraMs))
        while (recent.size > 400) recent.removeFirst()
    }

    /** A piece of text was written: every run of characters between spaces that has a letter or a digit is a word; letters are counted without digits and marks. */
    fun written(text: String) {
        var inWord = false
        for (ch in text) {
            if (ch.isLetter()) letters++
            if (ch.isLetterOrDigit()) { if (!inWord) { words++; inWord = true } }
            else if (ch.isWhitespace()) inWord = false
        }
    }

    /** Words per minute now, or null while there is too little to tell. */
    fun wpm(): Int? {
        val now = clock()
        while (recent.isNotEmpty() && now - recent.first().at > WINDOW) recent.removeFirst()
        val keys = recent.sumOf { it.count }
        if (keys >= MIN_KEYS && now - lastKeyAt <= IDLE) {
            var active = ACTIVE_FIRST
            var previous = recent.first().at
            for ((i, e) in recent.withIndex()) {
                if (i > 0) active += min(e.at - previous, GAP_CAP)
                active += e.extra
                previous = e.at
            }
            active += min(now - lastKeyAt, GAP_CAP)          // a pause lowers it gently, not at once
            return (keys / 5.0 / (active / 60000.0)).roundToInt()
        }
        if (totalKeys >= MIN_KEYS && activeMs > 0) return (totalKeys / 5.0 / (activeMs / 60000.0)).roundToInt()
        return null
    }

    companion object {
        const val WINDOW = 10_000L        // the live speed is over the last ten seconds
        const val GAP_CAP = 1_800L        // a pause longer than this counts as this much typing time
        const val ACTIVE_FIRST = 400L
        const val IDLE = 4_000L           // after this long without a key, the average of the session is shown
        const val MIN_KEYS = 5
    }
}
