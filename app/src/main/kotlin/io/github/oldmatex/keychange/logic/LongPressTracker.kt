package io.github.oldmatex.keychange.logic

/** Time source and scheduler, so the key timing can be tested on a PC with a fake clock. */
interface Clock {
    /** The current time in milliseconds. */
    fun now(): Long

    /** Runs [r] after [delayMs] ms. */
    fun post(r: Runnable, delayMs: Long)

    /** Cancels a pending [post]. */
    fun remove(r: Runnable)
}

/**
 * Times long presses of the volume buttons. By default it never swallows a key: a short press, and the first key-down
 * of every press, go through untouched, so apps (KOReader, EinkBro ...) and the volume HUD behave as without Key Change.
 * Only the auto-repeats that follow a fired long press are swallowed, which stops the firmware's own long-press action.
 *
 * A button whose short press is anything but [ShortPress.NORMAL] is swallowed completely (down, repeats and up),
 * whatever its long-press action; its long press still works, because the timing does not depend on the key reaching
 * any app. If the press ends before turning into a long press, [shortPress] is told (on release) so the service can send
 * the normal press or a Page key through Shizuku. If Shizuku is not ready the setting counts as NORMAL: the key is left alone.
 *
 * Both buttons together ([Config.chord]) is a third input: if the second button goes down while the first is still down
 * and the first has been down no longer than the hold time (and has not become a long press), [fireChord] runs at once
 * and neither button does anything else until it is released. To stop the first button's normal press leaking out
 * before the second arrives, a button set to [ShortPress.NORMAL] is held back (and sent on release) while a chord action
 * is set and Shizuku is ready; without Shizuku the first press still goes through.
 *
 * Everything that touches Android (receiving key events, running the action) is done by the service.
 *
 * @param clock time source and scheduler
 * @param config read afresh on every key-down, so changes in the settings apply at once
 * @param fire called once per press, when the key has been held for the hold time
 * @param shizukuReady asked on every key-down
 * @param shortPress called on release for a swallowed press that was a short one, with what it should now do
 * @param fireChord called once when both buttons are pressed together
 * @param foregroundPackage the app in front, or null if not known. In an app on [Config.normalApps] a volume button that
 *   has a long-press action is held back and sent as a normal press on release (needs Shizuku), so a long press never
 *   also page-turns; without Shizuku only the short press stays normal.
 */
class LongPressTracker(
    private val clock: Clock,
    private val config: () -> Config,
    private val fire: (Key, KeyConfig, Config) -> Unit,
    private val shizukuReady: () -> Boolean = { false },
    private val shortPress: (Key, ShortPress) -> Unit = { _, _ -> },
    private val fireChord: (KeyConfig, Config) -> Unit = { _, _ -> },
    private val foregroundPackage: () -> String? = { null },
) {
    /** What is known about one button's current press. */
    private class State {
        /** The pending "long press reached" timer; null when none. */
        var timer: Runnable? = null
        /** The long press has fired for this press. */
        var fired = false

        /** The button is physically down right now. */
        var isDown = false

        /** When this press began (ms), used for the both-buttons window. */
        var downAt = 0L
        /** This press became part of a both-buttons chord: nothing else happens for it. */
        var chord = false
        /** What a short press of this press does, decided at its first down. */
        var mode = ShortPress.NORMAL
        /** This press was swallowed from its first down, so its repeats and its up are too. */
        val swallowed get() = mode != ShortPress.NORMAL
    }

    /** One [State] per button. */
    private val states = Key.values().associateWith { State() }

    /** When an action last ran, for the [MIN_GAP_MS] rule (MIN_VALUE = never). */
    private var lastLaunchAt = Long.MIN_VALUE

    /** @return true if the key event must be swallowed (never for the first down of a press) */
    fun onDown(key: Key, repeatCount: Int): Boolean {
        val state = states.getValue(key)
        if (repeatCount == 0) {
            cancel(state)
            state.fired = false
            state.chord = false
            state.isDown = true
            state.downAt = clock.now()
            val cfg = config()
            val keyCfg = cfg.forKey(key)
            val ready = shizukuReady()

            // Both buttons together (the two volume buttons only): the other one is still down, young enough, and not yet a long press.
            val isVolume = key != Key.EXTRA_BUTTON
            val otherKey = if (key == Key.VOLUME_DOWN) Key.VOLUME_UP else Key.VOLUME_DOWN
            val other = states.getValue(otherKey)
            if (isVolume && cfg.enabled && cfg.chord.active && other.isDown && !other.fired && !other.chord &&
                state.downAt - other.downAt <= Limits.coerceHold(cfg.holdMs)
            ) {
                cancel(other)
                other.chord = true
                state.chord = true
                state.mode = ShortPress.NOTHING // this button's whole press is swallowed
                val now = clock.now()
                if (lastLaunchAt == Long.MIN_VALUE || now - lastLaunchAt >= MIN_GAP_MS) {
                    lastLaunchAt = now
                    fireChord(cfg.chord, cfg)
                }
                return true
            }

            var mode = if (cfg.enabled) cfg.shortFor(key).effective(ready) else ShortPress.NORMAL
            // In a "keep normal volume buttons" app the short press is always the normal one. With a long press set it is
            // sent on release, so a long press does not also act as a short one; without Shizuku it just passes through.
            if (cfg.enabled && isVolume && cfg.isNormalApp(foregroundPackage())) {
                mode = if (keyCfg.active && ready) ShortPress.NORMAL_ON_RELEASE else ShortPress.NORMAL
            }
            // Hold a normal press back until release, so it cannot leak out before a chord's second button arrives.
            if (isVolume && cfg.enabled && cfg.chord.active && mode == ShortPress.NORMAL && ready) mode = ShortPress.NORMAL_ON_RELEASE
            state.mode = mode
            if (!cfg.enabled || !keyCfg.active) return state.swallowed // no long press: only the short-press setting matters
            val t = Runnable {
                state.timer = null
                state.fired = true
                val now = clock.now()
                // Never act twice within MIN_GAP_MS, whatever the key does (no flicker loops).
                if (lastLaunchAt == Long.MIN_VALUE || now - lastLaunchAt >= MIN_GAP_MS) {
                    lastLaunchAt = now
                    fire(key, keyCfg, cfg)
                }
            }
            state.timer = t
            clock.post(t, Limits.coerceHold(cfg.holdMs))
            return state.swallowed
        }
        // The firmware's own long-press detection works on repeats; once ours has fired, don't pass them on.
        return state.swallowed || state.fired || state.chord
    }

    /** @return true if the key event must be swallowed (when this press was swallowed from its first down) */
    fun onUp(key: Key): Boolean {
        val state = states.getValue(key)
        cancel(state)
        val swallow = state.swallowed
        if (swallow && !state.fired && !state.chord && state.mode != ShortPress.NOTHING) shortPress(key, state.mode)
        state.fired = false
        state.chord = false
        state.isDown = false
        state.mode = ShortPress.NORMAL
        return swallow
    }

    /** Stops everything pending (service switched off or interrupted). */
    fun cancelAll() = states.values.forEach { cancel(it); it.fired = false; it.chord = false; it.isDown = false; it.mode = ShortPress.NORMAL }

    /** Stops a button's pending long-press timer. */
    private fun cancel(state: State) {
        state.timer?.let(clock::remove)
        state.timer = null
    }

    companion object {
        /** Smallest time between two actions (ms). */
        const val MIN_GAP_MS = 1500L
    }
}
