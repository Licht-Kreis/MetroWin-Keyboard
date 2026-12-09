package com.metrowin.keyboard

import com.metrowin.keyboard.clipboard.ClipKind
import com.metrowin.keyboard.clipboard.ClipboardStore
import com.metrowin.keyboard.engine.ProperWords
import com.metrowin.keyboard.engine.Snippets
import com.metrowin.keyboard.layout.KeyboardBuilder
import com.metrowin.keyboard.layout.KeyType
import com.metrowin.keyboard.layout.LanguageLayout
import com.metrowin.keyboard.theme.KeyboardTheme
import com.metrowin.keyboard.voice.VoiceCommands
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Locale

class NewFeaturesTest {
    @get:Rule val tmp = TemporaryFolder()

    // --- shortcuts and proper words ---------------------------------------------------------------------------------

    @Test fun snippetExpandsWithPlaceholders() {
        val s = Snippets("addr=Via Roma 1\nsig=Ciao,\\nPaolo\nnow={clipboard}!")
        assertEquals("Via Roma 1", s.expand("addr", Locale.ITALY, { null }))
        assertEquals("Ciao,\nPaolo", s.expand("sig", Locale.ITALY, { null }))
        assertEquals("ok!", s.expand("now", Locale.ITALY, { "ok" }))
        assertNull(s.expand("unknown", Locale.ITALY, { null }))
    }

    @Test fun dateAndTimeWordsOfferTheDate() {
        assertNotNull(Snippets.dateOrTime("oggi", Locale.ITALY))
        assertNotNull(Snippets.dateOrTime("time", Locale.US))
        assertNull(Snippets.dateOrTime("casa", Locale.ITALY))
    }

    @Test fun properWordsRememberCapitalsThatAPlainWordHasNot() {
        var stored = ""
        val p = ProperWords({ stored }, { stored = it })
        p.note("iPhone", midSentence = false)      // a capital inside the word
        p.note("Roma", midSentence = true)         // a capital in the middle of a sentence
        p.note("Casa", midSentence = false)        // a capital because it starts a sentence: not remembered
        assertEquals("iPhone", p.get("iphone"))
        assertEquals("Roma", p.get("roma"))
        assertNull(p.get("casa"))
        p.forget("roma")
        assertNull(p.get("roma"))
    }

    // --- voice ----------------------------------------------------------------------------------------------------------

    @Test fun spokenPunctuationBecomesSigns() {
        assertEquals("ciao, come stai?", VoiceCommands.process("ciao virgola come stai punto interrogativo", "it-IT").text)
        assertEquals("hello world.\nnext", VoiceCommands.process("hello world period new line next", "en-US").text)
        assertEquals("punto", VoiceCommands.process("punto", "xx").text)       // a language without a table is left alone
    }

    @Test fun deleteAloneTakesBackAWord() {
        val r = VoiceCommands.process("Cancella", "it-IT")
        assertEquals(1, r.deleteWords)
        assertEquals(0, VoiceCommands.process("cancella la riga", "it-IT").deleteWords)
    }

    @Test fun automaticPunctuationCapitalisesAndCloses() {
        assertEquals("ciao. Come stai?", VoiceCommands.polish("ciao. come stai?", Locale.ITALY))
        assertEquals("Va bene.", VoiceCommands.polish("Va bene", Locale.ITALY))
        assertEquals("Prima,", VoiceCommands.polish("Prima,", Locale.ITALY))
    }

    // --- clipboard --------------------------------------------------------------------------------------------------

    @Test fun clipKindsAreRecognised() {
        assertEquals(ClipKind.CODE, ClipKind.of("483920"))
        assertEquals(ClipKind.URL, ClipKind.of("https://example.org/a"))
        assertEquals(ClipKind.EMAIL, ClipKind.of("me@example.org"))
        assertEquals(ClipKind.PHONE, ClipKind.of("+39 333 123 4567"))
        assertEquals(ClipKind.IBAN, ClipKind.of("IT60 X054 2811 1010 0000 0123 456"))
        assertNull(ClipKind.of("just some words"))
    }

