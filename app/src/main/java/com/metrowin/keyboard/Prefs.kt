package com.metrowin.keyboard

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import com.metrowin.keyboard.calibration.Bias
import com.metrowin.keyboard.theme.Accents
import java.util.Locale

/** The keys of the settings; they are the same strings as in res/xml/prefs_*.xml. */
object K {
    const val LANGUAGES = "languages"
    const val CURRENT_LANGUAGE = "current_language"

    const val THEME_STYLE = "theme_style"
    const val THEME_MODE = "theme_mode"
    const val ACCENT_INDEX = "accent_index"
    const val CUSTOM_ACCENT = "custom_accent"          // ARGB int, 0 = off
    const val DYNAMIC_COLOR = "dynamic_color"
    const val IMAGE_BACKGROUND = "image_background"
    const val IMAGE_DIM = "image_dim"
    const val ADAPTIVE_COLOR = "adaptive_color"
    const val OLED_BLACK = "oled_black"
    const val LAUNCHER_SYNC = "launcher_sync"

    const val KEY_HEIGHT = "key_height"
    const val KEY_HEIGHT_LAND = "key_height_land"
    const val KEY_GAP = "key_gap"
    const val KEYBOARD_WIDTH = "keyboard_width"
    const val KEYBOARD_ALIGN = "keyboard_align"
    const val SPLIT_MODE = "split_mode"        // off, auto (a screen of 600 dp or more on its smaller side: tablets and unfolded foldables), on
    const val SPLIT_GAP = "split_gap"          // percent of the keyboard width left empty between the halves
    const val CALIB_ON = "calibration_on"
    const val CALIB_BIAS = "calibration_bias"           // learned touch correction, "" = none (see calibration/Calibrator.kt)
    const val CALIB_BIAS_LAND = "calibration_bias_land"
    const val CALIB_SIGMA = "calibration_sigma"         // spread of the taps in percent of a key, from the calibration
    const val SMART_CORRECT = "smart_correction"
    const val EMOJI_KEY = "emoji_key"
    const val SYMBOLS_EMOJI = "symbols_hold_emoji"
    const val SPACE_TASK = "space_task"
    const val MULTI_LANG = "multi_language"
    const val UPDATE_AUTO = "update_auto"
    const val UPDATE_LAST = "update_last_check"          // time of the last look for an update, ms
    const val UPDATE_RELEASE = "update_release"          // the newer release the last look found, as JSON, "" = none
    const val UPDATE_NEWEST = "update_newest"            // the highest version the last look saw published ("" = none)
    const val UPDATE_BLOCKED = "update_blocked"          // a newer version published without a keyboard file ("" = none)
    const val NUMBER_ROW = "number_row"
    const val KEY_HINTS = "key_hints"

    const val DOUBLE_SPACE = "double_space_period"
    const val LONG_PRESS_SYMBOLS = "long_press_symbols"
    const val LONG_PRESS_MS = "long_press_ms"
    const val AUTO_CAPS = "auto_caps"
    const val SPACE_STATS = "space_stats"               // off | speed | counts | both: the speed and the counts of what is typed, on the space bar
    const val SPACE_LANGS = "space_langs"               // the languages the suggestions come from, on the space bar
    const val STICK = "stick"                           // the precision pointing stick (replaces the space bar for moving the cursor)
    const val STICK_SIDE = "stick_side"                 // left | right
    const val STICK_SYNC = "stick_sync"                 // the stick has the accent colour of the keyboard
    const val STICK_COLOR = "stick_color"               // its own colour when it does not (ARGB int, 0 = not chosen yet)
    const val SPACE_CURSOR = "space_cursor"

    const val SOUND_MODE = "sound_mode"
    const val SOUND_VOLUME = "sound_volume"
    const val VIBRATION = "vibration"
    const val VIBRATION_INTENSITY = "vibration_intensity"

    const val SUGGESTIONS = "suggestions"
    const val SUGGEST_IGNORE_FLAG = "suggest_ignore_flag"
    const val SUGGEST_FADE = "suggest_fade"
    const val AUTOCORRECT = "autocorrect"
    const val NEXT_WORD = "next_word"
    const val SMART_EMOJI = "smart_emoji_search"
    const val PHRASES = "phrase_completion"
    const val BLOCK_OFFENSIVE = "block_offensive"
    const val CUSTOM_BLOCKED = "custom_blocked"
    const val LEARN = "learn_personal"
    const val SWIPE = "swipe_typing"

