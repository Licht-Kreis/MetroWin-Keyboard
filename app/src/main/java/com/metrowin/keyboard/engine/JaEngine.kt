package com.metrowin.keyboard.engine

import android.content.Context
import android.util.Log
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.channels.FileChannel

/**
 * The Japanese conversion as the keyboard uses it: the main dictionary (the one in the app's assets, or a file the user imported in
 * its place), the packs and text dictionaries the user added and chose to use, and what the user chose before, all behind [convert].
 * Loading takes a moment the first time (the dictionary is unpacked from the app), so it is done on a thread of its own and [convert]
 * says nothing until it is ready.
 *
 * Where things are: the main dictionary in `jacore/` (not part of a backup: it can be made again), what the user added in `jadict/` (part of
 * a backup), what was chosen in `user/ja-history.tsv` (with the other things the keyboard learns, so that clearing those clears it).
 */
class JaEngine(private val context: Context) {
    enum class State { IDLE, LOADING, READY, MISSING }

    /** A dictionary the user added: [kind] is "text" or "pack". */
    class Entry(val id: String, val kind: String, val name: String, val enabled: Boolean, val words: Int)

    class Imported(val kind: String, val name: String, val words: Int)

    @Volatile var state = State.IDLE
        private set
    @Volatile private var converter: JaConverter? = null
    @Volatile var coreWords = 0
        private set
    val history = JaHistory()

    private var core: JaDictionary? = null
    private val packs = HashMap<String, JaDictionary>()
    private val texts = HashMap<String, JaTextWords>()
    private val waiting = ArrayList<() -> Unit>()
    private var unsaved = 0

    private val dictDir get() = File(context.filesDir, "jadict")
    private val coreDir get() = File(context.filesDir, "jacore")
    private val historyFile get() = File(File(context.filesDir, "user"), "ja-history.tsv")
    private val registryFile get() = File(dictDir, "registry.tsv")

    val isReady get() = state == State.READY

    /** Starts loading if it has not started; [onReady] is called (on the loading thread) when it is done, if it was not already. */
    @Synchronized
    fun start(onReady: (() -> Unit)? = null) {
        when (state) {
            State.READY -> return
            State.MISSING -> return
            State.LOADING -> { if (onReady != null) waiting += onReady; return }
            State.IDLE -> {}
        }
        state = State.LOADING
        if (onReady != null) waiting += onReady
        Thread({ load() }, "ja-engine").start()
    }

    private fun load() {
        try {
            if (historyFile.exists()) history.load(historyFile.readText())
            val main = openCore()
            if (main == null) { state = State.MISSING } else { core = main; coreWords = main.wordCount; rebuild() }
        } catch (e: Exception) {
            Log.w("MetroWin", "Japanese dictionary not loaded", e)
            state = State.MISSING
        }
        val callbacks = synchronized(this) { waiting.toList().also { waiting.clear() } }
        callbacks.forEach { runCatching { it() } }
    }

    /** The conversions of [reading], or null while the dictionary is not there (not loaded yet, or not installed). */
    fun convert(reading: String, limit: Int): List<JaCandidate>? = converter?.convert(reading, limit)

    // ---- the main dictionary -------------------------------------------------------------------------------------------------

    private fun hasBundled() = runCatching { context.assets.open(ASSET).close(); true }.getOrDefault(false)

    /** Changes whenever the app is installed or updated (so that the dictionary of the app is unpacked again then). */
    private fun versionStamp(): String = "asset:" + runCatching { File(context.applicationInfo.sourceDir).lastModified() }.getOrDefault(0L)

