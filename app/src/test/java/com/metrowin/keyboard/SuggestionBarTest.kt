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

/** The bar above the keys, driven by touches: which button a touch reaches, and how the pages slide. */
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

    @Test fun moreSuggestionsComeInPagesThatTheFingerSlides() {
        bar.setSlots(listOf(Slot("a"), Slot("b"), Slot("c")), more())
        assertEquals(7, bar.moreForTest().size)
        swipe(900f, 300f)
        assertEquals(1f, bar.pageForTest(), 0.001f)
        // The second page is the next three, and a touch there chooses from it.
        tap(farLeft + bar.measuredHeight * 1.1f + 10f)
        assertEquals("p1", picked.last().text)
        // The buttons at the ends have not moved.
        tap(farRight)
        assertEquals(Tool.CLIPBOARD, tools.last())
        swipe(300f, 900f)
        assertEquals(0f, bar.pageForTest(), 0.001f)
    }

    @Test fun thePagesStopAtTheLastOne() {
        bar.setSlots(listOf(Slot("a"), Slot("b"), Slot("c")), more())
        repeat(6) { swipe(900f, 300f) }
        assertEquals("three more pages after the first", 3f, bar.pageForTest(), 0.001f)
    }

    @Test fun aTinySlideComesBack() {
        bar.setSlots(listOf(Slot("a"), Slot("b"), Slot("c")), more())
        swipe(500f, 480f)
        assertEquals(0f, bar.pageForTest(), 0.001f)
    }

    @Test fun newSuggestionsStartAgainAtTheFirstPage() {
        bar.setSlots(listOf(Slot("a"), Slot("b"), Slot("c")), more())
        swipe(900f, 300f)
        assertEquals(1f, bar.pageForTest(), 0.001f)
        bar.setSlots(listOf(Slot("x"), Slot("y"), Slot("z")), more())
        assertEquals(0f, bar.pageForTest(), 0.001f)
    }

    @Test fun withoutMoreThereIsNothingToSlide() {
        swipe(900f, 300f)
        assertEquals(0f, bar.pageForTest(), 0.001f)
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
