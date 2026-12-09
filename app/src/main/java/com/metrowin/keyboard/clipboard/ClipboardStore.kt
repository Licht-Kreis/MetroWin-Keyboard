package com.metrowin.keyboard.clipboard

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.UUID

class ClipItem(
    val id: String,
    val image: Boolean,
    var text: String?,
    val file: String?,
    var time: Long,
    var pinned: Boolean,
    /** A word of the user's that groups items (a folder, in effect). */
    var tag: String? = null,
    /** When the item goes away by itself (a one-time code), in ms; 0 for never. */
    var expires: Long = 0,
)

/** What a copied text is, so the panel can offer the right action: open a link, call a number, copy a code. */
enum class ClipKind {
    URL, PHONE, IBAN, EMAIL, CODE;

    companion object {
        private val url = Regex("^(https?://|www\\.)\\S+$", RegexOption.IGNORE_CASE)
        private val email = Regex("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$")
        private val phone = Regex("^\\+?[\\d\\s().-]{7,18}$")
        private val iban = Regex("^[A-Z]{2}\\d{2}[A-Z0-9 ]{11,30}$")
        private val code = Regex("^\\d{4,8}$")

        fun of(text: String?): ClipKind? {
            val t = text?.trim() ?: return null
            if (t.isEmpty() || t.length > 120 || '\n' in t) return null
            return when {
                code.matches(t) -> CODE
                url.matches(t) -> URL
                email.matches(t) -> EMAIL
                iban.matches(t.uppercase()) && t.count { it.isDigit() } >= 10 -> IBAN
                phone.matches(t) && t.count { it.isDigit() } >= 7 -> PHONE
                else -> null
            }
        }
    }
}

/**
 * The clipboard history on the phone: copied text and pictures, newest first, pinned ones on top and never dropped. The number
 * of items kept is the user's choice; when it is exceeded the oldest unpinned items go, with their picture files. Items can have a
 * tag, an expiry (one-time codes), and be edited or merged. [expireHours] drops the unpinned items older than that (0: never).
 * No Android classes, so it is tested on the JVM.
 */
