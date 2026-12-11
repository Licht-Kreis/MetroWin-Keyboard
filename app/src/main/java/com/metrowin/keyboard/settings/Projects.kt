package com.metrowin.keyboard.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.metrowin.keyboard.R
import com.metrowin.keyboard.ui.Fonts
import com.metrowin.keyboard.ui.dp

/**
 * Where to find the author: the main profile on GitHub and the organisation this keyboard lives in. Each is a Metro tile with its
 * initial, a line about it and a button that opens the page.
 */
class ProjectsFragment : TurnstileFragment() {
    private class Place(val initial: String, val title: Int, val text: Int, val url: String)

    private val places = listOf(
        Place("R", R.string.place_profile_title, R.string.place_profile_desc, "https://github.com/Reisbyfe"),
        Place("L", R.string.place_org_title, R.string.place_org_desc, "https://github.com/Licht-Kreis"),
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val c = requireContext()
        val list = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(0, c.dp(8f).toInt(), 0, c.dp(32f).toInt()) }
        for (p in places) list.addView(block(c, p))
        return ScrollView(c).apply { addView(list) }
    }

    override fun onResume() { super.onResume(); requireActivity().setTitle(R.string.screen_projects) }

    private fun block(c: Context, p: Place): View {
        val pad = c.dp(24f).toInt()
        val box = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(0, c.dp(16f).toInt(), 0, c.dp(12f).toInt()) }
        val head = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(pad, 0, pad, 0) }
        head.addView(
            TextView(c).apply {
                text = p.initial; gravity = Gravity.CENTER; textSize = 24f; setTextColor(0xFFFFFFFF.toInt()); typeface = Fonts.light(c)
                setBackgroundColor(MetroUi.accent(c)); contentDescription = null
            },
            LinearLayout.LayoutParams(c.dp(56f).toInt(), c.dp(56f).toInt()),
        )
        head.addView(MetroUi.label(c, getString(p.title), 26f, MetroUi.fg(c), Fonts.light(c)).apply { includeFontPadding = true; setPadding(c.dp(16f).toInt(), 0, 0, 0) })
        box.addView(head)
        box.addView(MetroUi.label(c, getString(p.text), 14f, MetroUi.subtle(c), Fonts.regular(c)).apply { includeFontPadding = true; setLineSpacing(0f, 1.15f); setPadding(pad, c.dp(10f).toInt(), pad, c.dp(10f).toInt()) })
        box.addView(MetroUi.button(c, getString(R.string.project_open_github), filled = false) { view(c, p.url) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(pad, c.dp(8f).toInt(), pad, 0) })
        return box
    }

    private fun view(c: Context, url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { Toast.makeText(c, R.string.no_browser, Toast.LENGTH_SHORT).show() }
    }
}
