package com.metrowin.keyboard.layout

enum class KeyType { CHAR, SHIFT, BACKSPACE, ENTER, SPACE, SYMBOLS, SYMBOLS_PAGE, EMOJI, LANGUAGE }

enum class Page { LETTERS, SYMBOLS_1, SYMBOLS_2, SYMBOLS_3, NUMBERS }

/**
 * A key of the keyboard. [label] is what a CHAR key types (lower case; the shift state decides the case). Position and size are
 * set by the view when it lays the rows out, which is why they are mutable: a keyboard is laid out once per size, not per frame.
 */
class Key(
    val type: KeyType,
    val label: String = "",
    val weight: Float = 1f,
    val popups: List<String> = emptyList(),
    /** Small text in the corner of the key (the digit under a letter, when the number row is hidden). */
    val hint: String? = null,
    /** Keys that look like part of the frame rather than part of the keys: shift, backspace, ?123. */
    val special: Boolean = false,
) {
    var left = 0f
    var top = 0f
    var right = 0f
    var bottom = 0f

    val centerX get() = (left + right) / 2f
    val centerY get() = (top + bottom) / 2f
    val width get() = right - left
    val height get() = bottom - top

    fun contains(x: Float, y: Float) = x >= left && x < right && y >= top && y < bottom

    /** Squared distance from a point to the key's rectangle (0 when inside), to pick the closest key for a touch in a gap. */
    fun distanceSq(x: Float, y: Float): Float {
        val dx = if (x < left) left - x else if (x > right) x - right else 0f
        val dy = if (y < top) top - y else if (y > bottom) y - bottom else 0f
        return dx * dx + dy * dy
    }
}

/** [splittable]: whether the keys may be drawn as two halves with a gap (not the pad of a number or phone field). */
class KeyboardPage(val rows: List<List<Key>>, val splittable: Boolean = true) {
    val keys: List<Key> = rows.flatten()
}

/** The label of the second half of a space bar that was cut in two for a split keyboard (it does not repeat the language name). */
const val SPACE_RIGHT_HALF = "right"

/** Builds the pages of the keyboard for a language and the user's choices. */
object KeyboardBuilder {
    private val digits = "1234567890".map { it.toString() }

    /** The long-press bar of a digit or symbol key: the key's own character first (letting go without sliding types it), then the alternatives. */
    private fun withBase(base: String, alternatives: List<String>): List<String> =
        if (alternatives.isEmpty()) emptyList() else listOf(base) + alternatives.filter { it != base }

    val symbolPopups: Map<String, List<String>> = mapOf(
        "-" to listOf("–", "—", "•", "_"),
        "\"" to listOf("«", "»", "“", "”", "„"),
        "'" to listOf("‘", "’", "‚", "`"),
        "." to listOf("…", ",", "!", "?", ":", ";"),
        "," to listOf(";", ":", "'", "\""),
        "!" to listOf("¡"),
        "?" to listOf("¿"),
        "$" to listOf("€", "£", "¥", "₹", "¢", "₩"),
        "%" to listOf("‰"),
        "+" to listOf("±", "×", "÷"),
        "=" to listOf("≠", "≈", "≤", "≥"),
        "(" to listOf("[", "{", "<"),
        ")" to listOf("]", "}", ">"),
        "&" to listOf("§", "¶"),
        "0" to listOf("°", "º"),
        "1" to listOf("¹", "½", "¼"),
        "2" to listOf("²"),
        "3" to listOf("³", "¾"),
        "/" to listOf("\\", "|"),
        "#" to listOf("№", "~"),
        "@" to listOf("©", "®", "™"),
    )

    fun letters(
        layout: LanguageLayout, showNumberRow: Boolean, showHints: Boolean, multiLanguage: Boolean, showEmoji: Boolean = true,
        split: Boolean = false, arrangement: String = "native", variant: String = "text", swap: Boolean = false,
    ): KeyboardPage {
        val rows = ArrayList<List<Key>>()
        if (showNumberRow) rows += digits.map { d -> Key(KeyType.CHAR, d, popups = withBase(d, symbolPopups[d].orEmpty())) }
        arranged(layout, arrangement).forEachIndexed { index, letters ->
            val keys = ArrayList<Key>()
            val isLast = index == layout.rows.lastIndex && layout.rows.size >= 3
            if (isLast) keys += Key(KeyType.SHIFT, weight = 1.5f, special = true)
            letters.forEachIndexed { col, l ->
                // With no number row, the first row carries the digits as hints and as the first long-press choice.
                val digit = if (!showNumberRow && index == 0 && col < 10) digits[col] else null
                // The first choice is the first accented form: holding a letter is how an accent is asked for. The plain letter and the digit follow.
                val accents = layout.longPress[l].orEmpty().filter { it != l }
                val popups = if (accents.isEmpty() && digit == null) emptyList() else accents + l + listOfNotNull(digit)
                keys += Key(KeyType.CHAR, l, popups = popups, hint = if (showHints) digit else null)
            }
            if (isLast) keys += Key(KeyType.BACKSPACE, weight = 1.5f, special = true)
            rows += keys
        }
        rows += bottomRow("?123", KeyType.SYMBOLS, multiLanguage, showEmoji, variant, swap, split, layout.comma, layout.period)
        return KeyboardPage(rows)
    }

