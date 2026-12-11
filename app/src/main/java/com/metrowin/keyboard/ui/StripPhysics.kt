package com.metrowin.keyboard.ui

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * How the strip of suggestions moves: a finger drags it, a flick throws it, and it has a "notch" at the word the keyboard is going to
 * use (the bold one), like the detent of a dial. No Android in here, so the feel can be tested and tuned by numbers.
 *
 * Positions are the place of the left edge of the visible part on the strip, in pixels; 0 is the strip at rest, with the bold word where
 * it belongs. [lo]..[hi] is how far it may go. The notch is a shallow well around [rest]:
 *  - a finger that drags through it moves the strip at about a third of its own speed there, so the strip hangs back a little but is
 *    never locked (it lets go as soon as the finger goes on);
 *  - a strip that is thrown loses some speed passing through; once it is slower than [CAPTURE_SPEED] inside the notch it is caught and
 *    eased to the exact rest position, while a decisive flick (even one that starts in the notch) goes through untouched by it;
 *  - a strip that stops anywhere else stays where it is.
 *
 * Ticks (for the vibration) are reported as the strip moves: [Tick.NOTCH] when it arrives at the bold word (the strong one), and
 * [Tick.ITEM] for every other word that passes the middle of the bar (a light one).
 */
class StripPhysics(private val onTick: (Tick) -> Unit = {}) {
    enum class Tick { ITEM, NOTCH }

    var position = 0f; private set
    var velocity = 0f; private set

    private var lo = 0f
    private var hi = 0f
    private var rest = 0f
    private var notch = false
    private var unit = 100f
    private var stops = FloatArray(0)      // the positions at which each word is in the middle of the bar
    private var notchStop = -1             // which of those is the bold word (its tick is the notch's)
    private var flying = false
    private var clock = 0f                 // milliseconds, advanced by the caller's times
    private var lastItemTick = -1_000f
    private var inLanding = false
    private var captured = false
    private var muted = false              // moving by itself because the words changed, not because the user moved it: no ticks
    private var escaping = false           // thrown out of the notch: it may not be caught again until it has left it

    /** True while the strip is moving by itself (after a flick, or coming back from past an end, or being drawn to the notch). */
    val isMoving get() = flying

    /**
     * [unit] is the width of one word's place, which the sizes of the notch and the ticks follow. [stops] are the positions at which
     * each word is in the middle; [notchStop] is the index of the bold word among them (-1 for none: no notch).
     */
    fun configure(lo: Float, hi: Float, rest: Float, unit: Float, stops: FloatArray, notchStop: Int) {
        this.lo = min(lo, rest)
        this.hi = max(hi, rest)
        this.rest = rest
        this.unit = max(unit, 1f)

        // Keep our own snapshot and only enable the notch when its index refers to an actual stop.
        this.stops = stops.copyOf()
        this.notchStop = notchStop.takeIf { it in this.stops.indices } ?: -1
        this.notch = this.notchStop >= 0

        position = position.coerceIn(this.lo - this.unit, this.hi + this.unit)
        inLanding = notch && abs(position - rest) <= landing()
    }

    /** Back to rest, at once (new suggestions came). */
    fun reset() { position = rest; velocity = 0f; flying = false; captured = false; escaping = false; muted = false; inLanding = notch }

    /** Let it go to rest by itself, smoothly (the bar changed while the strip was away from its rest). */
    fun returnToRest() { if (abs(position - rest) > 0.5f || velocity != 0f) { flying = true; returning = true; muted = true } }
    private var returning = false

    private fun notchRadius() = unit * 0.42f
    private fun landing() = unit * 0.10f

    /** How much of a finger's movement the strip makes: less in the notch, and much less past an end of the strip. */
    fun resistance(at: Float): Float {
        var k = 1f
        if (notch) {
            val d = abs(at - rest)
            val r = notchRadius()
            if (d < r) { val t = d / r; k = NOTCH_GRIP + (1f - NOTCH_GRIP) * t * t }
        }
        if (at < lo || at > hi) k *= EDGE_GRIP
        return k
    }

    /** The finger took hold of the strip. */
    fun grab() { flying = false; returning = false; captured = false; escaping = false; muted = false; velocity = 0f; clock = 0f; lastItemTick = -1_000f }

