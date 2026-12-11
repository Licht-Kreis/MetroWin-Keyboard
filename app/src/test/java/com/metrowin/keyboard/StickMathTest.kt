package com.metrowin.keyboard

import com.metrowin.keyboard.layout.Key
import com.metrowin.keyboard.layout.KeyType
import com.metrowin.keyboard.ui.StickGeometry
import com.metrowin.keyboard.ui.StickMath
import org.junit.Assert.*
import org.junit.Test

/** The pointing stick: how the pull becomes speed and vibration, and where the stick sits. */
class StickMathTest {
    @Test fun nothingMovesInsideTheDeadZone() {
        assertEquals(0f, StickMath.charsPerSecond(StickMath.DEAD * 0.9f), 0f)
        assertEquals(0f, StickMath.linesPerSecond(-StickMath.DEAD * 0.9f), 0f)
        assertEquals(0f, StickMath.haptic(StickMath.DEAD * 0.9f), 0f)
    }

    @Test fun theSpeedGrowsWithThePullInBothDirectionsAndHasASlowStart() {
        var last = 0f
        for (i in 16..100 step 4) {
            val v = StickMath.charsPerSecond(i / 100f)
            assertTrue("faster at $i%", v > last); last = v
            assertEquals(-v, StickMath.charsPerSecond(-i / 100f), 0.0001f)
        }
        assertTrue("slow start: ${StickMath.charsPerSecond(0.2f)}", StickMath.charsPerSecond(0.2f) < 4f)
        assertEquals(StickMath.CHARS_MAX, StickMath.charsPerSecond(1f), 0.01f)
        assertTrue("lines are slower than letters", StickMath.linesPerSecond(1f) < StickMath.charsPerSecond(1f))
    }

    @Test fun theVibrationGrowsWithThePullAndComesFasterTheHarderItIs() {
        var strength = 0f; var gap = 1000f
        for (i in 16..100 step 6) {
            val s = StickMath.haptic(i / 100f); val g = StickMath.hapticInterval(i / 100f)
            assertTrue("stronger at $i%", s > strength); assertTrue("faster at $i%", g < gap)
            strength = s; gap = g
        }
        assertEquals(1f, StickMath.haptic(1f), 0.001f)
        assertTrue(StickMath.haptic(0.16f) < 0.2f)
    }

    @Test fun aStraightPullStaysStraightAndADiagonalOneDoesNot() {
        assertEquals(0f, StickMath.straighten(0.8f, 0.2f).second, 0f)
        assertEquals(0f, StickMath.straighten(0.2f, -0.8f).first, 0f)
        val d = StickMath.straighten(0.7f, 0.6f)
        assertEquals(0.7f, d.first, 0f); assertEquals(0.6f, d.second, 0.0001f)
    }

    private fun steps(nx: Float, ny: Float, seconds: Float): Triple<Int, Int, Float> {
        val m = StickMath.Motion(); var sx = 0; var sy = 0; var first = -1f; var t = 0f
        val (px, py) = StickMath.straighten(nx, ny)
        while (t < seconds) { val (a, b) = m.update(px, py, 1f / 60f); if (first < 0 && (a != 0 || b != 0)) first = t; sx += a; sy += b; t += 1f / 60f }
        return Triple(sx, sy, first)
    }

    @Test fun aNudgeMovesOneLetterAtOnceAndThenCreeps() {
        val (x, _, first) = steps(0.2f, 0f, 0.5f)
        assertTrue("first step at $first", first in 0f..0.15f)
        assertTrue("$x letters in half a second", x in 1..2)
    }

    @Test fun aFullPullIsFastAndKeepsItsDirection() {
        val (x, y, _) = steps(1f, 0f, 1f)
        assertTrue("$x", x in 30..40); assertEquals(0, y)
        assertTrue(steps(-1f, 0f, 1f).first in -40..-30)
        val (_, down, _) = steps(0f, 1f, 1f)
        assertTrue("$down lines", down in 9..12)
        assertTrue(steps(0f, -1f, 1f).second in -12..-9)
    }

    @Test fun aThumbThatStopsPullingStopsTheCursor() {
        val m = StickMath.Motion()
        repeat(30) { m.update(1f, 0f, 1f / 60f) }
        assertEquals(0 to 0, m.update(0f, 0f, 1f / 60f))
    }

    private fun row(top: Float, vararg keys: Key): List<Key> {
        var x = 0f
        for (k in keys) { k.left = x; k.right = x + 50f * k.weight; k.top = top; k.bottom = top + 50f; x = k.right + 3f }
        return keys.toList()
    }

    private val page = listOf(
        row(3f, Key(KeyType.CHAR, "q"), Key(KeyType.CHAR, "w"), Key(KeyType.CHAR, "e")),
        row(56f, Key(KeyType.CHAR, "a"), Key(KeyType.CHAR, "s"), Key(KeyType.CHAR, "d")),
        row(109f, Key(KeyType.SHIFT, weight = 1.5f), Key(KeyType.CHAR, "z"), Key(KeyType.CHAR, "x"), Key(KeyType.BACKSPACE, weight = 1.5f)),
        row(162f, Key(KeyType.SYMBOLS, weight = 1.5f), Key(KeyType.CHAR, ","), Key(KeyType.SPACE, weight = 4f), Key(KeyType.CHAR, "."), Key(KeyType.ENTER, weight = 1.5f)),
    )

    @Test fun theStickSitsWhereFourKeysMeet() {
        fun gap(row: List<Key>, right: Boolean) = if (right) (row[row.size - 2].right + row[row.size - 1].left) / 2f else (row[0].right + row[1].left) / 2f
        val above = page[2]; val bottom = page[3]
        // Left: in the gap between shift and z and, below it, between the symbols key and the next one: halfway between the two gaps.
        val (x, y) = StickGeometry.anchor(page, right = false)!!
        assertEquals((gap(above, false) + gap(bottom, false)) / 2f, x, 0.01f)
        // On the line between the last two rows (the space between the bottom of the one and the top of the other).
        assertEquals((above.maxOf { it.bottom } + bottom.minOf { it.top }) / 2f, y, 0.01f)
        assertEquals(160.5f, y, 0.01f)
        // Right: between the last letter and the backspace, and between the full stop and enter.
        val (rx, ry) = StickGeometry.anchor(page, right = true)!!
        assertEquals((gap(above, true) + gap(bottom, true)) / 2f, rx, 0.01f)
        assertEquals(y, ry, 0f)
        assertTrue(rx > x)
    }

    @Test fun aPageWithoutABottomRowOfKeysHasNoStick() {
        assertNull(StickGeometry.anchor(page.take(2), false))
        assertNull(StickGeometry.anchor(page.take(3), false))
    }
}
