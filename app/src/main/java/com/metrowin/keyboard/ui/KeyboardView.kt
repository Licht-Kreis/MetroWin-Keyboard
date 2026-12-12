package com.metrowin.keyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import com.metrowin.keyboard.calibration.Bias
import com.metrowin.keyboard.calibration.Calibrator
import com.metrowin.keyboard.calibration.HitAreas
import com.metrowin.keyboard.engine.SwipePoint
import com.metrowin.keyboard.layout.Key
import com.metrowin.keyboard.layout.KeyType
import com.metrowin.keyboard.layout.KeyboardPage
import com.metrowin.keyboard.layout.SPACE_RIGHT_HALF
import com.metrowin.keyboard.theme.ColorMath
import com.metrowin.keyboard.theme.KeyboardColors
import com.metrowin.keyboard.theme.ThemeStyle
import kotlin.math.abs
import kotlin.math.hypot

/** What the keyboard view tells the input method. */
interface KeyboardListener {
    /** A key was pressed (finger down). Sound and vibration. */
    fun onPress(key: Key)

    /** A character key was released: [text] already has the case of the shift state. */
    fun onText(key: Key, text: String)

    /** A function key (shift, backspace, enter, space, symbols, emoji, language). Backspace comes here again for each repeat. */
    fun onFunction(key: Key, repeat: Boolean)

    /** The user picked a character from the long-press bar. */
    fun onPopupText(text: String)

    /** The finger drew a word over the letters. */
    fun onSwipe(path: List<SwipePoint>)

    /** The finger is still drawing: the path so far, now and then, for a word to show before it lifts. */
    fun onSwipePreview(path: List<SwipePoint>) {}

    /** The finger slid over the space bar: move the cursor by [steps] characters. */
    fun onCursorMove(steps: Int)

    /** Like [onCursorMove], and whether a second finger is down (select while moving) and whether to jump by words (a long slide). */
    fun onCursorMoveMode(steps: Int, select: Boolean, word: Boolean) { onCursorMove(steps) }

    /** The finger slid left over backspace: delete [words] words back; -1 means up to the start of the line. */
    fun onBackspaceSlide(words: Int) {}

    /** The globe key was held: offer the choice of keyboards (and languages of other keyboards) of the phone. */
    fun onLanguageLongPress() {}

    /** Shift was held down: lock capitals. */
    fun onShiftLongPress()

    /** Just before [onText] of a letter tapped on its key: how likely each key near the tap was the one meant (0..1), for the correction. */
    fun onTouch(likelihood: Map<Char, Float>) {}

    /** Just before [onText] of a letter tapped on its key, when live calibration is on: the raw tap and the key it was resolved to. */
    fun onTap(tap: com.metrowin.keyboard.calibration.LiveTap) {}

    /** SpaceTask: the finger held on the space bar slid to an item and let go on it. [id] is the item's id. */
    fun onSpaceTask(id: String) {}

    /** SpaceTask: the finger slid to one of the languages shown above the globe and let go on it. [id] is the layout's id. */
    fun onSpaceLanguage(id: String) {}

    /** The pointing stick moves the cursor: [dx] characters (right is positive) and [dy] lines (down is positive); [select] while another finger is down. */
    fun onStickMove(dx: Int, dy: Int, select: Boolean) {}

    /** A thumb took hold of the pointing stick, or let it go. */
    fun onStickEngaged(on: Boolean) {}

    /** A pulse of vibration for the stick: [strength] 0..1, [ms] long. */
    fun onPulse(strength: Float, ms: Int) {}
}

/** One place of the SpaceTask menu: an icon, a name shown while the finger is on it, and what the keyboard should do (by [id]). */
data class TaskItem(val id: String, val icon: Icon, val label: String)

/** One language offered above the globe of the SpaceTask menu: [label] is short, for the button; [name] is shown while the finger is on it. */
data class TaskLanguage(val id: String, val label: String, val name: String)

/**
 * The keys. One custom view that lays the rows out, draws them in the theme, and turns touches into key presses, long-press
 * bars, space-bar cursor sliding and swipe typing. Several fingers can type at once.
 */
class KeyboardView(context: Context) : View(context) {
    var listener: KeyboardListener? = null

    private var page: KeyboardPage? = null
    private var colors: KeyboardColors? = null
    private var shift = 0                        // 0 off, 1 next letter, 2 caps lock
    private var languageName = ""
    private var languageCode = ""
    private var languageOthers: List<SpaceLanguage> = emptyList()   // the other languages the suggestions come from
    private var spaceStats: SpaceStats? = null
    private var spaceSpeed = false
    private var spaceCounts = false
    private var enterIcon: Icon = Icon.ENTER
    private var enterLabel: String? = null
    private var backgroundBitmap: Bitmap? = null
    private var bgDim = 55

    private var heightPct = 100
    private var gapDp = 3f
    private var widthPct = 100
    private var align = "center"
    private var splitOn = false
    private var splitGapPct = 24
    private var bias: DoubleArray? = null
    private var keyAdjust: Map<Char, FloatArray>? = null
    private var holdSymbolsEmoji = true
    private val stick = PointerStick(this, object : PointerStick.Host {
        override fun stickMoved(dx: Int, dy: Int) { listener?.onStickMove(dx, dy, pointers.isNotEmpty()) }
        override fun stickPulse(strength: Float, ms: Int) { listener?.onPulse(strength, ms) }
        override fun stickEngaged(on: Boolean) { listener?.onStickEngaged(on) }
    })
    private var taskItems: List<TaskItem> = emptyList()
    private var taskPointer: Pointer? = null
    private var taskHover = -1
    private var taskLanguages: List<TaskLanguage> = emptyList()
    private var taskLanguageNow = ""
    private var langOpen = false             // the row of languages above the globe is out (the finger is on the globe, or above it on the way)
    private var langHover = -1
    private var langProgress = 0f
    private var langAnim: android.animation.ValueAnimator? = null
    private var taskProgress = 0f
    private var taskAnim: android.animation.ValueAnimator? = null
    private var touchSigma = 0.4f              // how far, in key sizes, a tap typically lands from the centre of the key meant
    private var longPressMs = 200L
    private var longPressEnabled = true
    private var swipeEnabled = true
    private var spaceCursorEnabled = true
    private var showHints = true
    private var preview = true
    private var spaceSwitchesLanguage = false
    private var textScale = 1f
    private var minTouchMs = 0L                  // a touch shorter than this is ignored (a tremor, a brush)
    private var previewDigits = true
    private var contrast = false
    private var lastPreview = 0L
    private var wantTouch = true                 // the correction is on: the tap positions are worth working out
    private var wantLive = false                 // live calibration is on: each letter tap is reported raw

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val trail = Path()

