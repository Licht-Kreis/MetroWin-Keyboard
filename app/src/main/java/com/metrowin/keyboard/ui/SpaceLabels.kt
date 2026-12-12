package com.metrowin.keyboard.ui

/** A language of the keyboard as it can be written on the space bar: [name] in full and [code] short (EN, IT). */
data class SpaceLanguage(val name: String, val code: String)

/** What is written on the space bar about the text being typed in this field: [wpm] is null while there is too little to tell. */
data class SpaceStats(val words: Int, val letters: Int, val wpm: Int?)

/** The languages on the space bar: the one of the keys, and the others the suggestions also come from, as in "English / Español". */
class LanguageLabel(val current: String, val others: List<String>) {
    fun text(): String = (listOf(current) + others).joinToString(SEPARATOR)

    companion object { const val SEPARATOR = " / " }
}

/** What the space bar writes, and how it makes it fit: the full text if there is room, shorter forms when there is not. No Android in here. */
object SpaceLabels {
    /** The label from the longest form to the shortest: all the names, then the codes, then only the language of the keys. */
    fun languageVariants(current: SpaceLanguage, others: List<SpaceLanguage>): List<LanguageLabel> {
        if (others.isEmpty()) return listOf(LanguageLabel(current.name, emptyList()))
        return listOf(
            LanguageLabel(current.name, others.map { it.name }),
            LanguageLabel(current.code, others.map { it.code }),
            LanguageLabel(current.name, emptyList()),
        )
    }

    /**
     * Which of [variants] (longest first) to write in [maxWidth], and at what size (1 is full): the first one that fits when shrunk by no
     * more than to [minScale]; when none does, the shortest, as small as [minScale].
     */
    fun <T> pick(variants: List<T>, maxWidth: Float, minScale: Float, width: (T) -> Float): Pair<T, Float> {
        for (v in variants) {
            val w = width(v)
            if (w <= maxWidth) return v to 1f
            if (maxWidth / w >= minScale) return v to maxWidth / w
        }
        val last = variants.last()
        val w = width(last)
        return last to (if (w <= 0f) 1f else (maxWidth / w).coerceIn(minScale, 1f))
    }

    /**
     * The line of numbers for a space bar. [counts] and [speed] are the long and the short form of each (null when not wanted); in the one
     * bar they come on one line, in a split keyboard each half has its own (see [forHalf]). Longest first.
     */
    fun statVariants(counts: Pair<String, String>?, speed: Pair<String, String>?): List<String> {
        if (counts == null && speed == null) return emptyList()
        if (counts == null) return listOf(speed!!.first, speed.second)
        if (speed == null) return listOf(counts.first, counts.second)
        val dot = "  ·  "
        return listOf(counts.first + dot + speed.first, counts.second + dot + speed.second, speed.second)
    }

    /** Which statistics a space bar shows: all of them on the one bar, the counts on the left half and the speed on the right half of a split one. */
    enum class Show { ALL, COUNTS, SPEED }

    fun forHalf(split: Boolean, rightHalf: Boolean): Show = if (!split) Show.ALL else if (rightHalf) Show.SPEED else Show.COUNTS
}
