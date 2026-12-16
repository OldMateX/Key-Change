package io.github.oldmatex.keychange

import android.view.KeyEvent

/**
 * Lets the "press the button" screen see every key press while it is open. The accessibility service hands each key
 * event to [offer] first; while a screen is listening, the keys are shown there and swallowed (so that, for example, the
 * Back button does not close the screen you are using to detect it). The Power button is never swallowed.
 */
object KeyDetector {

    /** The screen currently listening, or null. Set in onResume and cleared in onPause of that screen. */
    @Volatile var listener: ((KeyEvent) -> Unit)? = null

    /** Whether a screen is listening right now. */
    val active: Boolean
        get() = listener != null

    /**
     * Passes [event] to the listening screen.
     * @return true if the event must be swallowed (every key but Power)
     */
    fun offer(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_POWER) return false
        listener?.invoke(event)
        return true
    }

    /** A readable name for a key code, e.g. 4 -> "BACK". */
    fun name(code: Int): String = KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")
}
