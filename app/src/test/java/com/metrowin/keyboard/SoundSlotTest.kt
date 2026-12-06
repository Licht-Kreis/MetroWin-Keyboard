package com.metrowin.keyboard

import com.metrowin.keyboard.feedback.SoundSlot
import com.metrowin.keyboard.layout.KeyType
import org.junit.Assert.*
import org.junit.Test

/** Which sound a key plays when each group of keys can have a file of its own. */
class SoundSlotTest {
    @Test fun everyKeyHasASlot() {
        for (t in KeyType.entries) assertNotNull(SoundSlot.of(t))
    }

    @Test fun keysAreGroupedTheWayTheyFeel() {
        assertEquals(SoundSlot.KEY, SoundSlot.of(KeyType.CHAR))
        assertEquals(SoundSlot.SPACE, SoundSlot.of(KeyType.SPACE))
        assertEquals(SoundSlot.DELETE, SoundSlot.of(KeyType.BACKSPACE))
        assertEquals(SoundSlot.ENTER, SoundSlot.of(KeyType.ENTER))
        for (t in listOf(KeyType.SHIFT, KeyType.SYMBOLS, KeyType.SYMBOLS_PAGE, KeyType.EMOJI, KeyType.LANGUAGE)) assertEquals(SoundSlot.MODIFIER, SoundSlot.of(t))
    }

    @Test fun eachSlotHasItsOwnFileAndCode() {
        assertEquals(SoundSlot.entries.size, SoundSlot.entries.map { it.fileName }.toSet().size)
        assertEquals(SoundSlot.entries.size, SoundSlot.entries.map { it.code }.toSet().size)
        // The one-for-all file of the first version of the setting must not be taken for a slot's file.
        assertTrue(SoundSlot.entries.none { it.fileName == "custom_sound" })
        for (slot in SoundSlot.entries) assertEquals(slot, SoundSlot.from(slot.code))
        assertNull(SoundSlot.from("all"))
    }
}
