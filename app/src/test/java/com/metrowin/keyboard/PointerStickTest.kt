package com.metrowin.keyboard

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.metrowin.keyboard.layout.Key
import com.metrowin.keyboard.layout.KeyType
import com.metrowin.keyboard.layout.KeyboardBuilder
import com.metrowin.keyboard.layout.KeyboardPage
import com.metrowin.keyboard.ui.KeyboardListener
import com.metrowin.keyboard.ui.KeyboardView
import com.metrowin.keyboard.ui.StickGeometry
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration
import java.util.concurrent.TimeUnit

/** The precision pointing stick on the keyboard: it takes the touch from the keys around it, moves the cursor both ways, and replaces the space bar for it. */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PointerStickTest {
    @Before
    fun configureChoreographer() {
        // Keep Choreographer from advancing the clock on every self-posted frame.
        // The pause() helper below advances time in explicit frame-sized increments.
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        ShadowChoreographer.setPaused(true)
    }

    private class Spy : KeyboardListener {
        val texts = ArrayList<String>(); val functions = ArrayList<KeyType>()
        var dx = 0; var dy = 0; var engaged = ArrayList<Boolean>(); var pulses = 0; var maxPulse = 0f; var spaceSteps = 0
        override fun onPress(key: Key) {}
        override fun onText(key: Key, text: String) { texts += text }
        override fun onFunction(key: Key, repeat: Boolean) { functions += key.type }
        override fun onPopupText(text: String) {}
        override fun onSwipe(path: List<com.metrowin.keyboard.engine.SwipePoint>) {}
        override fun onCursorMove(steps: Int) { spaceSteps += steps }
        override fun onShiftLongPress() {}
        override fun onStickMove(dx: Int, dy: Int, select: Boolean) { this.dx += dx; this.dy += dy }
        override fun onStickEngaged(on: Boolean) { engaged += on }
        override fun onPulse(strength: Float, ms: Int) { pulses++; maxPulse = maxOf(maxPulse, strength) }
    }

    private fun setup(layoutId: String = "en"): Triple<KeyboardView, Spy, KeyboardPage> {
        val app = ApplicationProvider.getApplicationContext<KeyboardApp>()
        val activity = org.robolectric.Robolectric.buildActivity(androidx.appcompat.app.AppCompatActivity::class.java).setup().get()
        val view = KeyboardView(activity)
        activity.setContentView(view, android.view.ViewGroup.LayoutParams(1080, android.view.ViewGroup.LayoutParams.WRAP_CONTENT))
        val spy = Spy(); view.listener = spy
        val page = KeyboardBuilder.letters(app.layouts.get(layoutId)!!, false, true, false)
        view.setPage(page)
        view.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.AT_MOST))
        view.layout(0, 0, 1080, view.measuredHeight)
        view.setPage(page)
        return Triple(view, spy, page)
    }

    private fun touch(v: KeyboardView, action: Int, x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, action, x, y, 0))
    }

    /** Advance virtual time one frame at a time so a self-rescheduling animation stays bounded. */
    private fun pause(ms: Long) {
        val mainLooper = shadowOf(Looper.getMainLooper())
        var remaining = ms
        while (remaining > 0L) {
            val frameStep = minOf(16L, remaining)
            mainLooper.idleFor(frameStep, TimeUnit.MILLISECONDS)
            remaining -= frameStep
        }
    }

    private fun anchor(page: KeyboardPage, right: Boolean = false) = StickGeometry.anchor(page.rows, right)!!

    @Test fun aThumbOnTheStickTakesTheTouchFromTheKeysAroundIt() {
        val (v, spy, page) = setup(); v.setStick(true, false, 0)
        val (x, y) = anchor(page)
        touch(v, MotionEvent.ACTION_DOWN, x, y); pause(50); touch(v, MotionEvent.ACTION_UP, x, y)
        assertEquals(listOf(true, false), spy.engaged)
        assertTrue("no key was typed: ${spy.texts} ${spy.functions}", spy.texts.isEmpty() && spy.functions.isEmpty())
    }

    @Test fun withoutTheStickTheSamePlaceIsKeys() {
        val (v, spy, page) = setup(); v.setStick(false, false, 0)
        val (x, y) = anchor(page)
        touch(v, MotionEvent.ACTION_DOWN, x, y); touch(v, MotionEvent.ACTION_UP, x, y)
        assertTrue(spy.engaged.isEmpty())
        assertTrue(spy.texts.isNotEmpty() || spy.functions.isNotEmpty())
    }

    @Test fun pullingSidewaysMovesTheCursorThatWayAndHarderPullsMoveItFaster() {
        fun run(pull: Float): Int {
            val (v, spy, page) = setup(); v.setStick(true, false, 0)
            val (x, y) = anchor(page)
            touch(v, MotionEvent.ACTION_DOWN, x, y)
            touch(v, MotionEvent.ACTION_MOVE, x + pull, y)
            pause(1000)
            touch(v, MotionEvent.ACTION_UP, x + pull, y)
            assertEquals("straight pull, no lines", 0, spy.dy)
            return spy.dx
        }
        val gentle = run(14f); val hard = run(60f); val left = run(-60f)
        assertTrue("gentle $gentle", gentle in 1..8)
        assertTrue("hard $hard", hard > gentle * 3)
        assertEquals("the same pull the other way", -hard.toFloat(), left.toFloat(), hard / 4f + 2f)
    }

    @Test fun pullingUpAndDownMovesTheCursorByLines() {
        val (v, spy, page) = setup(); v.setStick(true, false, 0)
        val (x, y) = anchor(page)
        touch(v, MotionEvent.ACTION_DOWN, x, y); touch(v, MotionEvent.ACTION_MOVE, x, y - 60f); pause(1000)
        assertTrue("up: ${spy.dy}", spy.dy < -3); assertEquals(0, spy.dx)
        touch(v, MotionEvent.ACTION_MOVE, x, y + 60f); pause(1000)
        touch(v, MotionEvent.ACTION_UP, x, y + 60f)
        assertTrue("and down again: ${spy.dy}", spy.dy > -3)
    }

    @Test fun theVibrationIsStrongerTheHarderThePull() {
        fun peak(pull: Float): Float {
            val (v, spy, page) = setup(); v.setStick(true, false, 0)
            val (x, y) = anchor(page)
            touch(v, MotionEvent.ACTION_DOWN, x, y); spy.maxPulse = 0f
            touch(v, MotionEvent.ACTION_MOVE, x + pull, y); pause(600)
            touch(v, MotionEvent.ACTION_UP, x + pull, y)
            return spy.maxPulse
        }
        val light = peak(16f); val full = peak(70f)
        assertTrue("light $light full $full", full > light + 0.3f)
        assertTrue(full > 0.9f)
    }

    @Test fun letGoTheCursorStopsAndNothingElseFires() {
        val (v, spy, page) = setup(); v.setStick(true, false, 0)
        val (x, y) = anchor(page)
        touch(v, MotionEvent.ACTION_DOWN, x, y); touch(v, MotionEvent.ACTION_MOVE, x + 60f, y); pause(300)
        touch(v, MotionEvent.ACTION_UP, x + 60f, y)
        val at = spy.dx; val pulses = spy.pulses
        pause(1000)
        assertEquals(at, spy.dx); assertEquals(pulses, spy.pulses)
    }

    @Test fun onTheRightTheStickIsBesideBackspaceAndEnter() {
        val (v, spy, page) = setup(); v.setStick(true, true, 0)
        val (lx, _) = anchor(page, false); val (rx, ry) = anchor(page, true)
        assertTrue(rx > lx)
        // The left corner is now keys again, the right one is the stick.
        touch(v, MotionEvent.ACTION_DOWN, lx, ry); touch(v, MotionEvent.ACTION_UP, lx, ry)
        assertTrue(spy.engaged.isEmpty())
        touch(v, MotionEvent.ACTION_DOWN, rx, ry); touch(v, MotionEvent.ACTION_UP, rx, ry)
        assertEquals(listOf(true, false), spy.engaged)
    }

    @Test fun withTheStickTheSpaceBarDoesNotMoveTheCursorAndWithoutItDoes() {
        fun slide(stick: Boolean): Int {
            val (v, spy, page) = setup(); v.setBehavior(true, 300, false, true, true); v.setStick(stick, false, 0)
            val space = page.keys.first { it.type == KeyType.SPACE }
            touch(v, MotionEvent.ACTION_DOWN, space.centerX, space.centerY)
            pause(150)
            for (i in 1..6) { touch(v, MotionEvent.ACTION_MOVE, space.centerX + i * 40f, space.centerY); pause(20) }
            touch(v, MotionEvent.ACTION_UP, space.centerX + 240f, space.centerY)
            return spy.spaceSteps
        }
        assertEquals(0, slide(true))
        assertTrue("without the stick the space bar moves it: ${slide(false)}", slide(false) != 0)
    }

    @Test fun aPageWithoutABottomRowHasNoStick() {
        val app = ApplicationProvider.getApplicationContext<KeyboardApp>()
        val (v, spy, _) = setup(); v.setStick(true, false, 0)
        val pad = KeyboardBuilder.numbers(false)
        v.setPage(pad)
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.AT_MOST))
        v.layout(0, 0, 1080, v.measuredHeight)
        assertNull(StickGeometry.anchor(pad.rows, false))
        touch(v, MotionEvent.ACTION_DOWN, 200f, 200f); touch(v, MotionEvent.ACTION_UP, 200f, 200f)
        assertTrue(spy.engaged.isEmpty())
        assertNotNull(app)
    }
}