    const val CLIPBOARD = "clipboard"
    const val CLIPBOARD_MAX = "clipboard_max"
    const val CLIPBOARD_IMAGES = "clipboard_images"

    const val GIF_SOURCE = "gif_source"
    const val GIF_API_KEY = "gif_api_key"
    const val GIF_FOLDER = "gif_folder"
    const val GIF_CUSTOM_URL = "gif_custom_url"
    const val GIF_CUSTOM_LIST = "gif_custom_list"
    const val GIF_CUSTOM_PREVIEW = "gif_custom_preview"
    const val GIF_CUSTOM_FULL = "gif_custom_full"
    const val GIF_LINK_FALLBACK = "gif_link_fallback"
    const val GIF_RATING = "gif_rating"

    const val VOICE_CONTINUOUS = "voice_continuous"
    const val VOICE_OFFLINE = "voice_offline"

    const val EMOJI_RECENT = "emoji_recent"
    const val SOUND_FILE = "sound_file_set"
    const val BG_IMAGE_SET = "bg_image_set"
    const val QUICK_TOOL = "quick_tool"                 // a tool code, or "none": no quick button on the bar
    const val JA_CONVERT = "ja_convert"                 // Japanese: kanji conversion from the dictionary (off: only kana)
    const val MIC_BUTTON = "mic_button"                 // the microphone always at the far left of the bar, as on Windows Phone 10
    const val VOICE_STOP = "voice_stop"                 // what ends dictation: space_backspace, any (any key), never
    const val MORE_SUGGESTIONS = "more_suggestions"     // up to ten suggestions: swipe the bar sideways for the ones after the first three
    const val TURNSTILE = "turnstile"                   // the keyboard swings in like a Windows Phone turnstile
    const val SETTINGS_ANIM = "settings_anim"           // the screens of the settings turn like Windows Phone pages
    const val LANGUAGE_KEY = "language_key"
    const val KEY_PREVIEW = "key_preview"
    const val BOTTOM_PADDING = "bottom_padding"
    const val ONBOARDING_DONE = "onboarding_done"
    const val TUTORIAL_SEEN = "tutorial_seen_version"
    const val TRANSLATE_PROVIDER = "translate_provider"
    const val TRANSLATE_KEY = "translate_key"
    const val TRANSLATE_URL = "translate_url"
    const val TRANSLATE_SOURCE = "translate_source"
    const val TRANSLATE_TARGET = "translate_target"
    const val PICTURE_ACCENT = "picture_accent"
    const val USE_PICTURE_ACCENT = "use_picture_accent"

    const val DOUBLE_SPACE_CHAR = "double_space_char"
    const val AUTO_CAPS_MARKS = "auto_caps_marks"
    const val SNIPPETS = "snippets"
    const val CUSTOM_EMOTICONS = "custom_emoticons"
    const val ACTION_ROW = "action_row"
    const val ONE_HAND = "one_hand"
    const val ARRANGEMENT = "letter_arrangement"
    const val BOTTOM_SWAP = "bottom_swap"
    const val PREVIEW_DIGITS = "key_preview_digits"
    const val SEPARATE_LAND = "separate_land"
    const val KEYBOARD_WIDTH_LAND = "keyboard_width_land"
    const val NUMBER_ROW_LAND = "number_row_land"
    const val KEY_GAP_LAND = "key_gap_land"
    const val KEY_TEXT_SCALE = "key_text_scale"
    const val HIGH_CONTRAST = "high_contrast"
    const val DARK_FROM = "theme_dark_from"
    const val DARK_TO = "theme_dark_to"
    const val TOUCH_MIN_MS = "touch_min_ms"
    const val HAPTIC_PER_KEY = "haptic_per_key"
    const val BAR_SIZE = "bar_size"
    const val INCOGNITO = "incognito"
    const val CLIP_EXPIRE_H = "clip_expire_hours"
    const val CLIP_OTP_SECONDS = "clip_otp_seconds"
    const val VOICE_COMMANDS = "voice_commands"
    const val VOICE_PUNCT = "voice_punct"
    const val TRANSLATE_LIVE = "translate_live"
    const val TRANSLATE_HISTORY = "translate_history"
    const val TRANSLATE_RECENT = "translate_recent"
    const val GIF_FAVORITES = "gif_favorites"
    const val GIF_RECENT = "gif_recent"
    const val EMOJI_COUNTS = "emoji_counts"
    const val EMOJI_FAVORITES = "emoji_favorites"
    const val STATS_ON = "stats_on"
    const val STATS = "stats_data"
    const val CONTACTS_SUGGEST = "contacts_suggest"
    const val BACKUP_AUTO = "backup_auto"
    const val BACKUP_FOLDER = "backup_folder"
    const val APP_RULES = "app_rules"
    const val PROPER_WORDS = "proper_words"
    const val TYPING_TESTS = "typing_tests"
    const val CALIB_LAST = "calibration_last"
    const val CALIB_LIVE_ON = "calibration_live"        // keep calibrating while typing (see calibration/LiveCalibrator.kt)
    const val CALIB_LIVE = "calibration_live_state"      // what that learned: numbers only, "" = nothing yet
    const val CALIB_LIVE_LAND = "calibration_live_state_land"
}

