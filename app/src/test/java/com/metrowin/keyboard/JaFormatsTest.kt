package com.metrowin.keyboard

import com.metrowin.keyboard.engine.JaFormats
import com.metrowin.keyboard.engine.JaHistory
import org.junit.Assert.*
import org.junit.Test

/** The dictionary files a user may add, and what the keyboard learns from the choices of the user. Plain Kotlin. */
class JaFormatsTest {
    private val skk = """
        ;; -*- coding: utf-8 -*-
        ;; okuri-ari entries.
        わたr /渡/
        ;; okuri-nasi entries.
        きょう /今日/京;a note/(concat "x")/
        にほん /日本/二本/
    """.trimIndent()

    @Test fun skkDictionaries() {
        val p = JaFormats.parse(skk)
        assertEquals(JaFormats.Kind.SKK, p.kind)
        val words = p.words.map { it.first to it.second.surface }
        // Only the entries without okurigana; the note is dropped; the Lisp expression is not a word.
        assertEquals(listOf("きょう" to "今日", "きょう" to "京", "にほん" to "日本", "にほん" to "二本"), words)
        assertTrue(p.skipped >= 1)
        // The first writing is likelier than the next.
        assertTrue(p.words[0].second.cost < p.words[1].second.cost)
    }

    @Test fun mozcDictionaries() {
        val p = JaFormats.parse("ああると\t1851\t1851\t7132\tアアルト\nきょう\t1851\t1851\t3000\t今日\nbad line")
        assertEquals(JaFormats.Kind.MOZC, p.kind)
        assertEquals(2, p.words.size)
        assertEquals(1851, p.words[0].second.lid); assertEquals(7132, p.words[0].second.cost)
        assertEquals(1, p.skipped)
    }

    @Test fun userDictionariesWithAPartOfSpeech() {
        val p = JaFormats.parse("キョウ\t今日\t名詞\tcomment\nふじ\t藤\t人名\nぼう\t棒\t抑制単語\nxyz\tabc\t名詞")
        assertEquals(JaFormats.Kind.USER, p.kind)
        // Katakana readings are made hiragana; a suppressed word and a reading that is not kana are left out.
        assertEquals(listOf("きょう" to "今日", "ふじ" to "藤"), p.words.map { it.first to it.second.surface })
        assertEquals(1921, p.words[1].second.lid)           // 人名
        assertEquals(1851, p.words[0].second.lid)           // 名詞
        // A list this small is the user's own: its words win over the usual ones.
        assertTrue(p.words[0].second.cost < 5000)
    }

    @Test fun readingsAreHiraganaOrNothing() {
        assertEquals("あい", JaFormats.reading("アイ"))
        assertEquals("らーめん", JaFormats.reading("ラーメン"))
        assertNull(JaFormats.reading("ｱｲ")); assertNull(JaFormats.reading("abc")); assertNull(JaFormats.reading(""))
    }

    @Test fun whatIsWrittenCanBeReadBack() {
        val words = JaFormats.parse(skk).words
        val d = JaFormats.load(JaFormats.write(words))
        assertEquals(words.size, d.size)
        val found = ArrayList<String>()
        val r = "きょう"
        d.find(r, byteArrayOf(), 0, r.length, 10, object : com.metrowin.keyboard.engine.JaSink { override fun add(surface: String, lid: Int, rid: Int, cost: Int) { found += surface } })
        assertEquals(listOf("今日", "京"), found)
    }

    @Test fun historyIsCheaperTheMoreOftenAChoiceWasMade() {
        val h = JaHistory()
        fun cost(): Int { var c = -1; h.find("かんじ", byteArrayOf(), 0, 3, 5, object : com.metrowin.keyboard.engine.JaSink { override fun add(surface: String, lid: Int, rid: Int, cost: Int) { c = cost } }); return c }
        assertEquals(-1, cost())
        h.record("かんじ", "漢字"); val once = cost()
        h.record("かんじ", "漢字"); val twice = cost()
        assertTrue(once in 1..5000); assertTrue(twice < once)
    }

    @Test fun historySurvivesBeingSavedAndLoaded() {
        val h = JaHistory().apply { record("かんじ", "漢字"); record("かんじ", "漢字"); record("てんき", "天気") }
        val back = JaHistory().apply { load(h.serialize()) }
        assertEquals(h.serialize().lines().toSet(), back.serialize().lines().toSet())
        assertEquals(2, back.size)
    }

    @Test fun historyForgetsTheOldestBeyondItsCapacity() {
        val h = JaHistory()
        for (i in 0 until 5200) h.record("あ" + "い".repeat(i % 30 + 1), "字$i")
        assertTrue(h.size <= 5000)
        h.clear(); assertTrue(h.isEmpty); assertEquals(0, h.size)
    }

    @Test fun historyIgnoresWhatIsNotAChoice() {
        val h = JaHistory()
        h.record("あい", "あい"); h.record("", "愛"); h.record("あい", "")
        assertTrue(h.isEmpty)
    }
}
