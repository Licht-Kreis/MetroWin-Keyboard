package com.metrowin.keyboard.ui

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.graphics.Path
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import com.metrowin.keyboard.layout.Key
import com.metrowin.keyboard.theme.ColorMath
import com.metrowin.keyboard.theme.KeyboardColors
import kotlin.math.exp
import kotlin.math.hypot

/**
 * The precision pointing stick of Windows 10 Mobile: a small dot in the corner where four keys meet. A thumb put on it takes hold of a
 * pad that blooms around the dot; pulling the thumb in any direction moves the cursor that way, faster the farther it is pulled, and the
 * finger feels it: a vibration that grows with the pull. Letting go, the knob springs back and the pad closes into the dot again.
 *
 * What the numbers are is in [StickMath]; where the dot is, in [StickGeometry]. This class is the touch, the frame loop that turns a pull into
 * steps and pulses, and the drawing.
 */
internal class PointerStick(private val view: View, private val host: Host) {
    interface Host {
        /** The cursor is to move by [dx] characters (right is positive) and [dy] lines (down is positive). */
        fun stickMoved(dx: Int, dy: Int)
        /** A pulse of vibration of [strength] (0..1) lasting [ms]. */
        fun stickPulse(strength: Float, ms: Int)
        /** The thumb took hold of the stick, or let it go. */
        fun stickEngaged(on: Boolean)
    }

    private val density = view.resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    /** Whether the stick is switched on; and on which side of the keyboard it is. [color] is 0 to follow the accent colour of the keyboard. */
    var enabled = false; private set
    private var right = false
    private var color = 0

    private var cx = 0f
    private var cy = 0f
    private var dotR = 0f
    private var touchR = 0f
    private var present = false
    private val padR get() = dp(46f)
    private val knobR get() = dp(15f)
    private val maxPull get() = dp(50f)

    /** True when the stick is on and the page has a corner for it: then the space bar does not move the cursor. */
    val isPresent get() = present

    // The thumb.
    private var id = -1
    private var downX = 0f
    private var downY = 0f
    private var pullX = 0f
    private var pullY = 0f
    private val motion = StickMath.Motion()
    private var sincePulse = 0f
    private var lastFrame = 0L
    private var looping = false

    // What is drawn: how far the pad has opened, and where the knob is (in parts of the way to the edge, smoothed).
    private var engage = 0f
    private var knobX = 0f
    private var knobY = 0f
    private var engageAnim: ValueAnimator? = null
    private var backAnim: ValueAnimator? = null

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val arrow = Path()

    fun configure(enabled: Boolean, right: Boolean, color: Int) {
        if (this.enabled == enabled && this.right == right && this.color == color) return
        val moved = this.right != right || this.enabled != enabled
        this.enabled = enabled; this.right = right; this.color = color
        if (!enabled || moved) cancel()
        view.invalidate()
    }

    /** Works out where the dot goes for the rows of the page (called whenever the keys are laid out). */
    fun layout(rows: List<List<Key>>) {
        val at = if (enabled) StickGeometry.anchor(rows, right) else null
        val was = present
        present = at != null
        if (at == null) { if (was || id >= 0) cancel(); return }
        cx = at.first; cy = at.second
        val keyH = rows.last().firstOrNull()?.height ?: dp(48f)
        dotR = StickGeometry.dotRadius(keyH, density)
        touchR = StickGeometry.touchRadius(dotR, density)
    }

    fun contains(x: Float, y: Float) = present && hypot(x - cx, y - cy) <= touchR

    // --- touch -----------------------------------------------------------------------------------------------------------

    /** A finger went down at ([x], [y]): true if it took hold of the stick (then the keys do not see it). */
    fun begin(pointer: Int, x: Float, y: Float): Boolean {
        if (id >= 0 || !contains(x, y)) return false
        id = pointer; downX = x; downY = y; pullX = 0f; pullY = 0f
        motion.reset(); sincePulse = 0f
        host.stickEngaged(true)
        host.stickPulse(0.22f, 8)      // a soft tick: the stick has been taken
        backAnim?.cancel(); backAnim = null
        animateEngage(1f)
        startLoop()
        return true
    }

    fun move(pointer: Int, x: Float, y: Float): Boolean {
        if (pointer != id) return false
        pullX = x - downX; pullY = y - downY
        return true
    }

    fun end(pointer: Int): Boolean {
        if (pointer != id) return false
        release()
        return true
    }

    /** Anything that takes the thumb away (a cancelled touch, a new layout) lets the stick go. */
    fun cancel() { if (id >= 0) release() else { engageAnim?.cancel(); backAnim?.cancel(); engage = 0f; knobX = 0f; knobY = 0f } }

