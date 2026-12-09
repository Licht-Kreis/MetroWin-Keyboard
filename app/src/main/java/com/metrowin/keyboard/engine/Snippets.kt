package com.metrowin.keyboard.engine

import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Text shortcuts: the user writes "abbreviation=text" lines (one per line, "\n" inside a text is a line break) and typing the abbreviation
 * and a space or a punctuation mark types the text instead. Inside the text, {date}, {time}, {datetime}, {day} and {clipboard} are
 * filled in when it is used.
 */
class Snippets(raw: String) {
    private val map: Map<String, String> = raw.lineSequence().mapNotNull { line ->
        val i = line.indexOf('=')
        if (i <= 0) null else line.substring(0, i).trim() to line.substring(i + 1).trim().replace("\\n", "\n")
    }.filter { it.first.isNotEmpty() && it.second.isNotEmpty() }.toMap()

    val isEmpty get() = map.isEmpty()

    /** The text for [word] with the placeholders filled in, or null when [word] is not a shortcut. */
    fun expand(word: String, locale: Locale, clipboard: () -> String?, now: Date = Date()): String? {
        val t = map[word] ?: return null
        if ('{' !in t) return t
        return t.replace("{datetime}", DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(now))
            .replace("{date}", DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(now))
            .replace("{time}", DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(now))
            .replace("{day}", java.text.SimpleDateFormat("EEEE", locale).format(now))
            .replace("{clipboard}", clipboard().orEmpty())
    }

    companion object {
        private val dateWords = setOf("data", "date", "oggi", "today", "fecha", "hoy", "datum", "heute")
        private val timeWords = setOf("ora", "time", "now", "adesso", "hora", "ahora", "uhrzeit", "jetzt")

        /** For the words "date", "today", "time", "now"...: today's date or the time, offered as a suggestion; null for any other word. */
        fun dateOrTime(word: String, locale: Locale, now: Date = Date()): String? = when (word.lowercase()) {
            in dateWords -> DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(now)
            in timeWords -> DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(now)
            else -> null
        }
    }
}

/**
 * Words the user writes with capitals (names, acronyms, "iPhone"): remembered as they were typed, and put back when the same word is
 * typed in lower case. Kept in one text preference, newest last, and capped.
 */
class ProperWords(private val read: () -> String, private val write: (String) -> Unit) {
    private var raw = ""
    private var map = LinkedHashMap<String, String>()

    private fun load(): LinkedHashMap<String, String> {
        val now = read()
        if (now != raw) {
            raw = now
            map = LinkedHashMap()
            now.lineSequence().filter { it.isNotBlank() }.forEach { map[it.lowercase()] = it }
        }
        return map
    }

    fun get(lower: String): String? = load()[lower]

    /** Remembers [typed] when it has a capital that a plain word would not have: inside the word, or at the start in the middle of a sentence. */
    fun note(typed: String, midSentence: Boolean) {
        if (typed.length < 2 || typed.any { it.isDigit() }) return
        val inner = typed.drop(1).any { it.isUpperCase() }
        val lead = typed[0].isUpperCase() && midSentence
        if (!inner && !lead) return
        val m = load()
        if (m[typed.lowercase()] == typed) return
        m.remove(typed.lowercase()); m[typed.lowercase()] = typed
        while (m.size > MAX) m.remove(m.keys.first())
        raw = m.values.joinToString("\n"); write(raw)
    }

    fun forget(lower: String) { val m = load(); if (m.remove(lower) != null) { raw = m.values.joinToString("\n"); write(raw) } }

    private companion object { const val MAX = 500 }
}
