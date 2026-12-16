package io.github.oldmatex.keychange

import io.github.oldmatex.keychange.logic.RefreshFinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshFinderTest {

    private val log = """
        D/QSPanel( 1234): onReceive hanvon.intent.fullrefrsh.user
        D/QSPanel( 1234): onReceive hanvon.intent.fullrefrsh.user
        D/EpdService( 900): mode = 21 refresh requested by com.android.systemui.qs.tiles.RefreshTile
        I/System( 100): loading libeink_refresh.so and /system/lib/refresh.helper.so
        D/Other( 5): some.unrelated.action.thing happened
        D/Self( 7): io.github.oldmatex.keychange.refresh.test
        D/Epd( 9): android.view.Surface.epd.refresh
    """.trimIndent()

    @Test fun findsTheHanvonActionFirst() {
        val found = RefreshFinder.candidates(log)
        assertEquals("hanvon.intent.fullrefrsh.user", found.first().action)
        assertEquals(2, found.first().count)
    }

    @Test fun dropsClassNamesFilesAndItself() {
        val names = RefreshFinder.candidates(log).map { it.action }
        assertTrue(names.none { it.contains("RefreshTile") })
        assertTrue(names.none { it.endsWith(".so") })
        assertTrue(names.none { it.startsWith("io.github.oldmatex.keychange") })
        assertTrue(names.none { it.startsWith("some.unrelated") })
    }

    @Test fun emptyLogGivesNothing() {
        assertTrue(RefreshFinder.candidates("").isEmpty())
    }

    @Test fun limitIsRespected() {
        val big = (1..20).joinToString("\n") { "x.refresh.thing$it" }
        assertEquals(3, RefreshFinder.candidates(big, 3).size)
    }
}
