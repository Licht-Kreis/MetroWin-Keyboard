package com.metrowin.keyboard

import com.metrowin.keyboard.engine.*
import com.metrowin.keyboard.layout.LanguageLayout
import org.junit.Assert.*
import org.junit.Test
import java.io.StringReader
import java.util.Locale

/** The context half of the prediction engine: next words as probabilities, completions lifted by the word before, recency, sentence starts. */
class PredictionEngineTest {
    private val qwerty = LanguageLayout.parse("id=en\nname=English\nlocale=en_US\nrow=q w e r t y u i o p\nrow=a s d f g h j k l\nrow=z x c v b n m\n", true)!!
    private val o = SuggestOptions()

    private fun dict(text: String) = WordDictionary.parse(StringReader(text.trimIndent()).buffered(), Locale.ITALIAN)

    private fun suggester(words: String, seed: NextWordSeed = NextWordSeed.EMPTY, user: UserModel = UserModel()) =
        Suggester(dict(words), user, Blocklist(), Locale.ITALIAN, seed, Corrector(KeyGrid.of(qwerty)))

    @Test fun aRareWordTheContextPointsAtJoinsTheCompletions() {
        // Twenty common words start with "car"; the one the shipped text puts after "una" is far rarer than all of them.
        val common = ('a'..'t').joinToString("\n") { "car${it}x 1000" }
        val seed = NextWordSeed(mapOf("una" to listOf("cartolina" to 50_000)))
        val s = suggester("$common\ncartolina 3", seed)
        assertFalse(s.forTyped("car", null, o).candidates.contains("cartolina"))
        assertEquals("cartolina", s.forTyped("car", "una", o).candidates.first())
    }

    @Test fun aHabitSeenOnceStartsToWinAndRepeatingItSettlesIt() {
        val seed = NextWordSeed(mapOf("ho" to listOf("fatto" to 1000, "avuto" to 800)))
        val user = UserModel()
        val s = suggester("ho 100\nfatto 100\navuto 100\nmangiato 100", seed, user)
        assertEquals("fatto", s.nextWords("ho", null, 3, o).first())
        user.learn(null, "ho", "mangiato")
        assertEquals("mangiato", s.nextWords("ho", null, 3, o).first())
        repeat(5) { user.learn(null, "ho", "avuto") }
        assertEquals("avuto", s.nextWords("ho", null, 3, o).first())
        // The shipped answers are still there behind the user's own.
        assertTrue(s.nextWords("ho", null, 3, o).containsAll(listOf("fatto", "avuto", "mangiato")))
    }

    @Test fun twoWordsOfHabitBeatOne() {
        val seed = NextWordSeed(mapOf("una" to listOf("casa" to 900, "cosa" to 800)))
        val user = UserModel()
        repeat(2) { user.learn("ho", "una", "cosa") }
        val s = suggester("una 1\ncasa 100\ncosa 100", seed, user)
        assertEquals("cosa", s.nextWords("una", "ho", 3, o).first())
    }

    @Test fun theStartOfASentenceIsLearnedToo() {
        val seed = NextWordSeed(mapOf(NextWordSeed.START to listOf("non" to 900, "io" to 500)))
        val user = UserModel()
        val s = suggester("non 100\nio 100\nciao 100", seed, user)
        assertEquals("non", s.nextWords(null, null, 3, o).first())
        repeat(3) { user.learn(null, NextWordSeed.START, "ciao") }
        assertEquals("ciao", s.nextWords(null, null, 3, o).first())
        // It survives the file.
        val out = java.io.StringWriter(); user.write(out)
        val again = UserModel().also { it.read(out.toString().reader().buffered()) }
        assertEquals(3, again.followerCount(NextWordSeed.START, "ciao"))
    }

    @Test fun anEmptyDictionaryAndSeedStillAnswer() {
        assertTrue(Suggester(WordDictionary.EMPTY, UserModel(), Blocklist(), Locale.ITALIAN).nextWords("ciao", null, 3, o).isEmpty())
    }

    @Test fun aWordTypedJustNowIsLikelierThanOneLongAgo() {
        val user = UserModel()
        user.learn(null, null, "zorro")
        assertTrue(user.recency("zorro") > 0.9)
        assertEquals(0.0, user.recency("never"), 0.0)
        repeat(400) { user.learn(null, null, "w$it") }
        assertEquals(0.0, user.recency("zorro"), 0.0)
        // A name just typed beats an equally common word at the same letters.
        val u2 = UserModel(); u2.learn(null, null, "marta")
        val s = suggester("marco 500\nmarta 500", user = u2)
        assertEquals("marta", s.forTyped("mar", null, o).candidates.first())
    }

    @Test fun completionsOfTheUserModelComeFromARangeInOrder() {
        val user = UserModel()
        repeat(3) { user.learn(null, null, "carota") }
        repeat(5) { user.learn(null, null, "carlo") }
        user.learn(null, null, "cane")
        assertEquals(listOf("carlo", "carota"), user.complete("car", 5).map { it.first })
        assertEquals(listOf("carlo"), user.complete("car", 1).map { it.first })
        // The prefix itself is not a completion of itself.
        user.learn(null, null, "car")
        assertEquals(listOf("carlo", "carota"), user.complete("car", 5).map { it.first })
        user.forget("carlo")
        assertEquals(listOf("carota"), user.complete("car", 5).map { it.first })
    }

    @Test fun aTapOnTheKeyNextToTheFirstLetterIsStillFixed() {
        val s = suggester("home 500\nmoon 100")
        val r = s.forTyped("gome", null, o)
        assertTrue(r.candidates.toString(), r.candidates.contains("home"))
        assertEquals("home", r.autocorrect)
    }

    @Test fun anEndingThatFitsTheWordBeforeScoresHigher() {
        val seed = NextWordSeed(mapOf(
            "una" to listOf("bella" to 500, "tavola" to 300, "casa" to 500),
            "uno" to listOf("bello" to 500, "cane" to 500, "gatto" to 300),
        ))
        assertTrue(seed.classBonus("una", "mela") > seed.classBonus("una", "melo"))
        assertEquals(0.0, NextWordSeed.EMPTY.classBonus("una", "mela"), 0.0)
    }

    @Test fun fixesThatAreTooCloseToCallAreOnlyOffered() {
        val s = suggester("hope 500\nhome 500\nhole 100")
        val r = s.forTyped("hoe", null, o)
        assertNull(r.autocorrect)
        assertTrue(r.candidates.containsAll(listOf("hope", "home")))
    }
}
