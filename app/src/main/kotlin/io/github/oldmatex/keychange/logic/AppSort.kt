package io.github.oldmatex.keychange.logic

/** An app offered by "Open app". [isHome] marks launcher (home screen) apps. */
data class AppEntry(val label: String, val packageName: String, val isHome: Boolean)

/** Ordering of the "Open app" list. Plain Kotlin so it can be unit-tested on a PC. */
object AppSort {
    /** Launcher apps first, then everything else; each group alphabetical (ignoring case), one entry per package. */
    fun order(apps: List<AppEntry>): List<AppEntry> =
        apps.distinctBy { it.packageName }
            .sortedWith(
                compareByDescending<AppEntry> { it.isHome }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
                    .thenBy { it.packageName },
            )
}