    /**
     * The symbol pages, in the order of Gboard: page 1 the numbers and the common signs, page 2 the maths, the currencies and the marks,
     * page 3 what is left (quotes, fractions, rare currencies). The currency of the language is where Gboard has the dollar, and the quotes
     * of the language come first on page 3, so "€" is at hand on an Italian keyboard and "£" on a British one.
     */
    fun symbols(page: Page, showNumberRow: Boolean, layout: LanguageLayout? = null, showEmoji: Boolean = true, split: Boolean = false): KeyboardPage {
        val rows = ArrayList<List<Key>>()
        fun chars(s: String) = s.split(' ').map { c -> Key(KeyType.CHAR, c, popups = withBase(c, symbolPopups[c].orEmpty())) }
        fun toggle(n: Int) = Key(KeyType.SYMBOLS_PAGE, "$n/3", 1.5f, special = true)
        val backspace = Key(KeyType.BACKSPACE, weight = 1.5f, special = true)
        val local = layout?.let { LocaleSymbols.currency(it) } ?: "$"
        when (page) {
            Page.SYMBOLS_1 -> {
                rows += chars("1 2 3 4 5 6 7 8 9 0")
                val currency = Key(KeyType.CHAR, local, popups = withBase(local, "$ € £ ¥ ₹ ¢ ₩".split(' ').filter { it != local }))
                rows += chars("@ #") + currency + chars("_ & - + ( ) /")
                rows += listOf(toggle(1)) + chars("* \" ' : ; ! ?") + backspace
            }
            Page.SYMBOLS_2 -> {
                rows += chars("~ ` | • √ π ÷ × ¶ ∆")
                // Gboard's four (£ ¢ € ¥), the dollar in the place of the one that is already on page 1; a currency of another kind
                // takes the place of the cent sign, so the dollar and the euro are always somewhere.
                val base = "£ ¢ € ¥ $".split(' ').filter { it != local }
                val money = (if (base.size > 4) base.filter { it != "¢" } else base).joinToString(" ")
                rows += chars("$money ^ ° = { } \\")
                rows += listOf(toggle(2)) + chars("% © ® ™ ✓ [ ]") + backspace
            }
            else -> {
                val quotes = (LocaleSymbols.quotesFirst(layout) + "« » „ “ ” ‘ ’ ¿ ¡ ¤".split(' ')).distinct().take(10)
                rows += quotes.map { c -> Key(KeyType.CHAR, c, popups = withBase(c, symbolPopups[c].orEmpty())) }
                rows += chars("¹ ² ³ ½ ¼ ¾ § ± ‰ µ")
                rows += listOf(toggle(3)) + chars("₹ ₩ ₺ ₽ ₴ ₪ ₿") + backspace
            }
        }
        rows += bottomRow("ABC", KeyType.SYMBOLS, false, showEmoji, "text", false, split)
        return KeyboardPage(rows)
    }

    /** The pad for number and phone fields: big digits, the signs a phone number uses, no letters. */
    fun numbers(phone: Boolean): KeyboardPage {
        fun chars(s: String) = s.split(' ').map { c -> Key(KeyType.CHAR, c, popups = withBase(c, symbolPopups[c].orEmpty())) }
        val rows = listOf(
            chars("1 2 3"), chars("4 5 6"), chars("7 8 9"),
            chars(if (phone) "+ 0 #" else ". 0 -") ,
            listOf(Key(KeyType.CHAR, if (phone) "*" else ",", 1f), Key(KeyType.SPACE, weight = 1f), Key(KeyType.BACKSPACE, weight = 1f, special = true), Key(KeyType.ENTER, weight = 1f, special = true)),
        )
        return KeyboardPage(rows, splittable = false)
    }

    private val domains = listOf("gmail.com", "outlook.com", "yahoo.com", "icloud.com", "hotmail.com", "libero.it", "live.com")
    private val suffixes = listOf(".it", ".org", ".net", ".co.uk", ".de", ".fr", ".es")

