package com.metrowin.keyboard

import android.animation.Animator
import android.animation.ObjectAnimator
import androidx.fragment.app.FragmentTransaction
import androidx.test.core.app.ApplicationProvider
import com.metrowin.keyboard.settings.AppearanceFragment
import com.metrowin.keyboard.settings.HomeFragment
import com.metrowin.keyboard.settings.Navigation
import com.metrowin.keyboard.settings.PivotView
import com.metrowin.keyboard.settings.SettingsActivity
import com.metrowin.keyboard.settings.Turnstile
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** Opening a screen of the settings and coming back: where you return to, and the page turn. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsNavigationTest {
    private val app get() = ApplicationProvider.getApplicationContext<KeyboardApp>()
    private fun idle() = ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
    private val appearance = "com.metrowin.keyboard.settings.AppearanceFragment"

    @Test fun backFromAScreenReturnsToTheSectionYouWereOnNotToStart() {
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val fm = a.supportFragmentManager
        val home = fm.findFragmentById(R.id.settings_container) as HomeFragment
        (home.view as PivotView).showPage(1)
        assertTrue(Navigation.open(fm, appearance, a)); idle()
        assertTrue(fm.findFragmentById(R.id.settings_container) is AppearanceFragment)
        a.onBackPressedDispatcher.onBackPressed(); idle()
        val back = fm.findFragmentById(R.id.settings_container) as HomeFragment
        assertEquals("the pivot returns to settings", 1, (back.view as PivotView).currentPage())
    }

    @Test fun theLastSectionIsRememberedToo() {
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val fm = a.supportFragmentManager
        (fm.findFragmentById(R.id.settings_container)!!.view as PivotView).showPage(2)
        assertTrue(Navigation.open(fm, appearance, a)); idle()
        a.onBackPressedDispatcher.onBackPressed(); idle()
        assertEquals(2, (fm.findFragmentById(R.id.settings_container)!!.view as PivotView).currentPage())
    }

    @Test fun aSecondTapWhileTheFirstScreenIsTurningDoesNotOpenAnotherOne() {
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val fm = a.supportFragmentManager
        assertTrue(Navigation.open(fm, appearance, a))
        assertFalse(Navigation.open(fm, "com.metrowin.keyboard.settings.SizeFragment", a))
        idle()
        assertEquals(1, fm.backStackEntryCount)
    }

    private fun duration(a: Animator?) = (a as ObjectAnimator).duration

    @Test fun openingAScreenTurnsTheOldOneAwayThenTheNewOneInAndGoingBackDoesItTheOtherWay() {
        val c = app
        val open = FragmentTransaction.TRANSIT_FRAGMENT_OPEN; val close = FragmentTransaction.TRANSIT_FRAGMENT_CLOSE
        assertEquals("the old one turns away", 250L, duration(Turnstile.forFragment(c, open, false)))
        assertEquals("the new one waits, then swings in", 250L + 350L, duration(Turnstile.forFragment(c, open, true)))
        assertEquals("the screen that is left turns away", 250L, duration(Turnstile.forFragment(c, close, false)))
        assertEquals("the one before it comes back", 250L + 350L, duration(Turnstile.forFragment(c, close, true)))
        assertNull("no transition, no turn", Turnstile.forFragment(c, 0, true))
    }

    @Test fun theSettingTurnsTheAnimationsOff() {
        app.prefs.putBoolean(K.SETTINGS_ANIM, false)
        assertEquals(0L, duration(Turnstile.forFragment(app, FragmentTransaction.TRANSIT_FRAGMENT_OPEN, true)))
        assertFalse(Turnstile.enabled(app))
        app.prefs.putBoolean(K.SETTINGS_ANIM, true)
        assertTrue(Turnstile.enabled(app))
    }

    @Test fun everyScreenOfTheSettingsOpensThroughTheSameTransaction() {
        val src = java.io.File("src/main/java/com/metrowin/keyboard/settings").walkTopDown().filter { it.extension == "kt" && it.name != "Turnstile.kt" }
        for (f in src) assertFalse("${f.name} opens a screen by itself", f.readText().contains("addToBackStack"))
    }
}
