package com.metrowin.keyboard

import com.metrowin.keyboard.settings.TurnstileMath
import com.metrowin.keyboard.settings.TurnstileMath.Curve
import com.metrowin.keyboard.settings.TurnstileMath.Kind
import org.junit.Assert.*
import org.junit.Test

/** The page turn of the settings, as numbers. */
class TurnstileMathTest {
    @Test fun eachMovementGoesFromItsStartToItsEnd() {
        for (k in Kind.entries) {
            val c = Curve(k, if (k.entering) TurnstileMath.OUT_MS else 0L)
            assertEquals("$k start", k.from, c.angle(0f), 0.001f)
            assertEquals("$k end", k.to, c.angle(1f), 0.001f)
        }
    }

    @Test fun aPageThatWaitsIsNotSeenAndStaysWhereItStarts() {
        val c = Curve(Kind.FORWARD_IN, TurnstileMath.OUT_MS)
        val waiting = TurnstileMath.OUT_MS.toFloat() / c.durationMs
        for (p in listOf(0f, waiting * 0.5f, waiting)) { assertEquals(0f, c.alpha(p), 0.001f); assertEquals(-80f, c.angle(p), 0.001f) }
        assertEquals(1f, c.alpha(1f), 0.001f)
        assertEquals(TurnstileMath.OUT_MS + TurnstileMath.IN_MS, c.durationMs)
    }

    @Test fun thePageThatComesInSwingsQuicklyAtFirstAndSettlesSlowly() {
        val c = Curve(Kind.FORWARD_IN)
        val early = c.angle(0.2f) - c.angle(0f)
        val late = c.angle(1f) - c.angle(0.8f)
        assertTrue("early $early late $late", early > late * 5f)
    }

    @Test fun thePageThatLeavesBarelyMovesAtFirstAndFallsAwayAtTheEnd() {
        val c = Curve(Kind.FORWARD_OUT)
        assertTrue(c.angle(0.5f) < 5f)
        assertTrue(c.angle(1f) - c.angle(0.8f) > 25f)
        assertEquals(1f, c.alpha(0.5f), 0.001f)
        assertEquals(0f, c.alpha(1f), 0.001f)
    }

    @Test fun goingBackTurnsTheOtherWayRoundFromGoingForward() {
        assertTrue(Kind.FORWARD_OUT.to > 0 && Kind.BACKWARD_OUT.to < 0)
        assertTrue(Kind.FORWARD_IN.from < 0 && Kind.BACKWARD_IN.from > 0)
    }

    @Test fun theEasingStaysBetweenZeroAndOne() {
        for (i in 0..20) {
            val t = i / 20f
            assertTrue(TurnstileMath.easeIn(t) in 0f..1f); assertTrue(TurnstileMath.easeOut(t) in 0f..1f)
        }
        assertEquals(0f, TurnstileMath.easeIn(0f), 0f); assertEquals(1f, TurnstileMath.easeIn(1f), 0.0001f)
        assertEquals(0f, TurnstileMath.easeOut(0f), 0.0001f); assertEquals(1f, TurnstileMath.easeOut(1f), 0f)
    }
}
