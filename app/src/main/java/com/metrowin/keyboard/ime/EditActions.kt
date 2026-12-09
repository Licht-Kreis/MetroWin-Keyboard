package com.metrowin.keyboard.ime

import android.os.SystemClock
import android.view.KeyEvent
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import java.util.Locale

/**
 * The editing actions of the Edit panel, the backspace slide and the hardware shortcuts: select, cut and paste, move by word or line,
 * change case, delete a word or a line, and take back what was deleted. Everything goes through the input connection, so it works in
 * any app; a field that does not report where the cursor is simply gets the actions that need no position.
 */
class EditActions(private val connection: () -> InputConnection?, private val keys: (code: Int, meta: Int) -> Unit) {
    private var deletedRun = ""
    private var deletedAt = 0L

    private fun isWord(c: Char) = c.isLetterOrDigit() || c == '_' || c == '\'' || c == '’'

    /** Where the selection starts and ends in the whole text, or null when the field does not say. */
    fun selection(): Pair<Int, Int>? {
        val et = connection()?.getExtractedText(ExtractedTextRequest(), 0) ?: return null
        val o = et.startOffset
        return (minOf(et.selectionStart, et.selectionEnd) + o) to (maxOf(et.selectionStart, et.selectionEnd) + o)
    }

    /** Remembers text that was deleted, so that "restore" can bring it back; deletions close together are one run. */
    fun noteDeleted(text: CharSequence) {
        if (text.isEmpty()) return
        val now = SystemClock.uptimeMillis()
        if (now - deletedAt > 4000) deletedRun = ""
        deletedAt = now
        deletedRun = (text.toString() + deletedRun).take(2000)
    }

    /** The character (or emoji) before the cursor, to remember it before backspace removes it. */
    fun noteBackspace() {
        val c = connection() ?: return
        val sel = c.getSelectedText(0)
        if (!sel.isNullOrEmpty()) { noteDeleted(sel); return }
        val b = c.getTextBeforeCursor(2, 0) ?: return
        if (b.isEmpty()) return
        noteDeleted(if (b.length == 2 && Character.isLowSurrogate(b[1]) && Character.isHighSurrogate(b[0])) b else b.substring(b.length - 1))
    }

    fun restore(): Boolean {
        if (deletedRun.isEmpty() || SystemClock.uptimeMillis() - deletedAt > 300_000) return false
        connection()?.commitText(deletedRun, 1)
        deletedRun = ""
        return true
    }

    fun undo() { val c = connection() ?: return; if (!c.performContextMenuAction(android.R.id.undo)) keys(KeyEvent.KEYCODE_Z, KeyEvent.META_CTRL_ON) }
    fun redo() { val c = connection() ?: return; if (!c.performContextMenuAction(android.R.id.redo)) keys(KeyEvent.KEYCODE_Z, KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON) }
    fun selectAll() { connection()?.performContextMenuAction(android.R.id.selectAll) }
    fun cut() { val c = connection() ?: return; c.getSelectedText(0)?.let { noteDeleted(it) }; c.performContextMenuAction(android.R.id.cut) }
    fun copy() { connection()?.performContextMenuAction(android.R.id.copy) }
    fun paste() { connection()?.performContextMenuAction(android.R.id.paste) }

    /** The text on the clipboard without its formatting. */
    fun pastePlain(text: CharSequence?) { if (!text.isNullOrEmpty()) connection()?.commitText(text.toString(), 1) }

    fun selectWord(): Boolean {
        val c = connection() ?: return false
        val (s, e) = selection() ?: return false
        val before = c.getTextBeforeCursor(80, 0) ?: ""
        val after = c.getTextAfterCursor(80, 0) ?: ""
        var b = before.length; while (b > 0 && isWord(before[b - 1])) b--
        var a = 0; while (a < after.length && isWord(after[a])) a++
        val start = s - (before.length - b); val end = e + a
        if (end <= start) return false
        return c.setSelection(start, end)
    }

    fun selectLine(): Boolean {
        val c = connection() ?: return false
        val (s, e) = selection() ?: return false
        val before = c.getTextBeforeCursor(2000, 0) ?: ""
        val after = c.getTextAfterCursor(2000, 0) ?: ""
        val lb = before.length - (before.lastIndexOf('\n') + 1)
        val la = after.indexOf('\n').let { if (it < 0) after.length else it }
        return c.setSelection(s - lb, e + la)
    }

