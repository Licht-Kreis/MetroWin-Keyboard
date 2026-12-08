package com.metrowin.keyboard

import androidx.test.core.app.ApplicationProvider
import com.metrowin.keyboard.engine.JaDictionary
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.ByteBuffer

/** The Japanese engine on the phone: dictionaries the user adds, switches and removes, and what is remembered. (The small test dictionary stands for the main one.) */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class JaEngineTest {
    private val app = ApplicationProvider.getApplicationContext<KeyboardApp>()

    private fun withMainDictionary() {
        val bytes = javaClass.classLoader!!.getResourceAsStream("ja/fixture.mwj")!!.readBytes()
        app.ja.useForTest(JaDictionary(ByteBuffer.wrap(bytes)))
    }

    private fun top(reading: String) = app.ja.convert(reading, 5)!!.first().text

    @Test fun aTextDictionaryCanBeAddedSwitchedOffAndRemoved() {
        withMainDictionary()
        assertEquals("ぬ", top("ぬ"))
        val added = app.ja.import("mine.txt", "ぬ\t抜\t名詞\nあ\t亜\t名詞\n".byteInputStream())!!
        assertEquals("text", added.kind); assertEquals(2, added.words)
        assertEquals("抜", top("ぬ"))                          // a list this small is the user's own: its words win
        val id = app.ja.entries().single().id
        app.ja.setEnabled(id, false)
        assertEquals("ぬ", top("ぬ"))
        app.ja.setEnabled(id, true)
        assertEquals("抜", top("ぬ"))
        app.ja.remove(id)
        assertTrue(app.ja.entries().isEmpty())
        assertEquals("ぬ", top("ぬ"))
    }

    @Test fun aSkkDictionaryIsRead() {
        withMainDictionary()
        val r = app.ja.import("SKK-JISYO.S", ";; okuri-nasi entries.\nぬ /抜/\n".byteInputStream())!!
        assertEquals(1, r.words)
        assertTrue(app.ja.convert("ぬ", 5)!!.any { it.text == "抜" })
    }

    @Test fun whatIsNotADictionaryIsRefused() {
        withMainDictionary()
        assertNull(app.ja.import("note.txt", "hello world".byteInputStream()))
        assertTrue(app.ja.entries().isEmpty())
    }

    @Test fun whatWasChosenIsSavedAndForgotten() {
        withMainDictionary()
        assertEquals("感じ", top("かんじ"))
        app.ja.learn("かんじ", "漢字")
        assertEquals("漢字", top("かんじ"))
        app.ja.flush()
        val file = File(File(app.filesDir, "user"), "ja-history.tsv")
        assertTrue(file.exists() && file.readText().contains("漢字"))
        app.clearLearned()
        assertFalse(file.exists())
        assertEquals("感じ", top("かんじ"))
    }

    @Test fun withoutAMainDictionaryThereAreNoConversions() {
        // Nothing is installed in the tests: the engine says so, and the keyboard falls back to kana.
        assertNull(app.ja.convert("きょう", 5))
    }
}
