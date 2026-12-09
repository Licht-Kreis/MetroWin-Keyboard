package com.metrowin.keyboard.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.preference.EditTextPreference
import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat
import com.metrowin.keyboard.K
import com.metrowin.keyboard.KeyboardApp
import com.metrowin.keyboard.R
import com.metrowin.keyboard.ui.Fonts
import com.metrowin.keyboard.ui.dp
import org.json.JSONArray
import org.json.JSONObject

private fun BaseFragment.row(title: String, summary: String? = null, selectable: Boolean = true, onClick: (() -> Unit)? = null): Preference =
    Preference(requireContext()).also { p ->
        p.title = title; p.summary = summary; p.isIconSpaceReserved = false; p.isSelectable = selectable && onClick != null
        if (onClick != null) p.setOnPreferenceClickListener { onClick(); true }
    }

/** Named sets of settings: save what is set now, use one, delete one. */
class ProfilesFragment : BaseFragment(R.xml.prefs_dynamic, R.string.screen_profiles) {
    override fun setup() = rebuild()

    private fun rebuild() {
        val ps = preferenceScreen
        ps.removeAll()
        val profiles = app.profiles
        ps.addPreference(row(getString(R.string.profile_save)) { askName() })
        val names = profiles.names()
        if (names.isEmpty()) ps.addPreference(row(getString(R.string.profile_none), selectable = false))
        for (n in names) {
            val current = profiles.current == n
            ps.addPreference(row(n, if (current) getString(R.string.profile_current, n) else null) {
                AlertDialog.Builder(requireContext()).setTitle(n)
                    .setPositiveButton(getString(R.string.profile_apply, n)) { _, _ -> profiles.apply(n); rebuild() }
                    .setNegativeButton(getString(R.string.profile_delete, n)) { _, _ -> profiles.delete(n); rebuild() }
                    .setNeutralButton(R.string.cancel, null).show()
            })
        }
    }

    private fun askName() {
        val input = EditText(requireContext()).apply { hint = getString(R.string.profile_name_hint); setSingleLine(); setPadding(requireContext().dp(24f).toInt(), requireContext().dp(16f).toInt(), requireContext().dp(24f).toInt(), requireContext().dp(8f).toInt()) }
        AlertDialog.Builder(requireContext()).setTitle(R.string.profile_save).setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ -> input.text.toString().trim().take(30).takeIf { it.isNotEmpty() }?.let { app.profiles.save(it); rebuild() } }
            .setNegativeButton(R.string.cancel, null).show()
    }
}

/** The apps that have settings of their own (set from the Quick page of the editing panel, inside the app): look at them, forget them. */
class AppsFragment : BaseFragment(R.xml.prefs_dynamic, R.string.screen_apps) {
    override fun setup() = rebuild()

    private fun label(pkg: String): String = runCatching {
        val pm = requireContext().packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun rebuild() {
        val ps = preferenceScreen
        ps.removeAll()
        val rules = app.rules
        val listed = rules.listed()
        if (listed.isEmpty()) ps.addPreference(row(getString(R.string.apps_none), selectable = false))
        for (pkg in listed) {
            ps.addPreference(row(label(pkg), rules.describe(pkg)) {
                AlertDialog.Builder(requireContext()).setTitle(label(pkg)).setMessage(R.string.apps_forget)
                    .setPositiveButton(android.R.string.ok) { _, _ -> rules.forget(pkg); rebuild() }.setNegativeButton(R.string.cancel, null).show()
            })
        }
    }
}

/** What the keyboard learned from the user, per language: search, and forget a word with a tap. */
class WordsFragment : BaseFragment(R.xml.prefs_dynamic, R.string.screen_words) {
    private var query = ""

    override fun setup() { rebuild(emptyList()); load() }

    private fun load() {
        val ids = app.prefs.languages
        val q = query.trim().lowercase()
        background({ ids.flatMap { id -> runCatching { app.engine(id).user.words(q, 150).map { w -> Triple(id, w.first, w.second) } }.getOrDefault(emptyList()) }.sortedByDescending { it.third }.take(200) }) { rebuild(it) }
    }

