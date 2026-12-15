package io.github.oldmatex.keychange.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LongPressTrackerTest {
    private val clock = FakeClock()
    private var config = Config(
        volumeDown = KeyConfig(ActionType.OPEN_APP, "a.b.c"),
        volumeUp = KeyConfig(ActionType.RECENTS),
    )
    private val fired = mutableListOf<Pair<Key, ActionType>>()
    private val tracker = LongPressTracker(clock, { config }, { k, kc, _ -> fired += k to kc.action })
    private val hold get() = config.holdMs

    @Test fun shortPressDoesNothingAndIsNeverSwallowed() {
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(hold - 1)
        tracker.onUp(Key.VOLUME_DOWN)
        clock.advance(5000)
        assertTrue(fired.isEmpty())
    }

    @Test fun longPressFiresOnceAfterTheHoldTimeWithThatKeysAction() {
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(hold - 1)
        assertTrue(fired.isEmpty())
        clock.advance(1)
        assertEquals(listOf(Key.VOLUME_DOWN to ActionType.OPEN_APP), fired)
        clock.advance(5000)
        assertEquals(1, fired.size)
    }

    @Test fun eachKeyHasItsOwnAction() {
        tracker.onDown(Key.VOLUME_UP, 0); clock.advance(hold); tracker.onUp(Key.VOLUME_UP)
        clock.advance(LongPressTracker.MIN_GAP_MS)
        tracker.onDown(Key.VOLUME_DOWN, 0); clock.advance(hold); tracker.onUp(Key.VOLUME_DOWN)
        assertEquals(listOf(Key.VOLUME_UP to ActionType.RECENTS, Key.VOLUME_DOWN to ActionType.OPEN_APP), fired)
    }

    @Test fun repeatsAreSwallowedOnlyAfterTheLongPressFired() {
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 1)) // too early: passes on
        clock.advance(hold)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 2))
        tracker.onUp(Key.VOLUME_DOWN)
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0)) // the next press starts clean
    }

    @Test fun neverActsTwiceWithinTheMinimumGap() {
        repeat(10) { tracker.onDown(Key.VOLUME_DOWN, 0); clock.advance(hold); tracker.onUp(Key.VOLUME_DOWN) }
        assertEquals(4, fired.size) // 10 holds 500 ms apart: acts at 0.5, 2.0, 3.5 and 5.0 s
    }

    @Test fun actionNoneLeavesTheKeyCompletelyAlone() {
        config = config.copy(volumeDown = KeyConfig(ActionType.NONE))
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(10_000)
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 3)) // repeats pass too
        assertTrue(fired.isEmpty())
    }

    @Test fun openAppWithoutAnAppChosenDoesNothing() {
        config = config.copy(volumeDown = KeyConfig(ActionType.OPEN_APP, null))
        tracker.onDown(Key.VOLUME_DOWN, 0); clock.advance(10_000)
        assertTrue(fired.isEmpty())
    }

    @Test fun masterSwitchOffMeansNothingHappens() {
        config = config.copy(enabled = false)
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0)); clock.advance(10_000)
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 4))
        assertTrue(fired.isEmpty())
    }

    @Test fun holdTimeChangeAppliesToTheNextPress() {
        config = config.copy(holdMs = 1000)
        tracker.onDown(Key.VOLUME_DOWN, 0); clock.advance(999)
        assertTrue(fired.isEmpty())
        clock.advance(1)
        assertEquals(1, fired.size)
    }

    @Test fun absurdStoredHoldTimeIsClamped() {
        config = config.copy(holdMs = 5)
        tracker.onDown(Key.VOLUME_DOWN, 0); clock.advance(Limits.HOLD_MIN - 1)
        assertTrue(fired.isEmpty())
        clock.advance(1)
        assertEquals(1, fired.size)
    }

    @Test fun cancelAllStopsAPendingPress() {
        tracker.onDown(Key.VOLUME_DOWN, 0)
        tracker.cancelAll()
        clock.advance(10_000)
        assertTrue(fired.isEmpty())
    }

    // --- short press switched off ("blockShort") ---

    @Test fun blockedShortPressIsSwallowedCompletelyAndDoesNothing() {
        config = config.copy(volumeDown = KeyConfig(ActionType.OPEN_APP, "a.b.c", blockShort = true))
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(hold - 1)
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
        clock.advance(5000)
        assertTrue(fired.isEmpty())
    }

    @Test fun blockedButtonStillLongPresses() {
        config = config.copy(volumeDown = KeyConfig(ActionType.OPEN_APP, "a.b.c", blockShort = true))
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(hold)
        assertEquals(listOf(Key.VOLUME_DOWN to ActionType.OPEN_APP), fired)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 1)) // repeats swallowed too
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
    }

    @Test fun blockedShortPressWithNoLongPressActionSwallowsEverythingAndFiresNothing() {
        config = config.copy(volumeDown = KeyConfig(ActionType.NONE, blockShort = true))
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(10_000)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 5))
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
        assertTrue(fired.isEmpty())
    }

    @Test fun longPressWithNormalShortPressPassesTheFirstDownAndUp() {
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(hold)
        assertFalse(tracker.onUp(Key.VOLUME_DOWN))
    }

    @Test fun blockingOneButtonLeavesTheOtherAlone() {
        config = config.copy(volumeDown = KeyConfig(ActionType.NONE, blockShort = true))
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        assertFalse(tracker.onDown(Key.VOLUME_UP, 0))
        assertFalse(tracker.onUp(Key.VOLUME_UP))
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
    }

    @Test fun masterSwitchOffSwallowsNothingEvenIfBlocked() {
        config = config.copy(enabled = false, volumeDown = KeyConfig(ActionType.NONE, blockShort = true))
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
        assertFalse(tracker.onUp(Key.VOLUME_DOWN))
    }

    @Test fun anInFlightPressKeepsTheDecisionMadeAtItsFirstDown() {
        config = config.copy(volumeDown = KeyConfig(ActionType.NONE, blockShort = true))
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        config = config.copy(volumeDown = KeyConfig(ActionType.NONE, blockShort = false)) // setting changed mid-press
        assertTrue(tracker.onUp(Key.VOLUME_DOWN)) // its up is still swallowed, so the app never sees a lone up
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0)) // the next press follows the new setting
    }
}
