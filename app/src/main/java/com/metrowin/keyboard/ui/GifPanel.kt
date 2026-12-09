package com.metrowin.keyboard.ui

import android.content.Context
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
import com.metrowin.keyboard.gif.GifItem
import com.metrowin.keyboard.gif.GifRepository
import com.metrowin.keyboard.theme.KeyboardColors

/**
 * GIFs from the source the user chose. Shown full size with a row of ready-made searches (and the user's favourites and recents, which
 * need no connection), or, while the user types a search with the keyboard, as a single strip above the keys. Hold a GIF to make it a
 * favourite.
 */
class GifPanel(context: Context, private val repo: GifRepository, private val images: ImageLoader) : LinearLayout(context) {
    interface Listener {
        fun onGif(item: GifItem)
        fun onBack()
        fun onSearch()
        fun onOpenSettings()
        fun favorites(): List<GifItem> = emptyList()
        fun recents(): List<GifItem> = emptyList()
        /** Held on a GIF: add it to the favourites or take it out. Returns whether it is a favourite now. */
        fun onToggleFavorite(item: GifItem): Boolean = false
    }

    var listener: Listener? = null
    private var colors: KeyboardColors? = null
    private var strip = false
    private var language = "en"
    private var lastQuery: String? = null
    private var generation = 0
    private var active = TRENDING          // which chip is chosen: FAVORITES, RECENTS, or the index of a search chip

    private val header = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val back = IconButton(context, null, "ABC")
    private val search = IconButton(context, Icon.SEARCH)
    private val chipsScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
    private val chips = LinearLayout(context).apply { orientation = HORIZONTAL }
    private val list = RecyclerView(context)
    private val message = TextView(context)
    private val adapter = Cells()

