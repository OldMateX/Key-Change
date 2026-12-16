package io.github.oldmatex.keychange

import android.content.Context
import android.content.Intent
import io.github.oldmatex.keychange.logic.AppEntry
import io.github.oldmatex.keychange.logic.AppSort

/** Apps offered by "Open app": everything with a launcher icon plus launcher (home) apps, launchers first. */
object AppLister {
    /** Every launchable app plus every launcher, ordered by [AppSort] (launchers first). Key Change itself is left out. */
    fun list(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val home = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo.packageName }
            .toSet()
        val entries = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .toMutableList()
        // A launcher with no icon of its own still has to be offered.
        for (pkg in home) if (entries.none { it.first == pkg }) {
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
            entries += pkg to label
        }
        return AppSort.order(
            entries.filter { it.first != context.packageName }
                .map { (pkg, label) -> AppEntry(label, pkg, pkg in home) },
        )
    }

    /** The name to show for a chosen package, even if it has since been uninstalled. */
    fun labelFor(context: Context, pkg: String?): String {
        if (pkg.isNullOrBlank()) return "none chosen"
        return runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault("$pkg (not installed)")
    }
}
