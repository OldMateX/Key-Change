package io.github.oldmatex.keychange.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class AppSortTest {
    @Test fun launchersFirstThenAlphabeticalIgnoringCase() {
        val sorted = AppSort.order(
            listOf(
                AppEntry("zebra", "z", false),
                AppEntry("Yagni Launcher", "y", true),
                AppEntry("apple", "a", false),
                AppEntry("Readblio", "r", true),
                AppEntry("Banana", "b", false),
            ),
        )
        assertEquals(listOf("Readblio", "Yagni Launcher", "apple", "Banana", "zebra"), sorted.map { it.label })
    }

    @Test fun oneEntryPerPackage() {
        val sorted = AppSort.order(listOf(AppEntry("A", "p", true), AppEntry("A", "p", false)))
        assertEquals(1, sorted.size)
    }
}