/** Typed access to the settings, with the defaults in one place. */
class Prefs(context: Context) {
    val sp: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    private fun b(k: String, d: Boolean) = sp.getBoolean(k, d)
    private fun i(k: String, d: Int) = sp.getInt(k, d)
    private fun s(k: String, d: String) = sp.getString(k, d) ?: d

    /** Active languages in the order of the globe key; the language of the phone the first time. */
    var languages: List<String>
        get() = sp.getString(K.LANGUAGES, null)?.split(',')?.filter { it.isNotBlank() }?.ifEmpty { null } ?: listOf(Locale.getDefault().language.lowercase())
        set(v) { sp.edit().putString(K.LANGUAGES, v.joinToString(",")).apply() }

    var currentLanguage: String?
        get() = sp.getString(K.CURRENT_LANGUAGE, null)
        set(v) { sp.edit().putString(K.CURRENT_LANGUAGE, v).apply() }

    val themeStyle get() = s(K.THEME_STYLE, "classic")
    val themeMode get() = s(K.THEME_MODE, "system")
    val accentIndex get() = i(K.ACCENT_INDEX, Accents.DEFAULT_INDEX).coerceIn(0, Accents.metro.size - 1)
    val customAccent get() = i(K.CUSTOM_ACCENT, 0)
    val dynamicColor get() = b(K.DYNAMIC_COLOR, true)
    val imageBackground get() = b(K.IMAGE_BACKGROUND, false)
    val imageDim get() = i(K.IMAGE_DIM, 55)
    val adaptiveColor get() = b(K.ADAPTIVE_COLOR, false)
    val oledBlack get() = b(K.OLED_BLACK, false)
    val usePictureAccent get() = b(K.USE_PICTURE_ACCENT, true)
    val pictureAccent get() = i(K.PICTURE_ACCENT, 0)
    val launcherSync get() = b(K.LAUNCHER_SYNC, true)

