package com.metrowin.keyboard.ui

import android.content.Context
import android.view.ViewGroup
import android.widget.LinearLayout
import com.metrowin.keyboard.R
import com.metrowin.keyboard.theme.KeyboardColors

/** A thin row of editing buttons above the keys (undo, redo, select all, cut, copy, paste, more), shown with a selection or always. */
class ActionRow(context: Context) : LinearLayout(context) {
    var onAction: ((String) -> Unit)? = null
    private val buttons = ArrayList<IconButton>()

    init {
        orientation = HORIZONTAL
        for ((id, label) in listOf(
            "undo" to R.string.ed_undo, "redo" to R.string.ed_redo, "selectAll" to R.string.ed_select_all,
            "cut" to R.string.ed_cut, "copy" to R.string.ed_copy, "paste" to R.string.ed_paste, "edit" to R.string.st_edit,
        )) {
            val b = IconButton(context, null, context.getString(label))
            b.onClick = { onAction?.invoke(id) }
            buttons += b
            addView(b, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
    }

    fun setColors(c: KeyboardColors) { setBackgroundColor(c.bar); buttons.forEach { it.colors = c; it.invalidate() } }
}
