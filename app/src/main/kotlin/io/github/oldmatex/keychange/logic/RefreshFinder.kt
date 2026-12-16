package io.github.oldmatex.keychange.logic

/** A broadcast action found in the log that might be what refreshes the screen. */
data class RefreshCandidate(
    /** The action name, e.g. "hanvon.intent.fullrefrsh.user". */
    val action: String,
    /** How many log lines mentioned it. */
    val count: Int,
    /** One log line that mentioned it (shortened), so the user can judge. */
    val sample: String,
    /** How likely it looks (higher = more likely); only used for ordering. */
    val score: Int,
)

/**
 * Picks out the likely "full screen refresh" broadcast action names from a piece of system log recorded while the
 * user triggered their device's own refresh. Plain Kotlin (no Android) so it can be tested on a PC.
 *
 * It is a heuristic: it finds dotted names (like Android action names), throws away things that are clearly not actions
 * (class names, file names, Key Change itself), keeps those that mention refresh/e-ink words, and ranks them. The user
 * still tests each suggestion, so a wrong guess costs one tap.
 */
object RefreshFinder {

    /** Dotted names with at least three parts, e.g. "a.b.c" (Android action names look like this). */
    private val NAME = Regex("""[A-Za-z_][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+){2,}""")

    /** Words that make a name interesting. "refrsh" is the Hanvon spelling. */
    private val REFRESH_WORDS = listOf("refresh", "refrsh")

    /** Whole name parts that suggest an e-ink panel even without the word "refresh". */
    private val EINK_PART = Regex("""(^|[._])(epd|eink)([._]|$)""")

    /** Name parts that suggest the name is an intent action rather than a package or class. */
    private val ACTION_PARTS = listOf("intent", "action", "broadcast")

    /** Name endings that mean a file, not an action (e.g. "libeink_refresh.so"). */
    private val FILE_ENDINGS = listOf(".java", ".kt", ".so", ".xml", ".apk", ".jar", ".png", ".cpp", ".c", ".h", ".txt", ".log")

    /** Key Change's own names (it would otherwise find itself logging). */
    private const val OWN_PREFIX = "io.github.oldmatex.keychange"

    /**
     * The lines that are in [after] but were not in [before] (counting repeats: a line that appears twice more
     * counts twice). Used on the system's broadcast history, so only broadcasts sent between the two snapshots remain
     * (the history also holds old ones).
     */
    fun addedLines(before: String, after: String): String {
        val seen = HashMap<String, Int>()
        for (line in before.lineSequence()) seen[line] = (seen[line] ?: 0) + 1
        val added = StringBuilder()
        for (line in after.lineSequence()) {
            val n = seen[line] ?: 0
            if (n > 0) seen[line] = n - 1 else if (line.isNotBlank()) added.append(line).append('\n')
        }
        return added.toString()
    }

    /** @return at most [limit] candidates, most likely first. */
    fun candidates(log: String, limit: Int = 8): List<RefreshCandidate> {
        val counts = LinkedHashMap<String, Int>()
        val samples = HashMap<String, String>()
        for (line in log.lineSequence()) {
            for (m in NAME.findAll(line)) {
                val name = m.value.trimEnd('.')
                if (!plausible(name)) continue
                counts[name] = (counts[name] ?: 0) + 1
                if (name !in samples) samples[name] = line.trim().take(160)
            }
        }
        return counts.map { (name, count) -> RefreshCandidate(name, count, samples.getValue(name), score(name)) }
            .sortedWith(compareByDescending<RefreshCandidate> { it.score }.thenByDescending { it.count }.thenBy { it.action })
            .take(limit)
    }

    /** Whether [name] could be a refresh action at all. */
    private fun plausible(name: String): Boolean {
        val lower = name.lowercase()
        if (lower.startsWith(OWN_PREFIX)) return false
        if (FILE_ENDINGS.any { lower.endsWith(it) }) return false
        if (name.contains('$')) return false
        // A part like "RefreshTile" (capital then lower case) is a class name, not an action.
        if (name.split('.').any { it.length > 1 && it[0].isUpperCase() && it[1].isLowerCase() }) return false
        return REFRESH_WORDS.any { lower.contains(it) } || EINK_PART.containsMatchIn(lower)
    }

    /** Higher = more like a refresh broadcast. */
    private fun score(name: String): Int {
        val lower = name.lowercase()
        var s = 1
        if (REFRESH_WORDS.any { lower.contains(it) }) s += 3
        if (lower.contains("full")) s += 2
        if (lower.split('.').any { it in ACTION_PARTS }) s += 2
        return s
    }
}
