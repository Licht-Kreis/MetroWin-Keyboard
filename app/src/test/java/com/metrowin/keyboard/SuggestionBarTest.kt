package com.metrowin.keyboard

import android.app.Activity
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import com.metrowin.keyboard.ui.Slot
import com.metrowin.keyboard.ui.SuggestionBar
import com.metrowin.keyboard.ui.Tool
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** The bar above the keys, driven by touches: which button a touch reaches, and how the strip of suggestions slides. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SuggestionBarTest {
    private val width = 1080
    private lateinit var bar: SuggestionBar
    private val tools = mutableListOf<Tool>()
    private val picked = mutableListOf<Slot>()

    @Before fun setUp() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        bar = SuggestionBar(activity)
        activity.setContentView(FrameLayout(activity).apply { addView(bar) })
        bar.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        bar.layout(0, 0, width, bar.measuredHeight)
        bar.listener = object : SuggestionBar.Listener {
            override fun onSlot(slot: Slot) { picked += slot }
            override fun onTool(tool: Tool) { tools += tool }
        }
        bar.setSlots(listOf(Slot("uno"), Slot("due", best = true), Slot("tre")))
    }

    private fun idle() = ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)

    private fun send(action: Int, x: Float, down: Long): Boolean =
        bar.dispatchTouchEvent(MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, 20f, 0))

    private fun tap(x: Float) { val t = SystemClock.uptimeMillis(); send(MotionEvent.ACTION_DOWN, x, t); send(MotionEvent.ACTION_UP, x, t); idle() }

    private fun swipe(from: Float, to: Float) {
        val t = SystemClock.uptimeMillis()
        send(MotionEvent.ACTION_DOWN, from, t)
        send(MotionEvent.ACTION_MOVE, (from + to) / 2f, t)
        send(MotionEvent.ACTION_MOVE, to, t)
        send(MotionEvent.ACTION_UP, to, t)
        idle()
    }

    private val farRight get() = width - 5f
    private val farLeft get() = 5f

    @Test fun theQuickButtonIsAtTheRightAndCanBeLeftOut() {
        tap(farRight)
        assertEquals(listOf(Tool.CLIPBOARD), tools)
        bar.setQuickTool(null)
        tap(farRight)
        assertEquals("no button there any more", listOf(Tool.CLIPBOARD), tools)
        // The room is the suggestions': the last one reaches the edge.
        assertEquals("tre", picked.last().text)
    }

    @Test fun dictationLeavesTheClipboardButtonWhereItIs() {
        bar.setVoiceActive(true)
        tap(farLeft)
        assertEquals("the microphone is at the far left and stops it", listOf(Tool.MIC), tools)
        tap(farRight)
        assertEquals("and the quick button is not hidden by it", listOf(Tool.MIC, Tool.CLIPBOARD), tools)
        // Nothing in the middle can be chosen while it listens.
        tap(width / 2f)
        assertTrue(picked.isEmpty())
    }

    @Test fun theMicrophoneCanStayAtTheFarLeft() {
        bar.setMicButton(true)
        tap(farLeft)
        assertEquals(listOf(Tool.MIC), tools)
        // The three dots are next to it, and the toolbox does not offer the microphone twice.
        val bw = bar.measuredHeight * 1.1f
        tap(bw + 5f)
        tap(bw * 2f + 10f)
        assertEquals(Tool.TRANSLATE, tools.last())
    }

    private fun more() = (1..7).map { Slot("p$it") }

    @Test fun theOthersGoEitherSideOfTheThreeTheLikeliestNearest() {
        bar.setSlots(listOf(Slot("a"), Slot("b", best = true), Slot("c")), more())
        assertEquals(7, bar.moreForTest().size)
        // One on the left, one on the right in turn, the first of them nearest to the three.
        assertEquals(listOf("p7", "p5", "p3", "p1", "a", "b", "c", "p2", "p4", "p6"), bar.stripForTest().map { it?.text })
        assertTrue(bar.stripScrollsForTest())
    }

    @Test fun theFingerSlidesTheStripAndTheButtonsAtTheEndsStay() {
        bar.setSlots(listOf(Slot("a"), Slot("b", best = true), Slot("c")), more())
        swipe(900f, 300f)
        assertTrue("moved on to the right words: ${bar.stripPositionForTest()}", bar.stripPositionForTest() > 50f)
        tap(farRight)
        assertEquals(Tool.CLIPBOARD, tools.last())
        swipe(300f, 900f)
        assertTrue("and back: ${bar.stripPositionForTest()}", bar.stripPositionForTest() < 50f)
    }

    @Test fun theStripGoesOnlyAsFarAsItsWords() {
        bar.setSlots(listOf(Slot("a"), Slot("b", best = true), Slot("c")), more())
        repeat(8) { swipe(1000f, 200f) }
        idle()
        // The last word on the right is at the right edge, no further.
        val middle = width - 2 * bar.measuredHeight * 1.1f
        assertTrue("position ${bar.stripPositionForTest()}", bar.stripPositionForTest() <= middle * 1.1f)
        assertTrue(bar.stripPositionForTest() > 0f)
    }

    @Test fun aTinySlideIsATapAndDoesNotMoveTheStrip() {
        bar.setSlots(listOf(Slot("a"), Slot("b", best = true), Slot("c")), more())
        swipe(500f, 496f)
        assertEquals(0f, bar.stripPositionForTest(), 0.001f)
    }

    @Test fun newSuggestionsBringTheStripBackToRest() {
        bar.setSlots(listOf(Slot("a"), Slot("b", best = true), Slot("c")), more())
        swipe(900f, 300f)
        assertTrue(bar.stripPositionForTest() > 50f)
        bar.setSlots(listOf(Slot("x"), Slot("y", best = true), Slot("z")), more())
        idle()
        assertEquals(0f, bar.stripPositionForTest(), 1f)
    }

    @Test fun withoutMoreThereIsNothingToSlide() {
        swipe(900f, 300f)
        assertEquals(0f, bar.stripPositionForTest(), 0.001f)
        assertFalse(bar.stripScrollsForTest())
    }

    @Test fun aRankedListIsInOrderFromTheLeftWithoutTheBoldWordInTheMiddle() {
        bar.setSlots(listOf(Slot("uno", best = true), Slot("due"), Slot("tre")), more(), ranked = true)
        assertEquals(listOf("uno", "due", "tre", "p1", "p2", "p3", "p4", "p5", "p6", "p7"), bar.stripForTest().map { it?.text })
        // Its first word is where the strip begins: a touch at the left edge of the middle takes it.
        tap(bar.measuredHeight * 1.1f + 10f)
        assertEquals("uno", picked.last().text)
    }

    @Test fun theBoldWordsNotchGivesAStrongTickAndTheOthersALightOne() {
        val pulses = ArrayList<Pair<Float, Int>>()
        bar.haptic = { s, ms -> pulses += s to ms }
        bar.setSlots(listOf(Slot("a"), Slot("b", best = true), Slot("c")), more())
        // Drag the strip away from the bold word and back to it, in small steps.
        val t = SystemClock.uptimeMillis()
        send(MotionEvent.ACTION_DOWN, 900f, t)
        var x = 900f
        while (x > 400f) { x -= 20f; send(MotionEvent.ACTION_MOVE, x, t) }
        while (x < 900f) { x += 20f; send(MotionEvent.ACTION_MOVE, x, t) }
        assertTrue("strong tick on the way back: $pulses", pulses.any { it.first > 0.7f })
        assertTrue("light ticks: $pulses", pulses.any { it.first < 0.3f })
        send(MotionEvent.ACTION_UP, x, t)
    }

    @Test fun theWordsAreTheOnesTheBarIsGoingTo() {
        bar.setSlots(listOf(Slot("a"), Slot("b"), Slot("c")), more())
        assertEquals(listOf("a", "b", "c"), bar.slotsForTest().filterNotNull().map { it.text })
    }

    @Test fun theIntroFadesTheWordsInAndEndsFullyVisible() {
        bar.playIntro()
        idle()
        // Nothing is left half done: a touch on a word still chooses it.
        tap(width / 2f)
        assertEquals("due", picked.last().text)
    }
}
