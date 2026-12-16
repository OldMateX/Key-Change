package io.github.oldmatex.keychange.logic

/**
 * The buttons Key Change can handle. The two volume buttons are built in; [EXTRA_BUTTON] is one more button of the
 * user's choosing (for example the front button of a Boox), whose key code is stored in [Config.extraKeyCode].
 */
enum class Key { VOLUME_DOWN, VOLUME_UP, EXTRA_BUTTON }

/** [Config.extraKeyCode] value meaning "no extra button chosen". */
const val NO_KEY = 0

/**
 * Android key codes that must keep working: Home (3), Back (4) and Recent apps (187). Setting such a button's short press
 * to "Does nothing" could leave the device hard to use, so that one choice is not allowed for them (it counts as Normal).
 */
val ESSENTIAL_KEY_CODES: Set<Int> = setOf(3, 4, 187)

/** What a long press does. */
enum class ActionType(val label: String) {
    NONE("Nothing"),
    OPEN_APP("Open app"),
    HOME("Home"),
    RECENTS("Recent apps"),
    SCREENSHOT("Screenshot"),
    /** Full e-ink refresh (Hanvon devices: the broadcast the quick-settings Refresh tile sends). */
    REFRESH("Refresh screen (full e-ink refresh)"),
    BACK("Back");

    companion object {
        /** Unknown or missing names (old settings, hand edits) mean [NONE]. */
        fun fromName(name: String?): ActionType = values().firstOrNull { it.name == name } ?: NONE
    }
}

/** What a short press does. The ones that need Shizuku fall back to [NORMAL] while it is not ready. */
enum class ShortPress(val label: String, val needsShizuku: Boolean) {
    /** The button works as it always does (immediately, so a long press also gives one normal press). */
    NORMAL("Normal", false),
    /** The button's normal function is off: the key is swallowed and nothing happens. */
    NOTHING("Does nothing", false),
    /** Full e-ink refresh (Hanvon devices), sent when you let go. Swallows the key; needs no Shizuku. */
    REFRESH("Refresh screen (full e-ink refresh)", false),
    /** Android's Back action, sent when you let go. Swallows the key; needs no Shizuku. */
    BACK("Back", false),
    /** The key is held back and the normal press is sent when you let go, unless it turned into a long press. */
    NORMAL_ON_RELEASE("Normal, on release (a long press never also acts as a short one)", true),
    PAGE_UP("Page Up", true),
    PAGE_DOWN("Page Down", true);

    /** What really happens: an option that needs Shizuku is [NORMAL] (the key is left alone) when Shizuku is not ready. */
    fun effective(shizukuReady: Boolean): ShortPress = if (needsShizuku && !shizukuReady) NORMAL else this

    companion object {
        /** Unknown or missing names (old settings, hand edits) mean [NORMAL]. */
        fun fromName(name: String?): ShortPress = values().firstOrNull { it.name == name } ?: NORMAL
    }
}

/**
 * One button's settings. [action] is the long-press action ([appPackage] is only used by [ActionType.OPEN_APP]);
 * [short] is what a short press does. The two are independent.
 */
data class KeyConfig(
    /** What a long press does. */
    val action: ActionType = ActionType.NONE,
    /** The app to open when [action] is [ActionType.OPEN_APP]; null until one is chosen. */
    val appPackage: String? = null,
    /** What a short press does. */
    val short: ShortPress = ShortPress.NORMAL,
) {
    /** Whether the long press does anything. Open app with no app chosen does nothing. */
    val active: Boolean
        get() = action != ActionType.NONE && !(action == ActionType.OPEN_APP && appPackage.isNullOrBlank())
}

/** The refresh broadcast the Hanvon Clear7's quick-settings Refresh tile sends (the starting value of the refresh setting). */
const val DEFAULT_REFRESH_ACTION = "hanvon.intent.fullrefrsh.user"

/** The refresh broadcast Onyx Boox devices use (found on a Boox with "dumpsys activity broadcasts"; sending it with adb refreshed the screen). */
const val ONYX_REFRESH_ACTION = "onyx.android.intent.action.REFRESH_SCREEN"

