package io.github.oldmatex.keychange.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigTest {
    @Test fun unknownActionNamesMeanNothing() {
        assertEquals(ActionType.NONE, ActionType.fromName(null))
        assertEquals(ActionType.NONE, ActionType.fromName("SOMETHING_NEW"))
        assertEquals(ActionType.RECENTS, ActionType.fromName("RECENTS"))
    }

    @Test fun activeRules() {
        assertFalse(KeyConfig().active)
        assertFalse(KeyConfig(ActionType.OPEN_APP, "").active)
        assertTrue(KeyConfig(ActionType.OPEN_APP, "x.y").active)
        assertTrue(KeyConfig(ActionType.HOME).active)
    }

    @Test fun holdIsClamped() {
        assertEquals(Limits.HOLD_MIN, Limits.coerceHold(0))
        assertEquals(Limits.HOLD_MAX, Limits.coerceHold(99_999))
        assertEquals(700L, Limits.coerceHold(700))
    }

    @Test fun shortPressNamesAndFallbacks() {
        assertEquals(ShortPress.NORMAL, ShortPress.fromName(null))
        assertEquals(ShortPress.NORMAL, ShortPress.fromName("GONE"))
        assertEquals(ShortPress.PAGE_DOWN, ShortPress.fromName("PAGE_DOWN"))
        assertEquals(ShortPress.NORMAL, ShortPress.PAGE_DOWN.effective(false))
        assertEquals(ShortPress.PAGE_DOWN, ShortPress.PAGE_DOWN.effective(true))
        assertEquals(ShortPress.NOTHING, ShortPress.NOTHING.effective(false))
    }

    @Test fun usesShizukuOnlyWhenAButtonNeedsIt() {
        assertFalse(Config().usesShizuku)
        assertFalse(Config(volumeDown = KeyConfig(short = ShortPress.NOTHING)).usesShizuku)
        assertTrue(Config(volumeUp = KeyConfig(short = ShortPress.PAGE_UP)).usesShizuku)
    }

    @Test fun refreshIsAnActionAndNeedsNoShizuku() {
        assertTrue(KeyConfig(ActionType.REFRESH).active)
        assertFalse(ShortPress.REFRESH.needsShizuku)
        assertEquals(ShortPress.REFRESH, ShortPress.REFRESH.effective(false))
        assertFalse(Config(volumeDown = KeyConfig(short = ShortPress.REFRESH)).usesShizuku)
    }

    @Test fun backAndChordSettings() {
        assertTrue(KeyConfig(ActionType.BACK).active)
        assertFalse(ShortPress.BACK.needsShizuku)
        assertFalse(Config().chord.active)
        assertTrue(Config(chord = KeyConfig(ActionType.REFRESH)).chord.active)
        assertEquals(ActionType.BACK, ActionType.fromName("BACK"))
    }
}