    init {
        orientation = VERTICAL
        header.addView(back, LayoutParams(dp(64f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
        chipsScroll.addView(chips)
        header.addView(chipsScroll, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        header.addView(search, LayoutParams(dp(52f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
        addView(header, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44f).toInt()))
        list.adapter = adapter
        addView(list, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        message.gravity = Gravity.CENTER; message.textSize = 14f; message.setPadding(dp(16f).toInt(), dp(8f).toInt(), dp(16f).toInt(), dp(8f).toInt())
        addView(message, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        back.onClick = { listener?.onBack() }
        search.onClick = { listener?.onSearch() }
        message.setOnClickListener { if (repo.problem() != null) listener?.onOpenSettings() }
        setStrip(false)
    }

    fun setColors(c: KeyboardColors) {
        if (colors == c) return
        colors = c
        setBackgroundColor(c.background)
        back.colors = c; search.colors = c; back.invalidate(); search.invalidate()
        message.setTextColor(c.subtle)
        rebuildChips()
        adapter.notifyDataSetChanged()
    }

    fun setLanguage(tag: String) { language = tag }

    fun setStrip(on: Boolean) {
        strip = on
        header.visibility = if (on) GONE else VISIBLE
        list.layoutManager = if (on) LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false) else GridLayoutManager(context, 3)
        adapter.notifyDataSetChanged()
    }

    private fun rebuildChips() {
        chips.removeAllViews()
        val c = colors ?: return
        val names = context.resources.getStringArray(R.array.gif_chips)
        // First the favourites and the recents (kept on the phone), then trending (an empty search), then searches in the language of the phone.
        val all = listOf(FAVORITES to "★ " + context.getString(R.string.gif_favorites), RECENTS to "🕘 " + context.getString(R.string.gif_recents)) + names.mapIndexed { i, n -> i to n }
        for ((key, name) in all) {
            val on = key == active
            val tv = TextView(context).apply {
                text = name; textSize = 14f; gravity = Gravity.CENTER; setTextColor(if (on) c.onAccent else c.text)
                setPadding(dp(14f).toInt(), 0, dp(14f).toInt(), 0)
                background = GradientDrawable().apply { setColor(if (on) c.accent else c.key); cornerRadius = dp(18f) }
                setOnClickListener {
                    active = key
                    when (key) {
                        FAVORITES -> showSaved(listener?.favorites().orEmpty(), R.string.gif_no_favorites)
                        RECENTS -> showSaved(listener?.recents().orEmpty(), R.string.gif_no_recents)
                        else -> run(if (key == TRENDING) null else name)
                    }
                    rebuildChips()
                }
            }
            chips.addView(tv, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34f).toInt()).apply { setMargins(dp(3f).toInt(), 0, dp(3f).toInt(), 0) })
        }
    }

    private fun showSaved(items: List<GifItem>, emptyText: Int) {
        generation++
        adapter.items = items; adapter.notifyDataSetChanged()
        message.text = context.getString(emptyText); message.visibility = if (items.isEmpty()) VISIBLE else GONE
        list.scrollToPosition(0)
    }

    /** Shows what the source finds for [query] (trending when empty). */
    fun run(query: String?) {
        lastQuery = query
        val problem = repo.problem()
        if (problem != null) {
            adapter.items = emptyList(); adapter.notifyDataSetChanged()
            message.text = context.getString(when (problem) {
                GifRepository.GifProblem.NEEDS_KEY -> R.string.gif_needs_key
                GifRepository.GifProblem.NEEDS_FOLDER -> R.string.gif_needs_folder
                GifRepository.GifProblem.NEEDS_URL -> R.string.gif_needs_url
            })
            message.visibility = VISIBLE
            return
        }
        val mine = ++generation
        message.text = context.getString(R.string.gif_loading); message.visibility = VISIBLE
        repo.load(query, language) { r ->
            if (mine != generation) return@load
            r.onSuccess {
                adapter.items = it; adapter.notifyDataSetChanged()
                message.visibility = if (it.isEmpty()) VISIBLE else GONE
                message.text = context.getString(R.string.gif_none)
                list.scrollToPosition(0)
            }.onFailure {
                adapter.items = emptyList(); adapter.notifyDataSetChanged()
                message.text = context.getString(R.string.gif_error); message.visibility = VISIBLE
            }
        }
    }

    fun reload() = run(lastQuery)

    /** Opening the panel: trending, as before (a search typed with the keyboard has no chip). */
    fun openFresh() { active = TRENDING; rebuildChips(); run(null) }

    private inner class Cells : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var items: List<GifItem> = emptyList()
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val cell = FrameLayout(parent.context)
            cell.layoutParams = RecyclerView.LayoutParams(if (strip) dp(110f).toInt() else ViewGroup.LayoutParams.MATCH_PARENT, dp(96f).toInt()).apply {
                setMargins(dp(2f).toInt(), dp(2f).toInt(), dp(2f).toInt(), dp(2f).toInt())
            }
            val iv = ImageView(parent.context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            val star = TextView(parent.context).apply { text = "★"; textSize = 15f; gravity = Gravity.CENTER; visibility = GONE; setShadowLayer(4f, 0f, 0f, 0xFF000000.toInt()) }
            cell.addView(iv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            cell.addView(star, FrameLayout.LayoutParams(dp(28f).toInt(), dp(28f).toInt(), Gravity.TOP or Gravity.END))
            return object : RecyclerView.ViewHolder(cell) {}
        }
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val cell = holder.itemView as FrameLayout
            val iv = cell.getChildAt(0) as ImageView
            val star = cell.getChildAt(1) as TextView
            val item = items[position]
            val fav = listener?.favorites().orEmpty().any { it.fullUrl == item.fullUrl }
            star.visibility = if (fav) VISIBLE else GONE
            star.setTextColor(colors?.accent ?: 0xFFFFFFFF.toInt())
            iv.setBackgroundColor(colors?.key ?: 0x33FFFFFF)
            iv.setImageBitmap(null)
            iv.tag = item.previewUrl
            images.load(item.previewUrl, 260, { iv.tag != item.previewUrl }) { bmp -> if (iv.tag == item.previewUrl) iv.setImageBitmap(bmp) }
            cell.setOnClickListener { listener?.onGif(item) }
            cell.setOnLongClickListener {
                val now = listener?.onToggleFavorite(item) == true
                star.visibility = if (now) VISIBLE else GONE
                if (active == FAVORITES && !now) showSaved(listener?.favorites().orEmpty(), R.string.gif_no_favorites)
                true
            }
        }
    }

    private companion object { const val TRENDING = 0; const val FAVORITES = -1; const val RECENTS = -2 }
}
