package io.github.oldmatex.keychange

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import io.github.oldmatex.keychange.logic.ActionType
import io.github.oldmatex.keychange.logic.Clock
import io.github.oldmatex.keychange.logic.Config
import io.github.oldmatex.keychange.logic.Key
import io.github.oldmatex.keychange.logic.KeyConfig
import io.github.oldmatex.keychange.logic.LongPressTracker
import io.github.oldmatex.keychange.logic.ShortPress

/**
 * Receives the volume key events (accessibility key filter) and hands them to [LongPressTracker], which only times
 * the hold: a short press reaches the foreground app untouched unless that button's normal function is switched off.
 */
class KeyChangeService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val clock = object : Clock {
        override fun now(): Long = System.currentTimeMillis()
        override fun post(r: Runnable, delayMs: Long) { handler.postDelayed(r, delayMs) }
        override fun remove(r: Runnable) { handler.removeCallbacks(r) }
    }
    private val prefs by lazy { Prefs(this) }
    private val tracker by lazy {
        LongPressTracker(
            clock, { prefs.load() }, ::runAction, { ShizukuBridge.isReady() }, ::runShortPress, ::runChord,
        )
    }

    /** Takes the Shizuku notification away as soon as Shizuku is ready. */
    private val shizukuChanged: () -> Unit = {
        handler.post { if (ShizukuBridge.isReady()) ShizukuReminder.cancel(this) }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        ShizukuBridge.start(this)
        ShizukuBridge.addListener(shizukuChanged)
        // Shizuku needs a moment to connect; if a button needs it and it is still not ready, remind once.
        handler.postDelayed({
            if (prefs.load().usesShizuku) ShizukuReminder.show(this, ShizukuBridge.state(this))
        }, 3000)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // Nothing to do: this service exists for its key filter only.
    }

    override fun onInterrupt() {
        tracker.cancelAll()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        tracker.cancelAll()
        ShizukuBridge.removeListener(shizukuChanged)
        return super.onUnbind(intent)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // Keys Key Change itself (or another app) injected have the virtual keyboard as their device: never handle those.
        if (event.deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD) return false
        val key = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> Key.VOLUME_DOWN
            KeyEvent.KEYCODE_VOLUME_UP -> Key.VOLUME_UP
            else -> return false
        }
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> tracker.onDown(key, event.repeatCount)
            KeyEvent.ACTION_UP -> tracker.onUp(key)
            else -> false
        }
    }

    /** A swallowed short press ended before it became a long press: send what the setting says, through Shizuku. */
    private fun runShortPress(key: Key, mode: ShortPress) {
        val code = when (mode) {
            ShortPress.NORMAL_ON_RELEASE ->
                if (key == Key.VOLUME_DOWN) KeyEvent.KEYCODE_VOLUME_DOWN else KeyEvent.KEYCODE_VOLUME_UP
            ShortPress.PAGE_UP -> KeyEvent.KEYCODE_PAGE_UP
            ShortPress.PAGE_DOWN -> KeyEvent.KEYCODE_PAGE_DOWN
            ShortPress.REFRESH -> { refreshScreen(); return }
            ShortPress.BACK -> { performGlobalAction(GLOBAL_ACTION_BACK); return }
            ShortPress.NORMAL, ShortPress.NOTHING -> return
        }
        ShizukuBridge.pressKey(code)
    }

    private fun runAction(key: Key, keyCfg: KeyConfig, cfg: Config) {
        execute(if (key == Key.VOLUME_DOWN) "Volume Down long press" else "Volume Up long press", keyCfg, cfg)
    }

    /** Both volume buttons pressed together. */
    private fun runChord(keyCfg: KeyConfig, cfg: Config) {
        execute("Both volume buttons", keyCfg, cfg)
    }

    private fun execute(name: String, keyCfg: KeyConfig, cfg: Config) {
        if (cfg.showMessage) {
            val what = if (keyCfg.action == ActionType.OPEN_APP) keyCfg.appPackage.orEmpty() else keyCfg.action.label
            runCatching { Toast.makeText(this, "Key Change: $name: $what", Toast.LENGTH_SHORT).show() }
        }
        when (keyCfg.action) {
            ActionType.OPEN_APP -> keyCfg.appPackage?.let(::openApp)
            ActionType.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            ActionType.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            ActionType.SCREENSHOT ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
            ActionType.REFRESH -> refreshScreen()
            ActionType.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            ActionType.NONE -> Unit
        }
    }

    /**
     * Full e-ink refresh. On the Hanvon Clear7 the quick-settings Refresh tile sends this ordinary broadcast to SystemUI
     * (found with logcat: "hanvon.intent.fullrefrsh.user" -> a full redraw). The twin action ending in ".system" is
     * a protected broadcast only the system may send, so it is not used. Other devices ignore the broadcast.
     */
    private fun refreshScreen() {
        runCatching { sendBroadcast(Intent(REFRESH_ACTION)) }
    }

    private companion object {
        const val REFRESH_ACTION = "hanvon.intent.fullrefrsh.user"
    }

    /**
     * Opens the app like tapping its icon. On the Hanvon Clear7 a plain MAIN/LAUNCHER launch of the app's own activity
     * works, while a launch carrying the HOME category is swallowed by the firmware, so launcher apps are started the
     * same plain way, by the component their HOME entry names.
     */
    private fun openApp(pkg: String) {
        val component: ComponentName? =
            packageManager.getLaunchIntentForPackage(pkg)?.component
                ?: packageManager.queryIntentActivities(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(pkg), 0,
                ).firstOrNull()?.activityInfo?.let { ComponentName(it.packageName, it.name) }
        if (component == null) return
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        runCatching { startActivity(intent) }
    }
}
