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
    private var ready = true
    private val shorts = mutableListOf<Pair<Key, ShortPress>>()
    private val chords = mutableListOf<ActionType>()
    private val tracker = LongPressTracker(
        clock, { config }, { k, kc, _ -> fired += k to kc.action }, { ready }, { k, m -> shorts += k to m },
        { kc, _ -> chords += kc.action }, { foreground },
    )
    private var foreground: String? = null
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

    // --- short press switched off (ShortPress.NOTHING) ---

    @Test fun blockedShortPressIsSwallowedCompletelyAndDoesNothing() {
        config = config.copy(volumeDown = KeyConfig(ActionType.OPEN_APP, "a.b.c", short = ShortPress.NOTHING))
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(hold - 1)
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
        clock.advance(5000)
        assertTrue(fired.isEmpty())
    }

    @Test fun blockedButtonStillLongPresses() {
        config = config.copy(volumeDown = KeyConfig(ActionType.OPEN_APP, "a.b.c", short = ShortPress.NOTHING))
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(hold)
        assertEquals(listOf(Key.VOLUME_DOWN to ActionType.OPEN_APP), fired)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 1)) // repeats swallowed too
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
    }

    @Test fun blockedShortPressWithNoLongPressActionSwallowsEverythingAndFiresNothing() {
        config = config.copy(volumeDown = KeyConfig(ActionType.NONE, short = ShortPress.NOTHING))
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
        config = config.copy(volumeDown = KeyConfig(ActionType.NONE, short = ShortPress.NOTHING))
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        assertFalse(tracker.onDown(Key.VOLUME_UP, 0))
        assertFalse(tracker.onUp(Key.VOLUME_UP))
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
    }

    @Test fun masterSwitchOffSwallowsNothingEvenIfBlocked() {
        config = config.copy(enabled = false, volumeDown = KeyConfig(ActionType.NONE, short = ShortPress.NOTHING))
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
        assertFalse(tracker.onUp(Key.VOLUME_DOWN))
    }

    @Test fun anInFlightPressKeepsTheDecisionMadeAtItsFirstDown() {
        config = config.copy(volumeDown = KeyConfig(ActionType.NONE, short = ShortPress.NOTHING))
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        config = config.copy(volumeDown = KeyConfig(ActionType.NONE, short = ShortPress.NORMAL)) // setting changed mid-press
        assertTrue(tracker.onUp(Key.VOLUME_DOWN)) // its up is still swallowed, so the app never sees a lone up
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0)) // the next press follows the new setting
    }

    // --- Shizuku short-press modes ---

    private fun setDown(short: ShortPress, action: ActionType = ActionType.OPEN_APP) {
        config = config.copy(volumeDown = KeyConfig(action, "a.b.c", short))
    }

    @Test fun nothingModeNeverReportsAShortPress() {
        setDown(ShortPress.NOTHING)
        tracker.onDown(Key.VOLUME_DOWN, 0); clock.advance(100); tracker.onUp(Key.VOLUME_DOWN)
        assertTrue(shorts.isEmpty())
    }

    @Test fun pageDownIsSwallowedAndSentOnReleaseOfAShortPress() {
        setDown(ShortPress.PAGE_DOWN)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        assertTrue(shorts.isEmpty()) // nothing yet: it waits for the release
        clock.advance(100)
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
        assertEquals(listOf(Key.VOLUME_DOWN to ShortPress.PAGE_DOWN), shorts)
        assertTrue(fired.isEmpty())
    }

    @Test fun aLongPressIsNeverAlsoAShortPress() {
        setDown(ShortPress.NORMAL_ON_RELEASE)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(hold)
        assertEquals(1, fired.size)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 1))
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
        assertTrue(shorts.isEmpty()) // no replayed volume press
    }

    @Test fun normalOnReleaseReplaysTheShortPressOnRelease() {
        setDown(ShortPress.NORMAL_ON_RELEASE)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(hold - 1)
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
        assertEquals(listOf(Key.VOLUME_DOWN to ShortPress.NORMAL_ON_RELEASE), shorts)
    }

    @Test fun withoutALongPressActionAnyHoldCountsAsAShortPress() {
        setDown(ShortPress.PAGE_UP, ActionType.NONE)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(10_000)
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
        assertEquals(listOf(Key.VOLUME_DOWN to ShortPress.PAGE_UP), shorts)
    }

    @Test fun shizukuModesFallBackToLeavingTheKeyAloneWhenShizukuIsNotReady() {
        ready = false
        for (m in listOf(ShortPress.PAGE_DOWN, ShortPress.PAGE_UP, ShortPress.NORMAL_ON_RELEASE)) {
            setDown(m)
            assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
            assertFalse(tracker.onUp(Key.VOLUME_DOWN))
        }
        assertTrue(shorts.isEmpty())
    }

    @Test fun nothingModeDoesNotNeedShizuku() {
        ready = false
        setDown(ShortPress.NOTHING)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
    }

    @Test fun shizukuLostMidPressStillSwallowsTheUp() {
        setDown(ShortPress.PAGE_DOWN)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        ready = false
        assertTrue(tracker.onUp(Key.VOLUME_DOWN)) // no lone up reaches the app
    }

    @Test fun shortPressSettingsAreIndependentPerKey() {
        setDown(ShortPress.PAGE_DOWN)
        config = config.copy(volumeUp = KeyConfig(ActionType.NONE, null, ShortPress.PAGE_UP))
        tracker.onDown(Key.VOLUME_UP, 0); tracker.onUp(Key.VOLUME_UP)
        tracker.onDown(Key.VOLUME_DOWN, 0); tracker.onUp(Key.VOLUME_DOWN)
        assertEquals(listOf(Key.VOLUME_UP to ShortPress.PAGE_UP, Key.VOLUME_DOWN to ShortPress.PAGE_DOWN), shorts)
    }

    @Test fun masterSwitchOffReportsNoShortPresses() {
        config = config.copy(enabled = false)
        setDown(ShortPress.PAGE_DOWN)
        config = config.copy(enabled = false)
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
        assertFalse(tracker.onUp(Key.VOLUME_DOWN))
        assertTrue(shorts.isEmpty())
    }

    @Test fun refreshShortPressIsSwallowedAndReportedOnReleaseEvenWithoutShizuku() {
        ready = false
        setDown(ShortPress.REFRESH)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(100)
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
        assertEquals(listOf(Key.VOLUME_DOWN to ShortPress.REFRESH), shorts)
    }

    @Test fun refreshLongPressFiresLikeAnyOtherAction() {
        config = config.copy(volumeUp = KeyConfig(ActionType.REFRESH))
        tracker.onDown(Key.VOLUME_UP, 0); clock.advance(hold)
        assertEquals(listOf(Key.VOLUME_UP to ActionType.REFRESH), fired)
    }

    // --- both buttons together (chord) and Back ---

    private fun withChord(down: ShortPress = ShortPress.NORMAL, up: ShortPress = ShortPress.NORMAL) {
        config = config.copy(
            volumeDown = KeyConfig(ActionType.NONE, null, down),
            volumeUp = KeyConfig(ActionType.NONE, null, up),
            chord = KeyConfig(ActionType.BACK),
        )
    }

    @Test fun secondButtonWithinTheHoldTimeFiresTheChordOnceAndSwallowsIt() {
        ready = false
        withChord()
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0)) // no Shizuku: the first press still passes
        clock.advance(hold - 50)
        assertTrue(tracker.onDown(Key.VOLUME_UP, 0))
        assertEquals(listOf(ActionType.BACK), chords)
        assertFalse(tracker.onUp(Key.VOLUME_DOWN)) // its down went through, so its up must too
        assertTrue(tracker.onUp(Key.VOLUME_UP))
        assertTrue(fired.isEmpty() && shorts.isEmpty())
    }

    @Test fun chordWorksInEitherOrder() {
        withChord()
        tracker.onDown(Key.VOLUME_UP, 0); clock.advance(100)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        assertEquals(1, chords.size)
    }

    @Test fun secondButtonAfterTheHoldTimeIsNotAChord() {
        withChord()
        tracker.onDown(Key.VOLUME_DOWN, 0)
        clock.advance(hold + 1)
        tracker.onDown(Key.VOLUME_UP, 0)
        assertTrue(chords.isEmpty())
    }

    @Test fun aFirstButtonThatAlreadyBecameALongPressIsNotPartOfAChord() {
        config = config.copy(volumeDown = KeyConfig(ActionType.RECENTS), chord = KeyConfig(ActionType.BACK))
        tracker.onDown(Key.VOLUME_DOWN, 0)
        clock.advance(hold)
        tracker.onDown(Key.VOLUME_UP, 0)
        assertTrue(chords.isEmpty())
        assertEquals(1, fired.size)
    }

    @Test fun releasingTheFirstButtonBeforeThePressMeansNoChord() {
        withChord()
        tracker.onDown(Key.VOLUME_DOWN, 0); clock.advance(50); tracker.onUp(Key.VOLUME_DOWN)
        tracker.onDown(Key.VOLUME_UP, 0)
        assertTrue(chords.isEmpty())
    }

    @Test fun withShizukuTheFirstNormalPressIsHeldBackAndNeverLeaksIntoAChord() {
        withChord()
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0)) // held back so the second button can still arrive
        clock.advance(100)
        assertTrue(tracker.onDown(Key.VOLUME_UP, 0))
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
        assertTrue(tracker.onUp(Key.VOLUME_UP))
        assertTrue(shorts.isEmpty()) // no replayed volume press after the chord
        assertEquals(1, chords.size)
    }

    @Test fun withShizukuALoneNormalPressIsStillSentOnRelease() {
        withChord()
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(100)
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
        assertEquals(listOf(Key.VOLUME_DOWN to ShortPress.NORMAL_ON_RELEASE), shorts)
    }

    @Test fun withoutAChordActionNormalPressesAreUntouched() {
        config = config.copy(chord = KeyConfig(ActionType.NONE))
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
        assertFalse(tracker.onUp(Key.VOLUME_DOWN))
    }

    @Test fun chordNeverRepeatsWhileOneButtonStaysDown() {
        withChord()
        tracker.onDown(Key.VOLUME_DOWN, 0); tracker.onDown(Key.VOLUME_UP, 0)
        tracker.onUp(Key.VOLUME_UP)
        clock.advance(10)
        tracker.onDown(Key.VOLUME_UP, 0) // pressed again while the first is still held
        assertEquals(1, chords.size)
    }

    @Test fun chordIsOffWhenKeyChangeIsOff() {
        withChord()
        config = config.copy(enabled = false)
        tracker.onDown(Key.VOLUME_DOWN, 0)
        assertFalse(tracker.onDown(Key.VOLUME_UP, 0))
        assertTrue(chords.isEmpty())
    }

    @Test fun backShortPressIsSwallowedAndReportedOnReleaseWithoutShizuku() {
        ready = false
        setDown(ShortPress.BACK)
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(100)
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
        assertEquals(listOf(Key.VOLUME_DOWN to ShortPress.BACK), shorts)
    }

    // ---- the extra button ----

    @Test fun extraButtonHasItsOwnLongPress() {
        config = config.copy(extraKeyCode = 4, extra = KeyConfig(ActionType.HOME))
        tracker.onDown(Key.EXTRA_BUTTON, 0); clock.advance(hold); tracker.onUp(Key.EXTRA_BUTTON)
        assertEquals(listOf(Key.EXTRA_BUTTON to ActionType.HOME), fired)
    }

    @Test fun extraButtonShortBackModeSwallowsTheKeyAndReportsOnRelease() {
        config = config.copy(extraKeyCode = 4, extra = KeyConfig(ActionType.HOME, short = ShortPress.BACK))
        assertTrue(tracker.onDown(Key.EXTRA_BUTTON, 0))
        clock.advance(hold - 1)
        assertTrue(tracker.onUp(Key.EXTRA_BUTTON))
        assertEquals(listOf(Key.EXTRA_BUTTON to ShortPress.BACK), shorts)
    }

    @Test fun extraButtonLongPressInBackModeDoesNotAlsoGoBack() {
        config = config.copy(extraKeyCode = 4, extra = KeyConfig(ActionType.HOME, short = ShortPress.BACK))
        tracker.onDown(Key.EXTRA_BUTTON, 0); clock.advance(hold); tracker.onUp(Key.EXTRA_BUTTON)
        assertEquals(1, fired.size)
        assertTrue(shorts.isEmpty())
    }

    @Test fun essentialExtraButtonCannotBeSetToDoNothing() {
        config = config.copy(extraKeyCode = 4, extra = KeyConfig(short = ShortPress.NOTHING))
        assertFalse(tracker.onDown(Key.EXTRA_BUTTON, 0)) // treated as Normal: the key goes through
        assertFalse(tracker.onUp(Key.EXTRA_BUTTON))
    }

    @Test fun nonEssentialExtraButtonCanBeSetToDoNothing() {
        config = config.copy(extraKeyCode = 131, extra = KeyConfig(short = ShortPress.NOTHING))
        assertTrue(tracker.onDown(Key.EXTRA_BUTTON, 0))
        assertTrue(tracker.onUp(Key.EXTRA_BUTTON))
    }

    @Test fun extraButtonIsNotPartOfTheBothButtonsChord() {
        config = config.copy(extraKeyCode = 131, extra = KeyConfig(ActionType.HOME), chord = KeyConfig(ActionType.RECENTS))
        tracker.onDown(Key.VOLUME_DOWN, 0)
        tracker.onDown(Key.EXTRA_BUTTON, 0)
        assertTrue(chords.isEmpty())
    }

    @Test fun extraButtonShizukuOptionNeedsShizukuOnlyWhileAButtonIsChosen() {
        val c = Config(extra = KeyConfig(short = ShortPress.PAGE_DOWN))
        assertFalse(c.usesShizuku)
        assertTrue(c.copy(extraKeyCode = 131).usesShizuku)
    }

    // ---- apps that keep the normal volume buttons ----

    @Test fun inAListedAppAVolumeKeyWithALongPressIsHeldAndSentOnRelease() {
        foreground = "org.koreader.launcher"
        assertTrue(tracker.onDown(Key.VOLUME_DOWN, 0))
        clock.advance(hold - 1)
        assertTrue(tracker.onUp(Key.VOLUME_DOWN))
        assertEquals(listOf(Key.VOLUME_DOWN to ShortPress.NORMAL_ON_RELEASE), shorts)
    }

    @Test fun inAListedAppALongPressDoesNotAlsoSendANormalPress() {
        foreground = "org.koreader.launcher"
        tracker.onDown(Key.VOLUME_DOWN, 0); clock.advance(hold); tracker.onUp(Key.VOLUME_DOWN)
        assertEquals(1, fired.size)
        assertTrue(shorts.isEmpty())
    }

    @Test fun inAListedAppWithoutShizukuTheShortPressJustPassesThrough() {
        foreground = "org.koreader.launcher"
        ready = false
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
        assertFalse(tracker.onUp(Key.VOLUME_DOWN))
        assertTrue(shorts.isEmpty())
    }

    @Test fun inAListedAppAShortPressSettingIsOverriddenByTheNormalOne() {
        foreground = "info.plateaukao.einkbro"
        config = config.copy(volumeDown = KeyConfig(ActionType.HOME, short = ShortPress.PAGE_DOWN))
        tracker.onDown(Key.VOLUME_DOWN, 0); clock.advance(hold - 1); tracker.onUp(Key.VOLUME_DOWN)
        assertEquals(listOf(Key.VOLUME_DOWN to ShortPress.NORMAL_ON_RELEASE), shorts)
    }

    @Test fun inAListedAppAKeyWithNoLongPressIsLeftAlone() {
        foreground = "org.koreader.launcher"
        config = config.copy(volumeUp = KeyConfig(ActionType.NONE))
        assertFalse(tracker.onDown(Key.VOLUME_UP, 0))
        assertFalse(tracker.onUp(Key.VOLUME_UP))
    }

    @Test fun inAnUnlistedAppNothingChanges() {
        foreground = "some.other.app"
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
        assertFalse(tracker.onUp(Key.VOLUME_DOWN))
    }

    @Test fun theListIsEditable() {
        config = config.copy(normalApps = setOf("a.b"))
        foreground = "org.koreader.launcher"
        assertFalse(tracker.onDown(Key.VOLUME_DOWN, 0))
    }
}
