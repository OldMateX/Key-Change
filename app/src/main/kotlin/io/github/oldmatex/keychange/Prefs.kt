package io.github.oldmatex.keychange

import android.content.Context
import android.content.SharedPreferences
import io.github.oldmatex.keychange.logic.ActionType
import io.github.oldmatex.keychange.logic.Config
import io.github.oldmatex.keychange.logic.Key
import io.github.oldmatex.keychange.logic.KeyConfig
import io.github.oldmatex.keychange.logic.Limits
import io.github.oldmatex.keychange.logic.ShortPress

/** Stores [Config] in SharedPreferences. The service reads it afresh on every key-down, so changes apply at once. */
class Prefs(context: Context) {
    private val p: SharedPreferences = context.applicationContext.getSharedPreferences("key_change", Context.MODE_PRIVATE)

    fun load(): Config = Config(
        enabled = p.getBoolean(ENABLED, true),
        holdMs = Limits.coerceHold(p.getLong(HOLD_MS, Limits.HOLD_DEFAULT)),
        showMessage = p.getBoolean(SHOW_MESSAGE, false),
        volumeDown = loadKey(Key.VOLUME_DOWN),
        volumeUp = loadKey(Key.VOLUME_UP),
        chord = KeyConfig(
            action = ActionType.fromName(p.getString("chord_action", null)),
            appPackage = p.getString("chord_app", null),
        ),
    )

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

    fun setEnabled(v: Boolean) = p.edit().putBoolean(ENABLED, v).apply()
    fun setHoldMs(ms: Long) = p.edit().putLong(HOLD_MS, Limits.coerceHold(ms)).apply()
    fun setShowMessage(v: Boolean) = p.edit().putBoolean(SHOW_MESSAGE, v).apply()

    fun setKey(key: Key, cfg: KeyConfig) = p.edit()
        .putString("${key.name}_action", cfg.action.name)
        .putString("${key.name}_app", cfg.appPackage)
        .putString("${key.name}_short", cfg.short.name)
        .remove("${key.name}_block_short")
        .apply()

    fun setChord(cfg: KeyConfig) = p.edit()
        .putString("chord_action", cfg.action.name)
        .putString("chord_app", cfg.appPackage)
        .apply()

    private companion object {
        const val ENABLED = "enabled"
        const val HOLD_MS = "hold_ms"
        const val SHOW_MESSAGE = "show_message"
    }
}
