package com.metrowin.keyboard.voice

import java.util.Locale

/**
 * Spoken punctuation and commands for dictation: "comma", "full stop", "new line" become the signs, "delete" (alone) takes back the last
 * word. Per language, for what is said in that language only; a word that is not a command is never touched. Nothing is sent anywhere:
 * this works on the text the recogniser already returned.
 */
object VoiceCommands {
    class Result(val text: String, val deleteWords: Int)

    private val table: Map<String, List<Pair<String, String>>> = mapOf(
        "it" to listOf("punto e virgola" to ";", "punto interrogativo" to "?", "punto esclamativo" to "!", "due punti" to ":", "punto" to ".", "virgola" to ",", "a capo" to "\n", "nuova riga" to "\n", "nuovo paragrafo" to "\n\n", "apri parentesi" to "(", "chiudi parentesi" to ")", "virgolette" to "\"", "trattino" to "-", "puntini di sospensione" to "…"),
        "en" to listOf("question mark" to "?", "exclamation mark" to "!", "exclamation point" to "!", "full stop" to ".", "period" to ".", "semicolon" to ";", "colon" to ":", "comma" to ",", "new paragraph" to "\n\n", "new line" to "\n", "open parenthesis" to "(", "close parenthesis" to ")", "open quote" to "\"", "close quote" to "\"", "dash" to "-", "ellipsis" to "…"),
        "es" to listOf("punto y coma" to ";", "signo de interrogación" to "?", "signo de exclamación" to "!", "dos puntos" to ":", "punto" to ".", "coma" to ",", "nueva línea" to "\n", "nuevo párrafo" to "\n\n", "abre paréntesis" to "(", "cierra paréntesis" to ")", "comillas" to "\"", "guion" to "-"),
        "fr" to listOf("point d'interrogation" to "?", "point d'exclamation" to "!", "point-virgule" to ";", "point virgule" to ";", "deux-points" to ":", "deux points" to ":", "point" to ".", "virgule" to ",", "à la ligne" to "\n", "nouvelle ligne" to "\n", "nouveau paragraphe" to "\n\n", "ouvrez la parenthèse" to "(", "fermez la parenthèse" to ")", "tiret" to "-"),
        "de" to listOf("fragezeichen" to "?", "ausrufezeichen" to "!", "semikolon" to ";", "doppelpunkt" to ":", "punkt" to ".", "komma" to ",", "neue zeile" to "\n", "neuer absatz" to "\n\n", "klammer auf" to "(", "klammer zu" to ")", "bindestrich" to "-"),
        "pt" to listOf("ponto e vírgula" to ";", "ponto de interrogação" to "?", "ponto de exclamação" to "!", "dois pontos" to ":", "ponto" to ".", "vírgula" to ",", "nova linha" to "\n", "novo parágrafo" to "\n\n", "abre parênteses" to "(", "fecha parênteses" to ")", "hífen" to "-"),
    )

    private val deleteWord = mapOf("it" to "cancella", "en" to "delete", "es" to "borra", "fr" to "supprime", "de" to "löschen", "pt" to "apagar")

    fun process(text: String, languageTag: String): Result {
        val lang = languageTag.substringBefore('-').substringBefore('_').lowercase()
        val said = text.trim()
        if (deleteWord[lang]?.let { said.equals(it, ignoreCase = true) } == true) return Result("", 1)
        val rules = table[lang] ?: return Result(said, 0)
        var t = " $said "
        for ((phrase, sign) in rules) {
            val rx = Regex("(?<=\\s)" + Regex.escape(phrase) + "(?=[\\s.,;:!?]|$)", RegexOption.IGNORE_CASE)
            t = rx.replace(t, Regex.escapeReplacement(sign))
        }
        // A sign is written against the word before it, and what follows an opening bracket or a line break has no space before it.
        t = t.replace(Regex("\\s+([.,;:!?…)])"), "$1").replace(Regex("([(\n])\\s+"), "$1").replace(Regex("\\s+\n"), "\n")
        return Result(t.trim(' '), 0)
    }

    /**
     * Dictation with automatic punctuation: a capital after a full stop, a question mark or a line break, and a full stop at the end of a
     * phrase that has no sign. A phrase that ends with a comma or a colon is left as it is.
     */
    fun polish(text: String, locale: Locale): String {
        if (text.isBlank()) return text
        var t = Regex("([.!?…]\\s+|\n)(\\p{L})").replace(text) { m -> m.groupValues[1] + m.groupValues[2].uppercase(locale) }
        if (t.last().isLetterOrDigit() || t.last() == ')' || t.last() == '"') t += "."
        return t
    }
}