    private fun rebuild(words: List<Triple<String, String, Int>>) {
        val ps = preferenceScreen
        ps.removeAll()
        ps.addPreference(EditTextPreference(requireContext()).apply {
            key = "words_query"; title = getString(R.string.words_search_hint); summary = query.ifEmpty { "…" }; isPersistent = false; isIconSpaceReserved = false
            setOnPreferenceChangeListener { _, v -> query = v.toString(); load(); true }
        })
        if (words.isEmpty()) ps.addPreference(row(getString(R.string.words_empty), selectable = false))
        for ((id, w, n) in words) ps.addPreference(row(w, "×$n  ·  ${id.uppercase()}") {
            AlertDialog.Builder(requireContext()).setMessage(getString(R.string.words_forget, w))
                .setPositiveButton(android.R.string.ok) { _, _ -> background({ app.engine(id).user.forget(w); app.engine(id).save() }) { load() } }
                .setNegativeButton(R.string.cancel, null).show()
        })
    }
}

/** What was kept of the past typing tests: a few numbers, newest first. */
object TypingTests {
    class Entry(val time: Long, val wpm: Int, val accuracy: Int)

    fun all(prefs: com.metrowin.keyboard.Prefs): List<Entry> = runCatching {
        val a = JSONArray(prefs.string(K.TYPING_TESTS, "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Entry(o.getLong("t"), o.getInt("w"), o.getInt("a")) } }
    }.getOrDefault(emptyList())

    fun add(prefs: com.metrowin.keyboard.Prefs, e: Entry) {
        val a = JSONArray()
        (listOf(e) + all(prefs)).take(30).forEach { a.put(JSONObject().put("t", it.time).put("w", it.wpm).put("a", it.accuracy)) }
        prefs.putString(K.TYPING_TESTS, a.toString())
    }
}

/** The numbers kept while the statistics are on, the typing test and its history. */
class StatsFragment : BaseFragment(R.xml.prefs_dynamic, R.string.screen_stats) {
    override fun onResume() { super.onResume(); rebuild() }
    override fun setup() = rebuild()

    private fun rebuild() {
        val ps = preferenceScreen
        ps.removeAll()
        val stats = app.stats
        ps.addPreference(SwitchPreferenceCompat(requireContext()).apply { key = K.STATS_ON; title = getString(R.string.stats_toggle); setDefaultValue(false); isIconSpaceReserved = false })
        if (!stats.on && stats.get("keys") == 0L) ps.addPreference(row(getString(R.string.stats_empty), selectable = false))
        else {
            ps.addPreference(row(getString(R.string.stats_words, stats.get("words").toInt()), selectable = false))
            ps.addPreference(row(getString(R.string.stats_keys, stats.get("keys").toInt()), selectable = false))
            ps.addPreference(row(getString(R.string.stats_corrected, stats.get("corrected").toInt(), stats.get("undone").toInt()), selectable = false))
            ps.addPreference(row(getString(R.string.stats_deleted, stats.get("deleted").toInt(), stats.deleteShare()), selectable = false))
            stats.wordsPerMinute().takeIf { it > 0 }?.let { ps.addPreference(row(getString(R.string.stats_speed, it), selectable = false)) }
            stats.misses(6).takeIf { it.isNotEmpty() }?.let { m -> ps.addPreference(row(getString(R.string.stats_keys_missed), m.joinToString("   ") { "${it.first.uppercase()} ×${it.second}" }, selectable = false)) }
            // A lot deleted, and the touch not calibrated lately: say so, with a way to do it.
            if (stats.deleteShare() >= 20) ps.addPreference(row(getString(R.string.stats_recalibrate), getString(R.string.pref_calibrate_title)) { startActivity(Intent(requireContext(), CalibrationActivity::class.java)) })
            ps.addPreference(row(getString(R.string.stats_reset)) { stats.reset(); rebuild() })
        }
        ps.addPreference(row(getString(R.string.test_start)) { startActivity(Intent(requireContext(), TypingTestActivity::class.java)) })
        val tests = TypingTests.all(app.prefs)
        val fmt = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
        if (tests.isEmpty()) ps.addPreference(row(getString(R.string.test_none), selectable = false))
        else tests.take(8).forEach { ps.addPreference(row(getString(R.string.test_result, it.wpm, it.accuracy), fmt.format(java.util.Date(it.time)), selectable = false)) }
    }
}

/** Where each screen's preferences come from, for the search of the settings. */
object SettingsIndex {
    val xmls = linkedMapOf(
        "Languages" to R.xml.prefs_languages, "Appearance" to R.xml.prefs_appearance, "Size" to R.xml.prefs_size, "Typing" to R.xml.prefs_typing,
        "Suggestions" to R.xml.prefs_suggestions, "Japanese" to R.xml.prefs_japanese, "Feedback" to R.xml.prefs_feedback, "Clipboard" to R.xml.prefs_clipboard, "Translate" to R.xml.prefs_translate,
        "Gif" to R.xml.prefs_gif, "Voice" to R.xml.prefs_voice, "Launcher" to R.xml.prefs_launcher, "Backup" to R.xml.prefs_backup,
    )

    class Hit(val screen: String, val title: String, val summary: String, val key: String?)

    @android.annotation.SuppressLint("ResourceType")
    fun search(c: Context, q: String): List<Hit> {
        val needle = q.trim().lowercase()
        if (needle.isEmpty()) return emptyList()
        val out = ArrayList<Hit>()
        for ((name, xml) in xmls) {
            // The files are read as plain XML (the title, summary and key of each row), so no part of the preference library that is not public is used.
            runCatching {
                val parser = c.resources.getXml(xml)
                val attrs = android.util.Xml.asAttributeSet(parser)
                while (parser.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType != org.xmlpull.v1.XmlPullParser.START_TAG || parser.name == "PreferenceScreen" || parser.name == "PreferenceCategory") continue
                    val a = c.obtainStyledAttributes(attrs, intArrayOf(android.R.attr.title, android.R.attr.summary, android.R.attr.key))
                    val t = a.getString(0).orEmpty(); val s = a.getString(1).orEmpty(); val k = a.getString(2)
                    a.recycle()
                    if (t.lowercase().contains(needle) || s.lowercase().contains(needle)) out += Hit(name, t, s, k)
                }
            }
        }
        return out
    }
}

/** A box to search the settings: every title and summary of every screen; a tap opens the screen at that setting. */
class SearchFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val c = requireContext()
        val input = EditText(c).apply {
            hint = getString(R.string.search_hint); setSingleLine(); textSize = 20f; typeface = Fonts.light(c)
            setPadding(c.dp(24f).toInt(), c.dp(12f).toInt(), c.dp(24f).toInt(), c.dp(12f).toInt())
        }
        val list = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val root = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        root.addView(input)
        root.addView(ScrollView(c).apply { addView(list) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        fun show(q: String) {
            list.removeAllViews()
            val hits = SettingsIndex.search(c, q)
            if (q.isNotBlank() && hits.isEmpty()) list.addView(MetroUi.label(c, getString(R.string.search_none), 16f, MetroUi.subtle(c), Fonts.regular(c)).apply { setPadding(c.dp(24f).toInt(), c.dp(12f).toInt(), 0, 0) })
            for (h in hits.take(40)) {
                val v = LinearLayout(c).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(c.dp(24f).toInt(), c.dp(10f).toInt(), c.dp(24f).toInt(), c.dp(10f).toInt())
                    addView(MetroUi.label(c, h.title, 20f, MetroUi.fg(c), Fonts.light(c)))
                    addView(MetroUi.label(c, h.screen, 13f, MetroUi.accent(c), Fonts.semibold(c)))
                    setOnClickListener {
                        val f = parentFragmentManager.fragmentFactory.instantiate(c.classLoader, "com.metrowin.keyboard.settings.${h.screen}Fragment")
                        f.arguments = Bundle().apply { putString("scroll_to", h.key) }
                        parentFragmentManager.beginTransaction().replace(R.id.settings_container, f).addToBackStack(null).commit()
                    }
                    press()
                }
                list.addView(v)
            }
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = show(s.toString())
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
        })
        return root
    }

    override fun onResume() { super.onResume(); requireActivity().setTitle(R.string.screen_search) }
}
