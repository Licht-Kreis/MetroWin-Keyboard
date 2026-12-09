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
import android.view.animation.LinearInterpolator
import com.metrowin.keyboard.theme.ColorMath
import com.metrowin.keyboard.theme.KeyboardColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the toolbox offers. The same list feeds the quick button setting. */
enum class Tool(val code: String, val icon: Icon) {
    CLIPBOARD("clipboard", Icon.CLIPBOARD), TRANSLATE("translate", Icon.TRANSLATE), GIF("gif", Icon.GIF), EMOJI("emoji", Icon.EMOJI),
    MIC("mic", Icon.MIC), EDIT("edit", Icon.EDIT), HELP("help", Icon.HELP), SETTINGS("settings", Icon.SETTINGS);

    companion object {
        fun from(code: String?) = entries.firstOrNull { it.code == code } ?: CLIPBOARD

        /** The tool of the quick button, or null when the setting is "none": then there is no quick button and the suggestions have its room. */
        fun quickFrom(code: String?): Tool? = if (code == "none") null else from(code)
    }
}

/**
 * One of the three places of the bar. [best] is the word that space will insert; [literal] is exactly what was typed; [span] (Japanese)
 * is how many kana of the reading it takes.
 */
data class Slot(
    val text: String, val best: Boolean = false, val literal: Boolean = false, val phrase: Boolean = false, val emoji: Boolean = false,
    val span: Int = 0,
    /** Takes back the last automatic correction. */ val undo: Boolean = false,
    /** A code that was just copied (a one-time password), offered as a key. */ val otp: Boolean = false,
    /** A word already in the text that [text] replaces (the suggestions for a word the cursor is on). */ val replaces: String? = null,
    /** The live translation of the sentence being typed. */ val translated: Boolean = false,
    /** A name from the contacts, offered after an @. */ val contact: Boolean = false,
)

/**
 * The strip above the keys, laid out like an app bar. On the left the microphone (always, if the setting is on; while dictating it
 * is the one in colour) and the three dots that open the toolbox; in the middle the suggestions (or the tools, when the toolbox is
 * open); on the right a quick button that goes straight to one tool, with a dot when something new was copied, unless the setting
 * says there is none. The middle shows three suggestions; when there are more, they come in further pages of three that the finger
 * slides in sideways, while the buttons at the two ends stay where they are. Dictation replaces the middle with "Listening…" and a
 * flat Metro waveform of what the microphone hears. A short status text (a GIF search) can take the middle too. With more than
 * three slots (emoji found by ":dog") the middle is a row that slides sideways instead. A word that replaces another one, appears or
 * goes fades (a short cross-fade); a word that is only getting longer or shorter as it is typed changes at once.
 */
class SuggestionBar(context: Context) : View(context) {
    interface Listener {
        fun onSlot(slot: Slot)
        fun onTool(tool: Tool)
        /** A suggestion was held: add the typed word to the dictionary, or forget a learned one. */
        fun onSlotLong(slot: Slot) {}
        /** The status text (listening...) was tapped. */
        fun onStatusTap() {}
    }

