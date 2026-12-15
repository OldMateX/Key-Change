package io.github.oldmatex.keychange.logic

/** Time source and scheduler, so the key timing can be tested on a PC with a fake clock. */
interface Clock {
    fun now(): Long
    fun post(r: Runnable, delayMs: Long)
    fun remove(r: Runnable)
}

/**
 * Times long presses of the volume buttons. It never swallows a key: a short press, and the first key-down of every
 * press, always go through untouched, so apps (KOReader, EinkBro ...) and the volume HUD behave as without Key Change.
 * Only the auto-repeats that follow a fired long press are swallowed, which stops the firmware's own long-press action.
 *
 * Everything that touches Android (receiving key events, running the action) is done by the service.
 *
 * @param config read afresh on every key-down, so changes in the settings apply at once
 * @param fire called once per press, when the key has been held for the hold time
 */
class LongPressTracker(
    private val clock: Clock,
    private val config: () -> Config,
    private val fire: (Key, KeyConfig, Config) -> Unit,
) {
    private class State {
        var timer: Runnable? = null
        var fired = false
    }

    private val states = Key.values().associateWith { State() }
    private var lastLaunchAt = Long.MIN_VALUE

    /** @return true if the key event must be swallowed (never for the first down of a press) */
    fun onDown(key: Key, repeatCount: Int): Boolean {
        val state = states.getValue(key)
        if (repeatCount == 0) {
            cancel(state)
            state.fired = false
            val cfg = config()
            val keyCfg = cfg.forKey(key)
            if (!cfg.enabled || !keyCfg.active) return false // nothing to do: the key is left completely alone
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
            return false
        }
        // The firmware's own long-press detection works on repeats; once ours has fired, don't pass them on.
        return state.fired
    }

    fun onUp(key: Key) {
        val state = states.getValue(key)
        cancel(state)
        state.fired = false
    }

    /** Stops everything pending (service switched off or interrupted). */
    fun cancelAll() = states.values.forEach { cancel(it); it.fired = false }

    private fun cancel(state: State) {
        state.timer?.let(clock::remove)
        state.timer = null
    }

    companion object {
        /** Smallest time between two actions (ms). */
        const val MIN_GAP_MS = 1500L
    }
}