    private fun release() {
        id = -1
        host.stickEngaged(false)
        // The pad closes after a moment, and the knob springs back to the middle a little faster than that, with a small overshoot.
        animateEngage(0f)
        val fx = knobX; val fy = knobY
        backAnim?.cancel()
        backAnim = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 280; interpolator = OvershootInterpolator(2.4f)
            addUpdateListener { val t = it.animatedValue as Float; knobX = fx * t; knobY = fy * t; invalidateArea() }
            start()
        }
    }

    private fun animateEngage(to: Float) {
        engageAnim?.cancel()
        val from = engage
        engageAnim = ValueAnimator.ofFloat(from, to).apply {
            if (to > from) { duration = 260; interpolator = OvershootInterpolator(1.5f) }
            else { duration = 230; startDelay = 50; interpolator = AccelerateDecelerateInterpolator() }
            addUpdateListener { engage = it.animatedValue as Float; invalidateArea() }
            start()
        }
    }

    // --- the frame loop: while a thumb is on the stick, the pull becomes steps and pulses ------------------------------------

    private val frame = object : Runnable {
        override fun run() {
            if (id < 0) { looping = false; return }
            val now = SystemClock.elapsedRealtimeNanos()
            val dt = ((now - lastFrame) / 1e9f).coerceIn(0f, 0.05f)
            lastFrame = now
            step(dt)
            view.postOnAnimation(this)
        }
    }

    private fun startLoop() {
        if (looping) return
        looping = true; lastFrame = SystemClock.elapsedRealtimeNanos()
        view.postOnAnimation(frame)
    }

    private fun step(dt: Float) {
        var nx = (pullX / maxPull); var ny = (pullY / maxPull)
        val len = hypot(nx, ny)
        if (len > 1f) { nx /= len; ny /= len }
        val (sx, sy) = StickMath.straighten(nx, ny)
        val (dx, dy) = motion.update(sx, sy, dt)
        if (dx != 0 || dy != 0) host.stickMoved(dx, dy)
        // The vibration: pulses that come faster and harder the farther the thumb is pulled, in whatever direction.
        val l = StickMath.length(nx, ny)
        sincePulse += dt * 1000f
        if (StickMath.level(l) > 0f && sincePulse >= StickMath.hapticInterval(l)) {
            host.stickPulse(StickMath.haptic(l), StickMath.hapticDuration(l))
            sincePulse = 0f
        }
        // The knob follows the thumb with a little smoothing, so it glides instead of jumping from one touch event to the next.
        val k = 1f - exp(-dt * 30f)
        knobX += (nx - knobX) * k; knobY += (ny - knobY) * k
        invalidateArea()
    }

    // --- drawing ---------------------------------------------------------------------------------------------------------

    private fun padCentre(): Pair<Float, Float> {
        val m = padR + dp(4f)
        val w = view.width.toFloat(); val h = view.height.toFloat()
        return cx.coerceIn(m, maxOf(m, w - m)) to cy.coerceIn(m, maxOf(m, h - m))
    }

    private fun invalidateArea() {
        if (!present) return
        val r = padR + dp(14f)
        view.invalidate((cx - r).toInt(), (cy - r).toInt(), (cx + r).toInt() + 1, (cy + r).toInt() + 1)
    }

    fun draw(canvas: Canvas, c: KeyboardColors) {
        if (!present) return
        val col = if (color != 0) (color or 0xFF000000.toInt()) else c.accent
        val e = engage.coerceIn(0f, 1.3f)
        val open = e.coerceIn(0f, 1f)
        // The dot: ringed in the colour of the board, so that it sits in the gap between the keys like a stud. It dims while the pad is open.
        fill.style = Paint.Style.FILL
        fill.color = c.background
        canvas.drawCircle(cx, cy, dotR + dp(2.5f), fill)
        fill.color = ColorMath.withAlpha(col, (255 * (1f - 0.65f * open)).toInt())
        canvas.drawCircle(cx, cy, dotR * (1f - 0.15f * open), fill)
        if (e <= 0.01f && knobX == 0f && knobY == 0f) return

        val (px, py) = padCentre()
        val ox = cx + (px - cx) * open; val oy = cy + (py - cy) * open
        val r = dotR + (padR - dotR) * e
        // The pad.
        fill.color = ColorMath.withAlpha(col, (0x34 * open).toInt())
        canvas.drawCircle(ox, oy, r, fill)
        line.color = ColorMath.withAlpha(col, (0xC0 * open).toInt()); line.strokeWidth = dp(2f)
        canvas.drawCircle(ox, oy, r, line)
        // The four arrows: each brightens as the knob goes its way.
        val reach = padR * 0.72f * open
        if (open > 0.3f) {
            val dirs = arrayOf(floatArrayOf(0f, -1f), floatArrayOf(0f, 1f), floatArrayOf(-1f, 0f), floatArrayOf(1f, 0f))
            for (d in dirs) {
                val toward = (knobX * d[0] + knobY * d[1]).coerceIn(0f, 1f)
                fill.color = ColorMath.withAlpha(col, ((0.28f + 0.72f * toward) * 255f * ((open - 0.3f) / 0.7f)).toInt().coerceIn(0, 255))
                arrowAt(ox + d[0] * reach, oy + d[1] * reach, d[0], d[1], dp(4.5f))
                canvas.drawPath(arrow, fill)
            }
        }
        // The knob, in the colour, with the dot's ring so that it reads over the pad.
        val travel = (padR - knobR) * open
        val kx = ox + knobX * travel; val ky = oy + knobY * travel
        val kr = dotR + (knobR - dotR) * e.coerceAtMost(1.15f)
        fill.color = c.background; canvas.drawCircle(kx, ky, kr + dp(2f) * open, fill)
        fill.color = col; canvas.drawCircle(kx, ky, kr, fill)
    }

    /** A small triangle at ([x], [y]) pointing along ([dx], [dy]). */
    private fun arrowAt(x: Float, y: Float, dx: Float, dy: Float, s: Float) {
        arrow.reset()
        val px = -dy; val py = dx
        arrow.moveTo(x + dx * s, y + dy * s)
        arrow.lineTo(x - dx * s * 0.6f + px * s, y - dy * s * 0.6f + py * s)
        arrow.lineTo(x - dx * s * 0.6f - px * s, y - dy * s * 0.6f - py * s)
        arrow.close()
    }

    fun detach() { engageAnim?.cancel(); backAnim?.cancel(); id = -1; looping = false; engage = 0f; knobX = 0f; knobY = 0f }
}
