package com.metrowin.keyboard.ui

import com.metrowin.keyboard.layout.Key
import com.metrowin.keyboard.layout.KeyType
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The numbers behind the precision pointing stick (the one of Windows 10 Mobile): how far the thumb is pulled, how fast the cursor
 * goes for it, how strong the vibration is. No Android in here, so it can be tested.
 *
 * A pull is a fraction of the way to the edge of the pad (0 at the touch, 1 at the edge or beyond), in each direction: [nx] is
 * positive to the right, [ny] positive downwards, both in -1..1.
 */
object StickMath {
    /** Inside this part of the pad nothing moves: a thumb at rest is not a pull. */
    const val DEAD = 0.14f

    /** Characters per second at the smallest pull that moves, and at the full pull. A slow start is what makes it a precision tool. */
    const val CHARS_MIN = 1.6f
    const val CHARS_MAX = 36f

    /** Lines per second: a line is a bigger jump than a letter, so these are slower. */
    const val LINES_MIN = 1.1f
    const val LINES_MAX = 11f

    private const val CURVE = 1.8f

    /** How far past the dead zone a pull is, 0..1. */
    fun level(pull: Float): Float {
        val p = abs(pull)
        return if (p <= DEAD) 0f else ((p - DEAD) / (1f - DEAD)).coerceIn(0f, 1f)
    }

    /** Characters per second for a horizontal pull (signed: negative is to the left); 0 inside the dead zone. */
    fun charsPerSecond(nx: Float): Float {
        val l = level(nx)
        if (l == 0f) return 0f
        val v = CHARS_MIN + (CHARS_MAX - CHARS_MIN) * l.pow(CURVE)
        return if (nx < 0f) -v else v
    }

    /** Lines per second for a vertical pull (negative is up). */
    fun linesPerSecond(ny: Float): Float {
        val l = level(ny)
        if (l == 0f) return 0f
        val v = LINES_MIN + (LINES_MAX - LINES_MIN) * l.pow(CURVE)
        return if (ny < 0f) -v else v
    }

    /**
     * A thumb that pulls sideways drifts a little up or down, and the other way round: the smaller of the two pulls is held back
     * until it is about half the bigger one, so a straight pull stays straight and a diagonal one is still possible.
     */
    fun straighten(nx: Float, ny: Float): Pair<Float, Float> {
        val ax = abs(nx); val ay = abs(ny)
        if (ax == 0f && ay == 0f) return 0f to 0f
        fun keep(minor: Float, major: Float): Float = if (major <= 0f) 0f else ((minor / major - 0.45f) / 0.35f).coerceIn(0f, 1f)
        return if (ax >= ay) nx to ny * keep(ay, ax) else nx * keep(ax, ay) to ny
    }

    /** The length of the pull, 0..1, from the pull on each axis. */
    fun length(nx: Float, ny: Float): Float = sqrt(nx * nx + ny * ny).coerceIn(0f, 1f)

    /** The strength of the vibration for a pull of [length]: nothing inside the dead zone, a whisper at its edge, the full strength at the edge of the pad. */
    fun haptic(length: Float): Float {
        val l = level(length)
        return if (l == 0f) 0f else (0.10f + 0.90f * l.pow(1.25f)).coerceIn(0f, 1f)
    }

    /** Time between two pulses of the vibration: they come faster as the pull grows, from 85 ms to 38 ms. */
    fun hapticInterval(length: Float): Float = 85f - 47f * level(length)

    /** How long one pulse lasts, in ms. */
    fun hapticDuration(length: Float): Int = (10f + 9f * level(length)).toInt()

    /** Whole steps of the cursor, for the time that passed: what is not a whole step is kept for the next time. */
    class Motion {
        private var accX = 0f
        private var accY = 0f
        private var activeX = false
        private var activeY = false

        /** Returns the steps to the right and downwards (negative: left, up) for [dt] seconds of the pull ([nx], [ny]) as [straighten]ed. */
        fun update(nx: Float, ny: Float, dt: Float): Pair<Int, Int> {
            val rx = charsPerSecond(nx)
            val ry = linesPerSecond(ny)
            // The first step comes soon after the pull starts (a nudge must be able to move one letter), the next ones at the pace.
            if (rx == 0f) { accX = 0f; activeX = false } else { if (!activeX) { activeX = true; accX = if (rx > 0f) 0.85f else -0.85f }; accX += rx * dt }
            if (ry == 0f) { accY = 0f; activeY = false } else { if (!activeY) { activeY = true; accY = if (ry > 0f) 0.85f else -0.85f }; accY += ry * dt }
            val sx = whole(accX); accX -= sx
            val sy = whole(accY); accY -= sy
            return sx to sy
        }

        fun reset() { accX = 0f; accY = 0f; activeX = false; activeY = false }

        private fun whole(v: Float): Int = if (v >= 0f) floor(v).toInt() else -floor(-v).toInt()
    }
}

/** Where the stick sits: in the corner where four keys meet, between the function key and the first letter above and below. */
object StickGeometry {
    /** The size of the stick for keys of this height: a dot that fits the gaps between keys, and the room that answers to a touch. */
    fun dotRadius(keyHeight: Float, dp: Float): Float = (keyHeight * 0.2f).coerceIn(8f * dp, 13f * dp)
    fun touchRadius(dotRadius: Float, dp: Float): Float = maxOf(dotRadius * 1.7f, 20f * dp)

    /**
     * The place of the stick for the page [rows], at the left or the right: on the line between the last row of keys and the one above,
     * in the middle of the gap between the first two keys of both rows (the last two, on the right). Null for a page that has no such
     * corner: no full-width text-keyboard space bar, or fewer than three rows (such as a number or phone pad).
     */
    fun anchor(rows: List<List<Key>>, right: Boolean): Pair<Float, Float>? {
        if (rows.size < 3) return null
        val bottom = rows.last()
        val above = rows[rows.size - 2]
        val spaceWeight = bottom
            .filter { it.type == KeyType.SPACE }
            .sumOf { it.weight.toDouble() }
        // Number/phone pads have a narrow, weight-1 space key. A text keyboard has a
        // substantially wider space bar; summing also handles split space-bar halves.
        if (spaceWeight < 2.0 || bottom.size < 3 || above.size < 3) return null
        fun gapX(row: List<Key>): Float =
            if (right) (row[row.size - 2].right + row[row.size - 1].left) / 2f else (row[0].right + row[1].left) / 2f
        val x = (gapX(above) + gapX(bottom)) / 2f
        val y = (above.maxOf { it.bottom } + bottom.minOf { it.top }) / 2f
        return x to y
    }
}
