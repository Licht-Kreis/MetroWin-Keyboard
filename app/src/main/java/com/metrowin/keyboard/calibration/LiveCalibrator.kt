package com.metrowin.keyboard.calibration

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * One tap of a letter key as the keyboard saw it: where the finger went down (raw, before any correction), the size of the view and of a
 * key, and the key it was resolved to with the centre of that key. All in pixels.
 */
class LiveTap(
    val x: Float, val y: Float, val w: Int, val h: Int, val refW: Float, val refH: Float,
    val hit: Char, val hitX: Float, val hitY: Float,
)

/**
 * How far a key's own touch area is from the plain key: where the taps meant for it land (the key's [dx], [dy] in key sizes, from its
 * centre) and how much wider or narrower than a plain key it should be treated ([scale]). The key is not drawn differently.
 */
object HitAreas {
    /** How far the tap at ([x], [y]) is from the touch area of a key centred at ([cx], [cy]), in key sizes: the smallest wins. [adj] is [dx, dy, scale] or null. */
    fun score(x: Float, y: Float, cx: Float, cy: Float, w: Float, h: Float, adj: FloatArray?): Float {
        val dx = adj?.get(0) ?: 0f; val dy = adj?.get(1) ?: 0f; val scale = adj?.get(2) ?: 1f
        return hypot((x - cx) / w - dx, (y - cy) / h - dy) / scale
    }
}

/**
 * The calibration that goes on while the user types. The guided calibration (see [Calibrator]) knows the key meant because it dictates
 * the sentences; here the key meant is worked out afterwards: a letter typed in a word that was left alone, or corrected only in other
 * letters, was meant for the key it hit; a letter the user deleted and retyped as a neighbouring key was meant for that key; a letter the
 * automatic correction changed, and the user did not take back, was meant for the letter of the corrected word.
 *
 * Every labelled tap is the same kind of sample the guided calibration collects: where the finger landed relative to the key meant, in
 * key sizes, as a function of where on the keyboard it landed ([Bias]). They are added to the sums of a weighted least squares with a
 * memory (old taps count a little less each time, so a new grip or a new phone is followed), pulled gently to the saved calibration so a few
 * taps cannot send the correction far, and the answer is applied in small steps, only when it lowers the error on taps the fit never saw.
 * Most taps are hits: they hold the correction where it is when it is right, and the misses push it where it is not.
 *
 * On top of that: a **drift** check (the taps keep landing off in one direction: the grip changed, so the model moves faster for a while);
 * a **touch area per key** (where the taps meant for each key land after the correction, and how often they miss, so a key the finger
 * tends to drag away gets its area moved and widened a little); the **spread** of the taps (how much the finger is trusted when correcting
 * a word); and a **guard**: if the keys deleted right after being typed go up after the model moved, the model goes back to where it was
 * and learns nothing for a while.
 *
 * Pure (no Android classes), so it is tested on the JVM.
 */
class LiveCalibrator(private val base: DoubleArray?, val geometry: String) {
    private class Obs(val f: DoubleArray, val ex: Double, val ey: Double)
    private class KeyStat { var w = 0.0; var rx = 0.0; var ry = 0.0; var miss = 0.0 }

    private val n = if (base != null && base.size == 12) 6 else 3
    private val c0 = base?.takeIf { it.size == 2 * n } ?: DoubleArray(2 * n)
    private var coef = c0.copyOf()
    private val a = Array(n) { DoubleArray(n) }
    private val bx = DoubleArray(n)
    private val by = DoubleArray(n)
    private val holdout = ArrayDeque<Obs>()
    private var seen = 0
    private var sinceUpdate = 0
    private var rejects = 0

    // The keys: where their taps land after the correction, and how often they were missed.
    private val keys = HashMap<Char, KeyStat>()
    private var exported: Map<Char, FloatArray>? = null

    // The spread of the taps around the key meant, after the correction.
    private var sigW = 0.0; private var sigXX = 0.0; private var sigYY = 0.0

