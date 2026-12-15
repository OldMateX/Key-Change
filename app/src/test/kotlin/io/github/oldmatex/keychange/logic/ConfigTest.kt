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
}