    private fun openCore(): JaDictionary? {
        val file = File(coreDir, "core.mwj")
        val stamp = File(coreDir, "core.stamp")
        val have = if (stamp.exists()) stamp.readText() else ""
        val bundled = hasBundled()
        // The one in the app is unpacked on first use and again when the app has been updated; one the user imported is left alone.
        if (bundled && have != "imported" && (!file.exists() || have != versionStamp())) {
            coreDir.mkdirs()
            val tmp = File(coreDir, "core.tmp")
            context.assets.open(ASSET).use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 16) } }
            file.delete()
            if (!tmp.renameTo(file)) return null
            stamp.writeText(versionStamp())
        }
        if (!file.exists()) return null
        val dict = runCatching { map(file) }.getOrNull()
        if (dict == null || !dict.hasMatrix) { Log.w("MetroWin", "the Japanese dictionary file is not usable"); return null }
        return dict
    }

    private fun map(file: File): JaDictionary = RandomAccessFile(file, "r").use { f -> JaDictionary(f.channel.map(FileChannel.MapMode.READ_ONLY, 0, f.length())) }

    /** Whether the dictionary in use is one the user imported (and not the one of the app). */
    fun coreIsImported() = File(coreDir, "core.stamp").let { it.exists() && it.readText() == "imported" }

    /** Goes back to the dictionary of the app (the next start unpacks it again), if there is one. */
    fun resetCore() {
        File(coreDir, "core.stamp").delete(); File(coreDir, "core.mwj").delete()
    }

    // ---- what the user added -------------------------------------------------------------------------------------------------

    /** The dictionaries the user added. Not locked: the settings screen asks for it while a big file is being read. */
    fun entries(): List<Entry> {
        val f = registryFile
        if (!f.exists()) return emptyList()
        return runCatching { f.readLines() }.getOrDefault(emptyList()).mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 5) null else Entry(p[0], p[1], p[2], p[3] == "1", p[4].toIntOrNull() ?: 0)
        }
    }

    /** Written whole and then put in place, so that a reader never sees half of it. */
    private fun saveEntries(list: List<Entry>) {
        dictDir.mkdirs()
        val tmp = File(dictDir, "registry.tmp")
        tmp.writeText(list.joinToString("\n") { "${it.id}\t${it.kind}\t${it.name.replace('\t', ' ')}\t${if (it.enabled) 1 else 0}\t${it.words}" })
        if (!tmp.renameTo(registryFile)) { registryFile.delete(); tmp.renameTo(registryFile) }
    }

    /**
     * Adds what [input] holds: a dictionary file made by tools/ja/build_dictionary.py (a pack of words, or a whole dictionary that
     * replaces the main one), or a text dictionary in SKK, Mozc or user dictionary form. Returns null if it is none of these or has no words.
     * Reads the whole file: call it off the main thread. Only the last, quick step takes the lock.
     */
    fun import(name: String, input: InputStream): Imported? {
        dictDir.mkdirs()
        val tmp = File(dictDir, "import-" + System.nanoTime() + ".tmp")
        tmp.outputStream().use { input.copyTo(it, 1 shl 16) }
        try {
            val head = ByteArray(4)
            val n = tmp.inputStream().use { it.read(head) }
            val id = System.currentTimeMillis().toString(36)
            if (n == 4 && String(head, Charsets.ISO_8859_1) == "MWJ1") {
                val dict = runCatching { map(tmp) }.getOrNull() ?: return null
                if (dict.wordCount == 0) return null
                if (dict.hasMatrix) {
                    coreDir.mkdirs()
                    synchronized(this) {
                        val target = File(coreDir, "core.mwj")
                        target.delete()
                        tmp.copyTo(target, overwrite = true)
                        File(coreDir, "core.stamp").writeText("imported")
                        reload(reopenCore = true)
                    }
                    return Imported("core", name, dict.wordCount)
                }
                File(dictDir, "packs").mkdirs()
                val target = File(File(dictDir, "packs"), "$id.mwj")
                tmp.copyTo(target, overwrite = true)
                synchronized(this) {
                    saveEntries(entries() + Entry(id, "pack", name, true, dict.wordCount))
                    reload()
                }
                return Imported("pack", name, dict.wordCount)
            }
            val parsed = JaFormats.parse(tmp.readText())
            if (parsed.words.isEmpty()) return null
            File(dictDir, "text").mkdirs()
            File(File(dictDir, "text"), "$id.tsv").writeText(JaFormats.write(parsed.words))
            val words = JaTextWords().also { w -> parsed.words.forEach { (r, word) -> w.add(r, word) } }
            synchronized(this) {
                texts[id] = words                                  // already read: the converter need not read the file again
                saveEntries(entries() + Entry(id, "text", name, true, parsed.words.size))
                reload()
            }
            return Imported("text", name, parsed.words.size)
        } finally {
            tmp.delete()
        }
    }

    @Synchronized
    fun setEnabled(id: String, on: Boolean) {
        saveEntries(entries().map { if (it.id == id) Entry(it.id, it.kind, it.name, on, it.words) else it })
        reload()
    }

    @Synchronized
    fun remove(id: String) {
        val e = entries().firstOrNull { it.id == id } ?: return
        File(File(dictDir, if (e.kind == "pack") "packs" else "text"), if (e.kind == "pack") "$id.mwj" else "$id.tsv").delete()
        packs.remove(id); texts.remove(id)
        saveEntries(entries().filter { it.id != id })
        reload()
    }

    /** Builds the converter again from what is chosen now. */
    private fun reload(reopenCore: Boolean = false) {
        if (state != State.READY && state != State.MISSING) return          // still loading: it will find the new state itself
        if (reopenCore) { core = openCore(); coreWords = core?.wordCount ?: 0 }
        if (core == null) { converter = null; state = State.MISSING; return }
        rebuild()
    }

    private fun rebuild() {
        val main = core ?: return
        val sources = ArrayList<JaSource>()
        sources += main
        for (e in entries()) {
            if (!e.enabled) continue
            try {
                if (e.kind == "pack") {
                    sources += packs.getOrPut(e.id) { map(File(File(dictDir, "packs"), "${e.id}.mwj")) }
                } else {
                    sources += texts.getOrPut(e.id) { JaFormats.load(File(File(dictDir, "text"), "${e.id}.tsv").readText()) }
                }
            } catch (ex: Exception) {
                Log.w("MetroWin", "dictionary ${e.name} not loaded", ex)
            }
        }
        sources += history
        converter = JaConverter(main, sources)
        state = State.READY
    }

    // ---- what the user chose -------------------------------------------------------------------------------------------------

    /** For tests: uses [dictionary] as the main dictionary, already loaded. */
    internal fun useForTest(dictionary: JaDictionary, extra: List<JaSource> = emptyList()) {
        core = dictionary; coreWords = dictionary.wordCount
        converter = JaConverter(dictionary, listOf<JaSource>(dictionary) + extra + history)
        state = State.READY
    }

    /** Remembers that [surface] was chosen for [reading]. */
    fun learn(reading: String, surface: String) {
        history.record(reading, surface)
        if (++unsaved >= SAVE_EVERY) flush()
    }

    @Synchronized
    fun flush() {
        if (unsaved == 0) return
        unsaved = 0
        runCatching { historyFile.parentFile?.mkdirs(); historyFile.writeText(history.serialize()) }
    }

    fun clearHistory() { history.clear(); unsaved = 0; runCatching { historyFile.delete() } }

    /** Uses the dictionary of the app again in place of one the user imported. */
    @Synchronized
    fun restoreBundled() { resetCore(); reload(reopenCore = true) }

    companion object {
        private const val ASSET = "ja/core.mwj"
        private const val SAVE_EVERY = 10
    }
}
