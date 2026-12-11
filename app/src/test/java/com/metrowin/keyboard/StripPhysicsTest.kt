package com.metrowin.keyboard

import com.metrowin.keyboard.ui.StripPhysics
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

/** How the strip of suggestions moves: the notch at the bold word, flicks, the ends, and the ticks of vibration. */
class StripPhysicsTest {
    private val unit = 270f
    private val ticks = ArrayList<StripPhysics.Tick>()

    /** Ten words: the bold one (index 4) is at the rest position 0; the others are a word's width apart. */
    private fun strip(notch: Boolean = true): StripPhysics {
        val p = StripPhysics { ticks += it }
        val stops = FloatArray(10) { (it - 4) * unit }
        p.configure(-4 * unit, 5 * unit, 0f, unit, stops, if (notch) 4 else -1)
        p.reset(); ticks.clear()
        return p
    }

    /** Puts the strip at [x] the way a finger would (a drag, so the resistance applies and the ticks are heard), then silences the ticks. */
    private fun at(p: StripPhysics, x: Float) {
        p.grab()
        var guard = 0
        while (abs(p.position - x) > 1.5f && guard++ < 2000) p.drag(-(x - p.position) * 0.5f, guard * 8f)
        ticks.clear()
    }

    private fun run(p: StripPhysics, seconds: Float = 6f): Float {
        var t = 0f
        while (p.step(1f / 120f) && t < seconds) t += 1f / 120f
        return t
    }

    @Test fun aStripLetGoInsideTheNotchSettlesOnTheBoldWordWithoutBouncing() {
        val p = strip(); at(p, 70f)
        p.release(0f)
        var worst = 0f; var t = 0f
        while (p.step(1f / 120f) && t < 2f) { t += 1f / 120f; worst = minOf(worst, p.position) }
        assertEquals(0f, p.position, 0.01f)
        assertTrue("settled in ${t}s", t < 0.6f)
        assertTrue("overshoot $worst", worst > -8f)
    }

    @Test fun aFlickOutOfTheNotchLeavesIt() {
        val p = strip()
        p.grab(); p.release(-900f)          // the finger moving left throws the strip to the right
        run(p)
        assertTrue("went on to ${p.position}", p.position > unit * 0.5f)
    }

    @Test fun aSlowStripArrivingAtTheNotchIsCaught() {
        val p = strip(); at(p, 430f)
        p.release(1100f)                    // the strip moves towards the bold word and runs out of speed near it
        run(p)
        assertEquals(0f, p.position, 0.01f)
    }

    @Test fun aStripThatStopsAnywhereElseStays() {
        val p = strip(); at(p, 700f)
        p.release(0f)
        run(p)
        assertEquals(700f, p.position, 2f)
    }

    @Test fun withoutABoldWordThereIsNoNotch() {
        val p = strip(notch = false); at(p, 60f)
        p.release(0f)
        run(p)
        assertEquals(60f, p.position, 2f)
    }

    @Test fun theFingerMovesTheStripLessInTheNotch() {
        val p = strip()
        assertTrue(p.resistance(0f) < 0.4f)
        assertEquals(1f, p.resistance(unit), 0.001f)
        assertTrue("past the end", p.resistance(5 * unit + 50f) < 0.4f)
    }

    @Test fun pastTheEndItComesBackWithoutBouncingBack() {
        val p = strip(); at(p, 5 * unit)
        p.release(-4000f)
        run(p)
        assertEquals(5 * unit, p.position, 1f)
    }

    @Test fun theBoldWordGivesTheStrongTickOnArrivalAndOtherWordsALightOne() {
        val p = strip(); at(p, 3 * unit)
        // Drag back towards the bold word, slowly: the words in between give light ticks and the bold word the strong one, once.
        p.grab()
        var x = 3 * unit; var time = 0f
        while (x > -unit * 0.6f) { x -= 6f; p.drag(6f, time); time += 6f }
        assertEquals("strong ticks", 1, ticks.count { it == StripPhysics.Tick.NOTCH })
        assertTrue("light ticks", ticks.count { it == StripPhysics.Tick.ITEM } >= 2)
    }

    @Test fun aStripThatReturnsBecauseTheWordsChangedMakesNoSound() {
        val p = strip(); at(p, 3 * unit)
        p.returnToRest()
        run(p)
        assertEquals(0f, p.position, 0.5f)
        assertTrue("ticks: $ticks", ticks.isEmpty())
    }

    @Test fun lightTicksAreNotMoreFrequentThanTheFingerCanFeel() {
        val p = strip(); p.grab()
        var time = 0f
        // A very fast drag across many words: ticks are thinned out.
        repeat(100) { p.drag(-30f, time); time += 2f }
        val light = ticks.count { it == StripPhysics.Tick.ITEM }
        assertTrue("$light light ticks in ${time}ms", light <= time / StripPhysics.MIN_ITEM_TICK_MS + 1)
    }
}