    /** lower, then Title Case, then UPPER, on the selection (the word at the cursor when nothing is selected). */
    fun cycleCase(locale: Locale) {
        val c = connection() ?: return
        var t = c.getSelectedText(0)
        if (t.isNullOrEmpty()) { selectWord(); t = c.getSelectedText(0) }
        if (t.isNullOrEmpty()) return
        val s = t.toString()
        val upper = s.uppercase(locale); val lower = s.lowercase(locale)
        val title = lower.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(locale) } }
        val next = when { s == lower && s != title -> title; s == title && s != upper -> upper; else -> lower }
        val start = selection()?.first
        c.commitText(next, 1)
        if (start != null) c.setSelection(start, start + next.length)
    }

    fun deleteWord(): Boolean {
        val c = connection() ?: return false
        val sel = c.getSelectedText(0)
        if (!sel.isNullOrEmpty()) { noteDeleted(sel); c.commitText("", 1); return true }
        val before = c.getTextBeforeCursor(80, 0) ?: return false
        if (before.isEmpty()) return false
        var i = before.length
        while (i > 0 && before[i - 1].isWhitespace()) i--
        if (i > 0 && isWord(before[i - 1])) while (i > 0 && isWord(before[i - 1])) i-- else if (i > 0) i--
        val n = (before.length - i).coerceAtLeast(1)
        noteDeleted(before.substring(before.length - n))
        c.deleteSurroundingText(n, 0)
        return true
    }

    /** Deletes back to the start of the line (the line break itself when the cursor is already there). */
    fun deleteToLineStart() {
        val c = connection() ?: return
        val before = c.getTextBeforeCursor(2000, 0) ?: return
        if (before.isEmpty()) return
        val n = (before.length - (before.lastIndexOf('\n') + 1)).let { if (it == 0) 1 else it }
        noteDeleted(before.substring(before.length - n))
        c.deleteSurroundingText(n, 0)
    }

    fun deleteLine() {
        val c = connection() ?: return
        val before = c.getTextBeforeCursor(2000, 0) ?: ""
        val after = c.getTextAfterCursor(2000, 0) ?: ""
        val lb = before.length - (before.lastIndexOf('\n') + 1)
        val ai = after.indexOf('\n')
        // The line break that ends the line goes with it; on the last line, the one before it.
        val la = if (ai < 0) after.length else ai + 1
        val extra = if (ai < 0 && lb < before.length) 1 else 0
        noteDeleted(before.substring(before.length - lb - extra) + after.substring(0, la))
        c.deleteSurroundingText(lb + extra, la)
    }

    fun moveWord(dir: Int, select: Boolean = false) {
        if (select) { keys(if (dir < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON); return }
        val c = connection() ?: return
        val (s, e) = selection() ?: return
        if (dir < 0) {
            val b = c.getTextBeforeCursor(120, 0) ?: return
            var i = b.length
            while (i > 0 && !isWord(b[i - 1])) i--
            while (i > 0 && isWord(b[i - 1])) i--
            val to = s - (b.length - i); c.setSelection(to, to)
        } else {
            val a = c.getTextAfterCursor(120, 0) ?: return
            var i = 0
            while (i < a.length && !isWord(a[i])) i++
            while (i < a.length && isWord(a[i])) i++
            val to = e + i; c.setSelection(to, to)
        }
    }

    fun lineEdge(end: Boolean) {
        val c = connection() ?: return
        val (s, e) = selection() ?: return
        if (end) {
            val a = c.getTextAfterCursor(2000, 0) ?: return
            val n = a.indexOf('\n').let { if (it < 0) a.length else it }
            c.setSelection(e + n, e + n)
        } else {
            val b = c.getTextBeforeCursor(2000, 0) ?: return
            val n = b.length - (b.lastIndexOf('\n') + 1)
            c.setSelection(s - n, s - n)
        }
    }

    fun textEdge(end: Boolean) {
        val c = connection() ?: return
        if (!end) { c.setSelection(0, 0); return }
        val (_, e) = selection() ?: return
        val a = c.getTextAfterCursor(100_000, 0) ?: return
        c.setSelection(e + a.length, e + a.length)
    }

    /** Selects the next word the dictionary does not know, after the cursor and then from the start; false when there is none. */
    fun nextError(known: (String) -> Boolean): Boolean {
        val c = connection() ?: return false
        val (s, e) = selection() ?: return false
        val before = c.getTextBeforeCursor(3000, 0)?.toString() ?: ""
        val after = c.getTextAfterCursor(3000, 0)?.toString() ?: ""
        val text = before + (c.getSelectedText(0)?.toString() ?: "") + after
        val origin = s - before.length
        val from = (before.length + (e - s)).coerceAtMost(text.length)
        val rx = Regex("\\p{L}[\\p{L}'’]*")
        fun bad(w: String) = w.length >= 3 && w.none { it.isDigit() } && !known(w.lowercase())
        val hit = rx.findAll(text, from).firstOrNull { bad(it.value) } ?: rx.findAll(text).firstOrNull { it.range.first < from && bad(it.value) } ?: return false
        return c.setSelection(origin + hit.range.first, origin + hit.range.last + 1)
    }
}