    var listener: Listener? = null
    private var colors: KeyboardColors? = null
    private var slots: List<Slot?> = listOf(null, null, null)
    private var more: List<Slot> = emptyList()   // the suggestions after the first three, in pages of three
    private var page = 0f                        // which page is in view: 0 is the first three; between two numbers while the finger slides
    private var pageAtDown = 0f
    private var pressedPage = 0
    private var pageAnim: ValueAnimator? = null
    private var toolsOpen = false
    private var menuButton = true             // the three dots; left out when SpaceTask is the menu
    private var micButton = false             // the microphone always there at the far left
    private var status: String? = null
    private var voiceActive = false
    private var voiceLabel = "Listening"
    private var voicePhase = 0f
    private var voiceAnim: ValueAnimator? = null
    private val levels = FloatArray(LEVELS)      // what the microphone heard, newest last
    private var quick: Tool? = Tool.CLIPBOARD
    private var badge = false
    private var pressedIndex = NONE
    private var scroll = 0f
    private var scrollAtDown = 0f
    private var downY = 0f
    private var heldFired = false
    private var collapsed = false
    private var heightDp = 46f
    private val hold = Runnable { held() }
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
    private var intro = 1f                        // the suggestions fade in once when the keyboard first appears (turnstile setting)
    private var introAnim: ValueAnimator? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG)
    // The tool the quick button already offers is not repeated in the toolbox, nor the microphone when it has its own place.
    private val tools get() = Tool.entries.filter { it != quick && !(micButton && it == Tool.MIC) }

    fun setColors(c: KeyboardColors) { if (colors == c) return; colors = c; invalidate() }

    /** The three suggestions of the bar and, after them, [extra] ones that come in pages of three when the finger slides the bar. */
    fun setSlots(s: List<Slot?>, extra: List<Slot> = emptyList()) {
        val old = slots
        val moreChanged = extra != more
        more = extra
        if (s != old) { scroll = 0f; slots = s; beginFade(old, s) }
        if (s != old || moreChanged) stopPageAnim(0f)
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

    /**
     * The words fade in once, a little after the keyboard appears (the turnstile setting): they come last, when the keys are already
     * there. Only the words: the buttons are in place from the start.
     */
    fun playIntro() {
        introAnim?.let { introAnim = null; it.cancel() }
        if (!isAttachedToWindow) { intro = 1f; return }
        intro = 0f
        invalidate()
        val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = INTRO_DELAY_MS
            duration = INTRO_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { intro = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) { if (introAnim === a) introAnim = null; if (introAnim == null) { intro = 1f; invalidate() } }
            })
        }
        introAnim = anim
        anim.start()
    }

    override fun onDetachedFromWindow() {
        endFade(); stopVoiceAnim(); stopPageAnim(page)
        introAnim?.let { introAnim = null; it.cancel() }; intro = 1f
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (voiceActive) startVoiceAnim() }

    internal fun slotsForTest() = slots
    internal fun moreForTest() = more
    internal fun pageForTest() = page
    internal fun fadingForTest() = fadeAnim != null

    fun setStatus(text: String?) { status = text; invalidate() }

    /** Dictation is on: the microphone goes to the left in colour, "Listening…" and the waveform take the middle. */
    fun setVoiceActive(on: Boolean) {
        if (voiceActive == on) return
        voiceActive = on
        if (on) { toolsOpen = false; levels.fill(0f); startVoiceAnim() } else stopVoiceAnim()
        invalidate()
    }

    /** The word before the dots ("Listening"); the bar animates the dots itself. */
    fun setVoiceLabel(text: String) { voiceLabel = text; invalidate() }

    /** What the microphone hears, as the recogniser reports it (dB, about -2 for silence to 10 for a loud voice). */
    fun setVoiceLevel(db: Float) {
        System.arraycopy(levels, 1, levels, 0, LEVELS - 1)
        levels[LEVELS - 1] = ((db + 2f) / 12f).coerceIn(0f, 1f)
        if (voiceActive) invalidate()
    }

    private fun startVoiceAnim() {
        if (voiceAnim != null || !isAttachedToWindow) return
        voiceAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1300; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
            addUpdateListener { voicePhase = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun stopVoiceAnim() { voiceAnim?.cancel(); voiceAnim = null }

    fun setQuickTool(t: Tool?) { if (quick != t) { quick = t; invalidate() } }
    fun setBadge(on: Boolean) { if (badge != on) { badge = on; invalidate() } }
    /** Whether the three dots (the toolbox) are there; without them the suggestions have the room. */
    fun setMenuButton(on: Boolean) { if (menuButton != on) { menuButton = on; if (!on) toolsOpen = false; invalidate() } }
    /** Whether the microphone is always there at the far left, as on Windows Phone 10. */
    fun setMicButton(on: Boolean) { if (micButton != on) { micButton = on; invalidate() } }
    fun setBarHeight(dp: Float) { if (heightDp != dp) { heightDp = dp; requestLayout() } }
    fun isCollapsed() = collapsed
    private fun collapse(on: Boolean) { if (collapsed != on) { collapsed = on; if (on) toolsOpen = false; requestLayout(); invalidate() } }
    fun toggleTools() { if (!menuShown()) return; toolsOpen = !toolsOpen; endFade() }
    fun closeTools() { if (toolsOpen) { toolsOpen = false; invalidate() } }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(if (collapsed) 16f else heightDp).toInt())

    // --- geometry -----------------------------------------------------------------------------------------------------

    private fun buttonWidth() = height * 1.1f
    private fun micShown() = micButton || voiceActive
    private fun menuShown() = menuButton && !voiceActive          // dictation takes the place of the three dots
    private fun menuLeft() = if (micShown()) buttonWidth() else 0f
    private fun leftWidth() = (if (micShown()) buttonWidth() else 0f) + (if (menuShown()) buttonWidth() else 0f)
    private fun rightWidth() = if (quick != null) buttonWidth() else 0f
    private fun middleWidth() = width - leftWidth() - rightWidth()

    // --- pages ----------------------------------------------------------------------------------------------------------

    private fun pageCount() = if (more.isEmpty() || slots.size > 3) 1 else 1 + ceil(more.size / 3f).toInt()
    private fun paged() = pageCount() > 1 && !toolsOpen && status == null && !voiceActive
    private fun nearestPage() = page.roundToInt().coerceIn(0, pageCount() - 1)

    private fun slotAt(pg: Int, i: Int): Slot? = if (pg == 0) slots.getOrNull(i) else more.getOrNull((pg - 1) * 3 + i)

    private fun stopPageAnim(to: Float) { pageAnim?.cancel(); pageAnim = null; page = to }

    private fun snapTo(target: Int) {
        pageAnim?.cancel()
        val from = page
        pageAnim = ValueAnimator.ofFloat(from, target.toFloat()).apply {
            duration = PAGE_MS; interpolator = DecelerateInterpolator()
            addUpdateListener { page = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    // --- drawing --------------------------------------------------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        val c = colors ?: return
        canvas.drawColor(c.bar)
        val h = height.toFloat()
        if (collapsed) {
            fill.color = ColorMath.withAlpha(c.text, 0x70)
            canvas.drawRoundRect(width / 2f - dp(22f), h / 2f - dp(2f), width / 2f + dp(22f), h / 2f + dp(2f), dp(2f), dp(2f), fill)
            return
        }
        val bw = buttonWidth()
        if (micShown()) {
            if (pressedIndex == MIC) highlight(canvas, c, 0f, bw)
            icon.color = if (voiceActive) c.accent else c.text
            Icons.draw(canvas, Icon.MIC, bw / 2f, h / 2f, h * 0.42f, icon)
        }
        if (menuShown()) {
            val ml = menuLeft()
            if (pressedIndex == LEFT) highlight(canvas, c, ml, ml + bw)
            icon.color = if (toolsOpen) c.accent else c.subtle
            Icons.draw(canvas, Icon.ELLIPSIS, ml + bw / 2f, h / 2f, h * 0.42f, icon)
        }

        // The quick button, drawn where the Windows Phone app bar keeps its main action.
        val q = quick
        if (q != null) {
            val qx = width - bw
            if (pressedIndex == QUICK) highlight(canvas, c, qx, width.toFloat())
            icon.color = c.text
            Icons.draw(canvas, q.icon, qx + bw / 2f, h / 2f, h * 0.42f, icon)
            if (badge) { fill.color = c.accent; canvas.drawCircle(qx + bw / 2f + h * 0.2f, h / 2f - h * 0.2f, h * 0.075f, fill) }
        }

        val x0 = leftWidth()
        val w = middleWidth()
        if (voiceActive) { drawVoice(canvas, c, x0, w); return }
        val text = status
        if (text != null) { drawText(canvas, text, x0 + w / 2f, h / 2f, w - PAD, c.text, false, false); return }
        if (toolsOpen) {
            val cell = w / tools.size
            tools.forEachIndexed { i, t ->
                if (pressedIndex == i) highlight(canvas, c, x0 + cell * i, x0 + cell * (i + 1))
                icon.color = c.text
                Icons.draw(canvas, t.icon, x0 + cell * i + cell / 2f, h / 2f, h * 0.4f, icon)
            }
            return
        }
        if (scrolling()) { drawRow(canvas, c, x0, w); return }
        canvas.save()
        canvas.clipRect(x0, 0f, x0 + w, h)
        val first = floor(page).toInt().coerceIn(0, pageCount() - 1)
        val last = ceil(page).toInt().coerceIn(0, pageCount() - 1)
        for (pg in first..last) drawPage(canvas, c, pg, x0 + (pg - page) * w, w)
        canvas.restore()
        if (pageCount() > 1) drawPageDots(canvas, c, x0, w)
    }

    private fun tint(c: KeyboardColors, s: Slot, alpha: Float): Int {
        // The word space will insert is in the accent colour, unless that colour would not read on this bar.
        val readable = ColorMath.luminance(c.accent).let { abs(it - ColorMath.luminance(c.bar)) > 0.12 }
        val base = if (s.best && readable) c.accent else c.text
        val a = alpha * intro
        return if (a >= 0.99f) base else ColorMath.withAlpha(base, (a * 255f).toInt())
    }

    /** One page of three: the first one is the suggestions of the word (with their fade), the others the further ones, in equal cells. */
    private fun drawPage(canvas: Canvas, c: KeyboardColors, pg: Int, ox: Float, w: Float) {
        val h = height.toFloat()
        if (pg == 0) {
            val e = edges(w)
            for (i in 0 until 3) {
                val s = slots.getOrNull(i)
                val g = ghost[i]
                if (s == null && g == null) continue
                val cx = ox + (e[i] + e[i + 1]) / 2f
                val room = e[i + 1] - e[i] - PAD
                if (s != null && pressedIndex == i && pressedPage == 0) highlight(canvas, c, ox + e[i], ox + e[i + 1])
                if (g != null) { val a = ghostAlpha(i); if (a > 0.01f) drawText(canvas, shown(g), cx, h / 2f, room, tint(c, g, a), g.best, g.phrase) }
                if (s != null) { val a = curAlpha(i); if (a > 0.01f) drawText(canvas, shown(s), cx, h / 2f, room, tint(c, s, a), s.best, s.phrase) }
            }
            return
        }
        val cell = w / 3f
        for (i in 0 until 3) {
            val s = slotAt(pg, i) ?: continue
            if (pressedIndex == i && pressedPage == pg) highlight(canvas, c, ox + cell * i, ox + cell * (i + 1))
            drawText(canvas, shown(s), ox + cell * i + cell / 2f, h / 2f, cell - PAD, tint(c, s, 1f), s.best, s.phrase)
        }
    }

    /** Small dots under the words, one per page: a quiet hint that the bar has more to show. */
    private fun drawPageDots(canvas: Canvas, c: KeyboardColors, x0: Float, w: Float) {
        val n = pageCount()
        val r = dp(1.5f); val step = dp(8f)
        val cx = x0 + w / 2f - (n - 1) * step / 2f
        val cy = height - dp(4f)
        val now = nearestPage()
        for (i in 0 until n) { fill.color = ColorMath.withAlpha(c.text, if (i == now) 0xAA else 0x44); canvas.drawCircle(cx + i * step, cy, r, fill) }
    }

    /** "Listening" with three dots that pulse one after the other, and the flat bars of what the microphone hears. */
    private fun drawVoice(canvas: Canvas, c: KeyboardColors, x0: Float, w: Float) {
        val h = height.toFloat()
        paint.color = c.text
        style(false, false)
        paint.textAlign = Paint.Align.LEFT
        val m = paint.fontMetrics
        val baseline = h / 2f - (m.ascent + m.descent) / 2f
        val tx = x0 + PAD * 0.3f
        val tw = paint.measureText(voiceLabel)
        canvas.drawText(voiceLabel, tx, baseline, paint)
        paint.textAlign = Paint.Align.CENTER
        val r = h * 0.032f
        val dotsX = tx + tw + r * 3f
        for (i in 0 until 3) {
            val t = ((voicePhase - i * 0.18f) % 1f + 1f) % 1f
            val a = 0.25f + 0.75f * (0.5f + 0.5f * sin(2.0 * PI * t).toFloat())
            fill.color = ColorMath.withAlpha(c.text, (a * 255f).toInt())
            canvas.drawCircle(dotsX + i * r * 4f, baseline - r, r, fill)
        }
        // The waveform in the room that is left, centred in it: square-ended bars, a square dot where there is silence.
        val left = dotsX + 2 * r * 4f + r * 3f + PAD * 0.5f
        val right = x0 + w - PAD * 0.5f
        val bar = h * 0.06f; val step = bar * 2f
        val n = minOf(LEVELS, ((right - left) / step).toInt())
        if (n < 4) return
        val start = (left + right) / 2f - n * step / 2f + (step - bar) / 2f
        for (i in 0 until n) {
            val v = levels[LEVELS - n + i]
            val heard = if (v > HEARD) v else 0f
            val bh = bar + heard * h * 0.62f
            val older = 0.4f + 0.6f * (i + 1) / n
            fill.color = ColorMath.withAlpha(c.accent, ((if (heard > 0f) 1f else 0.5f) * older * 255f).toInt())
            canvas.drawRect(start + i * step, h / 2f - bh / 2f, start + i * step + bar, h / 2f + bh / 2f, fill)
        }
    }

    private fun scrolling() = slots.size > 3 && !toolsOpen && status == null && !voiceActive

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

    private fun shown(s: Slot) = when { s.undo -> "↶ ${s.text}"; s.otp -> "🔑 ${s.text}"; s.translated -> "→ ${s.text}"; s.literal -> "“${s.text}”"; s.phrase -> s.text + " …"; else -> s.text }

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

    // --- touch ----------------------------------------------------------------------------------------------------------

    private fun indexAt(x: Float): Int {
        val bw = buttonWidth()
        if (micShown() && x < bw) return MIC
        if (menuShown() && x >= menuLeft() && x < menuLeft() + bw) return LEFT
        if (quick != null && x > width - bw) return QUICK
        val lw = leftWidth()
        val w = middleWidth()
        if (scrolling()) return ((x - lw + scroll) / rowCell(w)).toInt().coerceIn(0, slots.size - 1)
        if (toolsOpen && status == null) return ((x - lw) / (w / tools.size)).toInt().coerceIn(0, tools.size - 1)
        if (nearestPage() > 0) return ((x - lw) / (w / 3f)).toInt().coerceIn(0, 2)
        val e = edges(w)
        return (0..2).firstOrNull { x - lw < e[it + 1] } ?: 2
    }

    private fun held() {
        if (pressedIndex < 0 || dragging || toolsOpen || status != null || voiceActive) return
        val s = slotAt(pressedPage, pressedIndex) ?: return
        heldFired = true
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        listener?.onSlotLong(s)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pageAnim?.cancel(); pageAnim = null
                pressedPage = nearestPage(); pageAtDown = page
                pressedIndex = if (collapsed) NONE else indexAt(e.x); downX = e.x; downY = e.y; scrollAtDown = scroll; dragging = false; heldFired = false
                removeCallbacks(hold); if (pressedIndex >= 0) postDelayed(hold, 450)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = e.y - downY
                // A slide down folds the bar to a thin handle, a slide up brings it back.
                if (!dragging && abs(dy) > slop * 3 && abs(dy) > abs(e.x - downX)) {
                    removeCallbacks(hold); pressedIndex = NONE; dragging = true
                    collapse(dy > 0); return true
                }
                if (collapsed) return true
                if (scrolling() && (dragging || (pressedIndex >= 0 && abs(e.x - downX) > slop))) {
                    removeCallbacks(hold)
                    dragging = true; pressedIndex = NONE
                    scroll = (scrollAtDown - (e.x - downX)).coerceIn(0f, maxScroll(middleWidth()))
                    invalidate()
                } else if (paged() && (dragging || (pressedIndex >= 0 && abs(e.x - downX) > slop))) {
                    // The finger slides the pages; the buttons at the ends do not move.
                    dragging = true; pressedIndex = NONE
                    page = (pageAtDown - (e.x - downX) / middleWidth()).coerceIn(0f, (pageCount() - 1).toFloat())
                    invalidate()
                } else if (indexAt(e.x) != pressedIndex) { removeCallbacks(hold); pressedIndex = NONE; invalidate() }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(hold)
                if (collapsed) { if (!dragging) collapse(false); dragging = false; return true }
                val i = indexAt(e.x)
                if (dragging && paged()) {
                    // A short slide is enough to turn the page; a tiny one comes back.
                    val moved = page - pageAtDown
                    val from = pageAtDown.roundToInt()
                    snapTo((if (moved > PAGE_TURN) from + 1 else if (moved < -PAGE_TURN) from - 1 else from).coerceIn(0, pageCount() - 1))
                } else if (!dragging && !heldFired && i == pressedIndex) when {
                    i == MIC -> listener?.onTool(Tool.MIC)
                    i == LEFT -> toggleTools()
                    i == QUICK -> quick?.let { listener?.onTool(it) }
                    voiceActive || status != null -> listener?.onStatusTap()
                    toolsOpen -> listener?.onTool(tools[i])
                    else -> slotAt(pressedPage, i)?.let { listener?.onSlot(it) }
                }
                pressedIndex = NONE; invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(hold)
                if (dragging && paged()) snapTo(pageAtDown.roundToInt().coerceIn(0, pageCount() - 1))
                pressedIndex = NONE; invalidate()
            }
        }
        return true
    }
    private val PAD get() = dp(12f)

    private companion object {
        const val NONE = -9; const val LEFT = -1; const val QUICK = -2; const val MIC = -3
        const val MIN_SCALE = 0.55f; const val FADE_MS = 140L
        const val PAGE_MS = 170L; const val PAGE_TURN = 0.12f
        const val INTRO_MS = 320L; const val INTRO_DELAY_MS = 140L
        const val LEVELS = 30; const val HEARD = 0.14f
    }
}
