package com.metrowin.keyboard.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.metrowin.keyboard.theme.ColorMath
import com.metrowin.keyboard.theme.KeyboardColors

/** What the toolbox offers. The same list feeds the quick button setting. */
enum class Tool(val code: String, val icon: Icon) {
    CLIPBOARD("clipboard", Icon.CLIPBOARD), TRANSLATE("translate", Icon.TRANSLATE), GIF("gif", Icon.GIF), EMOJI("emoji", Icon.EMOJI),
    MIC("mic", Icon.MIC), HELP("help", Icon.HELP), SETTINGS("settings", Icon.SETTINGS);

    companion object { fun from(code: String?) = entries.firstOrNull { it.code == code } ?: CLIPBOARD }
}

/** One of the three places of the bar. [best] is the word that space will insert; [literal] is exactly what was typed. */
data class Slot(val text: String, val best: Boolean = false, val literal: Boolean = false, val phrase: Boolean = false, val emoji: Boolean = false)

/**
 * The strip above the keys, laid out like an app bar: the three dots on the left open the toolbox, the middle holds three
 * suggestions (or the tools, when the toolbox is open), and on the right a quick button goes straight to one tool (the clipboard
 * by default), with a dot when something new was copied. Also shows a short status text (a GIF search, "listening"). With more than
 * three slots (emoji found by ":dog") the middle is a row that slides sideways. A word that replaces another one, appears or goes
 * fades (a short cross-fade); a word that is only getting longer or shorter as it is typed changes at once.
 */
class SuggestionBar(context: Context) : View(context) {
    interface Listener {
        fun onSlot(slot: Slot)
        fun onTool(tool: Tool)
    }

