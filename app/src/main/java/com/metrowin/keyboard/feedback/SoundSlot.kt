package com.metrowin.keyboard.feedback

import com.metrowin.keyboard.layout.KeyType

/**
 * The groups of keys that can each have a sound of their own. A slot with no file of its own plays the "one sound for every key"
 * file if there is one, and the built-in click otherwise, so a user can replace just the space bar and leave the rest alone.
 */
enum class SoundSlot(val code: String, internal val tick: SoundSynth.Tick) {
    KEY("key", SoundSynth.Tick.KEY),
    SPACE("space", SoundSynth.Tick.SPACE),
    DELETE("delete", SoundSynth.Tick.DELETE),
    ENTER("enter", SoundSynth.Tick.ENTER),
    MODIFIER("modifier", SoundSynth.Tick.SPECIAL);

    /** Name of the file, in the app's private storage, that holds the user's sound for this slot. */
    val fileName get() = "custom_sound_$code"

    companion object {
        /** Letters, digits and symbols; space; backspace; enter; and shift, the symbol pages, emoji and language keys. */
        fun of(type: KeyType): SoundSlot = when (type) {
            KeyType.CHAR -> KEY
            KeyType.SPACE -> SPACE
            KeyType.BACKSPACE -> DELETE
            KeyType.ENTER -> ENTER
            KeyType.SHIFT, KeyType.SYMBOLS, KeyType.SYMBOLS_PAGE, KeyType.EMOJI, KeyType.LANGUAGE -> MODIFIER
        }

        fun from(code: String?): SoundSlot? = entries.firstOrNull { it.code == code }
    }
}
