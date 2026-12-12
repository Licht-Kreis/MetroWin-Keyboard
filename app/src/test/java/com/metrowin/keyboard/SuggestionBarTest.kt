package com.metrowin.keyboard

import android.app.Activity
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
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
    private var width = 0
    private lateinit var bar: SuggestionBar
    private val tools = mutableListOf<Tool>()
    private val picked = mutableListOf<Slot>()

    @Before fun setUp() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        bar = SuggestionBar(activity)
        // Use the actual Robolectric display width. A hard-coded 1080 px test width is
        // not guaranteed to match the Activity's window: the decor can remeasure the
        // child to the smaller display width after setContentView(). Touches near the
        // hard-coded right edge would then fall outside the view, and swipes would begin
        // on the quick button instead of the suggestion strip.
        val metrics = activity.resources.displayMetrics
        val displayWidth = metrics.widthPixels.coerceAtLeast(1)
        val displayHeight = metrics.heightPixels.coerceAtLeast(1)
        val root = FrameLayout(activity).apply {
            addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        activity.setContentView(root)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(displayWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(displayHeight, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, displayWidth, displayHeight)
        width = bar.width
        assertTrue("SuggestionBar must have a usable measured width; actual=$width", width > bar.height * 2.2f)
        bar.listener = object : SuggestionBar.Listener {
            override fun onSlot(slot: Slot) { picked += slot }
            override fun onTool(tool: Tool) { tools += tool }
        }
        bar.setSlots(listOf(Slot("uno"), Slot("due", best = true), Slot("tre")))
    }

    private fun idle() = ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)

    private fun send(action: Int, x: Float, down: Long): Boolean {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, 20f, 0)
        return try {
            bar.dispatchTouchEvent(event)
        } finally {
            event.recycle()
        }
    }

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

    // The default bar has one menu button on the left and one quick button on the
    // right. Keep all gesture coordinates inside the actual middle strip, regardless
    // of the Robolectric device width.
    private val buttonWidth get() = bar.height * 1.1f
    private val stripLeft get() = buttonWidth
    private val stripWidth get() = width - 2f * buttonWidth
    // Use nearly the whole middle strip. The first MOVE only crosses touch slop and
    // establishes the drag origin; actual scrolling starts with the following MOVE.
    // A 95%-to-5% gesture leaves enough travel even on Robolectric's narrow default display.
    private val stripSwipeRight get() = stripLeft + stripWidth * 0.95f
    private val stripSwipeLeft get() = stripLeft + stripWidth * 0.05f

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
        val bw = buttonWidth
        tap(bw + 5f)
        // The toolbox occupies the middle strip. Tap the centre of its first cell
        // instead of relying on a fixed pixel offset that changes with window width.
        val toolCount = Tool.entries.size - 2 // quick clipboard and the permanent microphone are omitted
        val toolsLeft = bw * 2f
        val toolsWidth = width - toolsLeft - bw
        tap(toolsLeft + toolsWidth / (toolCount * 2f))
        assertEquals(listOf(Tool.MIC, Tool.TRANSLATE), tools)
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
        swipe(stripSwipeRight, stripSwipeLeft)
        assertTrue("moved on to the right words: ${bar.stripPositionForTest()}", bar.stripPositionForTest() > 50f)
        tap(farRight)
        assertEquals(Tool.CLIPBOARD, tools.last())
        swipe(stripSwipeLeft, stripSwipeRight)
        assertTrue("and back: ${bar.stripPositionForTest()}", bar.stripPositionForTest() < 50f)
    }

    @Test fun theStripGoesOnlyAsFarAsItsWords() {
        bar.setSlots(listOf(Slot("a"), Slot("b", best = true), Slot("c")), more())
        repeat(8) { swipe(stripSwipeRight, stripSwipeLeft) }
        idle()
        // The last word on the right is at the right edge, no further.
        val middle = stripWidth
        assertTrue("position ${bar.stripPositionForTest()}", bar.stripPositionForTest() <= middle * 1.1f)
        assertTrue(bar.stripPositionForTest() > 0f)
    }

    @Test fun aTinySlideIsATapAndDoesNotMoveTheStrip() {
        bar.setSlots(listOf(Slot("a"), Slot("b", best = true), Slot("c")), more())
        val centre = stripLeft + stripWidth / 2f
        swipe(centre, centre - 4f)
        assertEquals(0f, bar.stripPositionForTest(), 0.001f)
    }

    @Test fun newSuggestionsBringTheStripBackToRest() {
        bar.setSlots(listOf(Slot("a"), Slot("b", best = true), Slot("c")), more())
        swipe(stripSwipeRight, stripSwipeLeft)
        assertTrue(bar.stripPositionForTest() > 50f)
        bar.setSlots(listOf(Slot("x"), Slot("y", best = true), Slot("z")), more())
        idle()
        assertEquals(0f, bar.stripPositionForTest(), 1f)
    }

    @Test fun withoutMoreThereIsNothingToSlide() {
        swipe(stripSwipeRight, stripSwipeLeft)
        assertEquals(0f, bar.stripPositionForTest(), 0.001f)
        assertFalse(bar.stripScrollsForTest())
    }

    @Test fun aRankedListIsInOrderFromTheLeftWithoutTheBoldWordInTheMiddle() {
        bar.setSlots(listOf(Slot("uno", best = true), Slot("due"), Slot("tre")), more(), ranked = true)
        assertEquals(listOf("uno", "due", "tre", "p1", "p2", "p3", "p4", "p5", "p6", "p7"), bar.stripForTest().map { it?.text })
        // Its first word is where the strip begins: a touch at the left edge of the middle takes it.
        tap(buttonWidth + 10f)
        assertEquals("uno", picked.last().text)
    }

    @Test fun theBoldWordsNotchGivesAStrongTickAndTheOthersALightOne() {
        val pulses = ArrayList<Pair<Float, Int>>()
        bar.haptic = { s, ms -> pulses += s to ms }
        bar.setSlots(listOf(Slot("a"), Slot("b", best = true), Slot("c")), more())
        // Drag the strip away from the bold word and back to it, in small steps.
        val t = SystemClock.uptimeMillis()
        send(MotionEvent.ACTION_DOWN, stripSwipeRight, t)
        var x = stripSwipeRight
        val step = (stripSwipeRight - stripSwipeLeft) / 25f
        while (x > stripSwipeLeft) { x = maxOf(stripSwipeLeft, x - step); send(MotionEvent.ACTION_MOVE, x, t) }
        while (x < stripSwipeRight) { x = minOf(stripSwipeRight, x + step); send(MotionEvent.ACTION_MOVE, x, t) }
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
