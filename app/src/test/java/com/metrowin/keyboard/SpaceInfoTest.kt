package com.metrowin.keyboard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.metrowin.keyboard.layout.KeyType
import com.metrowin.keyboard.layout.KeyboardBuilder
import com.metrowin.keyboard.layout.KeyboardPage
import com.metrowin.keyboard.theme.KeyboardTheme
import com.metrowin.keyboard.ui.KeyboardView
import com.metrowin.keyboard.ui.SpaceLanguage
import com.metrowin.keyboard.ui.SpaceStats
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** What the space bar really draws: the languages, and the numbers, on the one bar and on both halves of a split keyboard. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SpaceInfoTest {
    private fun board(split: Boolean): Pair<KeyboardView, KeyboardPage> {
        val app = ApplicationProvider.getApplicationContext<KeyboardApp>()
        val activity = Robolectric.buildActivity(androidx.appcompat.app.AppCompatActivity::class.java).setup().get()
        val view = KeyboardView(activity)
        view.setColors(KeyboardTheme.resolve(app, app.prefs, false, null))
        activity.setContentView(view, android.view.ViewGroup.LayoutParams(1080, android.view.ViewGroup.LayoutParams.WRAP_CONTENT))
        val page = KeyboardBuilder.letters(app.layouts.get("en")!!, false, true, false, split = split)
        view.setPage(page)
        view.setSplit(split, 24)
        view.setStick(false, false, 0)        // nothing but the space bar is looked at
        view.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.AT_MOST))
        view.layout(0, 0, 1080, view.measuredHeight)
        view.setPage(page); view.setSplit(split, 24)
        return view to page
    }

    private fun render(v: KeyboardView): Bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    /** How many pixels of [area] differ between two pictures. */
    private fun changed(a: Bitmap, b: Bitmap, area: RectF): Int {
        var n = 0
        for (y in area.top.toInt() until area.bottom.toInt()) for (x in area.left.toInt() until area.right.toInt()) if (a.getPixel(x, y) != b.getPixel(x, y)) n++
        return n
    }

    private fun spaceRects(page: KeyboardPage) = page.keys.filter { it.type == KeyType.SPACE }.map { RectF(it.left, it.top, it.right, it.bottom) }

    private val stats = SpaceStats(words = 12, letters = 64, wpm = 42)

    @Test fun withNothingOnTheSpaceBarIsAsBeforeAndTheNumbersAreOffByDefault() {
        val (v, page) = board(false)
        v.setLanguageName("English")
        val plain = render(v)
        v.setSpaceStats(stats, speed = false, counts = false)       // the setting is off: nothing is drawn, whatever there is to tell
        assertNull(v.spaceStatsForTest())
        assertEquals(0, changed(plain, render(v), spaceRects(page)[0]))
    }

    @Test fun theOtherLanguagesAreWrittenBesideTheOneOfTheKeys() {
        val (v, page) = board(false)
        v.setLanguageName("English"); val one = render(v)
        v.setLanguageName("English", listOf(SpaceLanguage("Español", "ES")), "EN")
        assertEquals(listOf("English", "Español"), v.spaceLanguagesForTest())
        assertTrue("the bar looks different", changed(one, render(v), spaceRects(page)[0]) > 50)
        // ... and only the space bar does.
        val keys = page.keys.filter { it.type != KeyType.SPACE }
        for (k in keys.take(5)) assertEquals(0, changed(one, render(v), RectF(k.left, k.top, k.right, k.bottom)))
    }

    @Test fun theNumbersAppearOnTheSpaceBarWhenAsked() {
        val (v, page) = board(false)
        v.setLanguageName("English"); val plain = render(v)
        v.setSpaceStats(stats, speed = true, counts = false); val speed = render(v)
        v.setSpaceStats(stats, speed = true, counts = true); val both = render(v)
        val r = spaceRects(page)[0]
        assertTrue(changed(plain, speed, r) > 30)
        assertTrue("counts as well draw more", changed(plain, both, r) > changed(plain, speed, r))
    }

    @Test fun aSplitKeyboardHasTheCountsOnTheLeftHalfAndTheSpeedOnTheRightHalf() {
        val (v, page) = board(true)
        val (left, right) = spaceRects(page).sortedBy { it.left }
        assertEquals(2, spaceRects(page).size)
        v.setLanguageName("English"); val plain = render(v)
        v.setSpaceStats(stats, speed = false, counts = true); val counts = render(v)
        assertTrue("counts on the left", changed(plain, counts, left) > 30); assertEquals("not on the right", 0, changed(plain, counts, right))
        v.setSpaceStats(stats, speed = true, counts = false); val speed = render(v)
        assertEquals("not on the left", 0, changed(plain, speed, left)); assertTrue("speed on the right", changed(plain, speed, right) > 30)
        v.setSpaceStats(stats, speed = true, counts = true); val both = render(v)
        assertTrue(changed(plain, both, left) > 30 && changed(plain, both, right) > 30)
    }

    @Test fun theLanguageStaysOnTheLeftHalfOfASplitKeyboardAndTheRightHalfStaysBlankWithoutNumbers() {
        val (v, page) = board(true)
        val (left, right) = spaceRects(page).sortedBy { it.left }
        v.setLanguageName("English", listOf(SpaceLanguage("Español", "ES")), "EN")
        val bare = render(v)
        v.setLanguageName("English"); val single = render(v)
        assertTrue(changed(bare, single, left) > 0); assertEquals(0, changed(bare, single, right))
    }

    @Test fun aWordAndALongListOfLanguagesStillFitTheHalf() {
        val (v, page) = board(true)
        val (left, _) = spaceRects(page).sortedBy { it.left }
        v.setLanguageName("Português do Brasil", listOf(SpaceLanguage("Español", "ES"), SpaceLanguage("Français", "FR"), SpaceLanguage("Deutsch", "DE")), "PT")
        v.setSpaceStats(SpaceStats(1234, 56789, 123), true, true)
        val picture = render(v)          // it draws without a failure
        // Nothing is drawn outside the key it belongs to: the gap between the halves stays the colour of the keyboard.
        val gap = RectF(left.right + 2, left.top + 2, left.right + 6, left.bottom - 2)
        val colours = HashSet<Int>()
        for (y in gap.top.toInt() until gap.bottom.toInt()) for (x in gap.left.toInt() until gap.right.toInt()) colours += picture.getPixel(x, y)
        assertEquals(1, colours.size)
    }
}
