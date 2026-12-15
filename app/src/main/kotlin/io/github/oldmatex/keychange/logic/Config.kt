package io.github.oldmatex.keychange.logic

/** The buttons Key Change can give a long-press action. */
enum class Key { VOLUME_DOWN, VOLUME_UP }

/** What a long press does. */
enum class ActionType(val label: String) {
    NONE("Nothing"),
    OPEN_APP("Open app"),
    HOME("Home"),
    RECENTS("Recent apps"),
    SCREENSHOT("Screenshot");

    companion object {
        /** Unknown or missing names (old settings, hand edits) mean [NONE]. */
        fun fromName(name: String?): ActionType = values().firstOrNull { it.name == name } ?: NONE
    }
}

/**
 * One button's settings. [action] is the long-press action ([appPackage] is only used by [ActionType.OPEN_APP]).
 * [blockShort] switches the button's normal function off (a short press does nothing, the key never reaches any app);
 * it is independent of the long-press action, in both directions.
 */
data class KeyConfig(
    val action: ActionType = ActionType.NONE,
    val appPackage: String? = null,
    val blockShort: Boolean = false,
) {
    /** Whether the long press does anything. Open app with no app chosen does nothing. */
    val active: Boolean
        get() = action != ActionType.NONE && !(action == ActionType.OPEN_APP && appPackage.isNullOrBlank())
}

/** All settings, as the service reads them on every key press. */
data class Config(
    val enabled: Boolean = true,
    val holdMs: Long = Limits.HOLD_DEFAULT,
    val showMessage: Boolean = false,
    val volumeDown: KeyConfig = KeyConfig(),
    val volumeUp: KeyConfig = KeyConfig(),
) {
    fun forKey(key: Key): KeyConfig = if (key == Key.VOLUME_DOWN) volumeDown else volumeUp
}

object Limits {
    const val HOLD_MIN = 300L
    const val HOLD_MAX = 1500L
    const val HOLD_DEFAULT = 500L
    const val HOLD_STEP = 100L

    /** Keeps the hold time inside the range the screen offers, whatever is stored. */
    fun coerceHold(ms: Long): Long = ms.coerceIn(HOLD_MIN, HOLD_MAX)
}
