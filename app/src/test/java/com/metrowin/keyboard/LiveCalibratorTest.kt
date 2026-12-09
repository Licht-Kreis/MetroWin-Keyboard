package com.metrowin.keyboard

import com.metrowin.keyboard.calibration.Bias
import com.metrowin.keyboard.calibration.HitAreas
import com.metrowin.keyboard.calibration.LiveCalibrator
import com.metrowin.keyboard.calibration.LiveTap
import com.metrowin.keyboard.engine.KeyGrid
import com.metrowin.keyboard.layout.LanguageLayout
import org.junit.Assert.*
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.hypot

/**
 * A simulated thumb with a known way of missing types letters; the labels are made the way the keyboard makes them (a hit is taken as
 * meant, a miss the user notices and retypes is labelled with the key meant, one they do not notice stays a hit), and one label in five is wrong.
 */
class LiveCalibratorTest {
    private val layout = LanguageLayout.parse("id=en\nname=English\nlocale=en_US\nrow=q w e r t y u i o p\nrow=a s d f g h j k l\nrow=z x c v b n m\n", true)!!
    private val grid = KeyGrid.of(layout)
    private val letters = layout.rows.flatten().filter { it.length == 1 }.map { it[0] }
    private val keyW = 100f; private val keyH = 120f; private val pitch = 130f
    private val viewW = 1000; private val viewH = 400
    private fun cx(c: Char) = grid.position(c)!!.first * keyW
    private fun cy(c: Char) = grid.position(c)!!.second / KeyGrid.ROW_PITCH * pitch + keyH / 2

    private fun nearest(x: Float, y: Float): Char = letters.minByOrNull { (cx(it) - x) * (cx(it) - x) + (cy(it) - y) * (cy(it) - y) }!!

    /** The finger: aims at the centre and lands off by [bias] (in key sizes, a function of where) plus noise; [keyBias] adds a miss of its own to some keys. */
    private class Finger(val bx: (Double, Double) -> Double, val by: (Double, Double) -> Double, val sigma: Double = 0.3, val keyBias: Map<Char, Pair<Double, Double>> = emptyMap())

    private val straight = Finger({ _, _ -> 0.0 }, { _, _ -> 0.0 })
    private val rightAndLow = Finger({ u, _ -> 0.30 + 0.2 * u }, { _, v -> 0.22 + 0.1 * v })
    private val leftAndHigh = Finger({ u, _ -> -0.28 - 0.15 * u }, { _, v -> -0.2 })

    /** The key a tap at ([px], [py]) goes to, with the touch areas of [model] (what the keyboard does). */
    private fun resolve(model: LiveCalibrator, px: Float, py: Float, areas: Boolean = true): Char {
        val adj = if (areas) model.keyAdjust() else null
        return letters.minByOrNull { HitAreas.score(px, py, cx(it), cy(it), keyW, keyH, adj?.get(it)) }!!
    }

    /** One tap of [c] by [f]: raw position. */
    private fun land(f: Finger, c: Char, rnd: Random): Pair<Float, Float> {
        val u = cx(c) / viewW - 0.5; val v = cy(c) / viewH - 0.5
        val kb = f.keyBias[c]
        return (cx(c) + (f.bx(u, v) + (kb?.first ?: 0.0) + rnd.nextGaussian() * f.sigma) * keyW).toFloat() to
            (cy(c) + (f.by(u, v) + (kb?.second ?: 0.0) + rnd.nextGaussian() * f.sigma) * keyH).toFloat()
    }

    /**
     * Types [n] letters with [f]; returns the mean distance (key sizes) from the key meant, over the last 400 taps. A miss that is
     * noticed is deleted (the guard hears of it) and retyped; with [guard] off the guard hears of nothing.
     */
    private fun type(model: LiveCalibrator, f: Finger, n: Int, rnd: Random, noise: Double = 0.1, guard: Boolean = true): Double {
        var err = 0.0; var count = 0
        repeat(n) { i ->
            val c = letters[rnd.nextInt(letters.size)]
            val (x, y) = land(f, c, rnd)
            val (px, py) = Bias.correct(x, y, viewW, viewH, keyW, keyH, model.bias)
            val hit = resolve(model, px, py)
            if (i >= n - 400) { err += hypot((px - cx(c)) / keyW.toDouble(), (py - cy(c)) / keyH.toDouble()); count++ }
            val tap = LiveTap(x, y, viewW, viewH, keyW, keyH, hit, cx(hit), cy(hit))
            val noticed = hit != c && rnd.nextDouble() < 0.5      // the user saw the miss and retyped
            val meant = if (hit == c || noticed) c else hit       // else not noticed
            val label = if (rnd.nextDouble() < noise) letters[rnd.nextInt(letters.size)] else meant
            model.add(tap, meant, cx(label), cy(label), if (meant == c && hit != c) 0.7 else 0.5)
            if (guard) { model.noteKey(); if (noticed) model.noteDelete() }
        }
        return err / count
    }