    // Drift: a running mean of what is left of the error after the correction; while it is large, the model moves faster.
    private var driftX = 0.0; private var driftY = 0.0
    private var fastLeft = 0

    // The guard: epochs of typed keys, how many of them were deleted right away, and the model as it was when the epoch began.
    private var epochKeys = 0; private var epochDeletes = 0; private var epochDrift = false
    private var lastRate = -1.0
    private var epochStart = c0.copyOf()
    private var frozen = 0

    /** How many labelled taps went into the model, and how many updates and rollbacks it made. */
    var samples = 0; private set
    var updates = 0; private set
    var rollbacks = 0; private set

    /** Whether the model is moving fast now because the grip seems to have changed. */
    val drifting get() = fastLeft > 0

    /** The correction to use now; null while it does nothing. */
    val bias: DoubleArray? get() = coef.takeIf { c -> c.any { it != 0.0 } }?.copyOf()

    /** The calibration this model is pulled to: what the model was made against, to tell when the user calibrates again. */
    val baseKey: String get() = Bias.encode(base)

    /**
     * Adds a tap of which the key meant is [meant], centred at ([meantX], [meantY]). [weight] says how much the label is trusted (a hit is
     * a surer label than a retyped letter). Returns true when something the keyboard uses changed (the correction, the key areas) and
     * the model should be applied and saved.
     */
    fun add(tap: LiveTap, meant: Char, meantX: Float, meantY: Float, weight: Double): Boolean {
        val ex = (tap.x - meantX) / tap.refW.toDouble(); val ey = (tap.y - meantY) / tap.refH.toDouble()
        // A tap farther than this from the key said to be meant was not aiming at it: the label is wrong, not the finger.
        if (hypot(ex, ey) > MAX_AIM_ERROR || tap.w <= 0 || tap.h <= 0) return false
        val f = Bias.features(tap.x, tap.y, tap.w, tap.h, n)
        samples++
        if (frozen > 0) frozen--
        val rx = ex - offset(f, 0).coerceIn(-0.5, 0.5); val ry = ey - offset(f, n).coerceIn(-0.5, 0.5)

        // Drift.
        driftX += (rx - driftX) / DRIFT_N; driftY += (ry - driftY) / DRIFT_N
        if (samples >= DRIFT_MIN && frozen == 0 && hypot(driftX, driftY) > DRIFT_AT) { fastLeft = FAST_LEN; epochDrift = true }
        else if (fastLeft > 0) fastLeft--

        // Spread.
        val cx = rx.coerceIn(-0.6, 0.6); val cy = ry.coerceIn(-0.6, 0.6)
        sigW = sigW * DECAY + 1; sigXX = sigXX * DECAY + cx * cx; sigYY = sigYY * DECAY + cy * cy

        // The key.
        val ks = keys.getOrPut(meant) { KeyStat() }
        ks.w = ks.w * KEY_DECAY + weight; ks.rx = ks.rx * KEY_DECAY + weight * rx.coerceIn(-0.5, 0.5); ks.ry = ks.ry * KEY_DECAY + weight * ry.coerceIn(-0.5, 0.5)
        ks.miss = ks.miss * KEY_DECAY + (if (tap.hit != meant) weight else 0.0)

        // Every fifth tap is kept for judging the model and does not train it.
        if (++seen % HOLD_EVERY == 0) {
            holdout.addLast(Obs(f, ex, ey)); if (holdout.size > HOLD_MAX) holdout.removeFirst()
            return false
        }
        val r = hypot(ex - offset(f, 0), ey - offset(f, n))
        val w = weight * (if (r <= HUBER) 1.0 else HUBER / r)
        for (i in 0 until n) {
            for (j in 0 until n) a[i][j] = a[i][j] * DECAY + w * f[i] * f[j]
            bx[i] = bx[i] * DECAY + w * f[i] * ex; by[i] = by[i] * DECAY + w * f[i] * ey
        }
        // A model that has stopped finding anything to improve looks less often.
        if (++sinceUpdate < (if (rejects >= QUIET_AFTER && fastLeft == 0) EVERY_QUIET else EVERY)) return false
        sinceUpdate = 0
        val moved = frozen == 0 && update()
        val adj = keyAdjust()
        val adjChanged = !same(adj, exported)
        if (adjChanged) exported = adj
        return moved || adjChanged
    }

