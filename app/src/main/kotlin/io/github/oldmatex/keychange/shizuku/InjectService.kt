package io.github.oldmatex.keychange.shizuku

import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import kotlin.system.exitProcess

/**
 * Runs in its own process started by Shizuku, with shell rights (not inside the app). It sends key presses to the
 * system through the hidden InputManager.injectInputEvent, which only shell/system may call. Because it runs as shell,
 * the hidden-API restrictions that apply to normal apps do not apply here.
 *
 * Needs a public no-argument constructor: Shizuku creates it by name.
 */
class InjectService : IInjectService.Stub() {

    /** The system's hidden InputManager singleton, found by reflection. */
    private val inputManager: Any by lazy {
        Class.forName("android.hardware.input.InputManager").getMethod("getInstance").invoke(null)!!
    }
    /** InputManager.injectInputEvent(event, mode): the call that actually sends the key. */
    private val injectMethod by lazy {
        inputManager.javaClass.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
    }

    /** Shizuku calls this when it wants the helper process gone. */
    override fun destroy() {
        exitProcess(0)
    }

    /** One full press of [keyCode]: key down then key up, sharing one down time. */
    override fun pressKey(keyCode: Int): Boolean {
        val down = SystemClock.uptimeMillis()
        val a = inject(KeyEvent.ACTION_DOWN, keyCode, down)
        val b = inject(KeyEvent.ACTION_UP, keyCode, down)
        return a && b
    }

    /**
     * Follows the system log (starting from now) for [seconds] seconds and returns the lines that mention refresh or
     * e-ink words, so the app can look for the refresh broadcast. Filtering here keeps the answer small enough for
     * Android's limit on what one call may carry back.
     */
    override fun captureLog(seconds: Int): String {
        val out = StringBuilder()
        val process = try {
            ProcessBuilder("logcat", "-T", "1", "-v", "brief", "-b", "all").redirectErrorStream(true).start()
        } catch (e: Exception) {
            return ""
        }
        val reader = Thread {
            try {
                process.inputStream.bufferedReader().forEachLine { line ->
                    val lower = line.lowercase()
                    if (LOG_WORDS.any { lower.contains(it) }) synchronized(out) {
                        if (out.length < MAX_LOG_CHARS) out.append(line).append('\n')
                    }
                }
            } catch (e: Exception) {
                // The process was stopped: that is the normal way this ends.
            }
        }
        reader.start()
        try {
            Thread.sleep(seconds.coerceIn(1, 60) * 1000L)
        } catch (e: InterruptedException) {
            // Asked to stop early: return what we have.
        }
        process.destroy()
        reader.join(1000)
        return synchronized(out) { out.toString() }
    }

    /**
     * Runs "dumpsys activity broadcasts" (the system's list of recently sent broadcasts) and keeps only the lines that
     * mention refresh or e-ink words. Empty if the command could not run.
     */
    override fun broadcastHistory(): String {
        val out = StringBuilder()
        try {
            val process = ProcessBuilder("dumpsys", "activity", "broadcasts").redirectErrorStream(true).start()
            process.inputStream.bufferedReader().forEachLine { line ->
                val lower = line.lowercase()
                if (out.length < MAX_LOG_CHARS && LOG_WORDS.any { lower.contains(it) }) out.append(line).append('\n')
            }
            process.waitFor()
        } catch (e: Exception) {
            // Leave whatever was read.
        }
        return out.toString()
    }

    /** Builds and sends one key event; false if the system refuses it. */
    private fun inject(action: Int, keyCode: Int, downTime: Long): Boolean {
        // deviceId -1 (virtual keyboard) marks the event as not coming from the physical button, so Key Change's own
        // key filter recognises it and lets it through instead of handling it again.
        val event = KeyEvent(
            downTime, SystemClock.uptimeMillis(), action, keyCode, 0, 0,
            KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD,
        )
        return try {
            injectMethod.invoke(inputManager, event, INJECT_INPUT_EVENT_MODE_ASYNC) as Boolean
        } catch (e: Exception) {
            false
        }
    }

    private companion object {
        /** Log lines are kept only if they contain one of these (lower case). */
        val LOG_WORDS = listOf("refresh", "refrsh", "epd", "eink")

        /** Upper limit of the text returned (it travels through a size-limited call). */
        const val MAX_LOG_CHARS = 150_000

        /** Do not wait for the target app to handle the event. */
        const val INJECT_INPUT_EVENT_MODE_ASYNC = 0
    }
}