    var listener: Listener? = null
    private var colors: KeyboardColors? = null
    private var slots: List<Slot?> = listOf(null, null, null)
    private var toolsOpen = false
    private var menuButton = true             // the three dots; left out when SpaceTask is the menu
    private var status: String? = null
    private var voiceActive = false
    private var quick = Tool.CLIPBOARD
    private var badge = false
    private var pressedIndex = NONE
    private var scroll = 0f
    private var scrollAtDown = 0f
    private var downX = 0f
    private var dragging = false
    private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
    // The fade of the three cells. [slots] is always where the bar is going (what the tests and the touches see); these only say how
    // it is drawn on the way: the word that was in a cell fades out ([ghost]) while the new one fades in, over one shared progress.
    private var fadeOn = true
    private var fade = 1f
    private var fadeAnim: ValueAnimator? = null
    private val ghost = arrayOfNulls<Slot>(3)
    private val ghostStart = FloatArray(3)        // how visible the leaving word was when the change came
    private val curStart = FloatArray(3) { 1f }   // how visible the arriving word was when the change came
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG)
    // The tool the quick button already offers is not repeated in the toolbox.
    private val tools get() = Tool.entries.filter { it != quick }

    fun setColors(c: KeyboardColors) { colors = c; invalidate() }
    fun setSlots(s: List<Slot?>) {
        val old = slots
        if (s != old) { scroll = 0f; slots = s; beginFade(old, s) }
        if (!toolsOpen) invalidate()
    }

    /** Whether the suggestions fade in and out (a setting). */
    fun setFade(on: Boolean) { if (fadeOn != on) { fadeOn = on; if (!on) endFade() } }

    private fun curAlpha(i: Int) = curStart[i] + (1f - curStart[i]) * fade
    private fun ghostAlpha(i: Int) = ghostStart[i] * (1f - fade)

    private fun endFade() {
        val a = fadeAnim; fadeAnim = null; a?.cancel()
        fade = 1f
        for (i in 0 until 3) { ghost[i] = null; ghostStart[i] = 0f; curStart[i] = 1f }
        invalidate()
    }

    /** Typing on in the same word: "hel" becoming "hell" is not a new suggestion, and fading it at every key would only blur the bar. */
    private fun continues(o: Slot, n: Slot): Boolean {
        if (o.emoji || n.emoji || o.phrase != n.phrase || o.text.isEmpty() || n.text.isEmpty()) return false
        return o.text.startsWith(n.text, ignoreCase = true) || n.text.startsWith(o.text, ignoreCase = true)
    }

    private fun beginFade(old: List<Slot?>, new: List<Slot?>) {
        // Nothing to see (not on screen, or another look of the bar), or the sliding row of emoji: no fade.
        if (!fadeOn || !isAttachedToWindow || toolsOpen || status != null || old.size > 3 || new.size > 3) { if (fade < 1f) endFade(); return }
        // How visible each cell is right now, before this change, so that a change in the middle of a fade carries on from there.
        val cur = FloatArray(3) { curAlpha(it) }
        val gone = FloatArray(3) { ghostAlpha(it) }
        var moving = false
        for (i in 0 until 3) {
            val o = old.getOrNull(i); val n = new.getOrNull(i)
            if (o == n || (o != null && n != null && continues(o, n))) {
                // The same word, or the same word going on: no new fade, but one already running goes on from where it is.
                curStart[i] = cur[i]; ghostStart[i] = gone[i]
                if (cur[i] < 0.99f || (ghost[i] != null && gone[i] > 0.01f)) moving = true
            } else {
                ghost[i] = o; ghostStart[i] = if (o != null) cur[i] else 0f
                curStart[i] = if (n != null) 0f else 1f
                moving = true
            }
        }
        val previous = fadeAnim; fadeAnim = null; previous?.cancel()
        if (!moving) { fade = 1f; return }
        fade = 0f
        val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = FADE_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { fade = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) {
                    // A fade that was replaced by a newer one must not clear the newer one's state.
                    if (fadeAnim !== a) return
                    fadeAnim = null; fade = 1f
                    for (i in 0 until 3) { ghost[i] = null; ghostStart[i] = 0f; curStart[i] = 1f }
                    invalidate()
                }
            })
        }
        // Assigned before it starts: with the system's animations turned off it ends at once, and its end must find itself current.
        fadeAnim = anim
        anim.start()
    }

    override fun onDetachedFromWindow() { endFade(); super.onDetachedFromWindow() }
    internal fun slotsForTest() = slots
    internal fun fadingForTest() = fadeAnim != null
    fun setStatus(text: String?) { status = text; invalidate() }
    fun setVoiceActive(on: Boolean) { voiceActive = on; invalidate() }
    fun setQuickTool(t: Tool) { if (quick != t) { quick = t; invalidate() } }
    fun setBadge(on: Boolean) { if (badge != on) { badge = on; invalidate() } }
    /** Whether the three dots (the toolbox) are there; without them the suggestions have the room. */
    fun setMenuButton(on: Boolean) { if (menuButton != on) { menuButton = on; if (!on) toolsOpen = false; invalidate() } }
    fun toggleTools() { if (!menuButton) return; toolsOpen = !toolsOpen; endFade() }
    fun closeTools() { if (toolsOpen) { toolsOpen = false; invalidate() } }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(46f).toInt())

    private fun buttonWidth() = height * 1.1f
    private fun leftWidth() = if (menuButton) buttonWidth() else 0f

    override fun onDraw(canvas: Canvas) {
        val c = colors ?: return
        canvas.drawColor(c.bar)
        val h = height.toFloat()
        val bw = buttonWidth()
        if (menuButton) {
            if (pressedIndex == LEFT) highlight(canvas, c, 0f, bw)
            icon.color = if (toolsOpen) c.accent else c.subtle
            Icons.draw(canvas, Icon.ELLIPSIS, bw / 2f, h / 2f, h * 0.42f, icon)
        }

        // The quick button, drawn where the Windows Phone app bar keeps its main action.
        val qx = width - bw
        if (pressedIndex == QUICK) highlight(canvas, c, qx, width.toFloat())
        icon.color = c.text
        Icons.draw(canvas, quick.icon, qx + bw / 2f, h / 2f, h * 0.42f, icon)
        if (badge) { fill.color = c.accent; canvas.drawCircle(qx + bw / 2f + h * 0.2f, h / 2f - h * 0.2f, h * 0.075f, fill) }

        val x0 = leftWidth()
        val w = width - x0 - bw
        val text = status
        if (text != null) {
            drawText(canvas, text, x0 + w / 2f, h / 2f, w - PAD, c.text, false, false)
            if (voiceActive) { icon.color = c.accent; Icons.draw(canvas, Icon.MIC, qx + bw / 2f, h / 2f, h * 0.42f, icon) }
            return
        }
        if (toolsOpen) {
            val cell = w / tools.size
            tools.forEachIndexed { i, t ->
                if (pressedIndex == i) highlight(canvas, c, x0 + cell * i, x0 + cell * (i + 1))
                icon.color = if (t == Tool.MIC && voiceActive) c.accent else c.text
                Icons.draw(canvas, t.icon, x0 + cell * i + cell / 2f, h / 2f, h * 0.4f, icon)
            }
            return
        }
        if (scrolling()) { drawRow(canvas, c, x0, w); return }
        val e = edges(w)
        // The word space will insert is in the accent colour, unless that colour would not read on this bar.
        val readable = ColorMath.luminance(c.accent).let { kotlin.math.abs(it - ColorMath.luminance(c.bar)) > 0.12 }
        fun tint(s: Slot, alpha: Float): Int {
            val base = if (s.best && readable) c.accent else c.text
            return if (alpha >= 0.99f) base else ColorMath.withAlpha(base, (alpha * 255f).toInt())
        }
        for (i in 0 until 3) {
            val s = slots.getOrNull(i)
            val g = ghost[i]
            if (s == null && g == null) continue
            val cx = x0 + (e[i] + e[i + 1]) / 2f
            val room = e[i + 1] - e[i] - PAD
            if (s != null && pressedIndex == i) highlight(canvas, c, x0 + e[i], x0 + e[i + 1])
            if (g != null) { val a = ghostAlpha(i); if (a > 0.01f) drawText(canvas, shown(g), cx, h / 2f, room, tint(g, a), g.best, g.phrase) }
            if (s != null) { val a = curAlpha(i); if (a > 0.01f) drawText(canvas, shown(s), cx, h / 2f, room, tint(s, a), s.best, s.phrase) }
        }
    }

    private fun scrolling() = slots.size > 3 && !toolsOpen && status == null

    private fun rowCell(w: Float) = w / 5f
    private fun maxScroll(w: Float) = maxOf(0f, slots.size * rowCell(w) - w)

    /** The slots as a row of equal cells, five in view, that slides sideways. */
    private fun drawRow(canvas: Canvas, c: KeyboardColors, x0: Float, w: Float) {
        val cell = rowCell(w)
        canvas.save()
        canvas.clipRect(x0, 0f, x0 + w, height.toFloat())
        paint.color = c.text
        paint.typeface = Fonts.regular(context)
        paint.textSkewX = 0f
        paint.textSize = height * 0.52f
        val m = paint.fontMetrics
        slots.forEachIndexed { i, s ->
            val left = x0 + i * cell - scroll
            if (s == null || left + cell < x0 || left > x0 + w) return@forEachIndexed
            if (pressedIndex == i) highlight(canvas, c, left, left + cell)
            canvas.drawText(s.text, left + cell / 2f, height / 2f - (m.ascent + m.descent) / 2f, paint)
        }
        canvas.restore()
    }

    private fun shown(s: Slot) = when { s.literal -> "“${s.text}”"; s.phrase -> s.text + " …"; else -> s.text }

    private fun style(bold: Boolean, italic: Boolean) {
        paint.textSize = height * 0.38f
        paint.typeface = if (bold) Fonts.semibold(context) else if (italic) Fonts.light(context) else Fonts.regular(context)
        paint.textSkewX = if (italic) -0.18f else 0f
    }

    /**
     * Left edges of the three cells, plus the right end, over a width of [w]. Equal thirds while every text fits in one; otherwise the
     * room is shared in proportion to the texts, so that a long word is not cut.
     */
    private fun edges(w: Float): FloatArray {
        val want = FloatArray(3) { i ->
            slots.getOrNull(i)?.let { style(it.best, it.phrase); paint.measureText(shown(it)) + PAD } ?: 0f
        }
        val e = FloatArray(4)
        if (want.all { it <= w / 3f }) { for (i in 1..3) e[i] = w / 3f * i; return e }
        val share = FloatArray(3) { if (slots.getOrNull(it) == null) 0f else maxOf(want[it], w / 6f) }
        val k = w / share.sum()
        for (i in 0 until 3) e[i + 1] = e[i] + share[i] * k
        return e
    }

    private fun highlight(canvas: Canvas, c: KeyboardColors, left: Float, right: Float) {
        fill.color = ColorMath.withAlpha(c.text, 0x22)
        canvas.drawRect(left, 0f, right, height.toFloat(), fill)
    }

    private fun drawText(canvas: Canvas, text: String, cx: Float, cy: Float, maxW: Float, color: Int, bold: Boolean, italic: Boolean) {
        paint.color = color
        style(bold, italic)
        // A text that is too wide is made smaller; only below a size that still reads is it cut.
        val full = paint.measureText(text)
        if (full > maxW) paint.textSize = maxOf(paint.textSize * maxW / full, height * 0.38f * MIN_SCALE)
        val shown = TextUtils.ellipsize(text, TextPaint(paint), maxW, TextUtils.TruncateAt.END).toString()
        val m = paint.fontMetrics
        canvas.drawText(shown, cx, cy - (m.ascent + m.descent) / 2f, paint)
        paint.textSkewX = 0f
    }

    private fun indexAt(x: Float): Int {
        val bw = buttonWidth()
        val lw = leftWidth()
        if (menuButton && x < bw) return LEFT
        if (x > width - bw) return QUICK
        val w = width - lw - bw
        if (scrolling()) return ((x - lw + scroll) / rowCell(w)).toInt().coerceIn(0, slots.size - 1)
        if (toolsOpen && status == null) return ((x - lw) / (w / tools.size)).toInt().coerceIn(0, tools.size - 1)
        val e = edges(w)
        return (0..2).firstOrNull { x - lw < e[it + 1] } ?: 2
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pressedIndex = indexAt(e.x); downX = e.x; scrollAtDown = scroll; dragging = false; invalidate() }
            MotionEvent.ACTION_MOVE -> {
                if (scrolling() && (dragging || (pressedIndex >= 0 && kotlin.math.abs(e.x - downX) > slop))) {
                    dragging = true; pressedIndex = NONE
                    scroll = (scrollAtDown - (e.x - downX)).coerceIn(0f, maxScroll(width - leftWidth() - buttonWidth()))
                    invalidate()
                } else if (indexAt(e.x) != pressedIndex) { pressedIndex = NONE; invalidate() }
            }
            MotionEvent.ACTION_UP -> {
                val i = indexAt(e.x)
                if (!dragging && i == pressedIndex) when {
                    i == LEFT -> toggleTools()
                    i == QUICK -> listener?.onTool(quick)
                    status != null -> {}
                    toolsOpen -> listener?.onTool(tools[i])
                    else -> slots.getOrNull(i)?.let { listener?.onSlot(it) }
                }
                pressedIndex = NONE; invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { pressedIndex = NONE; invalidate() }
        }
        return true
    }

    private val PAD get() = dp(12f)

    private companion object { const val NONE = -9; const val LEFT = -1; const val QUICK = -2; const val MIN_SCALE = 0.55f; const val FADE_MS = 140L }
}