    /** A key was typed (a letter key, the user's own tap): counts toward the guard. Returns true when the guard took the model back. */
    fun noteKey(): Boolean {
        if (++epochKeys < EPOCH) return false
        val rate = epochDeletes.toDouble() / epochKeys
        var back = false
        val moved = !coef.contentEquals(epochStart)
        // A new grip raises the deletions too, whatever the model did: it is followed (see drift), not undone.
        if (moved && !epochDrift && lastRate >= 0 && epochDeletes >= MIN_DELETES && rate > lastRate * WORSE && rate - lastRate >= WORSE_ABS) {
            // The model moved and the keys deleted at once went up: it did not help. Back to where the epoch began, and wait.
            coef = epochStart.copyOf(); frozen = FREEZE; rollbacks++; back = true
            rejects = 0; fastLeft = 0
        } else lastRate = if (lastRate < 0) rate else if (moved) rate else (lastRate + rate) / 2
        epochKeys = 0; epochDeletes = 0; epochDrift = false; epochStart = coef.copyOf()
        return back
    }

    /** A letter was deleted right after it was typed (a miss, or a slip). */
    fun noteDelete() { epochDeletes++ }

    private fun offset(f: DoubleArray, from: Int): Double { var s = 0.0; for (i in 0 until n) s += coef[from + i] * f[i]; return s }

    /** The mean distance from the key meant, in key sizes, of the taps kept apart, after the offset [c] is taken off them. */
    private fun error(c: DoubleArray): Double {
        if (holdout.isEmpty()) return 0.0
        var sum = 0.0
        for (o in holdout) {
            var px = 0.0; var py = 0.0
            for (i in 0 until n) { px += c[i] * o.f[i]; py += c[n + i] * o.f[i] }
            sum += hypot(o.ex - px.coerceIn(-0.5, 0.5), o.ey - py.coerceIn(-0.5, 0.5))
        }
        return sum / holdout.size
    }

    private fun update(): Boolean {
        if (holdout.size < MIN_HOLD) return false
        // The saved calibration counts as a few taps of its own. The slopes are pulled harder the more taps there are: wrong labels are not
        // random (a tap on an edge key is mislabelled toward the middle), and left alone they grow a false slope.
        val pullSlope = PULL_SLOPE + SLOPE_SHRINK * a[0][0]
        val m = Array(n) { i -> a[i].copyOf().also { it[i] += if (i == 0) PULL_OFFSET else pullSlope } }
        val x = Calibrator.gauss(m, DoubleArray(n) { bx[it] + (if (it == 0) PULL_OFFSET else pullSlope) * c0[it] }, n)
        val y = Calibrator.gauss(m, DoubleArray(n) { by[it] + (if (it == 0) PULL_OFFSET else pullSlope) * c0[n + it] }, n)
        val fit = x + y
        val fast = fastLeft > 0
        val alpha = if (fast) ALPHA_FAST else ALPHA
        val grow = if (fast) 2.0 else 1.0
        val next = DoubleArray(2 * n) { i ->
            val k = i % n
            val cap = grow * (if (k == 0) STEP_OFFSET else STEP_SLOPE)
            val step = (alpha * (fit[i] - coef[i])).coerceIn(-cap, cap)
            val lim = if (k == 0) LIMIT_OFFSET else LIMIT_SLOPE
            (coef[i] + step).coerceIn(c0[i] - lim, c0[i] + lim)
        }
        if (error(next) >= error(coef) * MIN_GAIN) { rejects++; return false }
        coef = next; updates++; rejects = 0
        return true
    }