    private class Pointer(val id: Int, val startKey: Key, val downX: Float, val downY: Float) {
        var key: Key? = startKey
        var popupKey: Key? = null
        var popupIndex = 0
        var swiping = false
        var cursorMoved = false
        var cursorAnchorX = downX
        var longFired = false
        var slid = false
        var lineDone = false
        var cursorRun = 0
        var longRun: Runnable? = null
        val downTime = SystemClock.uptimeMillis()
        var repeat: Runnable? = null
        val path = ArrayList<SwipePoint>()
    }

    // TalkBack: every key is a virtual view with a spoken name; double tap activates it.
    private val a11y = object : androidx.customview.widget.ExploreByTouchHelper(this) {
        override fun getVirtualViewAt(x: Float, y: Float): Int = page?.keys?.indexOfFirst { it.contains(x, y) }?.takeIf { it >= 0 } ?: HOST_ID
        override fun getVisibleVirtualViews(ids: MutableList<Int>) { page?.keys?.indices?.forEach { ids.add(it) } }
        override fun onPopulateNodeForVirtualView(id: Int, node: androidx.core.view.accessibility.AccessibilityNodeInfoCompat) {
            val k = page?.keys?.getOrNull(id) ?: return
            node.contentDescription = spoken(k)
            node.setBoundsInParent(android.graphics.Rect(k.left.toInt(), k.top.toInt(), k.right.toInt().coerceAtLeast(k.left.toInt() + 1), k.bottom.toInt().coerceAtLeast(k.top.toInt() + 1)))
            node.addAction(androidx.core.view.accessibility.AccessibilityNodeInfoCompat.ACTION_CLICK)
        }
        override fun onPerformActionForVirtualView(id: Int, action: Int, args: android.os.Bundle?): Boolean {
            if (action != androidx.core.view.accessibility.AccessibilityNodeInfoCompat.ACTION_CLICK) return false
            val k = page?.keys?.getOrNull(id) ?: return false
            listener?.onPress(k)
            if (k.type == KeyType.CHAR) listener?.onText(k, if (shift != 0) k.label.uppercase() else k.label) else listener?.onFunction(k, false)
            return true
        }
    }

    private fun spoken(k: Key): String = when (k.type) {
        KeyType.SHIFT -> context.getString(com.metrowin.keyboard.R.string.acc_shift)
        KeyType.BACKSPACE -> context.getString(com.metrowin.keyboard.R.string.acc_backspace)
        KeyType.ENTER -> context.getString(com.metrowin.keyboard.R.string.acc_enter)
        KeyType.SPACE -> context.getString(com.metrowin.keyboard.R.string.acc_space)
        KeyType.SYMBOLS -> context.getString(com.metrowin.keyboard.R.string.acc_symbols)
        KeyType.SYMBOLS_PAGE -> context.getString(com.metrowin.keyboard.R.string.acc_symbols_page, k.label)
        KeyType.EMOJI -> context.getString(com.metrowin.keyboard.R.string.acc_emoji)
        KeyType.LANGUAGE -> context.getString(com.metrowin.keyboard.R.string.acc_language)
        KeyType.CHAR -> k.label
    }

    init { androidx.core.view.ViewCompat.setAccessibilityDelegate(this, a11y) }
    override fun dispatchHoverEvent(event: MotionEvent): Boolean = a11y.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private val pointers = HashMap<Int, Pointer>()
    private var fadingTrail: List<SwipePoint>? = null
    private var fadeStart = 0L

    // --- configuration ----------------------------------------------------------------------------------------------

    fun setPage(p: KeyboardPage) { page = p; layoutKeys(); requestLayout(); invalidate(); a11y.invalidateRoot() }
    fun setColors(c: KeyboardColors) { if (colors == c) return; colors = c; invalidate() }
    fun setShift(state: Int) { if (shift != state) { shift = state; invalidate() } }
    /**
     * What the space bar says about the language: [name] (and its short [code]) of the keys, and [others], the languages that the
     * suggestions also come from, written after it as "English / Español" when there is room.
     */
    fun setLanguageName(name: String, others: List<SpaceLanguage> = emptyList(), code: String = "") {
        if (languageName == name && languageOthers == others && languageCode == code) return
        languageName = name; languageOthers = others; languageCode = code
        invalidateSpaces()
    }

    /** The numbers on the space bar: the speed and the counts of the text typed in this field, either or both, or [stats] null for none. */
    fun setSpaceStats(stats: SpaceStats?, speed: Boolean, counts: Boolean) {
        val shown = if (speed || counts) stats else null
        if (spaceStats == shown && spaceSpeed == speed && spaceCounts == counts) return
        spaceStats = shown; spaceSpeed = speed; spaceCounts = counts
        invalidateSpaces()
    }

    internal fun spaceStatsForTest() = spaceStats
    internal fun spaceLanguagesForTest() = listOf(languageName) + languageOthers.map { it.name }

    private fun invalidateSpaces() {
        val spaces = page?.keys?.filter { it.type == KeyType.SPACE }
        if (spaces.isNullOrEmpty()) { invalidate(); return }
        for (k in spaces) invalidate(k.left.toInt() - 2, k.top.toInt() - 2, k.right.toInt() + 2, k.bottom.toInt() + 2)
    }
    fun setEnterAction(icon: Icon, label: String?) { enterIcon = icon; enterLabel = label; invalidate() }
    fun setBackgroundImage(b: Bitmap?, dim: Int) { backgroundBitmap = b; bgDim = dim; invalidate() }
    fun setBehavior(longPress: Boolean, longPressMs: Int, swipe: Boolean, spaceCursor: Boolean, hints: Boolean, preview: Boolean = true) {
        this.preview = preview
        this.longPressEnabled = longPress; this.longPressMs = longPressMs.toLong(); this.swipeEnabled = swipe
        this.spaceCursorEnabled = spaceCursor; this.showHints = hints; invalidate()
    }
    fun setSpaceLanguageSwitch(on: Boolean) { spaceSwitchesLanguage = on }

