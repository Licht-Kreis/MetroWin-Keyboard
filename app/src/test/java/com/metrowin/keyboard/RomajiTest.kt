package com.metrowin.keyboard

import com.metrowin.keyboard.engine.JapaneseCandidates
import com.metrowin.keyboard.engine.RomajiBuffer
import org.junit.Assert.*
import org.junit.Test

/** Rōmaji to kana and the candidates for it: plain Kotlin, no Android. */
class RomajiTest {
    private fun conv(s: String) = RomajiBuffer().also { b -> s.forEach { b.type(it) } }
    private fun hira(s: String) = conv(s).hiragana()

    @Test fun commonWords() {
        val cases = mapOf(
            "konnichiha" to "こんにちは", "nihongo" to "にほんご", "kitte" to "きって", "gakkou" to "がっこう", "shinbun" to "しんぶん",
            "tsukue" to "つくえ", "ryokou" to "りょこう", "kyou" to "きょう", "matcha" to "まっちゃ", "arigatou" to "ありがとう",
            "sayonara" to "さよなら", "watashi" to "わたし", "ohayou" to "おはよう", "chotto" to "ちょっと", "sanpo" to "さんぽ",
            "onnna" to "おんな", "ongaku" to "おんがく", "toukyou" to "とうきょう", "shashin" to "しゃしん", "ra-men" to "らーめん",
            "fairu" to "ふぁいる",
        )
        for ((romaji, kana) in cases) assertEquals(romaji, kana, hira(romaji))
    }

    @Test fun nIsNWhereTheNextLetterIsNotAVowel() {
        assertEquals("かんじ", hira("kanji"))          // n before a consonant
        assertEquals("かにょう", hira("kanyou"))        // n and yo
        assertEquals("ん", hira("n"))                  // a lone n at the end
        assertEquals("ん", hira("nn"))
        assertEquals("かんな", hira("kanna"))          // "nna" is ん and な
    }

    @Test fun lettersWaitForTheirSyllableAndShowAsTyped() {
        assertEquals("こk", conv("kok").display())
        assertEquals("こn", conv("kon").display())
        assertEquals("こん", conv("kon").hiragana())
        assertEquals("konnichiha", conv("konnichiha").raw())
    }

    @Test fun lettersThatMakeNothingStayAsTyped() {
        assertEquals("へlぉ", conv("hello").display())
        assertEquals("hello", conv("hello").raw())
    }

    @Test fun katakana() {
        assertEquals("コンニチハ", conv("konnichiha").katakana())
        assertEquals("ラーメン", conv("ra-men").katakana())
    }

    @Test fun backspaceTakesBackWhatIsOnScreen() {
        val b = conv("kak")
        b.backspace(); assertEquals("か", b.display())
        b.backspace(); assertEquals("", b.display()); assertTrue(b.isEmpty)
        val c = conv("kya"); c.backspace(); assertEquals("", c.display())     // a syllable goes whole
    }

    @Test fun settledKanaLeaveOutTheLetterThatWaits() {
        assertEquals("きょう", conv("kyou").settled())
        assertEquals("こ", conv("kok").settled())
        assertTrue(conv("kok").hasPending()); assertFalse(conv("ko").hasPending())
    }

    @Test fun aLoneNIsFinalWhenTheWordIsEnded() {
        val b = conv("kon")
        assertEquals("こ", b.settled())
        b.settleN()
        assertEquals("こん", b.settled()); assertFalse(b.hasPending())
    }

    @Test fun consumingTakesTheFirstKanaOff() {
        val b = conv("kyouhaii")
        b.consume(4)
        assertEquals("いい", b.display()); assertEquals("ii", b.raw().takeLast(2))
        // A syllable is never cut: きょ is one.
        val c = conv("kyou"); c.consume(1)
        assertEquals("う", c.display())
    }

    @Test fun fallbackCandidatesAreKanaAndWhatWasTyped() {
        assertEquals(listOf("にほん", "ニホン"), JapaneseCandidates.fallback(conv("nihon")).map { it.text })
        assertEquals("hello", JapaneseCandidates.fallback(conv("hello")).first().text)
        assertTrue(JapaneseCandidates.fallback(conv("nihon")).all { it.span == 0 })
    }
}