    /**
     * The touch area of each key that has enough taps: [dx, dy, scale]. The taps meant for a key land at its centre plus (dx, dy) key
     * sizes after the correction (shrunk toward 0 while there are few), and a key that is missed more than the others is treated as
     * a little wider, one that is missed less a little narrower. Null while nothing differs from a plain key.
     */
    fun keyAdjust(): Map<Char, FloatArray>? {
        var tw = 0.0; var tm = 0.0
        for (s in keys.values) { tw += s.w; tm += s.miss }
        val avg = if (tw > 0) tm / tw else 0.0
        val out = HashMap<Char, FloatArray>()
        for ((c, s) in keys) {
            if (s.w < MIN_KEY) continue
            val shrink = s.w / (s.w + KEY_PULL)
            val dx = (shrink * s.rx / s.w).coerceIn(-KEY_LIMIT, KEY_LIMIT).toFloat(); val dy = (shrink * s.ry / s.w).coerceIn(-KEY_LIMIT, KEY_LIMIT).toFloat()
            val scale = (1 + SCALE_GAIN * (s.miss / s.w - avg)).coerceIn(0.9, 1.15).toFloat()
            if (abs(dx) < 0.01f && abs(dy) < 0.01f && abs(scale - 1f) < 0.01f) continue
            out[c] = floatArrayOf(dx, dy, scale)
        }
        return out.takeIf { it.isNotEmpty() }
    }

    private fun same(x: Map<Char, FloatArray>?, y: Map<Char, FloatArray>?): Boolean {
        if (x == null || y == null) return x == null && y == null
        if (x.keys != y.keys) return false
        return x.all { (c, v) -> v.indices.all { abs(v[it] - y[c]!![it]) < 0.01f } }
    }

    /**
     * How far the taps spread around the key meant, in key sizes, as a share of a key (what the correction of typos trusts the finger
     * by); null while there are few taps. The labelled taps are mostly hits, so the spread they show is smaller than the finger's: it may widen the
     * [reference] by up to a third but narrow it by a tenth at most.
     */
    fun sigma(reference: Float): Float? {
        if (sigW < SIGMA_MIN) return null
        val s = ((sqrt(sigXX / sigW) + sqrt(sigYY / sigW)) / 2).toFloat()
        return s.coerceIn(reference * 0.9f, reference * 1.3f)
    }

    /** Back to the saved calibration, forgetting everything learned while typing. */
    fun reset() {
        coef = c0.copyOf(); for (r in a) r.fill(0.0); bx.fill(0.0); by.fill(0.0); holdout.clear(); keys.clear(); exported = null
        seen = 0; sinceUpdate = 0; rejects = 0; samples = 0; updates = 0; rollbacks = 0
        sigW = 0.0; sigXX = 0.0; sigYY = 0.0; driftX = 0.0; driftY = 0.0; fastLeft = 0
        epochKeys = 0; epochDeletes = 0; epochDrift = false; lastRate = -1.0; epochStart = c0.copyOf(); frozen = 0
    }

    /** The model as text for the preferences: numbers only (no text typed, only which key each number is for), so it is as private as the calibration itself. */
    fun encode(): String = buildString {
        append(VERSION).append('|').append(geometry).append('|').append(samples).append('|').append(updates).append('|').append(baseKey)
        for (part in listOf(coef, a.flatMap { it.asList() }.toDoubleArray(), bx, by)) append('|').append(part.joinToString(",") { it.toString() })
        append('|').append(keys.entries.joinToString(";") { (c, s) -> "${c.code}:${s.w}:${s.rx}:${s.ry}:${s.miss}" })
        append('|').append(listOf(sigW, sigXX, sigYY).joinToString(","))
    }

