package com.metrowin.keyboard.ui

import android.content.Context
import android.text.Layout
import android.view.View
import android.widget.TextView

fun Context.dp(v: Float) = v * resources.displayMetrics.density
fun View.dp(v: Float) = context.dp(v)
fun View.dp(v: Int) = context.dp(v.toFloat())

/**
 * For text of any length (a copied page, a translation): the default "high quality" line breaking takes seconds on one long
 * paragraph and, on the main thread, freezes the whole keyboard. Simple breaking is instant.
 */
fun TextView.quickBreaks() { breakStrategy = Layout.BREAK_STRATEGY_SIMPLE; hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE }
