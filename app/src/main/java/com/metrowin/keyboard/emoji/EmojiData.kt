package com.metrowin.keyboard.emoji

import android.content.Context
import android.graphics.Paint

enum class EmojiCategory(val tab: String, val columns: Int, val big: Boolean) {
    FAVORITES("★", 8, true), RECENT("🕘", 8, true), SMILEYS("😀", 8, true), PEOPLE("👋", 8, true), NATURE("🐻", 8, true), FOOD("🍔", 8, true),
    ACTIVITIES("⚽", 8, true), TRAVEL("🚗", 8, true), OBJECTS("💡", 8, true), SYMBOLS("❤", 8, true), FLAGS("🏳", 6, true),
    CLASSIC(":)", 3, false), KAOMOJI("ツ", 2, false),
}

/**
 * The emoji, read from assets/emoji/groups.tsv (built by tools/build_emoji_index.py from the latest emojibase) and kept to the
 * ones the phone can draw (an emoji the font lacks would show as an empty box). The classic ones are the text emoticons and the kaomoji, which work in every app and on every phone.
 */
object EmojiData {
    /** The emojibase group numbers of assets/emoji/groups.tsv (component emoji, group 2, are not in the file). */
    private val groups = mapOf(
        0 to EmojiCategory.SMILEYS, 1 to EmojiCategory.PEOPLE, 3 to EmojiCategory.NATURE, 4 to EmojiCategory.FOOD, 5 to EmojiCategory.TRAVEL,
        6 to EmojiCategory.ACTIVITIES, 7 to EmojiCategory.OBJECTS, 8 to EmojiCategory.SYMBOLS, 9 to EmojiCategory.FLAGS,
    )

    val classic = listOf(
        ":)", ":-)", ":(", ":-(", ";)", ";-)", ":D", ":-D", ":P", ":-P", ":O", ":-O", ":/", ":-/", ":|", ":-|", ":'(", ":*",
        "XD", "xD", ":3", ">:(", "B)", "8)", "O:)", "<3", "</3", "^_^", "-_-", "o_O", "O_o", "T_T", ">_<", "^^'", "=)", "=D", "=P", "=/",
        "\\o/", "o/", "\\o", ":v", ":^)", ":]", ":[", "(:", "):", "(;", ";(", ":>", ":<", "D:", "DX", "OwO", "UwU", ">:)", "}:)",
    )

    val kaomoji = listOf(
        "¯\\_(ツ)_/¯", "(╯°□°)╯︵ ┻━┻", "┬─┬ ノ( ゜-゜ノ)", "ಠ_ಠ", "( ͡° ͜ʖ ͡°)", "(づ｡◕‿‿◕｡)づ", "ʕ•ᴥ•ʔ", "(ง •̀_•́)ง", "(•_•)", "(⌐■_■)",
        "(＾▽＾)", "(*^‿^*)", "(≧▽≦)", "(｡•́︿•̀｡)", "(ノಠ益ಠ)ノ彡┻━┻", "(•‿•)", "ヽ(°〇°)ﾉ", "(^_−)☆", "(☞ﾟヮﾟ)☞", "☜(ﾟヮﾟ☜)",
        "(ᵔᴥᵔ)", "(◕‿◕✿)", "٩(◕‿◕)۶", "┏(＾0＾)┛", "(ʘ‿ʘ)", "(ಥ﹏ಥ)", "(T▽T)", "(；一_一)", "(￣▽￣)ゞ", "m(_ _)m",
    )

    private var cache: Map<EmojiCategory, List<String>>? = null

    /** The categories that can be drawn on this phone; [recent] fills the first one. */
    @Synchronized fun categories(context: Context, recent: List<String>, favorites: List<String> = emptyList(), custom: List<String> = emptyList()): Map<EmojiCategory, List<String>> {
        val built = cache ?: build(context).also { cache = it }
        return LinkedHashMap<EmojiCategory, List<String>>().apply {
            put(EmojiCategory.FAVORITES, favorites)
            put(EmojiCategory.RECENT, recent)
            putAll(built)
            // The emoticons the user added come first among the classic ones.
            if (custom.isNotEmpty()) put(EmojiCategory.CLASSIC, (custom + (built[EmojiCategory.CLASSIC] ?: emptyList())).distinct())
        }
    }

    private fun build(context: Context): Map<EmojiCategory, List<String>> {
        val paint = Paint()
        val byGroup = HashMap<EmojiCategory, MutableList<String>>()
        context.assets.open("emoji/groups.tsv").bufferedReader().useLines { lines ->
            for (line in lines) {
                val f = line.split('\t')
                val cat = if (f.size == 2) groups[f[0].toIntOrNull()] else null
                if (cat != null && paint.hasGlyph(f[1])) byGroup.getOrPut(cat) { ArrayList() } += f[1]
            }
        }
        val out = LinkedHashMap<EmojiCategory, List<String>>()
        for (cat in groups.values.sortedBy { it.ordinal }) out[cat] = byGroup[cat].orEmpty()
        out[EmojiCategory.CLASSIC] = classic
        out[EmojiCategory.KAOMOJI] = kaomoji
        return out.filterValues { it.isNotEmpty() }
    }

    /** The ones of [emoji] that this phone can draw. */
    fun drawable(emoji: List<String>): List<String> {
        val paint = Paint()
        return emoji.filter { paint.hasGlyph(it) }
    }

    private val tones = listOf(0x1F3FB, 0x1F3FC, 0x1F3FD, 0x1F3FE, 0x1F3FF).map { String(Character.toChars(it)) }

    /** The skin-tone variants of [emoji] that this phone can draw, or an empty list when it has none. */
    fun skinTones(emoji: String): List<String> {
        if (emoji.codePointCount(0, emoji.length) != 1) return emptyList()
        val paint = Paint()
        val variants = tones.map { emoji + it }.filter { paint.hasGlyph(it) }
        return if (variants.size == tones.size) listOf(emoji) + variants else emptyList()
    }
}