    val keyHeight get() = i(K.KEY_HEIGHT, 100)
    val keyHeightLand get() = i(K.KEY_HEIGHT_LAND, 100)
    val keyGap get() = i(K.KEY_GAP, 3)
    val keyboardWidth get() = i(K.KEYBOARD_WIDTH, 100)
    val keyboardAlign get() = s(K.KEYBOARD_ALIGN, "center")
    val splitMode get() = s(K.SPLIT_MODE, "auto")
    val splitGap get() = i(K.SPLIT_GAP, 24).coerceIn(10, 40)
    fun calibBias(land: Boolean) = if (b(K.CALIB_ON, true)) Bias.decode(s(if (land) K.CALIB_BIAS_LAND else K.CALIB_BIAS, "")) else null
    val calibOn get() = b(K.CALIB_ON, true)
    val calibLive get() = b(K.CALIB_LIVE_ON, true)
    val calibSigma get() = i(K.CALIB_SIGMA, 40).coerceIn(15, 90) / 100f
    val smartCorrect get() = b(K.SMART_CORRECT, true)
    val emojiKey get() = b(K.EMOJI_KEY, true)
    val symbolsHoldEmoji get() = b(K.SYMBOLS_EMOJI, true)
    val spaceTask get() = b(K.SPACE_TASK, true)
    val multiLanguage get() = b(K.MULTI_LANG, true)
    val updateAuto get() = b(K.UPDATE_AUTO, true)
    var updateLast: Long
        get() = sp.getLong(K.UPDATE_LAST, 0L)
        set(v) { sp.edit().putLong(K.UPDATE_LAST, v).apply() }
    var updateRelease: String
        get() = s(K.UPDATE_RELEASE, "")
        set(v) { putString(K.UPDATE_RELEASE, v) }
    var updateNewest: String
        get() = s(K.UPDATE_NEWEST, "")
        set(v) { putString(K.UPDATE_NEWEST, v) }
    var updateBlocked: String
        get() = s(K.UPDATE_BLOCKED, "")
        set(v) { putString(K.UPDATE_BLOCKED, v) }
    val numberRow get() = b(K.NUMBER_ROW, false)
    val quickTool get() = s(K.QUICK_TOOL, "clipboard")
    val japaneseConvert get() = b(K.JA_CONVERT, true)
    val micButton get() = b(K.MIC_BUTTON, false)
    val voiceStop get() = s(K.VOICE_STOP, "space_backspace")
    val moreSuggestions get() = b(K.MORE_SUGGESTIONS, true)
    val turnstile get() = b(K.TURNSTILE, false)
    val settingsAnimations get() = b(K.SETTINGS_ANIM, true)
    val languageKey get() = b(K.LANGUAGE_KEY, true)
    val keyPreview get() = b(K.KEY_PREVIEW, true)
    val bottomPadding get() = i(K.BOTTOM_PADDING, 0)
    val onboardingDone get() = b(K.ONBOARDING_DONE, false)
    var tutorialSeen: Int
        get() = i(K.TUTORIAL_SEEN, 0)
        set(v) { sp.edit().putInt(K.TUTORIAL_SEEN, v).apply() }
    val translateProvider get() = s(K.TRANSLATE_PROVIDER, "google")
    val translateKey get() = s(K.TRANSLATE_KEY, "").trim()
    val translateUrl get() = s(K.TRANSLATE_URL, "").trim()
    var translateSource: String
        get() = s(K.TRANSLATE_SOURCE, "auto")
        set(v) { putString(K.TRANSLATE_SOURCE, v) }
    var translateTarget: String
        get() = sp.getString(K.TRANSLATE_TARGET, null) ?: (languages.map { it.substringBefore('-') }.firstOrNull { it != java.util.Locale.getDefault().language } ?: "en")
        set(v) { putString(K.TRANSLATE_TARGET, v) }
    val keyHints get() = b(K.KEY_HINTS, true)

    val doubleSpace get() = b(K.DOUBLE_SPACE, true)
    val longPressSymbols get() = b(K.LONG_PRESS_SYMBOLS, true)
    val longPressMs get() = i(K.LONG_PRESS_MS, 200)
    val autoCaps get() = b(K.AUTO_CAPS, true)
    val spaceCursor get() = b(K.SPACE_CURSOR, true)
    val spaceStats get() = s(K.SPACE_STATS, "off")
    val spaceLangs get() = b(K.SPACE_LANGS, true)
    val stick get() = b(K.STICK, true)
    val stickSide get() = s(K.STICK_SIDE, "left")
    val stickSync get() = b(K.STICK_SYNC, true)
    val stickColor get() = i(K.STICK_COLOR, 0)

    val soundMode get() = s(K.SOUND_MODE, "metro")
    val soundVolume get() = i(K.SOUND_VOLUME, 60)
    val vibration get() = b(K.VIBRATION, true)
    val vibrationIntensity get() = i(K.VIBRATION_INTENSITY, 50)

    val suggestions get() = b(K.SUGGESTIONS, true)
    /** Words on the bar even where an app asks for "no suggestions" (it is a request about corrections, which stay off there). */
    val suggestFade get() = b(K.SUGGEST_FADE, true)
    val suggestIgnoreFlag get() = b(K.SUGGEST_IGNORE_FLAG, true)
    val autocorrect get() = b(K.AUTOCORRECT, true)
    val nextWord get() = b(K.NEXT_WORD, true)
    val smartEmoji get() = b(K.SMART_EMOJI, true)
    val phrases get() = b(K.PHRASES, true)
    val blockOffensive get() = b(K.BLOCK_OFFENSIVE, true)
    val customBlocked get() = s(K.CUSTOM_BLOCKED, "")
    val learn get() = b(K.LEARN, true)
    val swipe get() = b(K.SWIPE, true)

    val clipboard get() = b(K.CLIPBOARD, true)
    val clipboardMax get() = i(K.CLIPBOARD_MAX, 20).coerceIn(1, 500)
    val clipboardImages get() = b(K.CLIPBOARD_IMAGES, true)

