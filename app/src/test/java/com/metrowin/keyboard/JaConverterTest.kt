package com.metrowin.keyboard

import com.metrowin.keyboard.engine.JaCandidate
import com.metrowin.keyboard.engine.JaConverter
import com.metrowin.keyboard.engine.JaDictionary
import com.metrowin.keyboard.engine.JaHistory
import com.metrowin.keyboard.engine.JaSource
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer

/**
 * Kana to kanji with a tiny dictionary made for the test (tools/ja/test_data, built with tools/ja/build_dictionary.py): a few dozen
 * words and a connection matrix written by hand, so that what is expected can be worked out from them. Plain Kotlin, no Android.
 */
class JaConverterTest {
    private val dict: JaDictionary = JaDictionary(ByteBuffer.wrap(javaClass.classLoader!!.getResourceAsStream("ja/fixture.mwj")!!.readBytes()))

    private fun converter(vararg extra: JaSource) = JaConverter(dict, listOf<JaSource>(dict) + extra.toList())
    private fun texts(reading: String, c: JaConverter = converter()) = c.convert(reading, 10).map { it.text }

    @Test fun aSentenceIsConvertedWhole() {
        val c = converter().convert("きょうはいいてんきですね", 10)
        assertEquals("今日はいい天気ですね", c.first().text)
        assertEquals(12, c.first().span)
    }

    @Test fun theFirstPhraseIsOfferedAlone() {
        // So that a long sentence can be written phrase by phrase: "今日は" takes the first four kana.
        val c = converter().convert("きょうはいいてんきですね", 10)
        assertTrue(c.toString(), c.any { it.text == "今日は" && it.span == 4 })
    }

    @Test fun homophonesComeInOrderOfCost() {
        val t = texts("こうえん")
        assertEquals(listOf("公園", "講演", "公演", "後援"), t.take(4))
        assertTrue(t.contains("こうえん")); assertTrue(t.contains("コウエン"))
    }

    @Test fun aSentenceDoesNotBeginWithAParticle() {
        // Read as the particle は, "は" would be the cheapest; read as a word it is 歯 or 葉.
        assertEquals("歯", texts("は").first())
    }

    @Test fun aVerbTakesItsAuxiliary() {
        assertEquals("食べます", texts("たべます").first())
        assertEquals("東京", texts("とうきょう").first())
    }

    @Test fun whatNoWordReadsStaysAsKanaWithItsKatakana() {
        assertEquals(listOf("ぬ", "ヌ"), texts("ぬ"))
    }

    @Test fun whatIsNotKanaIsNotConverted() {
        assertEquals(listOf("abc"), texts("abc"))
    }

    @Test fun neverMoreThanAskedFor() {
        assertEquals(2, converter().convert("こうえん", 2).size)
        assertTrue(converter().convert("", 5).isEmpty())
    }

    @Test fun whatTheUserChoseComesFirstTheNextTime() {
        assertEquals("感じ", texts("かんじ").first())
        val h = JaHistory().apply { record("かんじ", "漢字") }
        assertEquals("漢字", texts("かんじ", converter(h)).first())
    }

    @Test fun aChoiceOfSeveralWordsIsRememberedWhole() {
        val h = JaHistory().apply { record("きょうは", "京は") }
        assertEquals("京は", texts("きょうは", converter(h)).first())
    }

    @Test fun theDictionaryFindsReadingsAndSaysWhenNoLongerOneBeginsTheSame() {
        val sink = ArrayList<String>()
        val out = object : com.metrowin.keyboard.engine.JaSink { override fun add(surface: String, lid: Int, rid: Int, cost: Int) { sink += surface } }
        fun find(r: String) = dict.find(r, JaDictionary.encode(r)!!, 0, r.length, 10, out)
        assertTrue(find("きょう") && sink == listOf("今日", "京", "強"))
        sink.clear()
        assertFalse(find("ぬ") || sink.isNotEmpty())
        sink.clear()
        // "とうきょ" is the start of とうきょう: there is no word of that reading, but a longer one begins with it.
        assertTrue(find("とうきょ") && sink.isEmpty())
    }

    @Test fun costsAreWhatTheDictionaryWasBuiltWith() {
        // The matrix of the test dictionary: noun then particle is cheap, particle then particle is not.
        assertEquals(300, dict.connection(1, 2))
        assertEquals(9000, dict.connection(2, 2))
        assertEquals(1000, dict.connection(0, 1))
        // An id the matrix does not have stands for a general noun.
        assertEquals(dict.connection(1, 2), dict.connection(1851, 2))
    }

    @Test fun candidatesPrintReadably() {
        assertEquals("今日/2", JaCandidate("今日", 2).toString())
    }
}
