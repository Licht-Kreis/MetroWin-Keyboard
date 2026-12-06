package com.metrowin.keyboard

import com.metrowin.keyboard.engine.JapaneseCandidates
import com.metrowin.keyboard.engine.JapaneseWords
import com.metrowin.keyboard.engine.RomajiBuffer
import org.junit.Assert.*
import org.junit.Test
import java.io.File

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

    private val words = JapaneseWords.parse(
        File("src/main/assets/ja/words.tsv").takeIf { it.exists() }?.readText() ?: File("app/src/main/assets/ja/words.tsv").readText(),
    )

    @Test fun candidatesAreHiraganaThenKanjiThenKatakana() {
        assertEquals(listOf("にほん", "日本", "ニホン"), JapaneseCandidates.build(conv("nihon"), words, 10).take(3))
        assertEquals(listOf("あめ", "雨", "飴", "アメ"), JapaneseCandidates.build(conv("ame"), words, 10).take(4))
        // The longer words that begin with it come after.
        assertTrue(JapaneseCandidates.build(conv("nihon"), words, 10).containsAll(listOf("日本語", "日本人")))
    }

    @Test fun whatIsNotJapaneseComesFirstAsTyped() {
        assertEquals("hello", JapaneseCandidates.build(conv("hello"), words, 10).first())
    }

    @Test fun neverMoreThanAskedFor() {
        assertTrue(JapaneseCandidates.build(conv("ka"), words, 3).size <= 3)
    }

    @Test fun everyReadingInTheListIsHiragana() {
        val text = (File("src/main/assets/ja/words.tsv").takeIf { it.exists() } ?: File("app/src/main/assets/ja/words.tsv")).readLines()
        for (line in text.filter { it.isNotBlank() && !it.startsWith("#") }) {
            val reading = line.substringBefore('\t')
            assertTrue(reading, reading.all { it in '\u3041'..'\u3096' || it == 'ー' })
            assertTrue(line, line.substringAfter('\t').isNotBlank())
        }
    }
}
