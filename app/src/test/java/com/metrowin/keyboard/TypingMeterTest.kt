package com.metrowin.keyboard

import com.metrowin.keyboard.ime.TypingMeter
import org.junit.Assert.*
import org.junit.Test

/** The speed and the counts shown on the space bar. */
class TypingMeterTest {
    private var now = 1_000_000L
    private val meter = TypingMeter { now }

    private fun type(keys: Int, gapMs: Long) { repeat(keys) { meter.key(); now += gapMs } }

    @Test fun nothingIsShownBeforeThereIsEnoughToTell() {
        assertNull(meter.wpm())
        type(3, 200)
        assertNull(meter.wpm())
    }

    @Test fun fiveKeysASecondIsAboutSixtyWordsAMinute() {
        type(50, 200)
        val w = meter.wpm()!!
        assertTrue("wpm $w", w in 55..64)
    }

    @Test fun aSlowTypistIsSlower() {
        type(25, 500)
        val w = meter.wpm()!!
        assertTrue("wpm $w", w in 20..28)
    }

    @Test fun aPauseLowersTheSpeedGentlyAndALongOneShowsTheAverage() {
        type(50, 200)
        val typing = meter.wpm()!!
        now += 1_500
        val shortPause = meter.wpm()!!
        assertTrue("$shortPause < $typing", shortPause < typing && shortPause > typing / 2)
        now += 10_000          // a long thought
        val after = meter.wpm()!!
        assertEquals("the average of the session, which the thought did not lower", typing.toFloat(), after.toFloat(), 8f)
    }

    @Test fun onlyTheLastSecondsCountWhileTyping() {
        type(40, 400)                 // slow, a while ago
        now += 9_000                  // then a pause shorter than the window can forget
        type(60, 150)                 // then fast
        val w = meter.wpm()!!
        assertTrue("wpm $w", w > 70)
    }

    @Test fun aSwipedWordCountsItsLettersAndTheTimeItTookToDraw() {
        meter.key(6, extraMs = 700); now += 1_000
        meter.key(7, extraMs = 800); now += 1_000
        val w = meter.wpm()!!
        assertTrue("wpm $w", w in 30..120)
    }

    @Test fun wordsAndLettersAreCountedAsTheyAreWritten() {
        meter.written("Hello ")
        meter.written("wörld, ")
        meter.written("it is 12:30 ")
        assertEquals(5, meter.words)                // Hello, wörld, it, is, 12:30
        assertEquals("letters only: no digits, no marks", 14, meter.letters)
        meter.written("日本語 ")
        assertEquals(6, meter.words); assertEquals(17, meter.letters)
    }

    @Test fun aNewFieldStartsAgain() {
        type(30, 200); meter.written("some words here ")
        meter.reset()
        assertEquals(0, meter.words); assertEquals(0, meter.letters); assertNull(meter.wpm())
    }
}
