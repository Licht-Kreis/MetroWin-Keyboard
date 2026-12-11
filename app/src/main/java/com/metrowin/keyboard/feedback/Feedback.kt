package com.metrowin.keyboard.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.metrowin.keyboard.Prefs
import com.metrowin.keyboard.layout.KeyType
import java.io.File

/**
 * Sound and vibration for a key press, from the settings: the synthesised click, Android's own, the user's own files, or nothing.
 * The user's own sounds can be one file for every key, or a file for each group of keys ([SoundSlot]); a group without a file
 * of its own uses the one-for-all file, and then the built-in click, so partly customised sets work.
 */
class Feedback(private val context: Context, private val prefs: Prefs) {
    private var pool: SoundPool? = null
    private val ticks = HashMap<SoundSynth.Tick, Int>()
    private val custom = HashMap<SoundSlot, Int>()
    // One effect per strength, made once: a key press must not build an object to vibrate.
    private val effects = HashMap<Int, VibrationEffect>()
    private val pulses = HashMap<Int, VibrationEffect>()
    private var loadedMode = ""
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31)
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    else @Suppress("DEPRECATION") context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    /** The one sound for every key (what this setting was before each group of keys could have its own). */
    fun customSoundFile() = File(context.filesDir, "custom_sound")

    fun customSoundFile(slot: SoundSlot) = File(context.filesDir, slot.fileName)

    /** The file that sounds for [slot]: its own, else the one for every key, else none. */
    private fun fileFor(slot: SoundSlot): File? = customSoundFile(slot).takeIf { it.exists() } ?: customSoundFile().takeIf { it.exists() }

    private fun customStamp(): String =
        (listOf(customSoundFile()) + SoundSlot.entries.map { customSoundFile(it) }).joinToString("|") { it.lastModified().toString() }

    /** Loads what the current settings need; cheap to call again when a setting changed. */
    fun prepare() {
        val mode = prefs.soundMode
        val signature = mode + (if (mode == "custom") customStamp() else "")
        if (signature == loadedMode) return
        release()
        loadedMode = signature
        if (mode != "metro" && mode != "custom") return
        // Fast typing overlaps clicks, and a file of the user's can be longer than the built-in tick.
        val sp = SoundPool.Builder().setMaxStreams(6)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .build()
        pool = sp
        // The built-in clicks are always loaded: they are the sound, or what a slot without a file of the user's falls back to.
        for (t in SoundSynth.Tick.entries) {
            val f = File(context.cacheDir, "tick_${t.name.lowercase()}.wav")
            if (!f.exists()) f.writeBytes(SoundSynth.wav(SoundSynth.pcm(t)))
            ticks[t] = sp.load(f.absolutePath, 1)
        }
        if (mode == "custom") {
            // Slots that share a file share one loaded sound.
            val byFile = HashMap<String, Int>()
            for (slot in SoundSlot.entries) {
                val f = fileFor(slot) ?: continue
                custom[slot] = byFile.getOrPut(f.absolutePath) { sp.load(f.absolutePath, 1) }
            }
        }
    }

    fun press(type: KeyType) {
        sound(type)
        vibrate(type)
    }

    private fun sound(type: KeyType) {
        val volume = (prefs.soundVolume / 100f).coerceIn(0f, 1f)
        when (prefs.soundMode) {
            "off" -> {}
            "system" -> audio.playSoundEffect(when (type) {
                KeyType.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                KeyType.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
                KeyType.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }, volume)
            else -> {
                val slot = SoundSlot.of(type)
                val id = custom[slot] ?: ticks[slot.tick]
                if (id != null) pool?.play(id, volume, volume, 1, 0, 1f)
            }
        }
    }

    private fun vibrate(type: KeyType) {
        if (!prefs.vibration) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        // Letters are light, delete and space medium, enter and shift strong (the user can turn the difference off).
        val kind = if (!prefs.hapticPerKey) 1.0 else when (type) { KeyType.CHAR -> 0.7; KeyType.BACKSPACE, KeyType.SPACE -> 1.0; else -> 1.4 }
        val strength = (prefs.vibrationIntensity * kind).toInt().coerceIn(1, 100)
        // 0-100 % of the strongest vibration the motor can do; a motor without amplitude control gets a longer or shorter tick instead.
        if (v.hasAmplitudeControl()) {
            v.vibrate(effects.getOrPut(strength) { VibrationEffect.createOneShot(14, (strength * 255 / 100).coerceIn(1, 255)) })
        } else {
            v.vibrate(effects.getOrPut(-strength) { VibrationEffect.createOneShot((6 + strength * 24L / 100), VibrationEffect.DEFAULT_AMPLITUDE) })
        }
    }

    /**
     * One pulse of a vibration that changes as it goes (the pointing stick, the strip of suggestions): [strength] is 0..1 of what the
     * motor can do, scaled by the strength the user chose for the keys, and [ms] is how long it lasts. A motor that cannot change its
     * strength gets a shorter or longer tick instead, and nothing for the faintest ones.
     */
    fun pulse(strength: Float, ms: Int) {
        if (!prefs.vibration) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val s = strength.coerceIn(0f, 1f)
        if (v.hasAmplitudeControl()) {
            val scale = 0.45f + 0.55f * (prefs.vibrationIntensity / 100f).coerceIn(0f, 1f)
            // 24 steps are enough to feel, and a few hundred effects are not built over a long pull.
            val amp = ((s * scale * 24f).toInt().coerceIn(1, 24) * 255 / 24)
            v.vibrate(pulses.getOrPut(amp * 1000 + ms) { VibrationEffect.createOneShot(ms.toLong(), amp) })
        } else if (s > 0.15f) {
            v.vibrate(pulses.getOrPut(-(ms + (s * 20f).toInt())) { VibrationEffect.createOneShot(4L + (s * 22f).toLong(), VibrationEffect.DEFAULT_AMPLITUDE) })
        }
    }

    fun release() {
        pool?.release(); pool = null; ticks.clear(); custom.clear(); loadedMode = ""
    }
}
