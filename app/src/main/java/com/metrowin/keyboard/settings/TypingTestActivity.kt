package com.metrowin.keyboard.settings

import android.os.Bundle
import android.os.SystemClock
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.metrowin.keyboard.KeyboardApp
import com.metrowin.keyboard.R
import com.metrowin.keyboard.ui.Fonts
import com.metrowin.keyboard.ui.dp
import java.util.Locale

/**
 * A short typing test with the keyboard: a sentence to copy, the clock starting at the first letter. At the end it says the speed in
 * words a minute (five letters make a word) and how many letters were right, and keeps the result so progress can be seen in Statistics.
 */
class TypingTestActivity : AppCompatActivity() {
    private lateinit var sentence: TextView
    private lateinit var input: EditText
    private lateinit var result: TextView
    private var target = ""
    private var started = 0L
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24f).toInt(), dp(16f).toInt(), dp(24f).toInt(), dp(16f).toInt()) }
        MetroUi.applyInsets(root)
        root.addView(MetroUi.label(this, getString(R.string.typing_test_title).lowercase(), 40f, MetroUi.fg(this), Fonts.light(this)))
        sentence = MetroUi.label(this, "", 22f, MetroUi.accent(this), Fonts.light(this)).apply { setPadding(0, dp(16f).toInt(), 0, dp(16f).toInt()) }
        root.addView(sentence)
        input = EditText(this).apply { textSize = 20f; hint = "…"; isSingleLine = false; gravity = Gravity.TOP or Gravity.START; minLines = 2 }
        root.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        result = MetroUi.label(this, "", 20f, MetroUi.fg(this), Fonts.semibold(this)).apply { setPadding(0, dp(16f).toInt(), 0, 0) }
        root.addView(result)
        setContentView(root)
        turnstileIn(savedInstanceState)
        input.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = changed(s.toString())
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
        })
        newSentence()
    }

    /** A sentence of the language of the keyboard, from the same short lists the calibration uses. */
    private fun newSentence() {
        val lang = KeyboardApp.of(this).prefs.languages.firstOrNull()?.substringBefore('-') ?: Locale.getDefault().language
        val lines = listOf(lang, "en").firstNotNullOfOrNull { l -> runCatching { assets.open("calibration/$l.txt").bufferedReader().readLines().filter { it.isNotBlank() } }.getOrNull() }.orEmpty()
        target = lines.randomOrNull()?.trim() ?: "the quick brown fox jumps over the lazy dog"
        sentence.text = target
        input.setText(""); started = 0L; done = false
        result.text = ""
        input.requestFocus()
    }

    private fun changed(text: String) {
        if (done || text.isEmpty()) return
        if (started == 0L) started = SystemClock.elapsedRealtime()
        if (text.length < target.length) return
        done = true
        val minutes = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1) / 60_000.0
        val right = target.indices.count { it < text.length && text[it] == target[it] }
        val wpm = (target.length / 5.0 / minutes).toInt()
        val accuracy = right * 100 / target.length
        result.text = getString(R.string.test_result, wpm, accuracy)
        TypingTests.add(KeyboardApp.of(this).prefs, TypingTests.Entry(System.currentTimeMillis(), wpm, accuracy))
        // A tap on the result starts another sentence.
        result.setOnClickListener { newSentence() }
        result.append("\n" + getString(R.string.test_again))
    }
}