    /** The finger moved by [dx] (positive to the right, as on the screen) at [timeMs]. The strip goes the other way, as paper does. */
    fun drag(dx: Float, timeMs: Float) {
        clock = timeMs
        // In small steps, so that the resistance is the one of the place the strip is in and not of where the step began.
        var left = -dx
        val n = max(1, (abs(left) / (unit * 0.05f)).toInt())
        val step = left / n
        repeat(n) { moveTo(position + step * resistance(position)) }
    }

    /** The finger let go at [fingerVelocity] px/s (positive to the right). */
    fun release(fingerVelocity: Float) {
        velocity = -fingerVelocity.coerceIn(-MAX_FLING, MAX_FLING)
        flying = true; returning = false; captured = false; muted = false
        escaping = notch && abs(position - rest) < notchRadius() && abs(velocity) >= CAPTURE_SPEED
    }

    /** Advances the movement by [dt] seconds; false when it has come to rest. */
    fun step(dt: Float): Boolean {
        if (!flying) return false
        var left = min(dt, 0.05f)
        // Sub-steps of at most 4 ms keep the notch's spring stable at any frame rate.
        while (left > 0f) {
            val h = min(left, 0.004f)
            left -= h
            advance(h)
            if (!flying) break
        }
        return flying
    }

    private fun advance(h: Float) {
        clock += h * 1000f
        var a = 0f
        if (position < lo || position > hi) {
            // Past an end: a spring brings it back, nearly critically damped, so that it does not bounce.
            val edge = if (position < lo) lo else hi
            a -= EDGE_K * (position - edge) + EDGE_C * velocity
        } else if (returning) {
            a -= RETURN_K * (position - rest) + RETURN_C * velocity
        } else {
            if (captured) {
                // Caught by the notch: a spring, critically damped, to the rest position.
                a -= CATCH_W2 * (position - rest) + CATCH_C * velocity
            } else {
                velocity *= exp(-FRICTION * h)
                if (notch && abs(position - rest) < notchRadius()) {
                    // Through the notch: a little drag; slow enough and it is caught (unless it was thrown out of it just now).
                    if (!escaping) {
                        velocity *= exp(-NOTCH_DRAG * h)
                        if (abs(velocity) < CAPTURE_SPEED) captured = true
                    }
                } else escaping = false
            }
        }
        velocity += a * h
        moveTo(position + velocity * h)
        val inside = position >= lo && position <= hi
        val still = abs(velocity) < STOP_SPEED
        if (returning) {
            if (abs(position - rest) < 0.4f && still) { moveTo(rest); velocity = 0f; flying = false; returning = false; muted = false }
        } else if (captured) {
            if (abs(position - rest) < 0.4f && still) { moveTo(rest); velocity = 0f; flying = false; captured = false }
        } else if (inside && still) {
            velocity = 0f; flying = false
        } else if (!inside && still && abs(position - (if (position < lo) lo else hi)) < 0.4f) {
            moveTo(if (position < lo) lo else hi); velocity = 0f; flying = false
        }
    }

    private fun moveTo(to: Float) {
        val from = position
        position = to
        if (from == to) return
        // The ticks: the bold word arriving in the notch is the strong one; any other word passing the middle is a light one.
        if (notch) {
            val near = abs(to - rest) <= landing()
            if (near && !inLanding && !muted) onTick(Tick.NOTCH)
            inLanding = near
        }
        for (i in stops.indices) {
            if (i == notchStop) continue
            val s = stops[i]
            if ((from - s) * (to - s) < 0f || (to == s && from != s)) {
                if (!muted && clock - lastItemTick >= MIN_ITEM_TICK_MS) { lastItemTick = clock; onTick(Tick.ITEM) }
            }
        }
    }

    companion object {
        const val NOTCH_GRIP = 0.35f      // the strip's speed in the middle of the notch, as a part of the finger's
        const val EDGE_GRIP = 0.35f
        const val FRICTION = 3.0f         // per second: a flick of 2000 px/s goes about 650 px
        const val STOP_SPEED = 20f        // px/s
        const val MAX_FLING = 6000f
        const val NOTCH_DRAG = 3.5f       // per second, while a thrown strip passes through the notch
        const val CAPTURE_SPEED = 380f    // px/s: slower than this inside the notch and the strip is caught
        const val CATCH_W2 = 520f         // the catching spring (1/s²) ...
        const val CATCH_C = 46f           // ... and its damping: about critical, so it settles without a bounce
        const val EDGE_K = 220f
        const val EDGE_C = 26f
        const val RETURN_K = 260f
        const val RETURN_C = 30f
        const val MIN_ITEM_TICK_MS = 28f
    }
}
