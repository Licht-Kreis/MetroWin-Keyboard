package com.metrowin.keyboard.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.metrowin.keyboard.K
import com.metrowin.keyboard.Prefs
import com.metrowin.keyboard.R
import com.metrowin.keyboard.theme.KeyboardColors
import com.metrowin.keyboard.translate.Providers
import com.metrowin.keyboard.translate.TranslateLanguages
import com.metrowin.keyboard.translate.Translator
import org.json.JSONArray
import org.json.JSONObject

/**
 * Translate what is in the field (the selection, or all of it) or what was last copied, and put the result back, next to the text, or on
 * the clipboard. Two cards, the text and its translation, between a header with the two languages and a row of three actions. The
 * languages are picked from a grid that starts with the ones used last; past translations are in the history. The text goes to the
 * chosen service only when the panel is opened or the arrow is tapped.
 */
class TranslatePanel(context: Context, private val translator: Translator, private val prefs: Prefs) : LinearLayout(context) {
    interface Listener {
        fun onBack()
        /** The text to translate from the field, and whether it is a selection. */
        fun readField(): Pair<String, Boolean>
        fun readClipboard(): String?
        fun replace(text: String, wasSelection: Boolean)
        fun insert(text: String)
        fun copy(text: String)
        fun openSettings()
        /** The languages last used in the app being typed in, if any. */
        fun loadPair(): Pair<String, String>? = null
        fun savePair(source: String, target: String) {}
        /** Whether typing is private now (incognito): nothing is kept in the history. */
        fun isPrivate(): Boolean = false
    }

    var listener: Listener? = null
    private var colors: KeyboardColors? = null
    private var fromField = true
    private var wasSelection = false
    private var detected: String? = null
    private var picking: Boolean? = null // null: not picking; true: source; false: target
    private var showingHistory = false
    private var translated = false
    private var sourceText = ""
    private var resultText = ""

    private val back = IconButton(context, null, "ABC")
    private val srcBtn = TextView(context)
    private val swap = IconButton(context, Icon.SWAP)
    private val tgtBtn = TextView(context)
    private val historyBtn = IconButton(context, Icon.HISTORY)
    private val sourceLabel = TextView(context)
    private val fieldChip = TextView(context)
    private val clipChip = TextView(context)
    private val counter = TextView(context)
    private val source = TextView(context)
    private val resultLabel = TextView(context)
    private val result = TextView(context)
    private val retry = TextView(context)
    private val settingsLink = TextView(context)
    private val replaceBtn = TextView(context)
    private val insertBtn = TextView(context)
    private val copyBtn = TextView(context)
    private val body = LinearLayout(context)
    private val sourceCard = LinearLayout(context)
    private val resultCard = LinearLayout(context)
    private val actions = LinearLayout(context)
    private val list = RecyclerView(context)
    private val langs = Languages()
    private val history = History()