    @Test fun expiredItemsGoButPinnedStay() {
        var t = 1_000L
        val s = ClipboardStore(tmp.root, { 20 }, { t })
        s.addText("123456", lifetimeMs = 60_000)
        s.addText("keep me")
        s.addText("pinned code", lifetimeMs = 60_000)
        s.all().first { it.text == "pinned code" }.let { s.togglePin(it.id) }
        t += 61_000
        val left = s.all().mapNotNull { it.text }
        assertFalse("123456" in left)
        assertTrue("keep me" in left)
        assertTrue("pinned code" in left)
    }

    @Test fun historyOlderThanTheLimitInHoursIsDropped() {
        var t = 0L
        val s = ClipboardStore(tmp.root, { 20 }, { t }, { 1 })
        s.addText("old")
        t += 2 * 3_600_000L
        s.addText("new")
        assertEquals(listOf("new"), s.all().mapNotNull { it.text })
    }

    @Test fun tagsEditAndMerge() {
        val s = ClipboardStore(tmp.root, { 20 })
        s.addText("one"); s.addText("two")
        val a = s.all().first { it.text == "one" }
        s.setTag(a.id, "work"); s.setText(a.id, "uno")
        assertEquals(listOf("work"), s.tags())
        assertEquals(listOf("uno"), s.search("un").mapNotNull { it.text })
        val merged = s.merge(s.all().map { it.id }.reversed(), " + ")
        assertNotNull(merged)
        assertTrue(merged!!.text!!.contains(" + "))
    }

    // --- keys -----------------------------------------------------------------------------------------------------------

    private val layout = LanguageLayout(
        "en", "English", Locale.US, "en", true,
        listOf("q w e r t y u i o p".split(' '), "a s d f g h j k l".split(' '), "z x c v b n m".split(' ')), emptyMap(),
    )

    @Test fun lettersCanBeArrangedAsDvorakOrAzerty() {
        assertEquals("a z e r t y u i o p".split(' '), KeyboardBuilder.arranged(layout, "azerty")[0])
        assertEquals("p y f g c r l".split(' '), KeyboardBuilder.arranged(layout, "dvorak")[0])
        assertEquals(layout.rows, KeyboardBuilder.arranged(layout, "native"))
        val letters = KeyboardBuilder.arranged(layout, "colemak").flatten().toSet()
        assertTrue(letters.containsAll(('a'..'z').map { it.toString() }.toSet() - "j" + "j"))
    }

    @Test fun emailAndUrlFieldsGetTheirOwnKeys() {
        val email = KeyboardBuilder.letters(layout, false, true, false, variant = "email").rows.last()
        assertEquals("@", email.first { it.type == KeyType.CHAR }.label)
        assertTrue(email.any { it.label == ".com" })
        val url = KeyboardBuilder.letters(layout, false, true, false, variant = "url").rows.last()
        assertEquals("/", url.first { it.type == KeyType.CHAR }.label)
        assertTrue(KeyboardBuilder.letters(layout, false, true, false).rows.last().none { it.label == ".com" })
    }

    @Test fun globeAndEmojiCanSitOnTheRight() {
        val left = KeyboardBuilder.letters(layout, false, true, true).rows.last().map { it.type }
        val right = KeyboardBuilder.letters(layout, false, true, true, swap = true).rows.last().map { it.type }
        assertTrue(left.indexOf(KeyType.EMOJI) < left.indexOf(KeyType.SPACE))
        assertTrue(right.indexOf(KeyType.EMOJI) > right.indexOf(KeyType.SPACE))
    }

    // --- theme ----------------------------------------------------------------------------------------------------------

    @Test fun darkHoursWrapPastMidnight() {
        assertTrue(KeyboardTheme.inDarkHours(20, 7, hour = 23))
        assertTrue(KeyboardTheme.inDarkHours(20, 7, hour = 3))
        assertFalse(KeyboardTheme.inDarkHours(20, 7, hour = 12))
        assertTrue(KeyboardTheme.inDarkHours(1, 5, hour = 2))
        assertFalse(KeyboardTheme.inDarkHours(1, 5, hour = 6))
    }
}