class ClipboardStore(
    private val dir: File,
    private val maxItems: () -> Int,
    private val now: () -> Long = System::currentTimeMillis,
    private val expireHours: () -> Int = { 0 },
    /** Where the file is written: the app passes a background thread so that a copy never waits for the disk; tests write at once. */
    private val writer: (Runnable) -> Unit = { it.run() },
) {
    private val items = ArrayList<ClipItem>()
    private val index = File(dir, "clips.json")
    private val listeners = ArrayList<() -> Unit>()
    private val dismissed = LinkedHashSet<String>()

    init {
        dir.mkdirs()
        load()
        loadDismissed()
    }

    @Volatile private var sorted: List<ClipItem>? = null

    @Synchronized fun all(): List<ClipItem> {
        purge()
        return sorted ?: items.sortedWith(compareByDescending<ClipItem> { it.pinned }.thenByDescending { it.time }).also { sorted = it }
    }

    @Synchronized fun size() = items.size

    /** The tags in use, in alphabetical order. */
    @Synchronized fun tags(): List<String> = items.mapNotNull { it.tag }.distinct().sorted()

    /** Items whose text contains [query] (ignoring case), or whose tag does. */
    fun search(query: String): List<ClipItem> {
        val q = query.trim().lowercase()
        return if (q.isEmpty()) all() else all().filter { !it.image && (it.text.orEmpty().lowercase().contains(q) || it.tag.orEmpty().lowercase().contains(q)) }
    }

    fun addListener(l: () -> Unit) { synchronized(listeners) { listeners += l } }
    fun removeListener(l: () -> Unit) { synchronized(listeners) { listeners -= l } }
    private fun changed() { sorted = null; writer(Runnable { save() }); synchronized(listeners) { listeners.toList() }.forEach { it() } }

    fun imageFile(item: ClipItem): File? = item.file?.let { File(dir, it) }

    /**
     * Adds [text]; if the same text is already there it moves to the top instead of being doubled.
     * [copied] is false when the text was only found on the phone's clipboard (keyboard opened), not just copied: then a text the user
     * deleted here is not brought back. [lifetimeMs] makes the item go away by itself after that long (0: it stays).
     */
    fun addText(text: String, copied: Boolean = true, lifetimeMs: Long = 0): Boolean {
        val t = text.take(MAX_TEXT)
        if (t.isBlank()) return false
        synchronized(this) {
            if (copied) { if (dismissed.remove(t)) saveDismissed() } else if (t in dismissed) return false
            val same = items.firstOrNull { !it.image && it.text == t }
            val until = if (lifetimeMs > 0) now() + lifetimeMs else 0L
            if (same != null) { same.time = now(); if (!same.pinned) same.expires = until }
            else items += ClipItem(UUID.randomUUID().toString(), false, t, null, now(), false, null, until)
            trim()
        }
        changed()
        return true
    }

    /** Adds a picture read from [source]. Returns false when it is empty or larger than [MAX_IMAGE] bytes. */
    fun addImage(source: InputStream, extension: String): Boolean {
        val bytes = source.use { s ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_IMAGE) return false
            }
            out.toByteArray()
        }
        if (bytes.isEmpty()) return false
        val ext = extension.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "img" }.take(5)
        val name = "${UUID.randomUUID()}.$ext"
        File(dir, name).writeBytes(bytes)
        synchronized(this) {
            items += ClipItem(UUID.randomUUID().toString(), true, null, name, now(), false)
            trim()
        }
        changed()
        return true
    }

    fun togglePin(id: String) {
        synchronized(this) { items.firstOrNull { it.id == id }?.let { it.pinned = !it.pinned; if (it.pinned) it.expires = 0 } }
        changed()
    }

    fun setTag(id: String, tag: String?) {
        synchronized(this) { items.firstOrNull { it.id == id }?.let { it.tag = tag?.trim()?.take(20)?.ifEmpty { null } } }
        changed()
    }

    /** Replaces the text of an item (the user edited it). */
    fun setText(id: String, text: String) {
        if (text.isBlank()) return
        synchronized(this) { items.firstOrNull { it.id == id && !it.image }?.let { it.text = text.take(MAX_TEXT); it.time = now() } }
        changed()
    }

    /** Makes one new item of the texts of [ids], in the order given, joined by [separator]. Returns it, or null when fewer than two have text. */
    fun merge(ids: List<String>, separator: String = "\n"): ClipItem? {
        val made: ClipItem
        synchronized(this) {
            val texts = ids.mapNotNull { id -> items.firstOrNull { it.id == id && !it.image }?.text }
            if (texts.size < 2) return null
            made = ClipItem(UUID.randomUUID().toString(), false, texts.joinToString(separator).take(MAX_TEXT), null, now(), false)
            items += made
            trim()
        }
        changed()
        return made
    }

    fun remove(id: String) {
        synchronized(this) {
            val it = items.firstOrNull { c -> c.id == id } ?: return
            dismiss(listOf(it))
            deleteFile(it); items.remove(it)
        }
        changed()
    }

    /** Removes everything that is not pinned (or everything, when [includePinned]). */
    fun clear(includePinned: Boolean = false) {
        synchronized(this) {
            val gone = items.filter { includePinned || !it.pinned }
            dismiss(gone)
            gone.forEach { deleteFile(it) }
            items.removeAll(gone.toSet())
        }
        changed()
    }

    /** Applies a lower limit at once. */
    fun enforceLimit() { synchronized(this) { trim() }; changed() }

    /** Drops what has run out: items with an expiry that has passed, and unpinned items older than the history limit in hours. */
    @Synchronized private fun purge() {
        val t = now()
        val hours = expireHours()
        val gone = items.filter { !it.pinned && ((it.expires in 1..t) || (hours > 0 && t - it.time > hours * 3_600_000L)) }
        if (gone.isEmpty()) return
        // Not remembered as "dismissed": a code that timed out may be copied again.
        gone.forEach { deleteFile(it) }
        items.removeAll(gone.toSet())
        sorted = null
        writer(Runnable { save() })
    }

    private fun trim() {
        val limit = maxItems().coerceAtLeast(1)
        val unpinned = items.filter { !it.pinned }.sortedByDescending { it.time }
        if (unpinned.size > limit) unpinned.drop(limit).forEach { deleteFile(it); items.remove(it) }
    }

    private fun deleteFile(item: ClipItem) { item.file?.let { File(dir, it).delete() } }

    /** Remembers deleted texts: the phone's clipboard may still hold one, and reading it again must not restore it. Capped, oldest first out. */
    private fun dismiss(gone: List<ClipItem>) {
        gone.mapNotNull { it.text }.forEach { dismissed.remove(it); dismissed.add(it) }
        while (dismissed.size > MAX_DISMISSED) dismissed.remove(dismissed.first())
        saveDismissed()
    }

    private fun saveDismissed() {
        runCatching { File(dir, "dismissed.json").writeText(JSONArray(dismissed.toList()).toString()) }
    }

    private fun loadDismissed() {
        runCatching {
            val arr = JSONArray(File(dir, "dismissed.json").readText())
            for (n in 0 until arr.length()) dismissed.add(arr.getString(n))
        }
    }

    private fun save() {
        val arr = JSONArray()
        synchronized(this) {
            for (i in items) arr.put(JSONObject().apply {
                put("id", i.id); put("image", i.image); put("time", i.time); put("pinned", i.pinned)
                i.text?.let { put("text", it) }; i.file?.let { put("file", it) }
                i.tag?.let { put("tag", it) }; if (i.expires > 0) put("expires", i.expires)
            })
        }
        runCatching { File(dir, "clips.json.tmp").also { it.writeText(arr.toString()) }.renameTo(index) }
    }

    private fun load() {
        runCatching {
            val arr = JSONArray(index.readText())
            for (n in 0 until arr.length()) {
                val o = arr.getJSONObject(n)
                val file = o.optString("file").ifEmpty { null }
                if (file != null && !File(dir, file).exists()) continue
                items += ClipItem(
                    o.getString("id"), o.optBoolean("image"), o.optString("text").ifEmpty { null }, file, o.optLong("time"), o.optBoolean("pinned"),
                    o.optString("tag").ifEmpty { null }, o.optLong("expires"),
                )
            }
        }
    }

    companion object {
        const val MAX_TEXT = 20_000
        const val MAX_IMAGE = 8 * 1024 * 1024
        const val MAX_DISMISSED = 50
    }
}
