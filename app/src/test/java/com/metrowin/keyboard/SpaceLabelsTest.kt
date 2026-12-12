package com.metrowin.keyboard

import com.metrowin.keyboard.ui.SpaceLabels
import com.metrowin.keyboard.ui.SpaceLanguage
import org.junit.Assert.*
import org.junit.Test

/** How the space bar chooses what to write, and how much of it, for the room it has. */
class SpaceLabelsTest {
    private val en = SpaceLanguage("English", "EN"); private val es = SpaceLanguage("Español", "ES"); private val fr = SpaceLanguage("Français", "FR")
    private fun width(l: com.metrowin.keyboard.ui.LanguageLabel) = l.text().length * 10f

    @Test fun oneLanguageIsJustItsName() {
        val v = SpaceLabels.languageVariants(en, emptyList())
        assertEquals(1, v.size); assertEquals("English", v[0].text())
    }

    @Test fun severalLanguagesGoFromTheNamesToTheCodesToTheKeyboardsOwn() {
        val v = SpaceLabels.languageVariants(en, listOf(es, fr))
        assertEquals(listOf("English / Español / Français", "EN / ES / FR", "English"), v.map { it.text() })
        assertEquals("the one of the keys is the first of every form", listOf("English", "EN", "English"), v.map { it.current })
    }

    @Test fun theFullFormIsUsedWhenThereIsRoomAndShrunkAtMostALittle() {
        val v = SpaceLabels.languageVariants(en, listOf(es))
        assertEquals(v[0] to 1f, SpaceLabels.pick(v, 500f, 0.7f, ::width).let { it.first to it.second })
        val (pick, scale) = SpaceLabels.pick(v, 140f, 0.7f, ::width)       // "English / Español" is 170 wide: 140 is 82%
        assertEquals("English / Español", pick.text()); assertEquals(140f / 170f, scale, 0.001f)
    }

    @Test fun whenTheNamesDoNotFitTheCodesDoAndWhenNothingDoesOnlyTheKeyboardsOwn() {
        val v = SpaceLabels.languageVariants(en, listOf(es, fr))
        assertEquals("EN / ES / FR", SpaceLabels.pick(v, 130f, 0.7f, ::width).first.text())
        val (last, scale) = SpaceLabels.pick(v, 40f, 0.7f, ::width)
        assertEquals("English", last.text()); assertEquals("as small as allowed", 0.7f, scale, 0.001f)
    }

    @Test fun theLineOfNumbersOnTheOneBarHasBothAndOnAHalfOnlyItsOwn() {
        val counts = "12 words · 64 letters" to "12w · 64ch"; val speed = "42 wpm" to "42wpm"
        assertEquals(listOf("12 words · 64 letters  ·  42 wpm", "12w · 64ch  ·  42wpm", "42wpm"), SpaceLabels.statVariants(counts, speed))
        assertEquals(listOf("42 wpm", "42wpm"), SpaceLabels.statVariants(null, speed))
        assertEquals(listOf("12 words · 64 letters", "12w · 64ch"), SpaceLabels.statVariants(counts, null))
        assertTrue(SpaceLabels.statVariants(null, null).isEmpty())
    }

    @Test fun aSplitKeyboardPutsTheCountsOnTheLeftAndTheSpeedOnTheRight() {
        assertEquals(SpaceLabels.Show.ALL, SpaceLabels.forHalf(split = false, rightHalf = false))
        assertEquals(SpaceLabels.Show.COUNTS, SpaceLabels.forHalf(split = true, rightHalf = false))
        assertEquals(SpaceLabels.Show.SPEED, SpaceLabels.forHalf(split = true, rightHalf = true))
    }
}
