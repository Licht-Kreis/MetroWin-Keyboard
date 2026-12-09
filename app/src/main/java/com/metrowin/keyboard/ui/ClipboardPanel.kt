package com.metrowin.keyboard.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.metrowin.keyboard.R
import com.metrowin.keyboard.clipboard.ClipItem
import com.metrowin.keyboard.clipboard.ClipKind
import com.metrowin.keyboard.clipboard.ClipboardStore
import com.metrowin.keyboard.theme.KeyboardColors

/** How much of a clipboard item the list lays out: three lines show a few hundred letters at most. */
private const val PREVIEW = 400

/**
 * The saved clipboard. Tap to paste. A header with the search, picture and clear buttons, a row of filters (all, pinned, and the user's
 * tags), and cards that show what a text is (link, number, code...). Hold a card for its actions: edit, tag, open or call. The check
 * button selects several cards to join them in one or paste them in a row.
 */
class ClipboardPanel(context: Context, private val store: ClipboardStore, private val images: ImageLoader) : LinearLayout(context) {
    interface Listener {
        fun onPaste(item: ClipItem)
        fun onPasteText(text: String)
        fun onAddImage()
        fun onBack()
        fun onSearch()
        fun onEdit(item: ClipItem)
        fun onTag(item: ClipItem)
        fun onKindAction(kind: ClipKind, text: String)
    }

    var listener: Listener? = null
    private var colors: KeyboardColors? = null
    private var filter = ALL
    private var query: String? = null
    private var selecting = false
    private val selected = LinkedHashSet<String>()
    private var expanded: String? = null
    private val list = RecyclerView(context)
    private val adapter = Rows()
    private val empty = TextView(context)
    private val back = IconButton(context, null, "ABC")
    private val searchBtn = IconButton(context, Icon.SEARCH)
    private val selectBtn = IconButton(context, Icon.CHECK)
    private val add = IconButton(context, Icon.IMAGE)
    private val clear = IconButton(context, Icon.TRASH)
    private val joinBtn = IconButton(context, null, context.getString(R.string.clip_join))
    private val pasteBtn = IconButton(context, null, context.getString(R.string.clip_paste_all))
    private val title = TextView(context)
    private val chipsScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
    private val chips = LinearLayout(context).apply { orientation = HORIZONTAL }
    private val top = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val changedListener: () -> Unit = { post { refresh() } }

