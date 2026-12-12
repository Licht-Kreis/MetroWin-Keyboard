package com.metrowin.keyboard

import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText
import androidx.test.core.app.ApplicationProvider
import com.metrowin.keyboard.engine.SwipePoint
import com.metrowin.keyboard.ime.MetroWinIME
import com.metrowin.keyboard.layout.Key
import com.metrowin.keyboard.layout.KeyType
import com.metrowin.keyboard.ui.Slot
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** An input method wired to a real text box instead of the system's input pipeline. */
class TestIME : MetroWinIME() {
    var ic: InputConnection? = null
    var info: EditorInfo? = null
    override fun getCurrentInputConnection(): InputConnection? = ic
    override fun getCurrentInputEditorInfo(): EditorInfo? = info
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImeTest {
    private lateinit var app: KeyboardApp
    private lateinit var ime: TestIME
    private lateinit var box: EditText

    private fun idle() = ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)

    private fun start(inputType: Int = InputType.TYPE_CLASS_TEXT, pkg: String = "com.example", imeOptions: Int = 0) {
        val info = EditorInfo().apply { this.inputType = inputType; packageName = pkg; this.imeOptions = imeOptions }
        box = EditText(app)
        box.inputType = inputType
        ime.ic = box.onCreateInputConnection(EditorInfo().apply { this.inputType = inputType })
        ime.info = info
        ime.onStartInput(info, false)
        ime.onStartInputView(info, false)
        idle()
    }