    companion object {
        private const val VERSION = "2"
        private const val DECAY = 0.998            // a tap counts for half after about 350 more: a new grip is followed within days
        private const val KEY_DECAY = 0.995        // the same for the taps of one key (each key has about a twenty-sixth of them)
        private const val EVERY = 40               // taps between two tries to update
        private const val EVERY_QUIET = 160        // and when the last few tries found nothing to improve
        private const val QUIET_AFTER = 5
        private const val HOLD_EVERY = 5           // one tap in five is kept for judging
        private const val HOLD_MAX = 120
        private const val MIN_HOLD = 20
        private const val HUBER = 0.3              // as in the guided calibration: a wild tap counts for less
        private const val MAX_AIM_ERROR = 1.5
        private const val ALPHA = 0.3              // share of the way to the fit taken at each update
        private const val ALPHA_FAST = 0.6         // ... while the grip seems to have changed
        private const val STEP_OFFSET = 0.03       // most a coefficient moves at one update, in key sizes
        private const val STEP_SLOPE = 0.06
        private const val LIMIT_OFFSET = 0.35      // farthest from the saved calibration a coefficient may go
        private const val LIMIT_SLOPE = 0.7
        private const val PULL_OFFSET = 4.0        // the saved calibration, in taps' worth
        private const val PULL_SLOPE = 8.0
        private const val SLOPE_SHRINK = 0.06      // and this share of the taps' weight more
        private const val MIN_GAIN = 0.998         // an update must lower the error on the kept-apart taps
        private const val DRIFT_N = 60.0           // the running mean of the leftover error looks back about this many taps
        private const val DRIFT_MIN = 100
        private const val DRIFT_AT = 0.12          // key sizes: a leftover error this large for this long is a new grip
        private const val FAST_LEN = 100
        private const val MIN_KEY = 12.0           // taps' worth of a key before its area is touched
        private const val KEY_PULL = 12.0
        private const val KEY_LIMIT = 0.2          // most a key's area moves, in key sizes
        private const val SCALE_GAIN = 0.5
        private const val SIGMA_MIN = 150.0
        private const val EPOCH = 600              // typed letters per guard period
        private const val MIN_DELETES = 20
        private const val WORSE = 1.3              // a period with this many times the deletions of the one before is worse
        private const val WORSE_ABS = 0.03         // and by at least this share of the keys
        private const val FREEZE = 1500            // taps the model learns nothing after a rollback

        /** The model saved by [encode] if it was made for the same keyboard and calibration, else null. */
        fun decode(s: String, base: DoubleArray?, geometry: String): LiveCalibrator? = runCatching {
            val p = s.split('|')
            if (p.size != 11 || p[0] != VERSION || p[1] != geometry || p[4] != Bias.encode(base)) return null
            val m = LiveCalibrator(base, geometry)
            fun nums(t: String) = t.split(',').map { it.toDouble() }
            val c = nums(p[5]); val aa = nums(p[6]); val x = nums(p[7]); val y = nums(p[8])
            if (c.size != 2 * m.n || aa.size != m.n * m.n || x.size != m.n || y.size != m.n) return null
            c.forEachIndexed { i, v -> m.coef[i] = v }
            for (i in 0 until m.n) { for (j in 0 until m.n) m.a[i][j] = aa[i * m.n + j]; m.bx[i] = x[i]; m.by[i] = y[i] }
            if (p[9].isNotEmpty()) for (e in p[9].split(';')) {
                val q = e.split(':')
                m.keys[q[0].toInt().toChar()] = KeyStat().also { k -> k.w = q[1].toDouble(); k.rx = q[2].toDouble(); k.ry = q[3].toDouble(); k.miss = q[4].toDouble() }
            }
            val sg = nums(p[10]); m.sigW = sg[0]; m.sigXX = sg[1]; m.sigYY = sg[2]
            m.samples = p[2].toInt(); m.updates = p[3].toInt()
            m.epochStart = m.coef.copyOf(); m.exported = m.keyAdjust()
            m
        }.getOrNull()
    }
}
