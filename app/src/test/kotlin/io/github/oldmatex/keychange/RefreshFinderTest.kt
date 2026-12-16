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

    private val historyBefore = """
        BroadcastRecord{1a u0 onyx.android.intent.action.REFRESH_SCREEN} to user 0
        Intent { act=onyx.android.intent.action.REFRESH_SCREEN flg=0x10 }
    """.trimIndent()

    private val historyAfter = """
        BroadcastRecord{1a u0 onyx.android.intent.action.REFRESH_SCREEN} to user 0
        Intent { act=onyx.android.intent.action.REFRESH_SCREEN flg=0x10 }
        BroadcastRecord{2b u0 onyx.android.intent.action.REFRESH_SCREEN} to user 0
        Intent { act=onyx.android.intent.action.REFRESH_SCREEN flg=0x10 }
    """.trimIndent()

    @Test fun addedLinesKeepsOnlyNewBroadcasts() {
        val added = RefreshFinder.addedLines(historyBefore, historyAfter).lines().filter { it.isNotBlank() }
        assertEquals(2, added.size)
        assertTrue(added.any { it.contains("{2b ") })
    }

    @Test fun addedLinesCountsRepeatedLines() {
        // Same text twice more than before: both copies are new.
        val added = RefreshFinder.addedLines("x", "x\nIntent { act=a.refresh.b }\nIntent { act=a.refresh.b }")
        assertEquals(2, added.lines().count { it.contains("a.refresh.b") })
    }

    @Test fun findsOnyxActionInBroadcastHistory() {
        val found = RefreshFinder.candidates(RefreshFinder.addedLines(historyBefore, historyAfter))
        assertEquals("onyx.android.intent.action.REFRESH_SCREEN", found.first().action)
    }

    @Test fun nothingNewInHistoryGivesNothing() {
        assertTrue(RefreshFinder.candidates(RefreshFinder.addedLines(historyAfter, historyAfter)).isEmpty())
    }

    @Test fun emptyLogGivesNothing() {
        assertTrue(RefreshFinder.candidates("").isEmpty())
    }

    @Test fun limitIsRespected() {
        val big = (1..20).joinToString("\n") { "x.refresh.thing$it" }
        assertEquals(3, RefreshFinder.candidates(big, 3).size)
    }
}
