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

    private val inputManager: Any by lazy {
        Class.forName("android.hardware.input.InputManager").getMethod("getInstance").invoke(null)!!
    }
    private val injectMethod by lazy {
        inputManager.javaClass.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
    }

    override fun destroy() {
        exitProcess(0)
    }

    override fun pressKey(keyCode: Int): Boolean {
        val down = SystemClock.uptimeMillis()
        val a = inject(KeyEvent.ACTION_DOWN, keyCode, down)
        val b = inject(KeyEvent.ACTION_UP, keyCode, down)
        return a && b
    }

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
        const val INJECT_INPUT_EVENT_MODE_ASYNC = 0
    }
}