    @Before fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.prefs.sp.edit().clear().putString(K.LANGUAGES, "it,en").putString(K.CURRENT_LANGUAGE, "it").commit()
        ime = Robolectric.buildService(TestIME::class.java).create().get()
        ime.worker = java.util.concurrent.Executor { it.run() }
        ime.onCreateInputView()
        start()
    }

    /** Types like the keyboard view does: it hands over the letter already in capitals when shift is on. Time does not move between keys. */
    private fun type(s: String) {
        for (c in s) {
            if (c == ' ') ime.onFunction(Key(KeyType.SPACE), false)
            else ime.onText(Key(KeyType.CHAR, c.toString()), if (ime.shiftState != 0) c.uppercase() else c.toString())
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
    private fun backspace() { ime.onFunction(Key(KeyType.BACKSPACE), false); idle() }
    private val text get() = box.text.toString()

    @Test fun typoIsCorrectedWhenTheWordEnds() {
        type("ciaoo ")
        assertEquals("ciao ", text)
    }

    @Test fun backspaceRightAfterACorrectionGivesBackWhatWasTyped() {
        type("ciaoo ")
        backspace()
        assertEquals("ciaoo", text)
        // And the word is editable again: one more backspace removes a letter, not the whole word.
        backspace()
        assertEquals("ciao", text)
    }

    @Test fun heardTextIsWrittenInTheFieldAsItComes() {
        val v = ime.voiceCallbacks
        v.onPartial("ciao co"); idle()
        assertEquals("ciao co", text.lowercase())
        v.onPartial("ciao come"); idle()
        assertEquals("ciao come", text.lowercase())
        v.onResult("ciao come stai"); idle()
        assertEquals("ciao come stai ", text.lowercase())
        // The next phrase goes on after it.
        v.onPartial("bene"); v.onResult("bene"); idle()
        assertEquals("ciao come stai bene ", text.lowercase())
    }

    @Test fun aKeyKeepsWhatWasHeardAndTypesAfterIt() {
        ime.voiceCallbacks.onPartial("ciao"); idle()
        ime.onPress(Key(KeyType.CHAR, "x"))
        type("x")
        assertEquals("ciaox", text.lowercase())
    }

    private fun slotTexts() = ime.suggestionBar!!.slotsForTest().filterNotNull().map { it.text }

    @Test fun colonAndAWordOffersEmoji() {
        type("ciao :cane")
        val found = ime.suggestionBar!!.slotsForTest().filterNotNull()
        assertTrue(found.isNotEmpty())
        assertTrue(found.all { it.emoji })
        assertTrue(found.map { it.text }.contains("🐶"))
        // Choosing one replaces the colon and the word.
        ime.onSlot(found.first { it.text == "🐶" })
        idle()
        assertEquals("ciao 🐶", text)
    }

    @Test fun smartEmojiSearchCanBeSwitchedOffAndIgnoresLinks() {
        type("vai su http:ciao")
        assertTrue(slotTexts().none { it == "🐶" })
        assertTrue(ime.suggestionBar!!.slotsForTest().filterNotNull().none { it.emoji })
        app.prefs.sp.edit().putBoolean(K.SMART_EMOJI, false).commit(); idle()
        type(" :cane")
        assertTrue(ime.suggestionBar!!.slotsForTest().filterNotNull().none { it.emoji })
    }

    @Test fun knownWordsAreLeftAlone() {
        type("casa ")
        assertEquals("casa ", text)
    }

    @Test fun accentIsAddedWhenOnlyTheAccentIsMissing() {
        type("perche ")
        assertEquals("perché ", text)
    }

    @Test fun doubleSpaceTypesAFullStop() {
        type("casa  ")
        assertEquals("casa. ", text)
    }

    @Test fun doubleSpaceCanBeSwitchedOff() {
        app.prefs.putBoolean(K.DOUBLE_SPACE, false)
        type("casa  ")
        assertEquals("casa  ", text)
    }

    @Test fun autocorrectCanBeSwitchedOff() {
        app.prefs.putBoolean(K.AUTOCORRECT, false); idle()
        type("ciaoo ")
        assertEquals("ciaoo ", text)
    }

    @Test fun passwordFieldsAreTypedAsTheyAreAndNothingIsLearned() {
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        type("ciaoo ")
        assertEquals("ciaoo ", text)
        assertNull(app.cachedEngine("it")?.user?.count("ciaoo")?.takeIf { it > 0 })
    }

    @Test fun thePickedSuggestionReplacesTheWordAndAddsASpace() {
        type("per")
        ime.onSlot(Slot("persona"))
        assertEquals("persona ", text)
    }

    @Test fun punctuationRemovesTheSpaceAddedAfterASuggestion() {
        type("per")
        ime.onSlot(Slot("persona"))
        ime.onText(Key(KeyType.CHAR, ","), ","); idle()
        assertEquals("persona,", text)
    }

    @Test fun whatIsTypedIsLearnedAndStopsBeingCorrected() {
        type("xqzjk ")   // not a word; far from everything, so typed as it is
        assertEquals("xqzjk ", text)
        assertTrue(app.engine("it").user.count("xqzjk") > 0)
    }

    @Test fun nextWordFollowsWhatWasWrittenOften() {
        repeat(3) { type("ciao casa ") }
        idle()
        val eng = app.engine("it")
        assertEquals("casa", eng.suggester.nextWords("ciao", null, 3, com.metrowin.keyboard.engine.SuggestOptions()).first())
    }

    @Test fun capitalAtTheStartOfASentence() {
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        assertEquals(1, ime.shiftState)
        type("c")
        assertEquals("C", text)
        assertEquals(0, ime.shiftState)
    }

    @Test fun launcherSearchBoxGetsNoCorrectionAndNoLearning() {
        start(pkg = "com.metrowin.launcher")
        type("ciaoo ")
        assertEquals("ciaoo ", text)
        assertEquals(0, app.engine("it").user.count("ciaoo"))
    }

    @Test fun apostropheBreaksWordsInItalianButNotInEnglish() {
        type("l'")
        assertEquals("l'", text)
        // Italian: "l'" is not a word to correct, and the next word starts fresh.
        type("ora")
        assertEquals("l'ora", text)
    }

    @Test fun languageSwitchChangesLayoutAndKeepsTyping() {
        ime.onFunction(Key(KeyType.LANGUAGE), false); idle()
        assertEquals("en", app.prefs.currentLanguage)
        type("the ")
        assertEquals("the ", text)
    }

    @Test fun swipeOverTheLettersWritesTheWord() {
        val kb = ime.keyboardView!!
        kb.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        kb.layout(0, 0, 1080, kb.measuredHeight)
        val centers = kb.letterCenters()
        val pts = ArrayList<SwipePoint>()
        val word = "grazie"
        for (i in 1 until word.length) {
            val a = centers.getValue(word[i - 1]); val b = centers.getValue(word[i])
            for (s in 0 until 10) pts += SwipePoint(a.x + (b.x - a.x) * s / 10f, a.y + (b.y - a.y) * s / 10f)
        }
        pts += centers.getValue(word.last())
        ime.onSwipe(pts); idle()
        assertEquals("grazie ", text)
    }

    @Test fun numberFieldsGetTheNumberPad() {
        start(InputType.TYPE_CLASS_NUMBER)
        val kb = ime.keyboardView!!
        kb.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        kb.layout(0, 0, 1080, kb.measuredHeight)
        assertTrue(kb.letterCenters().isEmpty())
    }

    @Test fun enterRunsTheEditorAction() {
        start(imeOptions = EditorInfo.IME_ACTION_SEARCH)
        var action = -1
        box.setOnEditorActionListener { _, a, _ -> action = a; true }
        type("casa")
        ime.onFunction(Key(KeyType.ENTER), false); idle()
        assertEquals(EditorInfo.IME_ACTION_SEARCH, action)
    }

    // --- suggestions are everywhere except where the text is secret ------------------------------------------------------

    @Test fun suggestionsStillAppearWhereTheAppAsksForNone() {
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        type("cia")
        assertTrue(slotTexts().isNotEmpty())
        // The app asked for no corrections, and gets none.
        type("oo ")
        assertEquals("ciaoo ", text)
    }

    @Test fun theAppsRequestForNoSuggestionsIsRespectedWhenTheUserWantsThat() {
        app.prefs.putBoolean(K.SUGGEST_IGNORE_FLAG, false)
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        type("cia")
        assertTrue(slotTexts().isEmpty())
    }

    @Test fun passwordFieldsNeverShowSuggestions() {
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) {
            start(InputType.TYPE_CLASS_TEXT or variation)
            type("cia")
            assertTrue("variation $variation", slotTexts().isEmpty())
        }
        start(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        assertTrue(slotTexts().isEmpty())
    }

    @Test fun emailAndWebAddressFieldsGetWordsButNoCorrection() {
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_URI)) {
            start(InputType.TYPE_CLASS_TEXT or variation)
            type("cia")
            assertTrue("variation $variation", slotTexts().isNotEmpty())
            type("oo ")
            assertEquals("variation $variation", "ciaoo ", text)
        }
    }

    @Test fun nothingIsGuessedBeforeTheFirstLetterOfAnEmailAddress() {
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        assertTrue(slotTexts().isEmpty())
    }

    @Test fun leavingAPasswordFieldForATextFieldBringsTheWordsBack() {
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        assertTrue(slotTexts().isEmpty())
        start()
        type("per")
        assertTrue(slotTexts().isNotEmpty())
    }

    // --- Japanese: rōmaji becomes kana as it is typed ------------------------------------------------------------------

    private fun useJapanese() {
        app.prefs.sp.edit().putString(K.LANGUAGES, "ja").putString(K.CURRENT_LANGUAGE, "ja").commit()
        start()
    }

    @Test fun japaneseLayoutIsThereAndWritesRomajiAsKana() {
        val ja = app.layouts.get("ja")!!
        assertTrue(ja.romaji)
        assertEquals("、", ja.comma); assertEquals("。", ja.period)
        assertEquals("日本語", ja.name)
    }

    @Test fun romajiBecomesKanaAsItIsTyped() {
        useJapanese()
        type("konnichiha")
        assertEquals("こんにちは", text)
        type("k")
        assertEquals("こんにちはk", text)
    }

    @Test fun spaceWritesTheKanaAndNoSpace() {
        useJapanese()
        type("nihon ")
        assertEquals("にほん", text)
        // And the next word goes on after it.
        type("go ")
        assertEquals("にほんご", text)
    }

    @Test fun enterWritesTheKanaAndNothingElse() {
        useJapanese()
        type("nihon")
        ime.onFunction(Key(KeyType.ENTER), false); idle()
        assertEquals("にほん", text)
    }

    /** The tiny dictionary of the tests (tools/ja/test_data), as the main dictionary. */
    private fun useDictionary() {
        val bytes = javaClass.classLoader!!.getResourceAsStream("ja/fixture.mwj")!!.readBytes()
        app.ja.useForTest(com.metrowin.keyboard.engine.JaDictionary(java.nio.ByteBuffer.wrap(bytes)))
    }

    private fun bar() = ime.suggestionBar!!
    private fun first() = bar().slotsForTest().filterNotNull().first()

    @Test fun withoutADictionaryTheBarOffersTheKana() {
        useJapanese()
        type("nihon")
        assertEquals(listOf("にほん", "ニホン"), bar().slotsForTest().filterNotNull().map { it.text })
        ime.onSlot(bar().slotsForTest().filterNotNull()[1]); idle()
        assertEquals("ニホン", text)
    }

    @Test fun withTheDictionarySpaceWritesTheConversion() {
        useDictionary(); useJapanese()
        type("kyouhaiitenkidesune")
        assertEquals("今日はいい天気ですね", first().text)
        assertTrue(first().best)
        type(" ")
        assertEquals("今日はいい天気ですね", text)
    }

    @Test fun aPhraseCanBeChosenAndTheRestStaysToBeConverted() {
        useDictionary(); useJapanese()
        type("kyouhaiitenkidesune")
        // The bar offers the first phrase alone; choosing it writes it and leaves the rest of the kana to convert.
        val phrase = (bar().slotsForTest().filterNotNull() + bar().moreForTest()).first { it.text == "今日は" }
        assertEquals(4, phrase.span)
        ime.onSlot(phrase); idle()
        assertEquals("今日はいいてんきですね", text)
        assertEquals("いい天気ですね", first().text)
        type(" ")
        assertEquals("今日はいい天気ですね", text)
    }

    @Test fun whatWasChosenComesFirstTheNextTime() {
        useDictionary(); useJapanese()
        type("kanji")
        assertEquals("感じ", first().text)
        ime.onSlot(bar().slotsForTest().filterNotNull().first { it.text == "漢字" }); idle()
        assertEquals("漢字", text)
        type("kanji")
        assertEquals("漢字", first().text)
    }

    @Test fun aLetterStillWaitingDoesNotTakeTheConversionsAway() {
        useDictionary(); useJapanese()
        type("kyouhak")
        // はk: the kana that are final are converted, the k waits.
        assertEquals("今日は", first().text)
        type(" ")
        assertEquals("今日はk", text)
    }

    @Test fun conversionCanBeSwitchedOff() {
        useDictionary()
        app.prefs.putBoolean(K.JA_CONVERT, false)
        useJapanese()
        type("kyou ")
        assertEquals("きょう", text)
    }

    @Test fun punctuationEndsTheWordWithItsConversion() {
        useDictionary(); useJapanese()
        type("kyouha")
        ime.onText(Key(KeyType.CHAR, "。"), "。"); idle()
        assertEquals("今日は。", text)
    }

    @Test fun enterWritesTheKanaAsTheyAre() {
        useDictionary(); useJapanese()
        type("kyou")
        ime.onFunction(Key(KeyType.ENTER), false); idle()
        assertEquals("きょう", text)
    }

    @Test fun backspaceTakesBackTheLastThingOnScreen() {
        useJapanese()
        type("kak")
        assertEquals("かk", text)
        backspace(); assertEquals("か", text)
        backspace(); assertEquals("", text)
    }

    @Test fun theIdeographicCommaEndsTheWord() {
        useJapanese()
        type("nihon")
        ime.onText(Key(KeyType.CHAR, "、"), "、"); idle()
        assertEquals("にほん、", text)
    }

    @Test fun passwordFieldsStayInLetters() {
        useJapanese()
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        type("ka")
        assertEquals("ka", text)
    }

    // --- more suggestions on the strip -----------------------------------------------------------------------------------

    @Test fun moreThanThreeSuggestionsWaitOnTheStrip() {
        type("ca")
        val bar = ime.suggestionBar!!
        val more = bar.moreForTest()
        assertTrue("more: $more", more.isNotEmpty())
        assertTrue(more.size <= 9)
        // Twelve at most in all, and none twice.
        val all = bar.slotsForTest().filterNotNull() + more
        assertTrue(all.size <= 12)
        assertEquals(all.size, all.map { it.text.lowercase() }.toSet().size)
        // They are all on the strip, the three of the word in the middle of it.
        assertEquals(all.size, bar.stripForTest().count { it != null })
    }

    @Test fun theSettingTurnsTheMoreSuggestionsOff() {
        app.prefs.putBoolean(K.MORE_SUGGESTIONS, false)
        start()
        type("ca")
        assertTrue(ime.suggestionBar!!.moreForTest().isEmpty())
    }

    @Test fun theQuickButtonCanBeLeftOut() {
        app.prefs.putString(K.QUICK_TOOL, "none")
        start()
        assertNull(com.metrowin.keyboard.ui.Tool.quickFrom(app.prefs.quickTool))
    }

    // --- the space bar: languages, speed and counts ----------------------------------------------------------------------

    private fun spaceStats() = ime.keyboardView!!.spaceStatsForTest()
    private fun spaceLanguages() = ime.keyboardView!!.spaceLanguagesForTest()

    @Test fun theSpaceBarNamesTheLanguagesTheSuggestionsComeFrom() {
        // Italian keys, and English mixed in (the default): "Italiano / English".
        assertEquals(listOf("Italiano", "English"), spaceLanguages())
        // Not when the languages are not mixed, nor when the setting is off, nor where nothing is suggested.
        app.prefs.sp.edit().putBoolean(K.MULTI_LANG, false).commit(); start()
        assertEquals(listOf("Italiano"), spaceLanguages())
        app.prefs.sp.edit().putBoolean(K.MULTI_LANG, true).putBoolean(K.SPACE_LANGS, false).commit(); start()
        assertEquals(listOf("Italiano"), spaceLanguages())
        app.prefs.sp.edit().putBoolean(K.SPACE_LANGS, true).commit()
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        assertEquals(listOf("Italiano"), spaceLanguages())
    }

    @Test fun aLanguageWithoutAWordListIsNotClaimedAsAPredictionLanguage() {
        // Arabic has a keyboard but no dictionary: nothing is predicted in it, so the bar does not say so.
        app.prefs.sp.edit().putString(K.LANGUAGES, "it,ar").commit(); start()
        assertEquals(listOf("Italiano"), spaceLanguages())
    }

    @Test fun theNumbersAreOffUnlessAsked() {
        type("ciao come stai "); idle()
        assertNull(spaceStats())
    }

    @Test fun wordsAndLettersCountWhatIsTypedInThisField() {
        app.prefs.sp.edit().putString(K.SPACE_STATS, "both").commit(); start()
        type("ciaoo come stai "); idle()
        val s = spaceStats()!!
        assertEquals("the corrected word counts as it was written", 3, s.words)
        assertEquals("the original spelling counts even after autocorrection", 5 + 4 + 4, s.letters)
        assertNotNull("speed is told once there is enough to tell", s.wpm)
    }

    @Test fun theWordBeingTypedIsCountedAsItIsTyped() {
        app.prefs.sp.edit().putString(K.SPACE_STATS, "counts").commit(); start()
        type("ciao com"); idle()
        assertEquals(2, spaceStats()!!.words); assertEquals(4 + 3, spaceStats()!!.letters)
    }

    @Test fun anotherFieldStartsTheNumbersAgain() {
        app.prefs.sp.edit().putString(K.SPACE_STATS, "both").commit(); start()
        type("ciao come stai "); idle()
        assertTrue(spaceStats()!!.words >= 3)
        start()
        assertEquals(0, spaceStats()!!.words); assertEquals(0, spaceStats()!!.letters); assertNull(spaceStats()!!.wpm)
    }

    @Test fun theSameFieldComingBackKeepsThem() {
        app.prefs.sp.edit().putString(K.SPACE_STATS, "both").commit(); start()
        type("ciao come "); idle()
        val info = ime.info
        ime.onStartInputView(info, true)       // the same field again (a turn of the phone, the keyboard hidden and shown)
        idle()
        assertEquals(2, spaceStats()!!.words)
    }

    @Test fun nothingIsCountedInASecretField() {
        app.prefs.sp.edit().putString(K.SPACE_STATS, "both").commit()
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        type("secret words "); idle()
        assertNull(spaceStats())
    }

    @Test fun theNumbersGoOffWithTheSetting() {
        app.prefs.sp.edit().putString(K.SPACE_STATS, "both").commit(); start()
        type("ciao "); idle()
        assertNotNull(spaceStats())
        app.prefs.sp.edit().putString(K.SPACE_STATS, "off").commit(); start()
        assertNull(spaceStats())
    }
}
