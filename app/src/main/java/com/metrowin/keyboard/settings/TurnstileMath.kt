package com.metrowin.keyboard.settings

import kotlin.math.exp

/**
 * The turnstile of Windows Phone, as numbers (the ones of its Silverlight toolkit): a page swings around a hinge a little left of
 * its left edge. Going forward the old page turns away to 50° in 250 ms, then the new one swings in from -80° in 350 ms; going back,
 * the page that is left turns away to -80° and the one before it comes back from 50°. The easing is exponential, so the swing is quick
 * at first and settles slowly. No Android in here, so the curves can be tested.
 */
object TurnstileMath {
    const val OUT_MS = 250L
    const val IN_MS = 350L

    /** Where the hinge is, as a part of the page's width from its left edge (negative: outside the page, on the left). */
    const val HINGE = -0.1f

    enum class Kind(val from: Float, val to: Float, val entering: Boolean) {
        FORWARD_IN(-80f, 0f, true),
        FORWARD_OUT(0f, 50f, false),
        BACKWARD_IN(50f, 0f, true),
        BACKWARD_OUT(0f, -80f, false),
    }

    /** Exponential ease-in: slow at first, fast at the end (the page turning away). */
    fun easeIn(t: Float, exponent: Float = 6f): Float {
        val x = t.coerceIn(0f, 1f)
        return ((exp(exponent * x) - 1f) / (exp(exponent) - 1f))
    }

    /** Exponential ease-out: fast at first, settling at the end (the page swinging in). */
    fun easeOut(t: Float, exponent: Float = 6f): Float = 1f - easeIn(1f - t.coerceIn(0f, 1f), exponent)

    /**
     * One movement: [kind], preceded by [waitMs] of nothing (the page that comes in waits for the one before it to turn away). The
     * progress [p] goes from 0 to 1 over [durationMs].
     */
    class Curve(val kind: Kind, val waitMs: Long = 0L) {
        private val moveMs = if (kind.entering) IN_MS else OUT_MS
        val durationMs: Long = (if (kind.entering) waitMs else 0L) + moveMs

        /** The part of the movement itself (0..1) at progress [p]; 0 while the page is still waiting. */
        private fun local(p: Float): Float {
            val wait = if (kind.entering) waitMs else 0L
            val t = (p.coerceIn(0f, 1f) * durationMs - wait) / moveMs
            return t.coerceIn(0f, 1f)
        }

        fun angle(p: Float): Float {
            val t = local(p)
            val e = if (kind.entering) easeOut(t) else easeIn(t)
            return kind.from + (kind.to - kind.from) * e
        }

        /** A page that is waiting is not there; it fades in quickly as it starts to swing; the one that leaves fades as it turns away. */
        fun alpha(p: Float): Float {
            val t = local(p)
            return if (kind.entering) {
                (t / 0.3f).coerceIn(0f, 1f)
            } else {
                1f - ((t - 0.55f) / 0.45f).coerceIn(0f, 1f)
            }
        }
    }
}