    /** The precision pointing stick: on or off, at the left or the right, in its own [color] (0 for the accent colour of the keyboard). */
    fun setStick(on: Boolean, right: Boolean, color: Int) {
        stick.configure(on, right, color)
        page?.let { stick.layout(it.rows) }
        invalidate()
    }
    /** Whether the keyboard should work out where each letter was tapped (only the correction uses it). */
    fun setWantTouch(on: Boolean) { wantTouch = on }
    fun setWantLive(on: Boolean) { wantLive = on }
    /** Touch and drawing options that are not part of the page: text size in percent, shortest touch in ms, preview on digits, high contrast. (The split halves are [setSplit].) */
    fun setExtras(textPercent: Int, minTouchMs: Int, previewDigits: Boolean, contrast: Boolean) {
        this.textScale = textPercent / 100f; this.minTouchMs = minTouchMs.toLong(); this.previewDigits = previewDigits; this.contrast = contrast
        invalidate()
    }
    /** The touch correction learned by the calibration (see [Bias]); null for none. It changes only where touches land, never how the keys look. */
    fun setBias(c: DoubleArray?) { bias = c }
    fun setTouchSigma(sigma: Float) { touchSigma = sigma }
    /** The learned touch area of each letter key ([HitAreas]); null for plain keys. */
    fun setKeyAdjust(a: Map<Char, FloatArray>?) { keyAdjust = a }
    /** Holding the symbols key goes straight to the emoji, so the emoji key can be left out. */
    fun setHoldSymbolsEmoji(on: Boolean) { holdSymbolsEmoji = on }
    /** The places of the SpaceTask menu, opened by holding the space bar; none turns SpaceTask off. */
    fun setSpaceTask(items: List<TaskItem>) { taskItems = items; if (items.isEmpty()) closeTask() }

    /** The languages that the SpaceTask menu offers above its globe (none, or one, for no row); [current] is the one in use. */
    fun setSpaceLanguages(languages: List<TaskLanguage>, current: String) {
        if (taskLanguages == languages && taskLanguageNow == current) return
        taskLanguages = languages; taskLanguageNow = current
        if (taskPointer != null) invalidate()
    }

