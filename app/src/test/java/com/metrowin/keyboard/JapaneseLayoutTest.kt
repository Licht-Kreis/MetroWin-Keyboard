package com.metrowin.keyboard

import com.metrowin.keyboard.layout.KeyType
import com.metrowin.keyboard.layout.KeyboardBuilder
import com.metrowin.keyboard.layout.LanguageLayout
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** The Japanese keyboard: the long-vowel mark is next to shift, as on the Windows Phone one. */
class JapaneseLayoutTest {
    private val layout = LanguageLayout.parse(File("src/main/assets/layouts/ja.mwl").readText(), true)!!

    @Test fun theLongVowelMarkIsTheFirstKeyAfterShift() {
        val rows = KeyboardBuilder.letters(layout, false, false, false).rows
        val third = rows[rows.size - 2]
        assertEquals(KeyType.SHIFT, third.first().type)
        assertEquals("ー", third[1].label)
        assertEquals(listOf("ー", "z", "x", "c", "v", "b", "n", "m"), third.drop(1).dropLast(1).map { it.label })
        assertEquals(KeyType.BACKSPACE, third.last().type)
    }

    @Test fun nothingBesideTheBackspaceIsTheMarkAnyMore() {
        val rows = KeyboardBuilder.letters(layout, false, false, false).rows
        val third = rows[rows.size - 2]
        assertEquals("m", third[third.size - 2].label)
    }
}
