package io.github.oldmatex.keychange

import android.content.Context
import android.content.SharedPreferences
import io.github.oldmatex.keychange.logic.ActionType
import io.github.oldmatex.keychange.logic.DEFAULT_NORMAL_APPS
import io.github.oldmatex.keychange.logic.DEFAULT_REFRESH_ACTION
import io.github.oldmatex.keychange.logic.Config
import io.github.oldmatex.keychange.logic.Key
import io.github.oldmatex.keychange.logic.KeyConfig
import io.github.oldmatex.keychange.logic.Limits
import io.github.oldmatex.keychange.logic.NO_KEY
import io.github.oldmatex.keychange.logic.ShortPress

/** Stores [Config] in SharedPreferences. The service reads it afresh on every key-down, so changes apply at once. */
class Prefs(context: Context) {
    /** The preferences file "key_change" (private to this app). */
    private val p: SharedPreferences = context.applicationContext.getSharedPreferences("key_change", Context.MODE_PRIVATE)

    /** Reads every setting (with defaults for anything never saved). */
    fun load(): Config = Config(
        enabled = p.getBoolean(ENABLED, true),
        holdMs = Limits.coerceHold(p.getLong(HOLD_MS, Limits.HOLD_DEFAULT)),
        showMessage = p.getBoolean(SHOW_MESSAGE, false),
        refreshAction = p.getString(REFRESH_ACTION, null) ?: DEFAULT_REFRESH_ACTION,
        volumeDown = loadKey(Key.VOLUME_DOWN),
        volumeUp = loadKey(Key.VOLUME_UP),
        normalApps = p.getStringSet(NORMAL_APPS, null)?.toSet() ?: DEFAULT_NORMAL_APPS,
        extra = loadKey(Key.EXTRA_BUTTON),
        extraKeyCode = p.getInt(EXTRA_KEY_CODE, NO_KEY),
        chord = KeyConfig(
            action = ActionType.fromName(p.getString("chord_action", null)),
            appPackage = p.getString("chord_app", null),
        ),
    )

    /** One button's long-press action, chosen app and short-press mode. Keys are prefixed with the button's name, e.g. VOLUME_DOWN_action. */
    private fun loadKey(key: Key) = KeyConfig(
        action = ActionType.fromName(p.getString("${key.name}_action", null)),
        appPackage = p.getString("${key.name}_app", null),
        short = loadShort(key),
    )

    /** Settings saved by the previous version had only an on/off "block short press" switch. */
    private fun loadShort(key: Key): ShortPress {
        if (p.contains("${key.name}_short")) return ShortPress.fromName(p.getString("${key.name}_short", null))
        return if (p.getBoolean("${key.name}_block_short", false)) ShortPress.NOTHING else ShortPress.NORMAL
    }

    /** Master switch. */
    fun setEnabled(v: Boolean) = p.edit().putBoolean(ENABLED, v).apply()
    /** Hold time in ms (clamped to the allowed range). */
    fun setHoldMs(ms: Long) = p.edit().putLong(HOLD_MS, Limits.coerceHold(ms)).apply()
    /** The broadcast action behind "Refresh screen" (blank switches refresh off). */
    fun setRefreshAction(action: String) = p.edit().putString(REFRESH_ACTION, action.trim()).apply()

    /** The apps where the volume buttons keep their normal behaviour. */
    fun setNormalApps(apps: Set<String>) = p.edit().putStringSet(NORMAL_APPS, apps).apply()

    /** The extra button's Android key code ([NO_KEY] removes the extra button). */
    fun setExtraKeyCode(code: Int) = p.edit().putInt(EXTRA_KEY_CODE, code).apply()

    /** The debug "message when a long press fires" switch. */
    fun setShowMessage(v: Boolean) = p.edit().putBoolean(SHOW_MESSAGE, v).apply()

    /** Saves one button's settings (and removes the old-version key it replaces). */
    fun setKey(key: Key, cfg: KeyConfig) = p.edit()
        .putString("${key.name}_action", cfg.action.name)
        .putString("${key.name}_app", cfg.appPackage)
        .putString("${key.name}_short", cfg.short.name)
        .remove("${key.name}_block_short")
        .apply()

    /** Saves the "both buttons together" action (only its action and app are used). */
    fun setChord(cfg: KeyConfig) = p.edit()
        .putString("chord_action", cfg.action.name)
        .putString("chord_app", cfg.appPackage)
        .apply()

    private companion object {
        const val ENABLED = "enabled"
        const val HOLD_MS = "hold_ms"
        const val SHOW_MESSAGE = "show_message"
        const val REFRESH_ACTION = "refresh_action"
        const val EXTRA_KEY_CODE = "extra_key_code"
        const val NORMAL_APPS = "normal_apps"
    }
}