    /** How often taps meant for [c] by [f] reach it, under [model] with or without its touch areas. */
    private fun hitRate(model: LiveCalibrator, f: Finger, c: Char?, areas: Boolean, seed: Long): Double {
        val rnd = Random(seed); var hit = 0; var all = 0
        repeat(6000) {
            val m = c ?: letters[rnd.nextInt(letters.size)]
            val (x, y) = land(f, m, rnd)
            val (px, py) = Bias.correct(x, y, viewW, viewH, keyW, keyH, model.bias)
            all++; if (resolve(model, px, py, areas) == m) hit++
        }
        return hit.toDouble() / all
    }

    private fun fresh(base: DoubleArray? = null) = LiveCalibrator(base, "portrait")

    @Test fun aThumbThatMissesTheSameWayIsFollowed() {
        val rnd = Random(3)
        val before = type(fresh(), rightAndLow, 400, Random(9))
        val m = fresh()
        type(m, rightAndLow, 1500, rnd)
        val after = type(m, rightAndLow, 800, Random(9))
        println("LIVE steady: error $before -> $after after ${m.samples} taps, ${m.updates} updates, bias ${m.bias?.joinToString { "%.2f".format(it) }}")
        assertTrue("error $before -> $after", after < before * 0.9)
    }

    @Test fun aPerfectThumbIsLeftAlone() {
        val m = fresh()
        type(m, straight, 3000, Random(4))
        val b = m.bias
        println("LIVE perfect: bias ${b?.joinToString { "%.3f".format(it) }}")
        // What counts is how far the correction moves a touch anywhere on the keyboard (u and v run from -0.5 to 0.5), not the size of one coefficient.
        fun reach(o: Int) = if (b == null) 0.0 else abs(b[o]) + 0.5 * abs(b[o + 1]) + 0.5 * abs(b[o + 2])
        assertTrue("moves a touch by ${reach(0)}, ${reach(3)}", reach(0) < 0.08 && reach(3) < 0.08)
    }

    @Test fun aNewGripIsFollowed() {
        val m = fresh()
        type(m, rightAndLow, 1500, Random(5))
        val stale = type(m, leftAndHigh, 400, Random(6))
        type(m, leftAndHigh, 2500, Random(7))
        val again = type(m, leftAndHigh, 800, Random(6))
        println("LIVE new grip: $stale -> $again")
        assertTrue("$stale -> $again", again < stale * 0.9)
    }

    @Test fun theSavedCalibrationHoldsTheModelNearItAtTheStart() {
        val base = doubleArrayOf(0.15, 0.0, 0.0, 0.1, 0.0, 0.0)
        val m = fresh(base)
        // The same finger as the calibration says: nothing to learn, and it must not wander off.
        type(m, Finger({ _, _ -> 0.15 }, { _, _ -> 0.1 }), 2000, Random(8))
        val b = m.bias!!
        assertTrue(abs(b[0] - 0.15) < 0.08 && abs(b[3] - 0.1) < 0.08)
    }

    @Test fun theModelSurvivesTheFileAndOnlyForTheSameKeyboard() {
        val m = fresh(); type(m, rightAndLow, 1200, Random(2))
        val text = m.encode()
        val back = LiveCalibrator.decode(text, null, "portrait")!!
        assertArrayEquals(m.bias, back.bias, 1e-12)
        assertEquals(m.samples, back.samples)
        assertNull("another keyboard size", LiveCalibrator.decode(text, null, "landscape"))
        assertNull("another saved calibration", LiveCalibrator.decode(text, doubleArrayOf(0.1, 0.0, 0.0, 0.0, 0.0, 0.0), "portrait"))
        assertNull(LiveCalibrator.decode("garbage", null, "portrait"))
        // And it goes on from where it was.
        type(back, rightAndLow, 400, Random(1))
    }

    @Test fun resetGoesBackToTheSavedCalibration() {
        val m = fresh(); type(m, rightAndLow, 1500, Random(2)); assertNotNull(m.bias)
        m.reset(); assertNull(m.bias); assertEquals(0, m.samples)
    }

    @Test fun aLabelFarFromTheTapIsNotAnAim() {
        val m = fresh()
        val tap = LiveTap(500f, 100f, viewW, viewH, keyW, keyH, 't', 500f, 100f)
        repeat(200) { assertFalse(m.add(tap, 't', 100f, 300f, 1.0)) }
        assertEquals(0, m.samples)
    }