    init {
        orientation = VERTICAL
        val top = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(back, LayoutParams(dp(60f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
        for (t in listOf(srcBtn, tgtBtn)) { t.gravity = Gravity.CENTER; t.textSize = 15f; t.maxLines = 1; t.typeface = Fonts.semibold(context); t.ellipsize = android.text.TextUtils.TruncateAt.END; t.setPadding(dp(8f).toInt(), 0, dp(8f).toInt(), 0) }
        top.addView(srcBtn, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        top.addView(swap, LayoutParams(dp(44f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
        top.addView(tgtBtn, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        top.addView(historyBtn, LayoutParams(dp(48f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
        addView(top, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44f).toInt()))

        body.orientation = VERTICAL
        body.setPadding(dp(6f).toInt(), dp(2f).toInt(), dp(6f).toInt(), dp(2f).toInt())
        // The text to translate.
        sourceCard.orientation = VERTICAL
        val sourceHead = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        label(sourceLabel); sourceHead.addView(sourceLabel, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        for (t in listOf(fieldChip, clipChip, counter)) { t.textSize = 10.5f; t.typeface = Fonts.regular(context); t.gravity = Gravity.CENTER; t.setPadding(dp(8f).toInt(), dp(2f).toInt(), dp(8f).toInt(), dp(2f).toInt()) }
        fieldChip.text = context.getString(R.string.tr_field); clipChip.text = context.getString(R.string.tr_clipboard)
        sourceHead.addView(fieldChip); sourceHead.addView(clipChip); sourceHead.addView(counter)
        sourceCard.addView(sourceHead, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        source.textSize = 14f; source.typeface = Fonts.regular(context); source.quickBreaks()
        sourceCard.addView(ScrollView(context).apply { addView(source) }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        sourceCard.setPadding(dp(10f).toInt(), dp(5f).toInt(), dp(10f).toInt(), dp(5f).toInt())
        body.addView(sourceCard, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.8f).apply { setMargins(0, dp(3f).toInt(), 0, dp(3f).toInt()) })
        // The translation.
        resultCard.orientation = VERTICAL
        label(resultLabel); resultCard.addView(resultLabel)
        result.textSize = 16f; result.typeface = Fonts.regular(context); result.quickBreaks()
        resultCard.addView(ScrollView(context).apply { addView(result) }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val problemRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        for (t in listOf(retry, settingsLink)) { t.textSize = 13f; t.typeface = Fonts.semibold(context); t.setPadding(0, dp(4f).toInt(), dp(18f).toInt(), dp(2f).toInt()); t.visibility = GONE; problemRow.addView(t) }
        retry.text = context.getString(R.string.tr_retry); settingsLink.text = context.getString(R.string.tr_open_settings)
        resultCard.addView(problemRow)
        resultCard.setPadding(dp(10f).toInt(), dp(5f).toInt(), dp(10f).toInt(), dp(5f).toInt())
        body.addView(resultCard, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.2f).apply { setMargins(0, dp(3f).toInt(), 0, dp(3f).toInt()) })
        addView(body, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        list.layoutManager = GridLayoutManager(context, 3)
        list.adapter = langs
        list.visibility = GONE
        addView(list, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        actions.orientation = HORIZONTAL
        actions.setPadding(dp(6f).toInt(), dp(2f).toInt(), dp(6f).toInt(), dp(4f).toInt())
        for (t in listOf(replaceBtn, insertBtn, copyBtn)) { t.gravity = Gravity.CENTER; t.textSize = 14f; t.typeface = Fonts.semibold(context); t.maxLines = 1 }
        replaceBtn.text = context.getString(R.string.tr_replace); insertBtn.text = context.getString(R.string.tr_insert); copyBtn.text = context.getString(R.string.tr_copy)
        actions.addView(replaceBtn, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.5f).apply { setMargins(dp(2f).toInt(), 0, dp(2f).toInt(), 0) })
        actions.addView(insertBtn, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(dp(2f).toInt(), 0, dp(2f).toInt(), 0) })
        actions.addView(copyBtn, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(dp(2f).toInt(), 0, dp(2f).toInt(), 0) })
        addView(actions, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46f).toInt()))

        back.onClick = { when { picking != null -> closePicker(); showingHistory -> closeHistory(); else -> { translator.cancel(); listener?.onBack() } } }
        swap.onClick = { swapLanguages() }
        srcBtn.setOnClickListener { openPicker(true) }
        tgtBtn.setOnClickListener { openPicker(false) }
        historyBtn.onClick = { if (showingHistory) closeHistory() else openHistory() }
        fieldChip.setOnClickListener { load(true) }
        clipChip.setOnClickListener { load(false) }
        replaceBtn.setOnClickListener { if (translated) listener?.replace(resultText, wasSelection) }
        insertBtn.setOnClickListener { if (translated) listener?.insert(resultText) }
        copyBtn.setOnClickListener { if (translated) listener?.copy(resultText) }
        retry.setOnClickListener { run() }
        settingsLink.setOnClickListener { listener?.openSettings() }
        resultLabel.setOnClickListener { if (translated) listener?.copy(resultText) }
        swap.contentDescription = context.getString(R.string.tr_swap); historyBtn.contentDescription = context.getString(R.string.tr_history)
    }

    private fun label(t: TextView) { t.textSize = 10.5f; t.typeface = Fonts.semibold(context); t.letterSpacing = 0.06f }

    private fun card(c: KeyboardColors, accentBar: Boolean) = GradientDrawable().apply {
        setColor(c.key); cornerRadius = dp(maxOf(c.cornerDp, 5f))
        if (accentBar) setStroke(dp(1.5f).toInt(), c.accent)
    }

    private fun button(v: TextView, c: KeyboardColors, filled: Boolean) {
        v.background = GradientDrawable().apply { setColor(if (filled) c.accent else c.key); cornerRadius = dp(maxOf(c.cornerDp, 5f)) }
        v.setTextColor(if (filled) c.onAccent else c.text)
        v.alpha = if (translated) 1f else 0.4f
    }

    private fun chip(v: TextView, c: KeyboardColors, on: Boolean) {
        v.background = GradientDrawable().apply { setColor(if (on) c.accent else 0); cornerRadius = dp(10f) }
        v.setTextColor(if (on) c.onAccent else c.subtle)
    }

    fun setColors(c: KeyboardColors) {
        if (colors == c) return
        colors = c
        setBackgroundColor(c.background)
        listOf(back, swap, historyBtn).forEach { it.colors = c; it.invalidate() }
        srcBtn.setTextColor(c.text); tgtBtn.setTextColor(c.accent)
        sourceCard.background = card(c, false); resultCard.background = card(c, true)
        sourceLabel.setTextColor(c.subtle); resultLabel.setTextColor(c.accent); counter.setTextColor(c.subtle)
        source.setTextColor(c.subtle); result.setTextColor(c.text)
        retry.setTextColor(c.accent); settingsLink.setTextColor(c.accent)
        paint()
        langs.notifyDataSetChanged(); history.notifyDataSetChanged()
    }

    private fun paint() {
        val c = colors ?: return
        chip(fieldChip, c, fromField); chip(clipChip, c, !fromField)
        button(replaceBtn, c, true); button(insertBtn, c, false); button(copyBtn, c, false)
    }

    /** Called when the panel is shown: takes the text of the field and translates it. */
    fun open() {
        closePicker(); closeHistory()
        listener?.loadPair()?.let { (s, t) -> prefs.translateSource = s; prefs.translateTarget = t }
        load(true)
    }

    private fun load(field: Boolean) {
        fromField = field
        val text = if (field) listener?.readField()?.also { wasSelection = it.second }?.first else listener?.readClipboard().also { wasSelection = false }
        sourceText = text.orEmpty()
        source.text = Providers.preview(sourceText).ifBlank { context.getString(if (field) R.string.tr_empty_field else R.string.tr_empty_clipboard) }
        sourceLabel.text = context.getString(when { !field -> R.string.tr_from_clipboard; wasSelection -> R.string.tr_from_selection; else -> R.string.tr_from_text }).uppercase()
        counter.text = if (sourceText.isBlank()) "" else context.getString(R.string.tr_chars, sourceText.length)
        resultText = ""; translated = false; detected = null
        result.text = ""; showProblem(false)
        refreshLabels(); paint()
        if (sourceText.isNotBlank()) run()
    }

    private fun showProblem(on: Boolean, withSettings: Boolean = false) {
        retry.visibility = if (on) VISIBLE else GONE
        settingsLink.visibility = if (on && withSettings) VISIBLE else GONE
    }

    private fun run() {
        if (sourceText.isBlank()) return
        val problem = translator.problem()
        if (problem != null) {
            result.text = context.getString(if (problem == "key") R.string.tr_needs_key else R.string.tr_needs_url); translated = false
            showProblem(true, withSettings = true); paint()
            return
        }
        result.text = context.getString(R.string.tr_working); translated = false; showProblem(false); paint()
        val src = prefs.translateSource; val tgt = prefs.translateTarget
        translator.translate(sourceText, src, tgt, { n, total -> if (total > 1 && !translated) result.text = context.getString(R.string.tr_working) + "  $n/$total" }) { r ->
            r.onSuccess { t ->
                resultText = t.text; result.text = Providers.preview(t.text); translated = true; detected = t.detectedLanguage
                showProblem(false); refreshLabels(); paint(); remember(sourceText, t.text, t.detectedLanguage ?: src, tgt)
            }.onFailure { result.text = context.getString(R.string.tr_error); translated = false; showProblem(true, withSettings = true); paint() }
        }
    }

    private fun swapLanguages() {
        val src = if (prefs.translateSource == Providers.AUTO) (detected ?: prefs.languages.firstOrNull() ?: "en") else prefs.translateSource
        val tgt = prefs.translateTarget
        prefs.translateSource = tgt; prefs.translateTarget = src
        listener?.savePair(prefs.translateSource, prefs.translateTarget)
        // Translate the result back: it becomes the new source.
        if (translated) { sourceText = resultText; source.text = Providers.preview(resultText); counter.text = context.getString(R.string.tr_chars, resultText.length); resultText = ""; result.text = ""; translated = false }
        refreshLabels(); run()
    }

    private fun refreshLabels() {
        val src = prefs.translateSource
        srcBtn.text = (if (src == Providers.AUTO) TranslateLanguages.name(Providers.AUTO) + (detected?.let { " · " + TranslateLanguages.name(it.substringBefore('-')) } ?: "") else TranslateLanguages.name(src)) + " ▾"
        tgtBtn.text = TranslateLanguages.name(prefs.translateTarget) + " ▾"
        resultLabel.text = (TranslateLanguages.name(prefs.translateTarget) + (if (translated) "  ·  " + context.getString(R.string.tr_tap_copy) else "")).uppercase()
    }

    // --- languages ----------------------------------------------------------------------------------------------

    private fun recents(): List<String> = prefs.string(K.TRANSLATE_RECENT).split(',').filter { it.isNotBlank() }

    private fun noteRecent(code: String) {
        if (code == Providers.AUTO) return
        prefs.putString(K.TRANSLATE_RECENT, (listOf(code) + recents().filter { it != code }).take(6).joinToString(","))
    }

    private fun openPicker(forSource: Boolean) {
        picking = forSource
        val recent = recents().filter { it in TranslateLanguages.codes }.take(3)
        val rest = TranslateLanguages.codes.filter { it !in recent }.sortedBy { TranslateLanguages.name(it) }
        langs.recentCount = recent.size
        langs.items = (if (forSource) listOf(Providers.AUTO) else emptyList()) + recent + rest
        langs.notifyDataSetChanged()
        body.visibility = GONE; list.adapter = langs; list.layoutManager = GridLayoutManager(context, 3); list.visibility = VISIBLE; actions.visibility = GONE
        list.scrollToPosition(0)
    }

    private fun closePicker() {
        picking = null
        body.visibility = VISIBLE; list.visibility = GONE; actions.visibility = VISIBLE
    }

    private inner class Languages : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var items: List<String> = emptyList()
        var recentCount = 0
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val tv = TextView(parent.context).apply { gravity = Gravity.CENTER; textSize = 15f; typeface = Fonts.regular(parent.context); maxLines = 1 }
            tv.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42f).toInt()).apply { setMargins(dp(3f).toInt(), dp(2f).toInt(), dp(3f).toInt(), dp(2f).toInt()) }
            return object : RecyclerView.ViewHolder(tv) {}
        }
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val tv = holder.itemView as TextView
            val c = colors
            val code = items[position]
            val current = if (picking == true) prefs.translateSource else prefs.translateTarget
            val auto = code == Providers.AUTO
            val recent = !auto && position < recentCount + (if (picking == true) 1 else 0)
            tv.text = TranslateLanguages.name(code)
            tv.typeface = if (recent || auto) Fonts.semibold(tv.context) else Fonts.regular(tv.context)
            tv.setTextColor(if (code == current) (c?.onAccent ?: 0xFF000000.toInt()) else c?.text ?: 0xFFFFFFFF.toInt())
            tv.background = GradientDrawable().apply {
                setColor(if (code == current) c?.accent ?: 0 else if (recent || auto) c?.key ?: 0 else 0)
                cornerRadius = dp(6f)
            }
            tv.setOnClickListener {
                if (picking == true) prefs.translateSource = code else { prefs.translateTarget = code; noteRecent(code) }
                listener?.savePair(prefs.translateSource, prefs.translateTarget)
                closePicker(); detected = null; refreshLabels(); run()
            }
        }
    }

    // --- history ------------------------------------------------------------------------------------------------

    private class Entry(val source: String, val result: String, val from: String, val to: String)

    private fun entries(): List<Entry> = runCatching {
        val a = JSONArray(prefs.string(K.TRANSLATE_HISTORY, "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Entry(o.getString("s"), o.getString("r"), o.optString("a"), o.optString("b")) } }
    }.getOrDefault(emptyList())

    private fun remember(source: String, result: String, from: String, to: String) {
        if (listener?.isPrivate() == true) return
        // Not kept in a private field's name: only what was translated in a normal field gets here (the panel is off for passwords).
        val kept = listOf(Entry(source.take(300), result.take(300), from, to)) + entries().filter { it.source != source.take(300) || it.to != to }
        val a = JSONArray()
        kept.take(30).forEach { a.put(JSONObject().put("s", it.source).put("r", it.result).put("a", it.from).put("b", it.to)) }
        prefs.putString(K.TRANSLATE_HISTORY, a.toString())
    }

    private fun openHistory() {
        showingHistory = true
        history.items = entries()
        history.notifyDataSetChanged()
        body.visibility = GONE; list.adapter = history; list.layoutManager = LinearLayoutManager(context); list.visibility = VISIBLE; actions.visibility = GONE
        historyBtn.highlighted = true; historyBtn.invalidate()
    }

    private fun closeHistory() {
        if (!showingHistory) return
        showingHistory = false
        body.visibility = VISIBLE; list.visibility = GONE; actions.visibility = VISIBLE
        historyBtn.highlighted = false; historyBtn.invalidate()
    }

    private inner class History : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var items: List<Entry> = emptyList()
        override fun getItemCount() = items.size.coerceAtLeast(1)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val tv = TextView(parent.context).apply { textSize = 13f; typeface = Fonts.regular(parent.context); maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END; quickBreaks(); setPadding(dp(12f).toInt(), dp(8f).toInt(), dp(12f).toInt(), dp(8f).toInt()) }
            tv.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(6f).toInt(), dp(3f).toInt(), dp(6f).toInt(), dp(3f).toInt()) }
            return object : RecyclerView.ViewHolder(tv) {}
        }
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val tv = holder.itemView as TextView
            val c = colors
            tv.background = GradientDrawable().apply { setColor(c?.key ?: 0); cornerRadius = dp(6f) }
            tv.setTextColor(c?.text ?: 0xFFFFFFFF.toInt())
            val e = items.getOrNull(position)
            if (e == null) { tv.text = context.getString(R.string.tr_history_empty); tv.setOnClickListener(null); return }
            val head = TranslateLanguages.name(e.from.substringBefore('-')) + " → " + TranslateLanguages.name(e.to)
            tv.text = android.text.SpannableStringBuilder(head + "\n").apply {
                setSpan(android.text.style.ForegroundColorSpan(c?.accent ?: 0), 0, head.length, 0)
                append(e.source.replace('\n', ' ')).append("\n").append(e.result.replace('\n', ' '))
            }
            tv.setOnClickListener {
                prefs.translateSource = e.from.ifBlank { Providers.AUTO }; prefs.translateTarget = e.to
                closeHistory()
                sourceText = e.source; source.text = Providers.preview(e.source); counter.text = context.getString(R.string.tr_chars, e.source.length)
                resultText = e.result; result.text = Providers.preview(e.result); translated = true; showProblem(false); refreshLabels(); paint()
            }
        }
    }
}
