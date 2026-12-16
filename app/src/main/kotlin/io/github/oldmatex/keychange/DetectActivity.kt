package io.github.oldmatex.keychange

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.oldmatex.keychange.logic.ESSENTIAL_KEY_CODES

/**
 * "Press the button" screen: shows the key code of whatever key is pressed (through the accessibility service, see
 * [KeyDetector]) and lets the user make it the extra button. If nothing appears when you press, either the
 * accessibility service is off or the device does not pass that button to apps at all.
 */
class DetectActivity : Activity() {

    /** The saved settings. */
    private lateinit var prefs: Prefs

    /** Shows the key that was pressed, or a hint. */
    private lateinit var result: TextView
    /** Saves the detected key as the extra button; disabled until a usable key has been pressed. */
    private lateinit var useButton: Button

    /** Key code of the last button pressed, or 0 if none yet (or one that cannot be used). */
    private var detected = 0

    /** Main-thread handler for the one-minute timeout. */
    private val handler = Handler(Looper.getMainLooper())

    /** Stops listening after a minute so the keys are never swallowed for long. */
    private val timeout = Runnable {
        KeyDetector.listener = null
        result.text = "Stopped listening (timed out). Go back and open this screen again to try again."
    }

    /** Converts density-independent pixels to real pixels. */
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** Builds the screen: instructions, the result line, and the two buttons. */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        column.addView(TextView(this).apply {
            text = "Press the button"
            textSize = 28f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.BLACK)
        })
        column.addView(TextView(this).apply {
            text = "Press the button you want to use. While this screen is open every key (except Power) is captured, so Back will not leave it: use the buttons below. Volume buttons are built in and cannot be chosen here."
            textSize = 14f
            setTextColor(Color.BLACK)
            setPadding(0, dp(8), 0, dp(12))
        })
        result = TextView(this).apply {
            text = "Waiting for a key..."
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.BLACK)
            setPadding(0, 0, 0, dp(12))
        }
        column.addView(result)
        useButton = UiStyle.outline(this, Button(this)).apply {
            text = "Use this button"
            isEnabled = false
            setOnClickListener {
                prefs.setExtraKeyCode(detected)
                finish()
            }
        }
        column.addView(useButton)
        column.addView(UiStyle.outline(this, Button(this)).apply {
            text = "Close"
            setOnClickListener { finish() }
        })
        setContentView(ScrollView(this).apply { addView(column) })
    }

    /** Starts listening (and the one-minute timeout). */
    override fun onResume() {
        super.onResume()
        KeyDetector.listener = ::onKey
        handler.postDelayed(timeout, 60_000)
    }

    /** Stops listening as soon as the screen is not showing, so no key is ever swallowed in the background. */
    override fun onPause() {
        KeyDetector.listener = null
        handler.removeCallbacks(timeout)
        super.onPause()
    }

    /** A key went down: show its code, and say whether it can be used. */
    private fun onKey(event: KeyEvent) {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return
        val code = event.keyCode
        val name = KeyDetector.name(code)
        when {
            code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN -> {
                detected = 0
                result.text = "$name ($code)\nThe volume buttons are already built in. Press a different button."
            }
            code in ESSENTIAL_KEY_CODES -> {
                detected = code
                result.text = "$name ($code)\nThis is a system key. It keeps working normally; you can change what a long press does, and its short press can be replaced, but not switched off."
            }
            else -> {
                detected = code
                result.text = "$name ($code)"
            }
        }
        useButton.isEnabled = detected != 0
    }
}