    val gifSource get() = s(K.GIF_SOURCE, "giphy")
    val gifApiKey get() = s(K.GIF_API_KEY, "").trim()
    val gifFolder get() = s(K.GIF_FOLDER, "")
    val gifCustomUrl get() = s(K.GIF_CUSTOM_URL, "").trim()
    val gifCustomList get() = s(K.GIF_CUSTOM_LIST, "data").trim()
    val gifCustomPreview get() = s(K.GIF_CUSTOM_PREVIEW, "images.fixed_width_small.url").trim()
    val gifCustomFull get() = s(K.GIF_CUSTOM_FULL, "images.original.url").trim()
    val gifLinkFallback get() = b(K.GIF_LINK_FALLBACK, true)
    val gifRating get() = s(K.GIF_RATING, "pg-13")

    val voiceContinuous get() = b(K.VOICE_CONTINUOUS, true)
    val voiceOffline get() = b(K.VOICE_OFFLINE, false)

    var emojiRecent: List<String>
        get() = sp.getString(K.EMOJI_RECENT, "")!!.split('\u001F').filter { it.isNotEmpty() }
        set(v) { sp.edit().putString(K.EMOJI_RECENT, v.joinToString("\u001F")).apply() }

    val doubleSpaceChar get() = s(K.DOUBLE_SPACE_CHAR, ".")
    val autoCapsMarks get() = s(K.AUTO_CAPS_MARKS, ".!?")
    val snippets get() = s(K.SNIPPETS, "")
    val customEmoticons get() = s(K.CUSTOM_EMOTICONS, "")
    val actionRow get() = s(K.ACTION_ROW, "auto")
    var oneHand: String
        get() = s(K.ONE_HAND, "off")
        set(v) { putString(K.ONE_HAND, v) }
    val arrangement get() = s(K.ARRANGEMENT, "native")
    val bottomSwap get() = b(K.BOTTOM_SWAP, false)
    val previewDigits get() = b(K.PREVIEW_DIGITS, true)
    val separateLand get() = b(K.SEPARATE_LAND, false)
    val keyboardWidthLand get() = i(K.KEYBOARD_WIDTH_LAND, 100)
    val numberRowLand get() = b(K.NUMBER_ROW_LAND, false)
    val keyGapLand get() = i(K.KEY_GAP_LAND, 3)
    val keyTextScale get() = i(K.KEY_TEXT_SCALE, 100)
    val highContrast get() = b(K.HIGH_CONTRAST, false)
    val darkFrom get() = i(K.DARK_FROM, 20)
    val darkTo get() = i(K.DARK_TO, 7)
    val touchMinMs get() = i(K.TOUCH_MIN_MS, 0)
    val hapticPerKey get() = b(K.HAPTIC_PER_KEY, true)
    val barSize get() = s(K.BAR_SIZE, "normal")
    var incognito: Boolean
        get() = b(K.INCOGNITO, false)
        set(v) { putBoolean(K.INCOGNITO, v) }
    val clipExpireHours get() = s(K.CLIP_EXPIRE_H, "0").toIntOrNull() ?: 0
    val clipOtpSeconds get() = i(K.CLIP_OTP_SECONDS, 60)
    val voiceCommands get() = b(K.VOICE_COMMANDS, true)
    val voicePunct get() = b(K.VOICE_PUNCT, false)
    val translateLive get() = b(K.TRANSLATE_LIVE, false)
    val statsOn get() = b(K.STATS_ON, false)
    val contactsSuggest get() = b(K.CONTACTS_SUGGEST, false)
    val backupAuto get() = s(K.BACKUP_AUTO, "off")
    val backupFolder get() = s(K.BACKUP_FOLDER, "")
    var appRules: String
        get() = s(K.APP_RULES, "{}")
        set(v) { putString(K.APP_RULES, v) }
    var properWords: String
        get() = s(K.PROPER_WORDS, "")
        set(v) { putString(K.PROPER_WORDS, v) }
    var calibLast: Long
        get() = sp.getLong(K.CALIB_LAST, 0L)
        set(v) { sp.edit().putLong(K.CALIB_LAST, v).apply() }

    fun string(k: String, d: String = "") = s(k, d)

    fun putString(k: String, v: String) = sp.edit().putString(k, v).apply()
    fun putInt(k: String, v: Int) = sp.edit().putInt(k, v).apply()
    fun putBoolean(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()
}
