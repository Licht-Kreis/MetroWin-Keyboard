package com.metrowin.keyboard

import android.os.Looper
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.test.core.app.ApplicationProvider
import com.metrowin.keyboard.calibration.LiveTap
import com.metrowin.keyboard.layout.Key
import com.metrowin.keyboard.layout.KeyType
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** Live calibration as the keyboard feeds it: which typed letters become labelled taps, and when they must not. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveCalibrationImeTest {
    private lateinit var app: KeyboardApp
    private lateinit var ime: TestIME
    private lateinit var box: EditText

    private fun idle() = ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)

    private fun start() {
        val type = InputType.TYPE_CLASS_TEXT
        val info = EditorInfo().apply { inputType = type; packageName = "com.example" }
        box = EditText(app); box.inputType = type
        ime.ic = box.onCreateInputConnection(EditorInfo().apply { inputType = type })
        ime.info = info
        ime.onStartInput(info, false); ime.onStartInputView(info, false); idle()
    }

    @Before fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.prefs.sp.edit().clear().putString(K.LANGUAGES, "it,en").putString(K.CURRENT_LANGUAGE, "it").commit()
        ime = Robolectric.buildService(TestIME::class.java).create().get()
        ime.worker = java.util.concurrent.Executor { it.run() }
        val root = ime.onCreateInputView()
        root.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(900, android.view.View.MeasureSpec.EXACTLY))
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        start()
    }

    /** Types letters the way the view reports them: the raw tap first, then the key. */
    private fun type(s: String) {
        for (c in s) {
            if (c == ' ') ime.onFunction(Key(KeyType.SPACE), false)
            else {
                ime.onTap(LiveTap(500f, 200f, 1000, 400, 100f, 120f, c, 500f, 200f))
                ime.onText(Key(KeyType.CHAR, c.toString()), c.toString())
            }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun backspace() { ime.onFunction(Key(KeyType.BACKSPACE), false); idle() }

    @Test fun theLettersOfAKnownWordLeftAloneAreLabelledAsHits() {
        type("ciao ")
        assertEquals(4, ime.liveSamples)
    }

    @Test fun aWordThatIsNotAWordIsNotALabel() {
        type("qzxwv ")
        assertEquals(0, ime.liveSamples)
    }

    @Test fun nothingIsCollectedWhenItIsOffOrPrivate() {
        app.prefs.sp.edit().putBoolean(K.CALIB_LIVE_ON, false).commit(); idle()
        type("ciao ")
        assertEquals(0, ime.liveSamples)
        app.prefs.sp.edit().putBoolean(K.CALIB_LIVE_ON, true).putBoolean(K.INCOGNITO, true).commit(); idle()
        type("ciao ")
        assertEquals(0, ime.liveSamples)
    }

    @Test fun aCorrectionIsLabelledOnlyIfTheUserDoesNotTakeItBack() {
        type("buongiprno ")
        assertEquals("buongiorno ", box.text.toString())
        backspace()                       // takes the correction back
        type("x")
        assertEquals("a taken-back correction teaches nothing", 0, ime.liveSamples)
        // Left in place and followed by more typing, the same correction is labelled.
        box.setText(""); start()
        type("buongiprno ")
        type("a")
        assertTrue("a kept correction gives labelled taps, got ${ime.liveSamples}", ime.liveSamples >= 2)
    }
}
