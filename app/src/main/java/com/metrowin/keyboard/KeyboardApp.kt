package com.metrowin.keyboard

import android.app.Application
import android.content.Context
import com.metrowin.keyboard.clipboard.ClipboardStore
import com.metrowin.keyboard.engine.LanguageEngine
import com.metrowin.keyboard.layout.LayoutRegistry
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** The things the input method, the settings and the services share. Created once with the process. */
class KeyboardApp : Application() {
    val prefs by lazy { Prefs(this) }
    val rules by lazy { AppRules(prefs) }
    val profiles by lazy { Profiles(prefs, File(filesDir, "profiles.json")) }
    val stats by lazy { Stats(prefs) }
    val layouts by lazy { LayoutRegistry(this) }
    val clipboard by lazy { ClipboardStore(File(filesDir, "clipboard"), { prefs.clipboardMax }, expireHours = { prefs.clipExpireHours }, writer = { clipWriter.execute(it) }) }
    private val clipWriter = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "clip-writer").apply { isDaemon = true } }
    private val engines = ConcurrentHashMap<String, LanguageEngine>()

    override fun onCreate() {
        super.onCreate()
        runCatching { com.metrowin.keyboard.update.UpdateScheduler.sync(this) }
        runCatching { com.metrowin.keyboard.backup.AutoBackup.sync(this) }
    }

    /** The engine of [id], loading its dictionary on first use. Call from a background thread: a big dictionary takes a moment. */
    fun engine(id: String): LanguageEngine = engines.getOrPut(id) {
        LanguageEngine.load(this, layouts.get(id) ?: layouts.fallback(), prefs.customBlocked)
    }

    fun cachedEngine(id: String): LanguageEngine? = engines[id]

    /** Forget loaded engines (after a dictionary import or a change of the blocked words); they are rebuilt on next use. */
    fun reloadEngines() { engines.values.forEach { it.save() }; engines.clear() }

    fun saveAll() { engines.values.forEach { it.save() }; ja.flush(); stats.save() }

    /** Japanese conversion: the dictionaries, and what the user chose. */
    val ja by lazy { com.metrowin.keyboard.engine.JaEngine(this) }

    fun clearLearned() {
        engines.values.forEach { it.user.clear() }
        ja.clearHistory()
        File(filesDir, "user").listFiles()?.forEach { it.delete() }
    }

    companion object {
        fun of(c: Context) = c.applicationContext as KeyboardApp
    }
}
