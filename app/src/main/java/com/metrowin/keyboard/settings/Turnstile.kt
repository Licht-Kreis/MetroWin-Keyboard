package com.metrowin.keyboard.settings

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.Property
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentTransaction
import com.metrowin.keyboard.KeyboardApp
import com.metrowin.keyboard.R
import com.metrowin.keyboard.settings.TurnstileMath.Curve
import com.metrowin.keyboard.settings.TurnstileMath.Kind

/**
 * The page turn of Windows Phone for the screens of the settings (see [TurnstileMath] for the numbers): opening a screen turns the one
 * you leave away and swings the new one in; going back does the same the other way round, to the screen you came from. One animator
 * does the waiting and the swinging, so a page that has to wait for the one before it is hidden from its very first frame.
 *
 * Off where the system's animations are off, and by the setting "Animations in the settings".
 */
object Turnstile {
    private class Turn(private val curve: Curve) : Property<View, Float>(Float::class.java, "turnstile") {
        override fun get(v: View): Float = 0f
        override fun set(v: View, p: Float) = pose(v, curve.angle(p), curve.alpha(p))
    }

    /** Puts a view at [angle] around the hinge left of its edge, with some perspective, and at [alpha]. */
    private fun pose(v: View, angle: Float, alpha: Float) {
        if (v.width > 0) {
            v.pivotX = TurnstileMath.HINGE * v.width
            v.pivotY = v.height / 2f
            v.cameraDistance = v.width * 2.6f
        }
        v.rotationY = angle
        v.alpha = alpha
    }

    fun rest(v: View) { v.rotationY = 0f; v.alpha = 1f }

    /** Whether the animations are wanted: the setting, and the system's own animation scale not at zero. */
    fun enabled(c: Context): Boolean =
        KeyboardApp.of(c).prefs.settingsAnimations &&
            Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

    /** An animator for one movement; the target is given later (by the fragment manager) or with [ObjectAnimator.setTarget]. */
    fun animator(kind: Kind, waitMs: Long = 0L): ObjectAnimator {
        val curve = Curve(kind, waitMs)
        return ObjectAnimator.ofFloat<View>(null, Turn(curve), 0f, 1f).apply {
            duration = curve.durationMs
            interpolator = LinearInterpolator()
        }
    }

    /**
     * The animation of a fragment that is added or removed by a transaction with a transition: [TRANSIT_FRAGMENT_OPEN] is forward and
     * its reverse (what a back press makes of it) is back. The fragment that comes in waits for the one that goes out.
     */
    fun forFragment(c: Context?, transit: Int, enter: Boolean): Animator? {
        c ?: return null
        val forward = when (transit) {
            FragmentTransaction.TRANSIT_FRAGMENT_OPEN -> true
            FragmentTransaction.TRANSIT_FRAGMENT_CLOSE -> false
            else -> return null
        }
        // Without animations the fragment manager's own fade must not take over either: an animator that ends at once.
        if (!enabled(c)) return ObjectAnimator.ofFloat<View>(null, Turn(Curve(Kind.FORWARD_IN)), 1f, 1f).apply { duration = 0L }
        val kind = when {
            forward && enter -> Kind.FORWARD_IN
            forward -> Kind.FORWARD_OUT
            enter -> Kind.BACKWARD_IN
            else -> Kind.BACKWARD_OUT
        }
        return animator(kind, if (enter) TurnstileMath.OUT_MS else 0L).also { a ->
            // What has turned away is taken out of the way; what came in is left standing straight.
            a.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { (a.target as? View)?.let { if (enter) rest(it) } }
            })
        }
    }

    /** The whole of a screen swinging in, as when the app opens. */
    fun playIn(c: Context, view: View) {
        if (!enabled(c)) return
        animator(Kind.FORWARD_IN).apply {
            setTarget(view)
            addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(animation: Animator) = rest(view) })
            start()
        }
    }

    /**
     * The big title over a screen: the old one turns away and the new one swings in, in step with the page below. [commit] puts the new text
     * in (and hides the view for no text) when the old one has gone.
     */
    fun title(c: Context, v: TextView, forward: Boolean, text: String, previous: Animator?, animate: Boolean = true, commit: () -> Unit): Animator? {
        previous?.cancel()
        val showing = v.visibility == View.VISIBLE && v.text.isNotEmpty()
        if (!animate || !enabled(c) || !v.isAttachedToWindow) { rest(v); commit(); return null }
        val out = if (showing) animator(if (forward) Kind.FORWARD_OUT else Kind.BACKWARD_OUT).also { it.setTarget(v) } else null
        val comes = text.isNotEmpty()
        val set = AnimatorSet()
        val arrive = Runnable {
            commit()
            if (comes) {
                val inn = animator(if (forward) Kind.FORWARD_IN else Kind.BACKWARD_IN, if (showing) 0L else TurnstileMath.OUT_MS).also { it.setTarget(v) }
                inn.addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(animation: Animator) = rest(v) })
                pose(v, if (forward) Kind.FORWARD_IN.from else Kind.BACKWARD_IN.from, 0f)
                inn.start()
            } else rest(v)
        }
        if (out == null) { arrive.run(); return null }
        out.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) { cancelled = true; rest(v) }
            override fun onAnimationEnd(animation: Animator) { if (!cancelled) arrive.run() }
        })
        set.play(out)
        set.start()
        return set
    }
}

/** For the screens that are activities of their own (the tour, the guide, the tests): they swing in when they are opened, not when they are turned. */
fun android.app.Activity.turnstileIn(savedInstanceState: android.os.Bundle?) {
    if (savedInstanceState == null) Turnstile.playIn(this, findViewById(android.R.id.content))
}

/** A plain fragment of the settings that turns like the others. */
abstract class TurnstileFragment : Fragment() {
    override fun onCreateAnimator(transit: Int, enter: Boolean, nextAnim: Int): Animator? = Turnstile.forFragment(context, transit, enter)
}

/** Opening a screen of the settings: the one transaction every place that does it uses, so they all turn the same way. */
object Navigation {
    // When each fragment manager (each settings activity) last opened a screen.
    private val last = java.util.WeakHashMap<FragmentManager, Long>()

    /**
     * Puts [fragment] over the current screen, with the page turn, and a place in the back stack to return to. A second call so soon after
     * the first that the first is still turning is ignored: a double tap must not open the screen twice.
     */
    fun open(fm: FragmentManager, fragment: Fragment): Boolean {
        val now = SystemClock.uptimeMillis()
        val before = last[fm]
        if (before != null && now >= before && now - before < 650L) return false
        last[fm] = now
        fm.beginTransaction()
            .setReorderingAllowed(true)
            .setTransition(FragmentTransaction.TRANSIT_FRAGMENT_OPEN)
            .replace(R.id.settings_container, fragment)
            .addToBackStack(null)
            .commit()
        return true
    }

    fun open(fm: FragmentManager, className: String, c: Context): Boolean = open(fm, fm.fragmentFactory.instantiate(c.classLoader, className))
}