/**
 * Apps where the volume buttons keep their normal job (page turns in a reader, say) when the app is in front. KOReader
 * and EinkBro are offered from the start; the list can be changed on the main screen. A package that is not installed does nothing.
 */
val DEFAULT_NORMAL_APPS: Set<String> = setOf("org.koreader.launcher", "info.plateaukao.einkbro")

/** All settings, as the service reads them on every key press. */
data class Config(
    /** Master switch: when false every key behaves as if Key Change were not installed. */
    val enabled: Boolean = true,
    /** How long a button must be held for a long press, in milliseconds (see [Limits]). */
    val holdMs: Long = Limits.HOLD_DEFAULT,
    /** Troubleshooting: show a short message whenever a long press fires. */
    val showMessage: Boolean = false,
    /**
     * The broadcast action sent by the "Refresh screen" actions. Blank = refresh does nothing. It is an ordinary
     * broadcast, so it works without Shizuku; Shizuku is only used (once) to help find it.
     */
    val refreshAction: String = DEFAULT_REFRESH_ACTION,
    /** The Volume Down button's settings. */
    val volumeDown: KeyConfig = KeyConfig(),
    /** The Volume Up button's settings. */
    val volumeUp: KeyConfig = KeyConfig(),
    /** Packages of the apps where the volume buttons keep their normal behaviour (see [isNormalApp]). */
    val normalApps: Set<String> = DEFAULT_NORMAL_APPS,
    /** The extra button's settings; only used while [extraKeyCode] is not [NO_KEY]. */
    val extra: KeyConfig = KeyConfig(),
    /** Android key code of the extra button, or [NO_KEY]. Chosen with the "press it" detector. */
    val extraKeyCode: Int = NO_KEY,
    /** The third input: both volume buttons pressed together. Only [KeyConfig.action] and [KeyConfig.appPackage] are used. */
    val chord: KeyConfig = KeyConfig(),
) {
    /** The settings of one button. */
    fun forKey(key: Key): KeyConfig = when (key) {
        Key.VOLUME_DOWN -> volumeDown
        Key.VOLUME_UP -> volumeUp
        Key.EXTRA_BUTTON -> extra
    }

    /** Whether [packageName] (the app in front) is on the "keep normal volume buttons" list. */
    fun isNormalApp(packageName: String?): Boolean = packageName != null && packageName in normalApps

    /** Whether the extra button is a system key (Home, Back, Recent apps) that must not be disabled. */
    val extraIsEssential: Boolean
        get() = extraKeyCode in ESSENTIAL_KEY_CODES

    /**
     * What a short press of [key] does, with the safety rule applied: an essential extra button can never be set to
     * "Does nothing" (that counts as Normal).
     */
    fun shortFor(key: Key): ShortPress {
        val short = forKey(key).short
        return if (key == Key.EXTRA_BUTTON && extraIsEssential && short == ShortPress.NOTHING) ShortPress.NORMAL else short
    }

    /** True if any button's setting needs Shizuku (used for the crossed-out options, the status line and the reminders). */
    val usesShizuku: Boolean
        get() = volumeDown.short.needsShizuku || volumeUp.short.needsShizuku ||
            (extraKeyCode != NO_KEY && extra.short.needsShizuku)
}

/** The allowed range and steps of the hold time (the time a button must be held for a long press), in milliseconds. */
object Limits {
    /** Shortest hold time offered (ms). */
    const val HOLD_MIN = 300L
    /** Longest hold time offered (ms). */
    const val HOLD_MAX = 1500L
    /** Hold time used until the user changes it (ms). */
    const val HOLD_DEFAULT = 500L
    /** How much Shorter / Longer changes the hold time (ms). */
    const val HOLD_STEP = 100L

    /** Keeps the hold time inside the range the screen offers, whatever is stored. */
    fun coerceHold(ms: Long): Long = ms.coerceIn(HOLD_MIN, HOLD_MAX)
}
