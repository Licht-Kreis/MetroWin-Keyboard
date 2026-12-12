package com.metrowin.keyboard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.metrowin.keyboard.ui.Slot
import com.metrowin.keyboard.ui.SuggestionBar
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** A bar that has nothing to show yet, or no room: it must draw and be touched without failing (it used to crash on the very first draw). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SuggestionBarDrawTest {
    private fun bar(width: Int = 1080): SuggestionBar {
        ApplicationProvider.getApplicationContext<KeyboardApp>()
        val activity = Robolectric.buildActivity(androidx.appcompat.app.AppCompatActivity::class.java).setup().get()
        val b = SuggestionBar(activity)
        activity.setContentView(b)
        b.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.AT_MOST))
        b.layout(0, 0, width, b.measuredHeight.coerceAtLeast(1))
        return b
    }

    private fun draw(b: SuggestionBar) { if (b.width > 0 && b.height > 0) b.draw(Canvas(Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888))) }
    private fun touch(b: SuggestionBar, action: Int, x: Float) { val t = SystemClock.uptimeMillis(); b.dispatchTouchEvent(MotionEvent.obtain(t, t, action, x, 20f, 0)) }

    @Test fun aBarThatHasNeverBeenGivenAnythingDrawsAndIsTouched() {
        val b = bar()
        draw(b)
        touch(b, MotionEvent.ACTION_DOWN, 500f); touch(b, MotionEvent.ACTION_MOVE, 300f); touch(b, MotionEvent.ACTION_UP, 300f)
        draw(b)
        assertTrue(b.stripForTest().isEmpty())
    }

    @Test fun anEmptyListOfSuggestionsDraws() {
        val b = bar()
        b.setSlots(emptyList()); draw(b)
        b.setSlots(listOf(null, null, null)); draw(b)
        b.setSlots(emptyList(), listOf(Slot("a"), Slot("b"))); draw(b)
        b.setSlots(emptyList(), emptyList(), ranked = true); draw(b)
        b.setSlots(listOf(Slot("x"), Slot("y", best = true), Slot("z"))); draw(b)
        b.setSlots(emptyList()); draw(b)
    }

    @Test fun aBarWithNoRoomDoesNotFail() {
        val b = bar(width = 40)           // narrower than its buttons: the middle has no width at all
        b.setSlots(listOf(Slot("a"), Slot("b", best = true), Slot("c")), listOf(Slot("d"), Slot("e")))
        draw(b)
        touch(b, MotionEvent.ACTION_DOWN, 20f); touch(b, MotionEvent.ACTION_MOVE, 5f); touch(b, MotionEvent.ACTION_UP, 5f)
        draw(b)
    }

    @Test fun suggestionsGivenBeforeTheBarHasASizeAreThereWhenItIsDrawn() {
        val activity = Robolectric.buildActivity(androidx.appcompat.app.AppCompatActivity::class.java).setup().get()
        val b = SuggestionBar(activity)
        b.setSlots(listOf(Slot("a"), Slot("b", best = true), Slot("c")), listOf(Slot("d")))     // not measured yet
        activity.setContentView(b)
        b.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.AT_MOST))
        b.layout(0, 0, 1080, b.measuredHeight)
        draw(b)
        assertEquals(listOf("d", "a", "b", "c"), b.stripForTest().map { it?.text })
    }
}
