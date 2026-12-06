package com.metrowin.keyboard

import android.app.Activity
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.metrowin.keyboard.ui.Slot
import com.metrowin.keyboard.ui.SuggestionBar
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SuggestionFadeTest {
    private fun attachedBar(): SuggestionBar {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val bar = SuggestionBar(activity)
        activity.setContentView(FrameLayout(activity).apply { addView(bar) })
        ShadowLooper.idleMainLooper()
        return bar
    }

    private fun idle() = ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)

    @Test fun theBarAlwaysHoldsWhereItIsGoingNotTheStateOfTheFade() {
        val bar = attachedBar()
        val next = listOf<Slot?>(Slot("ciao"), Slot("caro", best = true), null)
        bar.setSlots(listOf(Slot("a"), Slot("b"), Slot("c")))
        bar.setSlots(next)
        assertEquals(next, bar.slotsForTest())
    }

    @Test fun aWordThatAppearsFadesInAndTheFadeEnds() {
        val bar = attachedBar()
        bar.setSlots(listOf(null, Slot("ciao", best = true), null))
        assertTrue(bar.fadingForTest())
        idle()
        assertFalse(bar.fadingForTest())
    }

    @Test fun aWordThatIsOnlyGettingLongerDoesNotFade() {
        val bar = attachedBar()
        bar.setSlots(listOf(null, Slot("hel"), null)); idle()
        bar.setSlots(listOf(null, Slot("hell"), null))
        assertFalse(bar.fadingForTest())
    }

    @Test fun aDifferentWordFades() {
        val bar = attachedBar()
        bar.setSlots(listOf(Slot("casa"), null, null)); idle()
        bar.setSlots(listOf(Slot("cane"), null, null))
        assertTrue(bar.fadingForTest())
    }

    @Test fun theFadeCanBeSwitchedOff() {
        val bar = attachedBar()
        bar.setFade(false)
        bar.setSlots(listOf(null, Slot("ciao"), null))
        assertFalse(bar.fadingForTest())
    }

    @Test fun aBarThatIsNotOnScreenDoesNotAnimate() {
        val bar = SuggestionBar(ApplicationProvider.getApplicationContext<KeyboardApp>())
        bar.setSlots(listOf(null, Slot("ciao"), null))
        assertFalse(bar.fadingForTest())
    }
}
