package com.metrowin.keyboard

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.metrowin.keyboard.translate.Provider
import com.metrowin.keyboard.translate.Providers
import com.metrowin.keyboard.translate.Translator
import com.metrowin.keyboard.ui.TranslatePanel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A very long text must never reach a text view whole, and no piece of it may be one the services refuse. */
@RunWith(RobolectricTestRunner::class)
class LongTranslationTest {
    private fun cyrillic(n: Int) = "Привет мир, это очень длинное предложение. ".repeat(n / 42 + 1).take(n)

    @Test fun aPieceThatWouldNeedAHugeAddressIsCutUntilItFits() {
        val text = cyrillic(1200)
        val req = Providers.request(Provider.GOOGLE, text, "auto", "en", "", "")
        assertTrue("1,200 Cyrillic letters make ${req.url.length} characters of address", Providers.tooBig(Provider.GOOGLE, text, req))
        // Halving until it fits ends, and loses nothing.
        fun cut(s: String): List<String> =
            if (!Providers.tooBig(Provider.GOOGLE, s, Providers.request(Provider.GOOGLE, s, "auto", "en", "", ""))) listOf(s)
            else Providers.halve(s).let { (a, b) -> cut(a) + cut(b) }
        val parts = cut(text)
        assertTrue(parts.size > 1)
        assertEquals(text, parts.joinToString(""))
        assertTrue(parts.all { Providers.request(Provider.GOOGLE, it, "auto", "en", "", "").url.length <= 6000 })
        // Plain Latin text of the usual piece size is left alone.
        val latin = "word ".repeat(240)
        assertFalse(Providers.tooBig(Provider.GOOGLE, latin, Providers.request(Provider.GOOGLE, latin, "auto", "en", "", "")))
    }

    @Test fun myMemoryTakesAtMost500BytesAPiece() {
        val s = cyrillic(450)
        assertTrue(Providers.tooBig(Provider.MYMEMORY, s, Providers.request(Provider.MYMEMORY, s, "auto", "en", "", "")))
        assertFalse(Providers.tooBig(Provider.MYMEMORY, "ciao", Providers.request(Provider.MYMEMORY, "ciao", "it", "en", "", "")))
    }

    @Test fun halvingAlwaysMakesProgress() {
        for (s in listOf("ab", "abc", "a b", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", " ", "x\n\n\n\n\ny")) {
            if (s.length < 2) continue
            val (a, b) = Providers.halve(s)
            assertTrue(s, a.isNotEmpty() && b.isNotEmpty() && a + b == s)
        }
    }

    @Test fun aPreviewIsShortButTheTextIsKept() {
        val big = "x".repeat(2_000_000)
        assertTrue(Providers.preview(big).length <= Providers.PREVIEW + 1)
        assertEquals("short", Providers.preview("short"))
    }

    private fun texts(v: View, out: MutableList<TextView> = ArrayList()): List<TextView> {
        if (v is TextView) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    @Test fun thePanelNeverLaysOutMoreThanThePreview() {
        val app = ApplicationProvider.getApplicationContext<KeyboardApp>()
        val prefs = Prefs(app)
        // A service that still needs an address: nothing goes to the network in the test.
        prefs.putString(K.TRANSLATE_PROVIDER, Provider.LIBRE.code); prefs.putString(K.TRANSLATE_URL, "")
        val panel = TranslatePanel(app, Translator(prefs), prefs)
        val huge = cyrillic(3_000_000)
        panel.listener = object : TranslatePanel.Listener {
            override fun onBack() {}
            override fun readField() = huge to false
            override fun readClipboard() = huge
            override fun replace(text: String, wasSelection: Boolean) {}
            override fun insert(text: String) {}
            override fun copy(text: String) {}
            override fun openSettings() {}
        }
        panel.open()
        assertTrue(texts(panel).all { it.text.length <= Providers.PREVIEW + 100 })
    }
}