    private fun openTask(p: Pointer) {
        taskPointer = p; taskHover = -1; taskProgress = 0f; langOpen = false; langHover = -1; langProgress = 0f
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        taskAnim?.cancel()
        taskAnim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260; interpolator = android.view.animation.DecelerateInterpolator(1.4f)
            addUpdateListener { taskProgress = it.animatedValue as Float; invalidate() }
            start()
        }
        invalidate()
    }

    private fun closeTask() {
        taskAnim?.cancel(); taskAnim = null
        langAnim?.cancel(); langAnim = null
        if (taskPointer != null || taskHover != -1) { taskPointer = null; taskHover = -1; taskProgress = 0f; langOpen = false; langHover = -1; langProgress = 0f; invalidate() }
    }

    private fun spaceTop() = page?.keys?.firstOrNull { it.type == KeyType.SPACE }?.top ?: (height * 0.8f)

    /** The size of an item, and where the row of them sits: just above the space bar, across the width. */
    private fun taskItemSize() = minOf(dp(54f), (width - dp(16f)) / taskItems.size.coerceAtLeast(1) - dp(6f))
    private fun taskCentreY() = (spaceTop() - taskItemSize() * 0.85f).coerceAtLeast(taskItemSize() * 0.75f)

    private fun globeIndex() = taskItems.indexOfFirst { it.id == "language" }
    private fun languagesOffered() = taskLanguages.size > 1 && globeIndex() >= 0

    // The languages: a row of buttons above the icons, centred on the globe (kept inside the screen), one for each language in use.
    private fun langChipH() = dp(34f)
    private fun langChipW() = minOf(dp(66f), (width - dp(16f)) / taskLanguages.size.coerceAtLeast(1) - dp(8f)).coerceAtLeast(dp(36f))
    private fun langCentreY() = (taskCentreY() - taskItemSize() * 1.05f).coerceAtLeast(langChipH() / 2f + dp(24f))
    private fun langRowLeft(): Float {
        val n = taskLanguages.size
        val rowW = n * langChipW() + (n - 1) * dp(8f)
        val globeX = (width.toFloat() / taskItems.size.coerceAtLeast(1)) * (globeIndex() + 0.5f)
        return (globeX - rowW / 2f).coerceIn(dp(8f), maxOf(dp(8f), width - dp(8f) - rowW))
    }
    private fun langCentreX(i: Int) = langRowLeft() + langChipW() / 2f + i * (langChipW() + dp(8f))

    /** Where the icons begin: a finger above this, with the language row out, is choosing a language and not an icon. */
    private fun iconBandTop() = taskCentreY() - taskItemSize() * 0.55f

    private fun setLangOpen(open: Boolean) {
        if (langOpen == open) return
        langOpen = open
        if (!open) langHover = -1
        langAnim?.cancel()
        langAnim = android.animation.ValueAnimator.ofFloat(langProgress, if (open) 1f else 0f).apply {
            duration = if (open) 200 else 110
            interpolator = if (open) android.view.animation.OvershootInterpolator(1.1f) else android.view.animation.DecelerateInterpolator()
            addUpdateListener { langProgress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    /**
     * The item under the finger: the one in the column of the finger, once the finger is above the space bar. On the globe, when there is
     * more than one language, a row of them comes out above it; the finger can slide up to one of them (and the row stays out for as long as
     * the finger is above the icons, so that going to a button that is not straight above the globe does not close it).
     */
    private fun updateTaskHover(x: Float, y: Float) {
        val n = taskItems.size
        if (n == 0 || y > spaceTop() - dp(4f)) {
            if (taskHover != -1 || langOpen) { taskHover = -1; setLangOpen(false); invalidate() }
            return
        }
        val offered = languagesOffered()
        val column = (x / (width.toFloat() / n)).toInt().coerceIn(0, n - 1)
        var item = column
        var lang = -1
        if (offered && langOpen && y < iconBandTop()) {
            // On the row of languages: the nearest button in the direction across (the globe stays the item, for its label and highlight).
            item = globeIndex()
            lang = (0 until taskLanguages.size).minByOrNull { kotlin.math.abs(langCentreX(it) - x) } ?: -1
        } else if (offered) {
            setLangOpen(column == globeIndex())
        }
        if (item != taskHover || lang != langHover) {
            val changed = item != taskHover || lang != langHover
            taskHover = item; langHover = lang
            if (changed) performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            invalidate()
        }
    }

    private fun drawTask(canvas: Canvas, c: KeyboardColors) {
        if (taskPointer == null || taskItems.isEmpty()) return
        val pr = taskProgress.coerceIn(0f, 1f)
        // The keys step back, and the menu rises out of the space bar, one place after the other.
        canvas.drawColor(ColorMath.withAlpha(c.background, (0xC8 * pr).toInt()))
        val n = taskItems.size
        val size = taskItemSize()
        val cell = width.toFloat() / n
        val cy = taskCentreY()
        val rise = dp(26f)
        taskItems.forEachIndexed { i, item ->
            val t = (pr * 1.5f - i * 0.06f).coerceIn(0f, 1f)
            val scale = 0.35f + 0.65f * t
            val cx = cell * (i + 0.5f)
            val y = cy + (1f - t) * rise
            val hover = i == taskHover
            val r = size / 2f * scale * (if (hover) 1.14f else 1f)
            keyPaint.style = Paint.Style.FILL
            keyPaint.color = ColorMath.withAlpha(if (hover) c.accent else c.key, (0xFF * t).toInt())
            canvas.drawCircle(cx, y - (if (hover) dp(6f) else 0f), r, keyPaint)
            iconPaint.color = ColorMath.withAlpha(if (hover) c.onAccent else c.text, (0xFF * t).toInt())
            Icons.draw(canvas, item.icon, cx, y - (if (hover) dp(6f) else 0f), r * 1.0f, iconPaint)
        }
        val chips = languagesOffered() && langProgress > 0.01f
        if (chips) drawLanguages(canvas, c)
        if (taskHover >= 0) {
            textPaint.color = c.text; textPaint.textSize = dp(15f); textPaint.typeface = Fonts.semibold(context)
            val m = textPaint.fontMetrics
            // The name of what the finger is on: of the language when it is on one, above the row of them when it is out.
            val text = if (langHover >= 0) taskLanguages[langHover].name else taskItems[taskHover].label
            val baseY = if (chips) langCentreY() - langChipH() / 2f - dp(14f) else cy - size * 0.95f
            canvas.drawText(text, width / 2f, baseY.coerceAtLeast(dp(14f)) - (m.ascent + m.descent) / 2f, textPaint)
        }
    }

    /** The row of languages: round-ended buttons that rise out of the globe, the one in use outlined, the one under the finger in colour. */
    private fun drawLanguages(canvas: Canvas, c: KeyboardColors) {
        val pr = langProgress.coerceIn(0f, 1.2f)
        val w = langChipW(); val h = langChipH()
        val cy = langCentreY()
        val globeX = (width.toFloat() / taskItems.size) * (globeIndex() + 0.5f)
        taskLanguages.forEachIndexed { i, l ->
            val t = (pr * 1.4f - i * 0.07f).coerceIn(0f, 1.15f)
            val a = (255 * t.coerceIn(0f, 1f)).toInt()
            val hover = i == langHover
            val current = l.id == taskLanguageNow
            // Each button comes out of the globe: it starts at the globe's column and ends at its place.
            val x = globeX + (langCentreX(i) - globeX) * t.coerceAtMost(1f)
            val y = cy + (1f - t.coerceAtMost(1f)) * dp(16f) - (if (hover) dp(4f) else 0f)
            val sc = (0.5f + 0.5f * t) * (if (hover) 1.1f else 1f)
            rect.set(x - w / 2f * sc, y - h / 2f * sc, x + w / 2f * sc, y + h / 2f * sc)
            keyPaint.style = Paint.Style.FILL
            keyPaint.color = ColorMath.withAlpha(if (hover) c.accent else c.key, a)
            canvas.drawRoundRect(rect, h / 2f, h / 2f, keyPaint)
            if (current && !hover) {
                strokePaint.color = ColorMath.withAlpha(c.accent, a); strokePaint.strokeWidth = dp(2f)
                canvas.drawRoundRect(rect, h / 2f, h / 2f, strokePaint)
            }
            textPaint.color = ColorMath.withAlpha(if (hover) c.onAccent else c.text, a)
            textPaint.textSize = dp(if (l.label.length > 3) 13f else 15f); textPaint.typeface = Fonts.semibold(context)
            val m = textPaint.fontMetrics
            canvas.drawText(l.label, x, y - (m.ascent + m.descent) / 2f, textPaint)
        }
    }

    /** For each letter key near a tap, how likely it is the key meant: a Gaussian of the distance from the tap to the key centre in key sizes. */
    private fun touchLikelihood(rawX: Float, rawY: Float): Map<Char, Float> {
        val (x, y) = corrected(rawX, rawY)
        val out = HashMap<Char, Float>()
        for (k in page?.keys.orEmpty()) {
            if (k.type != KeyType.CHAR || k.label.length != 1 || !k.label[0].isLetter()) continue
            val d = hypot((x - k.centerX) / k.width, (y - k.centerY) / k.height)
            if (d > 2.5f * touchSigma) continue          // the likelihood would be under 0.05 and is dropped anyway
            val p = kotlin.math.exp(-d * d / (2 * touchSigma * touchSigma))
            if (p > 0.05f) out[k.label[0].lowercaseChar()] = p
        }
        return out
    }
    /** Draws the keys as two halves with [gapPct] percent of the width between them (for tablets and foldables). */
    fun setSplit(on: Boolean, gapPct: Int) {
        if (splitOn == on && splitGapPct == gapPct) return
        splitOn = on; splitGapPct = gapPct.coerceIn(8, 50)
        layoutKeys(); invalidate()
    }

    fun setMetrics(heightPct: Int, gapDp: Int, widthPct: Int, align: String) {
        if (this.heightPct == heightPct && this.gapDp == gapDp.toFloat() && this.widthPct == widthPct && this.align == align) return
        this.heightPct = heightPct; this.gapDp = gapDp.toFloat(); this.widthPct = widthPct; this.align = align
        requestLayout(); layoutKeys(); invalidate()
    }

    /** Centres of the letter keys in view coordinates, for the swipe decoder; and the width of a key. */
    fun letterCenters(): Map<Char, SwipePoint> {
        val out = HashMap<Char, SwipePoint>()
        page?.keys?.forEach { k -> if (k.type == KeyType.CHAR && k.label.length == 1 && k.label[0].isLetter()) out[k.label[0].lowercaseChar()] = SwipePoint(k.centerX, k.centerY) }
        return out
    }

    fun keyWidth(): Float = page?.keys?.firstOrNull { it.type == KeyType.CHAR }?.width ?: dp(36f)

    // --- layout -----------------------------------------------------------------------------------------------------

    private fun baseRowHeight(): Float {
        val land = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        return dp(if (land) 40f else 52f) * heightPct / 100f
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val rows = page?.rows?.size ?: 4
        val gap = dp(gapDp)
        val h = (rows * baseRowHeight() + (rows + 1) * gap + dp(2f)).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { layoutKeys() }

    private fun layoutKeys() {
        placeKeys()
        page?.let { stick.layout(it.rows) }
    }

    private fun placeKeys() {
        val p = page ?: return
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val gap = dp(gapDp)
        val contentW = w * widthPct / 100f
        val offset = when (align) { "left" -> 0f; "right" -> w - contentW; else -> (w - contentW) / 2f }
        val rowH = (h - gap * (p.rows.size + 1) - dp(2f)) / p.rows.size
        if (splitOn && p.splittable) { layoutSplit(p, offset, contentW, gap, rowH); return }
        p.rows.forEachIndexed { r, row ->
            val total = row.sumOf { it.weight.toDouble() }.toFloat()
            val unit = (contentW - gap * (row.size + 1)) / total
            var x = offset + gap
            val top = gap + r * (rowH + gap)
            for (k in row) {
                k.left = x; k.right = x + unit * k.weight; k.top = top; k.bottom = top + rowH
                x = k.right + gap
            }
        }
    }

    /**
     * Two halves with a gap between them. A key belongs to the left half if its centre is in the left half of the row (so z x c v | b n m,
     * and half a space bar on each side). Both halves of a row use the same key size, the one that makes the fuller half fit; what is left
     * in the lighter half goes to the outer key if it is a function key (shift, backspace, enter), so those still reach the edge, and
     * otherwise stays empty at the outer edge, like the stagger of the rows of a keyboard.
     */
    private fun layoutSplit(p: KeyboardPage, offset: Float, contentW: Float, gap: Float, rowH: Float) {
        val mid = contentW * splitGapPct / 100f
        val half = (contentW - mid) / 2f
        p.rows.forEachIndexed { r, row ->
            val top = gap + r * (rowH + gap)
            val total = row.sumOf { it.weight.toDouble() }.toFloat()
            val left = ArrayList<Key>(); val right = ArrayList<Key>()
            // A split space bar is a semantic pair, not two ordinary weighted keys. With
            // both the emoji and language keys present, the left half's weighted centre
            // can fall just to the right of the row midpoint; a generic midpoint split
            // would then put BOTH space halves on the right. Keep the unlabelled half
            // under the left thumb and SPACE_RIGHT_HALF under the right thumb.
            val hasSplitSpacePair = row.any { it.type == KeyType.SPACE && it.label == SPACE_RIGHT_HALF } &&
                row.count { it.type == KeyType.SPACE } == 2
            var before = 0f
            for (k in row) {
                val centre = before + k.weight / 2f
                before += k.weight
                if (hasSplitSpacePair && k.type == KeyType.SPACE) {
                    if (k.label == SPACE_RIGHT_HALF) right += k else left += k
                } else if (centre <= total / 2f + 0.001f) left += k else right += k
            }
            val wl = left.sumOf { it.weight.toDouble() }.toFloat(); val wr = right.sumOf { it.weight.toDouble() }.toFloat()
            val fitLeft = if (wl > 0f) (half - gap * (left.size + 1)) / wl else Float.MAX_VALUE
            val fitRight = if (wr > 0f) (half - gap * (right.size + 1)) / wr else Float.MAX_VALUE
            val unit = maxOf(minOf(fitLeft, fitRight), 1f)
            // The left half starts at the outer edge; its spare room goes to its first key if that is a function key.
            var x = offset + gap
            val spareLeft = maxOf(0f, half - gap * (left.size + 1) - unit * wl)
            left.forEachIndexed { i, k ->
                val extra = if (i == 0 && k.special) spareLeft else 0f
                k.left = x; k.right = x + unit * k.weight + extra; k.top = top; k.bottom = top + rowH
                x = k.right + gap
            }
            // The right half starts at the gap; its spare room goes to its last key if that is a function key.
            x = offset + half + mid + gap
            val spareRight = maxOf(0f, half - gap * (right.size + 1) - unit * wr)
            right.forEachIndexed { i, k ->
                val extra = if (i == right.lastIndex && k.special) spareRight else 0f
                k.left = x; k.right = x + unit * k.weight + extra; k.top = top; k.bottom = top + rowH
                x = k.right + gap
            }
        }
    }

    // --- drawing ----------------------------------------------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        val c = colors ?: return
        val p = page ?: return
        drawBackground(canvas, c)
        val corner = dp(c.cornerDp)
        for (k in p.keys) drawKey(canvas, k, c, corner)
        stick.draw(canvas, c)
        drawPopup(canvas, c)
        drawPreview(canvas, c)
        drawTrail(canvas, c)
        drawTask(canvas, c)
    }

    private fun drawBackground(canvas: Canvas, c: KeyboardColors) {
        canvas.drawColor(c.background)
        val bmp = backgroundBitmap ?: return
        val scale = maxOf(width / bmp.width.toFloat(), height / bmp.height.toFloat())
        val dw = bmp.width * scale; val dh = bmp.height * scale
        rect.set((width - dw) / 2f, (height - dh) / 2f, (width + dw) / 2f, (height + dh) / 2f)
        canvas.drawBitmap(bmp, null, rect, bgPaint)
        // The dim keeps the keys readable over any picture.
        canvas.drawColor(ColorMath.withAlpha(if (c.dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), bgDim * 255 / 100))
    }

    private fun isPressed(k: Key): Boolean = pointers.isNotEmpty() && pointers.values.any { it.key === k && it.popupKey == null && !it.swiping }

    private fun drawKey(canvas: Canvas, k: Key, c: KeyboardColors, corner: Float) {
        val pressed = isPressed(k)
        val isEnter = k.type == KeyType.ENTER
        val shiftOn = k.type == KeyType.SHIFT && shift != 0
        val fill = when {
            pressed -> c.keyPressed
            isEnter || shiftOn && c.style == ThemeStyle.CLASSIC -> c.accent
            k.special -> c.special
            else -> c.key
        }
        if (pressed) { val inset = minOf(k.width, k.height) * 0.05f; rect.set(k.left + inset, k.top + inset, k.right - inset, k.bottom - inset) }
        else rect.set(k.left, k.top, k.right, k.bottom)
        keyPaint.color = fill
        canvas.drawRoundRect(rect, corner, corner, keyPaint)
        if ((c.strokeDp > 0f || contrast) && !pressed) {
            strokePaint.color = if (contrast) c.text else c.stroke; strokePaint.strokeWidth = dp(if (contrast) 1.6f else c.strokeDp)
            canvas.drawRoundRect(rect, corner, corner, strokePaint)
        }
        val fg = when {
            isEnter || (pressed && c.style != ThemeStyle.CLASSIC) -> if (isEnter) c.onAccent else ColorMath.onColor(fill)
            shiftOn && c.style == ThemeStyle.CLASSIC -> c.onAccent
            pressed -> c.onAccent
            else -> c.text
        }
        iconPaint.color = fg
        val cx = k.centerX; val cy = k.centerY
        val iconSize = minOf(k.height, k.width) * 0.46f
        when (k.type) {
            KeyType.SHIFT -> Icons.draw(canvas, if (shift == 2) Icon.SHIFT_LOCK else Icon.SHIFT, cx, cy, iconSize, iconPaint.apply { color = if (shiftOn && c.style != ThemeStyle.CLASSIC) c.accent else fg })
            KeyType.BACKSPACE -> Icons.draw(canvas, Icon.BACKSPACE, cx, cy, iconSize, iconPaint)
            KeyType.ENTER -> if (enterLabel != null) drawLabel(canvas, enterLabel!!, cx, cy, k.height * 0.30f, fg, true) else Icons.draw(canvas, enterIcon, cx, cy, iconSize, iconPaint)
            KeyType.EMOJI -> Icons.draw(canvas, Icon.EMOJI, cx, cy, iconSize, iconPaint)
            KeyType.LANGUAGE -> Icons.draw(canvas, Icon.GLOBE, cx, cy, iconSize, iconPaint)
            KeyType.SPACE -> drawSpace(canvas, k, c)
            KeyType.SYMBOLS, KeyType.SYMBOLS_PAGE -> drawLabel(canvas, k.label, cx, cy, k.height * 0.30f, fg, false)
            KeyType.CHAR -> {
                val label = if (shift != 0) k.label.uppercase() else k.label
                drawLabel(canvas, label, cx, cy, k.height * (if (label.length > 1) 0.30f else 0.42f), fg, false)
                if (showHints && k.hint != null) {
                    hintPaint.color = c.subtle; hintPaint.textSize = k.height * 0.22f
                    canvas.drawText(k.hint, k.right - dp(5f), k.top + k.height * 0.28f, hintPaint)
                }
            }
        }
    }

    // --- the space bar: the language(s), and the numbers of what is being typed ---------------------------------------------------

    private fun measure(text: String, size: Float): Float {
        textPaint.typeface = Fonts.light(context); textPaint.textSize = size * textScale
        return textPaint.measureText(text)
    }

    /** The lines of numbers that this space bar writes (longest first): all of them on the one bar; counts left and speed right on a split one. */
    private fun statLines(split: Boolean, rightHalf: Boolean): List<String> {
        val s = spaceStats ?: return emptyList()
        val show = SpaceLabels.forHalf(split, rightHalf)
        val counts = if (spaceCounts && show != SpaceLabels.Show.SPEED)
            context.getString(com.metrowin.keyboard.R.string.space_counts_long, s.words, s.letters) to context.getString(com.metrowin.keyboard.R.string.space_counts_short, s.words, s.letters)
        else null
        val speed = if (spaceSpeed && show != SpaceLabels.Show.COUNTS) {
            val w = s.wpm
            if (w != null) context.getString(com.metrowin.keyboard.R.string.space_wpm_long, w) to context.getString(com.metrowin.keyboard.R.string.space_wpm_short, w)
            else context.getString(com.metrowin.keyboard.R.string.space_wpm_none_long) to context.getString(com.metrowin.keyboard.R.string.space_wpm_none_short)
        } else null
        return SpaceLabels.statVariants(counts, speed)
    }

    private fun drawSpace(canvas: Canvas, k: Key, c: KeyboardColors) {
        val right = k.label == SPACE_RIGHT_HALF
        val split = (page?.keys?.count { it.type == KeyType.SPACE } ?: 1) > 1
        val showLanguage = languageName.isNotEmpty() && !right
        val lines = statLines(split, right)
        if (!showLanguage && lines.isEmpty()) return
        val h = k.height; val cx = k.centerX; val cy = k.centerY
        val maxW = k.width - dp(14f)
        val two = showLanguage && lines.isNotEmpty()
        if (showLanguage) drawLanguages(canvas, cx, if (two) cy - h * 0.14f else cy, maxW, h, c)
        if (lines.isNotEmpty()) {
            val size = h * (if (two) 0.20f else 0.24f)
            val (text, scale) = SpaceLabels.pick(lines, maxW, 0.7f) { measure(it, size) }
            drawLabel(canvas, text, cx, if (showLanguage) cy + h * 0.21f else cy, size * scale, ColorMath.withAlpha(c.text, 0x78), false)
        }
    }

    /** "English", or "English / Español" with the language of the keys first and the others fainter; shorter forms when there is no room. */
    private fun drawLanguages(canvas: Canvas, cx: Float, cy: Float, maxW: Float, h: Float, c: KeyboardColors) {
        val own = SpaceLanguage(languageName, languageCode.ifEmpty { languageName.take(2).uppercase() })
        val size = h * 0.26f
        val (label, scale) = SpaceLabels.pick(SpaceLabels.languageVariants(own, languageOthers), maxW, 0.72f) { measure(it.text(), size) }
        val s = size * scale
        val rest = if (label.others.isEmpty()) "" else LanguageLabel.SEPARATOR + label.others.joinToString(LanguageLabel.SEPARATOR)
        val ownW = measure(label.current, s); val restW = if (rest.isEmpty()) 0f else measure(rest, s)
        val left = cx - (ownW + restW) / 2f
        drawLabel(canvas, label.current, left + ownW / 2f, cy, s, ColorMath.withAlpha(c.text, 0x90), false)
        if (rest.isNotEmpty()) drawLabel(canvas, rest, left + ownW + restW / 2f, cy, s, ColorMath.withAlpha(c.text, 0x58), false)
    }

    private fun drawLabel(canvas: Canvas, text: String, cx: Float, cy: Float, size: Float, color: Int, bold: Boolean) {
        textPaint.color = color; textPaint.textSize = size * textScale
        textPaint.typeface = if (bold) Fonts.semibold(context) else Fonts.light(context)
        val m = textPaint.fontMetrics
        canvas.drawText(text, cx, cy - (m.ascent + m.descent) / 2f, textPaint)
    }

    /** The big letter above the finger while a key is down, in the accent colour, as on Windows Phone. */
    private fun drawPreview(canvas: Canvas, c: KeyboardColors) {
        if (!preview) return
        for (p in pointers.values) {
            val k = p.key ?: continue
            if (k.type != KeyType.CHAR || p.popupKey != null || p.swiping || k.label.isEmpty()) continue
            if (!previewDigits && !k.label[0].isLetter()) continue
            val w = maxOf(k.width * 1.35f, dp(52f)); val h = k.height * 1.3f
            var left = k.centerX - w / 2f
            left = left.coerceIn(0f, maxOf(0f, width - w))
            val top = maxOf(0f, k.top - h - dp(4f))
            rect.set(left, top, left + w, top + h)
            keyPaint.color = c.accent
            canvas.drawRect(rect, keyPaint)
            val label = if (shift != 0) k.label.uppercase() else k.label
            drawLabel(canvas, label, rect.centerX(), rect.centerY(), h * 0.55f, c.onAccent, false)
        }
    }

    // --- long-press bar ---------------------------------------------------------------------------------------------

    private fun popupGeometry(p: Pointer): FloatArray? {
        val k = p.popupKey ?: return null
        val items = k.popups.size
        val itemW = maxOf(k.width, dp(40f))
        val total = itemW * items
        val reversed = k.centerX > width * 0.6f
        var left = if (reversed) k.centerX + itemW / 2f - total else k.centerX - itemW / 2f
        left = left.coerceIn(0f, maxOf(0f, width - total))
        val h = k.height * 1.05f
        val top = maxOf(0f, k.top - h - dp(2f))
        return floatArrayOf(left, top, itemW, h, if (reversed) 1f else 0f)
    }

    private fun drawPopup(canvas: Canvas, c: KeyboardColors) {
        for (p in pointers.values) {
            val k = p.popupKey ?: continue
            val g = popupGeometry(p) ?: continue
            val left = g[0]; val top = g[1]; val itemW = g[2]; val h = g[3]
            val reversed = g[4] == 1f
            val total = itemW * k.popups.size
            rect.set(left, top, left + total, top + h)
            keyPaint.color = c.popup
            val corner = dp(maxOf(c.cornerDp, 6f))
            canvas.drawRoundRect(rect, corner, corner, keyPaint)
            k.popups.forEachIndexed { i, s ->
                val x = if (reversed) left + total - (i + 1) * itemW else left + i * itemW
                if (i == p.popupIndex) {
                    rect.set(x + dp(2f), top + dp(2f), x + itemW - dp(2f), top + h - dp(2f))
                    keyPaint.color = c.accent
                    canvas.drawRoundRect(rect, corner, corner, keyPaint)
                }
                val shown = if (shift != 0) s.uppercase() else s
                drawLabel(canvas, shown, x + itemW / 2f, top + h / 2f, h * 0.45f, if (i == p.popupIndex) c.onAccent else c.text, false)
            }
        }
    }

    private fun drawTrail(canvas: Canvas, c: KeyboardColors) {
        val live = pointers.values.firstOrNull { it.swiping }?.path
        val pts = live ?: fadingTrail ?: return
        var alpha = 0xC0
        if (live == null) {
            val t = (SystemClock.uptimeMillis() - fadeStart) / 280f
            if (t >= 1f) { fadingTrail = null; return }
            alpha = (0xC0 * (1f - t)).toInt()
            postInvalidateOnAnimation()
        }
        if (pts.size < 2) return
        trail.reset()
        trail.moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) trail.lineTo(pts[i].x, pts[i].y)
        trailPaint.color = ColorMath.withAlpha(c.accent, alpha)
        trailPaint.strokeWidth = dp(7f)
        canvas.drawPath(trail, trailPaint)
    }

    // --- touch ------------------------------------------------------------------------------------------------------

    private fun corrected(x: Float, y: Float): Pair<Float, Float> {
        val ref = page?.keys?.firstOrNull { it.type == KeyType.CHAR }
        // While a calibration runs the keyboard uses what the calibration has learned so far, not the saved correction.
        val running = Calibrator.current
        val b = if (running != null) running.liveBias else bias
        return if (b != null && ref != null) Bias.correct(x, y, width, height, ref.width, ref.height, b) else x to y
    }

    private fun keyAt(rawX: Float, rawY: Float): Key? {
        val keys = page?.keys ?: return null
        // The learned correction of where the finger lands.
        val (x, y) = corrected(rawX, rawY)
        var best: Key? = null
        var bestD = Float.MAX_VALUE
        for (k in keys) {
            val d = k.distanceSq(x, y)
            if (d == 0f) return k
            if (d < bestD) { bestD = d; best = k }
        }
        // A touch far outside the keyboard is not a key press.
        if (bestD > dp(14f) * dp(14f)) return null
        return refine(best, x, y, keys)
    }

    /** With learned touch areas (see [HitAreas]), a tap near the border of two letter keys goes to the one whose own area it is closer to. */
    private fun refine(nominal: Key?, x: Float, y: Float, keys: List<Key>): Key? {
        val adj = keyAdjust
        if (adj == null || nominal == null || !isLetter(nominal)) return nominal
        var best = nominal; var bestS = Float.MAX_VALUE
        for (k in keys) {
            if (!isLetter(k) || kotlin.math.abs(x - k.centerX) > 1.2f * k.width || kotlin.math.abs(y - k.centerY) > 1.2f * k.height) continue
            val s = HitAreas.score(x, y, k.centerX, k.centerY, k.width, k.height, adj[k.label[0].lowercaseChar()])
            if (s < bestS) { bestS = s; best = k }
        }
        return best
    }

    private fun isLetter(k: Key) = k.type == KeyType.CHAR && k.label.length == 1 && k.label[0].isLetter()

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                down(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) move(e.getPointerId(i), e.getX(i), e.getY(i))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                up(e.getPointerId(i), e.getX(i), e.getY(i), cancel = false)
            }
            MotionEvent.ACTION_CANCEL -> { stick.cancel(); for (id in pointers.keys.toList()) up(id, 0f, 0f, cancel = true) }
        }
        return true
    }

    private fun down(id: Int, x: Float, y: Float) {
        // The stick has the corner where four keys meet; not while the SpaceTask menu is open over the keys.
        if (taskPointer == null && stick.begin(id, x, y)) return
        val key = keyAt(x, y) ?: return
        val p = Pointer(id, key, x, y)
        p.path += SwipePoint(x, y)
        pointers[id] = p
        listener?.onPress(key)
        when (key.type) {
            KeyType.BACKSPACE -> {
                listener?.onFunction(key, false)
                scheduleRepeat(p)
            }
            else -> if (canLongPress(key)) { val r = longPressRunnable(p); p.longRun = r; postDelayed(r, if (key.type == KeyType.SPACE && taskItems.isNotEmpty()) maxOf(longPressMs, 380L) else longPressMs) }
        }
        invalidateKey(key)
    }

    /** Redraws only the band of the keyboard where [k] and what rises above it (the preview, the long-press bar) are; the rest did not change. */
    private fun invalidateKey(k: Key) =
        invalidate(0, (k.top - k.height * 1.7f).toInt().coerceAtLeast(0), width, k.bottom.toInt() + 1)

    private fun canLongPress(key: Key) = when (key.type) {
        KeyType.CHAR -> longPressEnabled && key.popups.isNotEmpty()
        KeyType.SHIFT -> true
        KeyType.SPACE -> taskItems.isNotEmpty() || spaceSwitchesLanguage
        KeyType.SYMBOLS -> holdSymbolsEmoji
        KeyType.LANGUAGE -> true
        else -> false
    }

    private fun longPressRunnable(p: Pointer) = object : Runnable {
        override fun run() {
            if (pointers[p.id] !== p || p.swiping || p.cursorMoved) return
            val k = p.key ?: return
            if (k !== p.startKey) return
            p.longFired = true
            if (k.type == KeyType.SHIFT) { listener?.onShiftLongPress(); return }
            if (k.type == KeyType.LANGUAGE) { performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); listener?.onLanguageLongPress(); return }
            if (k.type == KeyType.SYMBOLS) { performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); listener?.onFunction(Key(KeyType.EMOJI), false); return }
            if (k.type == KeyType.SPACE && taskItems.isNotEmpty()) { openTask(p); return }
            if (k.type == KeyType.SPACE) { performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); listener?.onFunction(Key(KeyType.LANGUAGE), false); return }
            p.popupKey = k; p.popupIndex = 0
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            invalidate()
        }
    }

    private fun scheduleRepeat(p: Pointer) {
        var delay = maxOf(longPressMs, 320L)
        val r = object : Runnable {
            override fun run() {
                if (pointers[p.id] !== p) return
                listener?.onFunction(p.startKey, true)
                delay = (delay * 0.85).toLong().coerceAtLeast(45L)
                postDelayed(this, if (delay < 120L) 45L else delay)
            }
        }
        postDelayed(r, delay)
        p.repeat = r
    }

    private fun move(id: Int, x: Float, y: Float) {
        if (stick.move(id, x, y)) return
        val p = pointers[id] ?: return
        if (taskPointer === p) { updateTaskHover(x, y); return }
        p.path += SwipePoint(x, y)
        val start = p.startKey

        if (p.popupKey != null) {
            val g = popupGeometry(p) ?: return
            val idx = if (g[4] == 1f) ((g[0] + g[2] * p.popupKey!!.popups.size - x) / g[2]).toInt() else ((x - g[0]) / g[2]).toInt()
            val n = p.popupKey!!.popups.size
            val clamped = idx.coerceIn(0, n - 1)
            if (clamped != p.popupIndex) { p.popupIndex = clamped; invalidate() }
            return
        }
        if (p.swiping) {
            val now = SystemClock.uptimeMillis()
            if (now - lastPreview > 90) { lastPreview = now; listener?.onSwipePreview(p.path.map { pt -> corrected(pt.x, pt.y).let { SwipePoint(it.first, it.second) } }) }
            invalidate(); return
        }

        // Where the pointing stick is, it moves the cursor, and the space bar does not.
        if (start.type == KeyType.SPACE && spaceCursorEnabled && !stick.isPresent) {
            // A long slide in one direction goes on by words; a second finger on the keys selects while the cursor moves.
            val word = abs(p.cursorRun) >= 12
            val step = dp(if (word) 34f else 14f)
            val dx = x - p.cursorAnchorX
            if (abs(dx) >= step) {
                val steps = (dx / step).toInt()
                p.cursorAnchorX += steps * step
                p.cursorMoved = true
                p.cursorRun = if ((p.cursorRun > 0) == (steps > 0) && p.cursorRun != 0) p.cursorRun + steps else steps
                listener?.onCursorMoveMode(steps, pointers.size > 1, word)
            }
            return
        }
        if (start.type == KeyType.BACKSPACE) {
            // Slide left: a word back for each step. Slide up: everything to the start of the line.
            val dx = x - p.cursorAnchorX
            if (dx < -dp(38f)) {
                p.repeat?.let { removeCallbacks(it) }
                p.slid = true; p.cursorAnchorX = x
                listener?.onBackspaceSlide(1)
            } else if (y - p.downY < -dp(48f) && !p.lineDone) {
                p.repeat?.let { removeCallbacks(it) }
                p.slid = true; p.lineDone = true
                listener?.onBackspaceSlide(-1)
            }
            return
        }

        val travelled = hypot(x - p.downX, y - p.downY)
        if (swipeEnabled && start.type == KeyType.CHAR && start.label.length == 1 && start.label[0].isLetter() && !p.longFired &&
            travelled > maxOf(start.width, dp(34f)) * 0.95f
        ) {
            p.swiping = true
            p.key = null
            invalidate()
            return
        }
        // Slide to another key: the highlight follows the finger and the key under it at release is the one typed.
        val under = keyAt(x, y)
        if (under !== p.key && start.type != KeyType.BACKSPACE) { p.key = under; invalidate() }
    }

    private fun up(id: Int, x: Float, y: Float, cancel: Boolean) {
        if (stick.end(id)) return
        val p = pointers.remove(id) ?: return
        p.repeat?.let { removeCallbacks(it) }
        p.longRun?.let { removeCallbacks(it) }
        if (taskPointer === p) {
            val chosen = taskHover
            val language = langHover
            closeTask()
            if (!cancel && language >= 0) taskLanguages.getOrNull(language)?.let { listener?.onSpaceLanguage(it.id) }
            else if (!cancel && chosen >= 0) taskItems.getOrNull(chosen)?.let { listener?.onSpaceTask(it.id) }
            invalidate()
            return
        }
        if (!cancel) {
            when {
                p.popupKey != null -> {
                    val k = p.popupKey!!
                    k.popups.getOrNull(p.popupIndex)?.let {
                        page?.let { pg -> Calibrator.current?.tap(p.downX, p.downY, pg.keys, width, height, k, it) }
                        listener?.onPopupText(if (shift != 0) it.uppercase() else it)
                    }
                }
                p.swiping -> {
                    p.path += SwipePoint(x, y)
                    fadingTrail = p.path.toList(); fadeStart = SystemClock.uptimeMillis()
                    listener?.onSwipe(p.path.map { pt -> corrected(pt.x, pt.y).let { SwipePoint(it.first, it.second) } })
                }
                p.cursorMoved || p.longFired -> {}
                p.startKey.type == KeyType.BACKSPACE -> {}
                // A touch that is too short to be meant (a tremor, a brush of the thumb) types nothing.
                minTouchMs > 0 && SystemClock.uptimeMillis() - p.downTime < minTouchMs -> {}
                else -> {
                    val k = p.key ?: keyAt(x, y)
                    if (k != null) {
                        page?.let { Calibrator.current?.tap(p.downX, p.downY, it.keys, width, height, k, if (k.type == KeyType.CHAR) k.label else "") }
                        if (k.type == KeyType.CHAR) {
                            if (k.label.length == 1 && k.label[0].isLetter()) {
                                if (wantTouch) listener?.onTouch(touchLikelihood(p.downX, p.downY))
                                val ref = page?.keys?.firstOrNull { it.type == KeyType.CHAR }
                                if (wantLive && ref != null && Calibrator.current == null) listener?.onTap(com.metrowin.keyboard.calibration.LiveTap(p.downX, p.downY, width, height, ref.width, ref.height, k.label[0].lowercaseChar(), k.centerX, k.centerY))
                            }
                            listener?.onText(k, if (shift != 0) k.label.uppercase() else k.label)
                        }
                        else listener?.onFunction(k, false)
                    }
                }
            }
        }
        if (p.swiping || p.popupKey != null || p.cursorMoved || p.slid || cancel) invalidate() else { invalidateKey(p.startKey); p.key?.takeIf { it !== p.startKey }?.let { invalidateKey(it) } }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        pointers.clear(); closeTask(); stick.detach()
    }
}
