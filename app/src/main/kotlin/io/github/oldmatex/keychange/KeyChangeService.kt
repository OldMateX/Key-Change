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
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import io.github.oldmatex.keychange.logic.ActionType
import io.github.oldmatex.keychange.logic.Clock
import io.github.oldmatex.keychange.logic.Config
import io.github.oldmatex.keychange.logic.Key
import io.github.oldmatex.keychange.logic.KeyConfig
import io.github.oldmatex.keychange.logic.LongPressTracker
import io.github.oldmatex.keychange.logic.NO_KEY
import io.github.oldmatex.keychange.logic.ShortPress

/**
 * Receives the volume key events (accessibility key filter) and hands them to [LongPressTracker], which only times
 * the hold: a short press reaches the foreground app untouched unless that button's normal function is switched off.
 */
class KeyChangeService : AccessibilityService() {

    /** Main-thread handler: key events arrive on the main thread, so timers must run there too. */
    private val handler = Handler(Looper.getMainLooper())

    /** Real-time [Clock] for the tracker (tests use a fake one). */
    private val clock = object : Clock {
        override fun now(): Long = System.currentTimeMillis()
        override fun post(r: Runnable, delayMs: Long) { handler.postDelayed(r, delayMs) }
        override fun remove(r: Runnable) { handler.removeCallbacks(r) }
    }
    /** Settings, created on first use (a service has no context until it is connected). */
    private val prefs by lazy { Prefs(this) }

    /** The timing logic. Its callbacks are the functions below that touch Android (run an action, send a key). */
    private val tracker by lazy {
        LongPressTracker(
            clock, { prefs.load() }, ::runAction, { ShizukuBridge.isReady() }, ::runShortPress, ::runChord, { foreground },
        )
    }

    /** Takes the Shizuku notification away as soon as Shizuku is ready. */
    private val shizukuChanged: () -> Unit = {
        handler.post { if (ShizukuBridge.isReady()) ShizukuReminder.cancel(this) }
    }

    /** The user turned the service on (or the phone started): connect to Shizuku and remind once if it is needed but not ready. */
    override fun onServiceConnected() {
        super.onServiceConnected()
        ShizukuBridge.start(this)
        ShizukuBridge.addListener(shizukuChanged)
        // Shizuku needs a moment to connect; if a button needs it and it is still not ready, remind once.
        handler.postDelayed({
            if (prefs.load().usesShizuku) ShizukuReminder.show(this, ShizukuBridge.state(this))
        }, 3000)
    }

    /** The app currently in front (its package name), learned from window changes; null until the first one. */
    @Volatile private var foreground: String? = null

    /** Packages of the installed keyboards, whose windows must not count as "the app in front". Looked up on first use. */
    private val keyboardPackages by lazy {
        runCatching {
            getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }.toSet()
        }.getOrDefault(emptySet())
    }

    /**
     * Learns which app is in front from window changes. Only the package name is read (the service cannot read window
     * contents). The system UI, system dialogs and keyboards are ignored so that, for example, pulling down the
     * notification shade over KOReader does not make Key Change think KOReader has gone.
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == "com.android.systemui" || pkg == "android" || pkg in keyboardPackages) return
        foreground = pkg
    }

    /** Android asks the service to stop what it is doing: forget any press in progress. */
    override fun onInterrupt() {
        tracker.cancelAll()
    }

    /** The service is being switched off: cancel timers and stop listening to Shizuku. */
    override fun onUnbind(intent: Intent?): Boolean {
        tracker.cancelAll()
        ShizukuBridge.removeListener(shizukuChanged)
        return super.onUnbind(intent)
    }

    /**
     * Every physical key press passes through here before the system sees it. Only the two volume keys matter.
     * Returns true to swallow the event, false to let it carry on; the decision comes from [LongPressTracker].
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        // Keys Key Change itself (or another app) injected have the virtual keyboard as their device: never handle those.
        if (event.deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD) return false
        // The "press the button" screen, while open, takes every key so it can show the key code.
        if (KeyDetector.active) return KeyDetector.offer(event)
        val key = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> Key.VOLUME_DOWN
            KeyEvent.KEYCODE_VOLUME_UP -> Key.VOLUME_UP
            else -> {
                // Any other key is handled only if it is the extra button the user chose.
                val chosen = prefs.load().extraKeyCode
                if (chosen != NO_KEY && event.keyCode == chosen) Key.EXTRA_BUTTON else return false
            }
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
            ShortPress.NORMAL_ON_RELEASE -> when (key) {
                Key.VOLUME_DOWN -> KeyEvent.KEYCODE_VOLUME_DOWN
                Key.VOLUME_UP -> KeyEvent.KEYCODE_VOLUME_UP
                Key.EXTRA_BUTTON -> prefs.load().extraKeyCode
            }
            ShortPress.PAGE_UP -> KeyEvent.KEYCODE_PAGE_UP
            ShortPress.PAGE_DOWN -> KeyEvent.KEYCODE_PAGE_DOWN
            ShortPress.REFRESH -> { refreshScreen(); return }
            ShortPress.BACK -> { performGlobalAction(GLOBAL_ACTION_BACK); return }
            ShortPress.NORMAL, ShortPress.NOTHING -> return
        }
        ShizukuBridge.pressKey(code)
    }

    /** A button's long press fired: run its action. */
    private fun runAction(key: Key, keyCfg: KeyConfig, cfg: Config) {
        val name = when (key) {
            Key.VOLUME_DOWN -> "Volume Down long press"
            Key.VOLUME_UP -> "Volume Up long press"
            Key.EXTRA_BUTTON -> "${KeyDetector.name(cfg.extraKeyCode)} long press"
        }
        execute(name, keyCfg, cfg)
    }

    /** Both volume buttons pressed together. */
    private fun runChord(keyCfg: KeyConfig, cfg: Config) {
        execute("Both volume buttons", keyCfg, cfg)
    }

    /** Does what [keyCfg] says (open an app, go Home, ...). [name] only labels the optional debug message. */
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
     * Full e-ink refresh: sends the broadcast action saved in the settings (Advanced > Screen refresh). It starts as the
     * one the Hanvon Clear7's quick-settings Refresh tile sends ("hanvon.intent.fullrefrsh.user"; its twin ending in
     * ".system" is protected, only the system may send it). Other devices can learn their own with "Learn refresh".
     */
    private fun refreshScreen() {
        RefreshSender.send(this, prefs.load().refreshAction)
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