    /** Rows of letters in the order the user chose, when the layout has the plain Latin alphabet; the layout's own rows otherwise. */
    fun arranged(layout: LanguageLayout, arrangement: String): List<List<String>> {
        val plain = ('a'..'z').map { it.toString() }
        val scheme = when (arrangement) {
            "qwerty" -> listOf("q w e r t y u i o p", "a s d f g h j k l", "z x c v b n m")
            "qwertz" -> listOf("q w e r t z u i o p", "a s d f g h j k l", "y x c v b n m")
            "azerty" -> listOf("a z e r t y u i o p", "q s d f g h j k l m", "w x c v b n")
            "dvorak" -> listOf("p y f g c r l", "a o e u i d h t n s", "q j k x b m w v z")
            "colemak" -> listOf("q w f p g j l u y", "a r s t d h n e i o", "z x c v b k m")
            else -> return layout.rows
        }
        if (layout.rows.size < 3 || !layout.letters.containsAll(plain)) return layout.rows
        val rows = scheme.map { it.split(' ') }.toMutableList()
        // A letter the layout has besides a-z (ñ, ø...) keeps a key, at the end of the middle row.
        val extra = layout.letters - plain.toSet()
        if (extra.isNotEmpty()) rows[1] = rows[1] + extra.toList()
        return rows
    }

    /**
     * [variant] is "email" or "url" in those fields: the comma becomes "@" or "/", and a ".com" key (holding it offers other endings) sits
     * next to the full stop. [swap] puts the emoji and globe keys on the right of the space bar instead of the left.
     */
    private fun bottomRow(
        toggleLabel: String, toggleType: KeyType, multiLanguage: Boolean, showEmoji: Boolean, variant: String = "text", swap: Boolean = false,
        split: Boolean = false, comma: String = ",", period: String = ".",
    ): List<Key> = buildList {
        val first = when (variant) {
            "email" -> Key(KeyType.CHAR, "@", 0.9f, popups = listOf("@") + domains)
            "url" -> Key(KeyType.CHAR, "/", 0.9f, popups = withBase("/", listOf("-", "_", "?", "=", "&", "#", ":")))
            else -> Key(KeyType.CHAR, comma, 0.8f, popups = withBase(comma, symbolPopups[comma].orEmpty()))
        }
        val dot = Key(KeyType.CHAR, period, 0.8f, popups = withBase(period, symbolPopups[period].orEmpty()))
        val ending = if (variant == "email" || variant == "url") Key(KeyType.CHAR, ".com", 1.2f, popups = listOf(".com") + suffixes) else null
        val emoji = if (showEmoji) Key(KeyType.EMOJI, "☺", 1f, special = true) else null
        val globe = if (multiLanguage) Key(KeyType.LANGUAGE, "", 1f, special = true) else null
        add(Key(toggleType, toggleLabel, 1.5f, special = true))
        if (!swap) { emoji?.let { add(it) }; globe?.let { add(it) } }
        add(first)
        // The space bar takes the room of the keys that are not there.
        val space = 4.2f - (if (multiLanguage) 1f else 0f) + (if (showEmoji) 0f else 1f) - (if (ending != null) 1.2f else 0f)
        // A split keyboard has half a space bar under each thumb; both halves are the space bar.
        if (split) { add(Key(KeyType.SPACE, "", space / 2f)); add(Key(KeyType.SPACE, SPACE_RIGHT_HALF, space / 2f)) }
        else add(Key(KeyType.SPACE, "", space))
        add(dot)
        ending?.let { add(it) }
        if (swap) { emoji?.let { add(it) }; globe?.let { add(it) } }
        add(Key(KeyType.ENTER, "", 1.5f, special = true))
    }
}

/** What a language adds to the symbols: the currency it writes, and the quotation marks it uses first. */
object LocaleSymbols {
    fun currency(layout: LanguageLayout): String = when (layout.id.substringBefore('-')) {
        "en" -> if (layout.locale.country == "GB") "£" else "$"
        "it", "es", "fr", "de", "pt", "nl", "el" -> "€"
        "pl" -> "zł"
        "tr" -> "₺"
        "ru" -> "₽"
        "uk" -> "₴"
        "cs" -> "Kč"
        "sv" -> "kr"
        "ro" -> "lei"
        "he" -> "₪"
        else -> "$"
    }

    fun quotesFirst(layout: LanguageLayout?): List<String> = when (layout?.id?.substringBefore('-')) {
        "es" -> listOf("¿", "¡", "«", "»")
        "de", "cs" -> listOf("„", "“", "»", "«")
        "pl", "ro" -> listOf("„", "”", "«", "»")
        "fr", "it", "pt", "ru", "uk", "el" -> listOf("«", "»", "“", "”")
        else -> listOf("“", "”", "‘", "’")
    }
}
