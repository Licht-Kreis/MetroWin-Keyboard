package com.metrowin.keyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.metrowin.keyboard.R
import com.metrowin.keyboard.theme.KeyboardColors

/** One button of the panel: [id] is what the keyboard is told, [label] what is written on it, [repeat] whether holding it repeats it. */
class PanelAction(val id: String, val label: String, val repeat: Boolean = false)

/**
 * The editing panel: two pages of big flat buttons. "Edit" has what a text needs (undo, select, cut and paste, arrows, words, case);
 * "Quick" has the switches that are wanted while typing (autocorrect, private typing, one hand, what applies to this app only).
 */
class EditPanel(context: Context) : LinearLayout(context) {
    interface Listener {
        fun onBack()
        fun onAction(id: String)
        /** Whether a switch is on; null for a plain button. */
        fun stateOf(id: String): Boolean?
        /** The text a button should show now (for buttons that cycle), or null for its own label. */
        fun labelOf(id: String): String?
    }

    var listener: Listener? = null
    private var colors: KeyboardColors? = null
    private var page = 0
    private val back = IconButton(context, null, "ABC")
    private val tabEdit = IconButton(context, null, context.getString(R.string.edit_tab_edit))
    private val tabQuick = IconButton(context, null, context.getString(R.string.edit_tab_quick))
    private val body = LinearLayout(context).apply { orientation = VERTICAL }
    private val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false; addView(body) }
    private val tiles = ArrayList<Pair<PanelAction, TextView>>()

    private val editActions = listOf(
        PanelAction("undo", s(R.string.ed_undo)), PanelAction("redo", s(R.string.ed_redo)), PanelAction("selectAll", s(R.string.ed_select_all)), PanelAction("selectWord", s(R.string.ed_select_word)),
        PanelAction("selectLine", s(R.string.ed_select_line)), PanelAction("cut", s(R.string.ed_cut)), PanelAction("copy", s(R.string.ed_copy)), PanelAction("paste", s(R.string.ed_paste)),
        PanelAction("pastePlain", s(R.string.ed_paste_plain)), PanelAction("case", s(R.string.ed_case)), PanelAction("delWord", s(R.string.ed_del_word), true), PanelAction("delLine", s(R.string.ed_del_line)),
        PanelAction("restore", s(R.string.ed_restore)), PanelAction("spell", s(R.string.ed_spell)), PanelAction("up", "▲", true), PanelAction("down", "▼", true),
        PanelAction("left", "◀", true), PanelAction("right", "▶", true), PanelAction("wordLeft", s(R.string.ed_word_left), true), PanelAction("wordRight", s(R.string.ed_word_right), true),
        PanelAction("home", s(R.string.ed_home)), PanelAction("end", s(R.string.ed_end)), PanelAction("docStart", s(R.string.ed_doc_start)), PanelAction("docEnd", s(R.string.ed_doc_end)),
        PanelAction("tab", "Tab"), PanelAction("esc", "Esc"), PanelAction("ctrl", "Ctrl"), PanelAction("alt", "Alt"),
    )
    private val quickActions = listOf(
        PanelAction("autocorrect", s(R.string.q_autocorrect)), PanelAction("suggestions", s(R.string.q_suggestions)), PanelAction("incognito", s(R.string.q_incognito)), PanelAction("oneHand", s(R.string.q_one_hand)),
        PanelAction("translateLive", s(R.string.q_translate_live)), PanelAction("profile", s(R.string.q_profile)), PanelAction("appHeader", s(R.string.q_this_app)), PanelAction("appNoSuggest", s(R.string.q_app_no_suggest)),
        PanelAction("appNoAutocorrect", s(R.string.q_app_no_autocorrect)), PanelAction("appPrivate", s(R.string.q_app_private)), PanelAction("appNoClip", s(R.string.q_app_no_clip)), PanelAction("appGifLink", s(R.string.q_app_gif_link)),
        PanelAction("appHeight", s(R.string.q_app_height)), PanelAction("settings", s(R.string.st_settings)),
    )

    private fun s(id: Int) = context.getString(id)

    init {
        orientation = VERTICAL
        val top = LinearLayout(context).apply { orientation = HORIZONTAL }
        top.addView(back, LayoutParams(dp(64f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
        top.addView(tabEdit, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        top.addView(tabQuick, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        addView(top, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44f).toInt()))
        addView(scroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        back.onClick = { listener?.onBack() }
        tabEdit.onClick = { show(0) }
        tabQuick.onClick = { show(1) }
    }

    fun setColors(c: KeyboardColors) {
        if (colors == c) return
        colors = c
        setBackgroundColor(c.background)
        listOf(back, tabEdit, tabQuick).forEach { it.colors = c; it.invalidate() }
        build()
    }

    fun open() { show(page) }

    fun refresh() = tiles.forEach { (a, v) -> style(a, v) }

    private fun show(p: Int) {
        page = p
        tabEdit.highlighted = p == 0; tabQuick.highlighted = p == 1
        tabEdit.invalidate(); tabQuick.invalidate()
        build()
    }

    private fun style(a: PanelAction, v: TextView) {
        val c = colors ?: return
        val on = listener?.stateOf(a.id)
        val header = a.id == "appHeader"
        v.text = listener?.labelOf(a.id) ?: a.label
        v.background = GradientDrawable().apply {
            setColor(when { header -> 0; on == true -> c.accent; else -> c.key })
            cornerRadius = dp(maxOf(c.cornerDp, 3f))
        }
        v.setTextColor(when { header -> c.accent; on == true -> c.onAccent; else -> c.text })
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun build() {
        val c = colors ?: return
        body.removeAllViews(); tiles.clear()
        val actions = if (page == 0) editActions else quickActions
        val cols = if (page == 0) 4 else 2
        val pad = dp(4f).toInt()
        body.setPadding(pad, pad, pad, pad)
        actions.chunked(cols).forEach { chunk ->
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (a in chunk) {
                val v = TextView(context).apply {
                    gravity = Gravity.CENTER; textSize = if (page == 0) 14f else 15f; typeface = Fonts.regular(context)
                    maxLines = 2; setPadding(dp(4f).toInt(), 0, dp(4f).toInt(), 0)
                }
                style(a, v)
                if (a.id != "appHeader") attach(v, a)
                tiles += a to v
                row.addView(v, LayoutParams(0, dp(if (page == 0) 46f else 50f).toInt(), 1f).apply { setMargins(pad, pad, pad, pad) })
            }
            // A last row that is short keeps the same cell width.
            repeat(cols - chunk.size) { row.addView(View(context), LayoutParams(0, dp(46f).toInt(), 1f)) }
            body.addView(row, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        // The "this app" header spans the row it is in.
        tiles.firstOrNull { it.first.id == "appHeader" }?.second?.let { it.textSize = 13f; it.gravity = Gravity.CENTER_VERTICAL or Gravity.START; it.setTextColor(c.accent) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attach(v: TextView, a: PanelAction) {
        val fire = Runnable { listener?.onAction(a.id); refresh() }
        val again = object : Runnable { override fun run() { listener?.onAction(a.id); v.postDelayed(this, 60) } }
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { v.alpha = 0.7f; if (a.repeat) { listener?.onAction(a.id); v.postDelayed(again, 380) } }
                MotionEvent.ACTION_UP -> {
                    v.alpha = 1f
                    if (a.repeat) v.removeCallbacks(again) else if (e.x in 0f..v.width.toFloat() && e.y in 0f..v.height.toFloat()) fire.run()
                }
                MotionEvent.ACTION_CANCEL -> { v.alpha = 1f; v.removeCallbacks(again) }
            }
            true
        }
        v.contentDescription = a.label
    }
}