    @Test fun aKeyThePhoneMissesOnItsOwnGetsAnAreaOfItsOwn() {
        val f = Finger({ _, _ -> 0.0 }, { _, _ -> 0.0 }, 0.25, mapOf('k' to (0.28 to 0.0)))
        val m = fresh(); type(m, f, 6000, Random(11))
        val adj = m.keyAdjust()
        println("LIVE key areas: k=${adj?.get('k')?.joinToString { "%.2f".format(it) }}, ${adj?.size} keys")
        assertNotNull(adj); val k = adj!!['k']!!
        assertTrue("k lands to the right: dx ${k[0]}", k[0] > 0.05f)
        val plainK = hitRate(m, f, 'k', false, 5); val areaK = hitRate(m, f, 'k', true, 5)
        val plainAll = hitRate(m, f, null, false, 6); val areaAll = hitRate(m, f, null, true, 6)
        println("LIVE key areas: k $plainK -> $areaK, all $plainAll -> $areaAll")
        assertTrue("k $plainK -> $areaK", areaK > plainK)
        assertTrue("all $plainAll -> $areaAll", areaAll >= plainAll - 0.003)
    }

    @Test fun aChangedGripIsFollowedFast() {
        val m = fresh()
        type(m, rightAndLow, 2000, Random(5))
        val stale = type(m, leftAndHigh, 400, Random(6))
        val soon = type(m, leftAndHigh, 600, Random(6))
        println("LIVE drift: $stale -> $soon after 1000 taps, drifting=${m.drifting}, rollbacks=${m.rollbacks}")
        assertTrue("$stale -> $soon", soon < stale * 0.85)
    }

    @Test fun aSteadyThumbIsNotRolledBack() {
        val m = fresh(); type(m, rightAndLow, 4000, Random(3))
        assertEquals(0, m.rollbacks)
    }

    @Test fun moreDeletionsAfterTheModelMovedTakeItBack() {
        val m = fresh()
        type(m, rightAndLow, 2500, Random(3), guard = false)
        // A period with 40 deletions in 600 keys (the model learned its way here: that is not a rollback).
        repeat(600) { m.noteKey(); if (it < 40) m.noteDelete() }
        assertEquals(0, m.rollbacks)
        // The model moves a little (the thumb is a little different)...
        val before = m.bias!!.copyOf(); val u = m.updates
        type(m, Finger({ x, _ -> 0.36 + 0.2 * x }, { _, y -> 0.26 + 0.1 * y }), 800, Random(4), guard = false)
        assertTrue("updates ${m.updates} from $u", m.updates > u)
        // ...and the next period has twice the deletions.
        var back = false
        repeat(600) { if (m.noteKey()) back = true; if (it < 80) m.noteDelete() }
        assertTrue(back); assertEquals(1, m.rollbacks)
        assertArrayEquals("back to where the period began", before, m.bias!!, 1e-12)
        // And it learns nothing for a while.
        val n = m.updates
        type(m, rightAndLow, 1000, Random(4), guard = false)
        assertEquals(n, m.updates)
    }

    @Test fun theSpreadOfTheTapsIsKnownOnlyAfterEnoughTapsAndFollowsTheFinger() {
        val m = fresh(); assertNull(m.sigma(0.4f))
        val tight = fresh(); type(tight, Finger({ _, _ -> 0.0 }, { _, _ -> 0.0 }, 0.2), 2500, Random(1))
        val loose = fresh(); type(loose, Finger({ _, _ -> 0.0 }, { _, _ -> 0.0 }, 0.5), 2500, Random(1))
        val a = tight.sigma(0.25f)!!; val b = loose.sigma(0.25f)!!
        println("LIVE sigma: tight $a, loose $b")
        assertTrue("$a < $b", a < b)
        assertTrue(tight.sigma(0.1f)!! in 0.09f..0.13f)      // never far from the calibration's
    }

    @Test fun keyAreasSurviveTheFileAndAnOldFileIsNotRead() {
        val f = Finger({ _, _ -> 0.0 }, { _, _ -> 0.0 }, 0.25, mapOf('k' to (0.28 to 0.0)))
        val m = fresh(); type(m, f, 3000, Random(11))
        val back = LiveCalibrator.decode(m.encode(), null, "portrait")!!
        val a = m.keyAdjust()!!; val b = back.keyAdjust()!!
        assertEquals(a.keys, b.keys); for (c in a.keys) assertArrayEquals(a[c], b[c], 1e-4f)
        assertEquals(m.sigma(0.4f), back.sigma(0.4f))
        assertNull(LiveCalibrator.decode("1|portrait|10|2|" + Bias.encode(null) + "|0,0,0,0,0,0|0|0|0", null, "portrait"))
    }

    @Test fun resetForgetsKeyAreasSpreadAndGuard() {
        val f = Finger({ _, _ -> 0.0 }, { _, _ -> 0.0 }, 0.25, mapOf('k' to (0.28 to 0.0)))
        val m = fresh(); type(m, f, 3000, Random(11))
        m.reset()
        assertNull(m.keyAdjust()); assertNull(m.sigma(0.4f)); assertEquals(0, m.rollbacks); assertFalse(m.drifting)
    }
}