    init {
        orientation = VERTICAL
        title.textSize = 16f; title.gravity = Gravity.CENTER_VERTICAL; title.maxLines = 1; title.typeface = Fonts.semibold(context)
        title.setPadding(dp(8f).toInt(), 0, 0, 0)
        layoutHeader()
        addView(top, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44f).toInt()))
        chipsScroll.addView(chips)
        addView(chipsScroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36f).toInt()))
        val frame = FrameLayout(context)
        list.layoutManager = LinearLayoutManager(context)
        list.adapter = adapter
        frame.addView(list, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        empty.gravity = Gravity.CENTER; empty.textSize = 14f
        frame.addView(empty, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(frame, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        back.onClick = { if (selecting) leaveSelection() else listener?.onBack() }
        searchBtn.onClick = { if (query != null) { query = null; refresh() } else listener?.onSearch() }
        selectBtn.onClick = { selecting = true; selected.clear(); layoutHeader(); refresh() }
        add.onClick = { listener?.onAddImage() }
        clear.onClick = { store.clear(includePinned = false) }
        joinBtn.onClick = { store.merge(selectedInOrder().map { it.id })?.let { leaveSelection() } }
        pasteBtn.onClick = { val t = selectedInOrder().mapNotNull { it.text }.joinToString("\n"); if (t.isNotEmpty()) { listener?.onPasteText(t); leaveSelection() } }
        empty.text = context.getString(R.string.clipboard_empty)
        searchBtn.contentDescription = context.getString(R.string.clip_search)
        selectBtn.contentDescription = context.getString(R.string.clip_select)
    }

    private fun selectedInOrder() = store.all().filter { it.id in selected }.sortedBy { it.time }

    private fun leaveSelection() { selecting = false; selected.clear(); layoutHeader(); refresh() }

    private fun layoutHeader() {
        top.removeAllViews()
        top.addView(back, LayoutParams(dp(64f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
        top.addView(title, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        if (selecting) {
            top.addView(joinBtn, LayoutParams(dp(78f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
            top.addView(pasteBtn, LayoutParams(dp(78f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
        } else {
            top.addView(searchBtn, LayoutParams(dp(48f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
            top.addView(selectBtn, LayoutParams(dp(48f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
            if (add.visibility != GONE) top.addView(add, LayoutParams(dp(48f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
            top.addView(clear, LayoutParams(dp(48f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }

    fun setColors(c: KeyboardColors) {
        if (colors == c) return
        colors = c
        setBackgroundColor(c.background)
        title.setTextColor(c.text); empty.setTextColor(c.subtle)
        listOf(back, searchBtn, selectBtn, add, clear, joinBtn, pasteBtn).forEach { it.colors = c; it.invalidate() }
        adapter.notifyDataSetChanged(); rebuildChips()
    }

    fun setImagesEnabled(on: Boolean) { add.visibility = if (on) VISIBLE else GONE; layoutHeader() }

    /** Shows only the texts that contain [q] (null: all). Set by the search the user typed with the keyboard. */
    fun setQuery(q: String?) { query = q?.ifBlank { null }; refresh() }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); store.addListener(changedListener); refresh() }
    override fun onDetachedFromWindow() { store.removeListener(changedListener); super.onDetachedFromWindow() }

    fun refresh() {
        val all = query?.let { store.search(it) } ?: store.all()
        adapter.items = when (filter) { ALL -> all; PINNED -> all.filter { it.pinned }; else -> all.filter { it.tag == filter } }
        adapter.notifyDataSetChanged()
        empty.visibility = if (adapter.items.isEmpty()) VISIBLE else GONE
        title.text = when {
            selecting -> context.getString(R.string.clip_selected, selected.size)
            query != null -> "“$query”"
            else -> context.getString(R.string.clipboard_title)
        }
        searchBtn.highlighted = query != null; searchBtn.invalidate()
        rebuildChips()
    }

    private fun rebuildChips() {
        val c = colors ?: return
        chips.removeAllViews()
        val names = listOf(ALL to context.getString(R.string.clip_all), PINNED to context.getString(R.string.clip_pinned)) + store.tags().map { it to it }
        if (filter != ALL && filter != PINNED && filter !in store.tags()) filter = ALL
        for ((key, label) in names) {
            val on = key == filter
            val tv = TextView(context).apply {
                text = label; textSize = 13f; gravity = Gravity.CENTER; typeface = Fonts.regular(context)
                setTextColor(if (on) c.onAccent else c.text)
                setPadding(dp(14f).toInt(), 0, dp(14f).toInt(), 0)
                background = GradientDrawable().apply { setColor(if (on) c.accent else c.key); cornerRadius = dp(16f) }
                setOnClickListener { filter = key; refresh() }
            }
            chips.addView(tv, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(28f).toInt()).apply { setMargins(dp(4f).toInt(), dp(4f).toInt(), dp(2f).toInt(), dp(4f).toInt()) })
        }
    }

    private fun kindLabel(k: ClipKind) = context.getString(when (k) {
        ClipKind.URL -> R.string.clip_kind_url; ClipKind.PHONE -> R.string.clip_kind_phone; ClipKind.IBAN -> R.string.clip_kind_iban
        ClipKind.EMAIL -> R.string.clip_kind_email; ClipKind.CODE -> R.string.clip_kind_code
    })

    private inner class Row(
        val card: LinearLayout, val text: TextView, val thumb: ImageView, val badge: TextView, val pin: IconButton, val remove: IconButton,
        val actions: LinearLayout,
    ) : RecyclerView.ViewHolder(card)

    private inner class Rows : RecyclerView.Adapter<Row>() {
        var items: List<ClipItem> = emptyList()
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Row {
            val ctx = parent.context
            val card = LinearLayout(ctx).apply { orientation = VERTICAL }
            card.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(6f).toInt(), dp(3f).toInt(), dp(6f).toInt(), dp(3f).toInt())
            }
            val line = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val thumb = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            val badge = TextView(ctx).apply { textSize = 10f; gravity = Gravity.CENTER; typeface = Fonts.semibold(ctx); setPadding(dp(6f).toInt(), dp(2f).toInt(), dp(6f).toInt(), dp(2f).toInt()) }
            val text = TextView(ctx).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END; quickBreaks(); textSize = 14f; setPadding(dp(12f).toInt(), dp(8f).toInt(), dp(8f).toInt(), dp(8f).toInt()) }
            val pin = IconButton(ctx, Icon.PIN)
            val remove = IconButton(ctx, Icon.CLOSE)
            line.addView(thumb, LayoutParams(dp(64f).toInt(), dp(56f).toInt()))
            val mid = LinearLayout(ctx).apply { orientation = VERTICAL }
            mid.addView(badge, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(12f).toInt(), dp(6f).toInt(), 0, 0) })
            mid.addView(text, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            line.addView(mid, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            line.addView(pin, LayoutParams(dp(40f).toInt(), dp(44f).toInt()))
            line.addView(remove, LayoutParams(dp(40f).toInt(), dp(44f).toInt()))
            val actions = LinearLayout(ctx).apply { orientation = HORIZONTAL; visibility = GONE }
            card.addView(line, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            card.addView(actions, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40f).toInt()))
            return Row(card, text, thumb, badge, pin, remove, actions)
        }

        override fun onBindViewHolder(h: Row, position: Int) {
            val item = items[position]
            val c = colors
            val on = item.id in selected
            h.card.background = GradientDrawable().apply {
                setColor(c?.key ?: 0x33FFFFFF); cornerRadius = dp(c?.cornerDp ?: 4f).coerceAtLeast(dp(4f))
                if ((item.pinned || on) && c != null) setStroke(dp(if (on) 3f else 2f).toInt(), c.accent)
            }
            h.text.setTextColor(c?.text ?: 0xFFFFFFFF.toInt())
            h.pin.colors = c; h.remove.colors = c
            h.pin.highlighted = item.pinned
            h.pin.invalidate(); h.remove.invalidate()
            h.pin.visibility = if (selecting) GONE else VISIBLE; h.remove.visibility = if (selecting) GONE else VISIBLE
            val kind = if (item.image) null else ClipKind.of(item.text)
            // The small label above the text: what it is, and the tag.
            val label = listOfNotNull(kind?.let { kindLabel(it) }, item.tag?.let { "#$it" }, if (item.expires > 0) context.getString(R.string.clip_temporary) else null).joinToString("  ·  ")
            h.badge.visibility = if (label.isEmpty()) GONE else VISIBLE
            h.badge.text = label
            h.badge.setTextColor(c?.accent ?: 0xFFFFFFFF.toInt())
            if (item.image) {
                h.thumb.visibility = View.VISIBLE
                h.text.text = ""
                h.thumb.setImageBitmap(null)
                val file = store.imageFile(item)
                if (file != null) images.load(file.toURI().toString(), 220) { bmp: Bitmap? -> if (h.bindingAdapterPosition == position || h.bindingAdapterPosition == RecyclerView.NO_POSITION) h.thumb.setImageBitmap(bmp) }
            } else {
                h.thumb.visibility = View.GONE
                // Three lines show a few hundred letters at most: laying out all of a 20,000-letter item for them is wasted work.
                h.text.text = item.text?.take(PREVIEW)
            }
            fillActions(h, item, kind)
            h.card.setOnClickListener {
                if (selecting) { if (!selected.add(item.id)) selected.remove(item.id); refresh() }
                else if (expanded == item.id) { expanded = null; notifyItemChanged(position) }
                else listener?.onPaste(item)
            }
            h.card.setOnLongClickListener {
                if (selecting) return@setOnLongClickListener false
                val before = expanded; expanded = if (before == item.id) null else item.id
                notifyDataSetChanged(); true
            }
            h.pin.onClick = { store.togglePin(item.id) }
            h.remove.onClick = { store.remove(item.id) }
        }

        private fun fillActions(h: Row, item: ClipItem, kind: ClipKind?) {
            val open = expanded == item.id && !selecting
            h.actions.visibility = if (open) VISIBLE else GONE
            h.actions.removeAllViews()
            if (!open) return
            val c = colors
            fun button(label: String, go: () -> Unit) {
                val b = IconButton(context, null, label)
                b.colors = c; b.onClick = { go() }
                h.actions.addView(b, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            }
            if (!item.image) button(context.getString(R.string.clip_edit)) { expanded = null; listener?.onEdit(item) }
            button(context.getString(R.string.clip_tag)) { expanded = null; listener?.onTag(item) }
            if (kind != null && kind != ClipKind.CODE && kind != ClipKind.IBAN) button(context.getString(when (kind) {
                ClipKind.URL -> R.string.clip_open; ClipKind.PHONE -> R.string.clip_call; else -> R.string.clip_write
            })) { listener?.onKindAction(kind, item.text.orEmpty().trim()) }
        }
    }

    private companion object { const val ALL = "\u0000all"; const val PINNED = "\u0000pinned" }
}

/** The matches of a clipboard search, in the strip above the keys while the user types the search: cards that slide sideways. */
class ClipResults(context: Context) : FrameLayout(context) {
    var onPick: ((ClipItem) -> Unit)? = null
    private var colors: KeyboardColors? = null
    private var items: List<ClipItem> = emptyList()
    private val list = RecyclerView(context)
    private val empty = TextView(context).apply { gravity = Gravity.CENTER; textSize = 14f; setText(R.string.clip_search_none) }
    private val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val tv = TextView(parent.context).apply { textSize = 13f; maxLines = 4; ellipsize = android.text.TextUtils.TruncateAt.END; quickBreaks(); setPadding(dp(10f).toInt(), dp(8f).toInt(), dp(10f).toInt(), dp(8f).toInt()) }
            tv.layoutParams = RecyclerView.LayoutParams(dp(170f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT).apply { setMargins(dp(3f).toInt(), dp(4f).toInt(), dp(3f).toInt(), dp(4f).toInt()) }
            return object : RecyclerView.ViewHolder(tv) {}
        }
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val tv = holder.itemView as TextView
            val item = items[position]
            tv.text = item.text?.take(PREVIEW)
            tv.setTextColor(colors?.text ?: 0xFFFFFFFF.toInt())
            tv.background = GradientDrawable().apply { setColor(this@ClipResults.colors?.key ?: 0x33FFFFFF); cornerRadius = dp(6f) }
            tv.setOnClickListener { onPick?.invoke(item) }
        }
    }

    init {
        list.layoutManager = LinearLayoutManager(context, RecyclerView.HORIZONTAL, false)
        list.adapter = adapter
        addView(list, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(empty, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        empty.visibility = View.GONE
    }

    fun setColors(c: KeyboardColors) { colors = c; setBackgroundColor(c.background); empty.setTextColor(c.subtle); adapter.notifyDataSetChanged() }

    fun setResults(results: List<ClipItem>, none: Boolean) {
        items = results
        adapter.notifyDataSetChanged()
        list.scrollToPosition(0)
        empty.visibility = if (none) View.VISIBLE else View.GONE
    }
}

/** The text being edited or tagged, shown in the strip above the keys while the user types it with the keyboard. */
class MiniField(context: Context) : FrameLayout(context) {
    private val label = TextView(context).apply { textSize = 12f; setPadding(dp(14f).toInt(), dp(6f).toInt(), dp(14f).toInt(), 0) }
    private val text = TextView(context).apply { textSize = 16f; quickBreaks(); setPadding(dp(14f).toInt(), dp(4f).toInt(), dp(14f).toInt(), dp(6f).toInt()); typeface = Fonts.regular(context) }
    private val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    init {
        box.addView(label); box.addView(text)
        addView(android.widget.ScrollView(context).apply { addView(box) }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    fun setColors(c: KeyboardColors) { setBackgroundColor(c.background); label.setTextColor(c.accent); text.setTextColor(c.text) }
    fun show(prompt: String, value: String) { label.text = prompt; text.text = value + "▏" }
}
