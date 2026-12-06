package com.metrowin.keyboard

import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.metrowin.keyboard.layout.Key
import com.metrowin.keyboard.layout.KeyType
import com.metrowin.keyboard.layout.KeyboardBuilder
import com.metrowin.keyboard.layout.KeyboardPage
import com.metrowin.keyboard.layout.Page
import com.metrowin.keyboard.ui.KeyboardView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SplitKeyboardTest {
    private val app = ApplicationProvider.getApplicationContext<KeyboardApp>()
    private val width = 1600

    private fun laidOut(page: KeyboardPage, split: Boolean, gapPct: Int = 24): KeyboardPage {
        val kb = KeyboardView(app)
        kb.setMetrics(100, 3, 100, "center")
        kb.setSplit(split, gapPct)
        kb.setPage(page)
        kb.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        kb.layout(0, 0, width, kb.measuredHeight)
        return page
    }

    private fun letters(split: Boolean) = KeyboardBuilder.letters(app.layouts.get("it")!!, true, true, true, true, split)
    private fun key(p: KeyboardPage, c: String) = p.keys.first { it.type == KeyType.CHAR && it.label == c }

    @Test fun theHalvesAreSeparatedByTheGapAndNothingOverlaps() {
        val p = laidOut(letters(true), true, 24)
        val mid = width / 2f
        val gapHalf = width * 0.24f / 2f
        for (row in p.rows) {
            val left = row.filter { it.centerX < mid }; val right = row.filter { it.centerX >= mid }
            assertTrue(left.isNotEmpty() && right.isNotEmpty())
            // No key enters the gap in the middle.
            assertTrue(left.all { it.right <= mid - gapHalf + 1f })
            assertTrue(right.all { it.left >= mid + gapHalf - 1f })
            // Keys of a half are in order and do not overlap.
            for (half in listOf(left, right)) half.zipWithNext().forEach { (a, b) -> assertTrue(a.right <= b.left) }
        }
    }

    @Test fun theLettersAreSplitWhereTheHandsMeet() {
        val p = laidOut(letters(true), true)
        val mid = width / 2f
        for (c in "qwert asdfg zxcv".filter { it != ' ' }.map { it.toString() }) assertTrue("$c on the left", key(p, c).centerX < mid)
        for (c in "yuiop hjkl bnm".filter { it != ' ' }.map { it.toString() }) assertTrue("$c on the right", key(p, c).centerX > mid)
    }

    @Test fun theSpaceBarIsHalfUnderEachThumb() {
        val p = laidOut(letters(true), true)
        val spaces = p.keys.filter { it.type == KeyType.SPACE }
        assertEquals(2, spaces.size)
        assertTrue(spaces[0].centerX < width / 2f && spaces[1].centerX > width / 2f)
        // Unsplit there is one.
        assertEquals(1, letters(false).keys.count { it.type == KeyType.SPACE })
    }

    @Test fun functionKeysStillReachTheOuterEdges() {
        val p = laidOut(letters(true), true)
        val shift = p.keys.first { it.type == KeyType.SHIFT }; val backspace = p.keys.first { it.type == KeyType.BACKSPACE }
        val enter = p.keys.first { it.type == KeyType.ENTER }
        assertEquals(shift.left, p.keys.minOf { it.left }, 1f)
        assertEquals(backspace.right, p.keys.maxOf { it.right }, 1f)
        assertEquals(enter.right, p.keys.maxOf { it.right }, 1f)
    }

    @Test fun theNumberPadIsNeverSplit() {
        val pad = KeyboardBuilder.numbers(false)
        assertFalse(pad.splittable)
        laidOut(pad, true)
        val mid = width / 2f
        // The keys of the middle column cross the middle: it is still one pad.
        assertTrue(pad.rows[0].any { it.left < mid && it.right > mid })
    }

    @Test fun symbolPagesSplitToo() {
        val p = laidOut(KeyboardBuilder.symbols(Page.SYMBOLS_1, false, app.layouts.get("it"), true, true), true)
        assertEquals(2, p.keys.count { it.type == KeyType.SPACE })
        val mid = width / 2f
        assertTrue(p.keys.none { it.left < mid && it.right > mid })
    }
}
