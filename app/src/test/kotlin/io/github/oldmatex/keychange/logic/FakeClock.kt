package io.github.oldmatex.keychange.logic

/** Test clock: time only moves when [advance] is called, and posted runnables run at their time. */
class FakeClock : Clock {
    var t = 1_000_000L
    private val posted = mutableListOf<Pair<Long, Runnable>>()
    override fun now() = t
    override fun post(r: Runnable, delayMs: Long) { posted += (t + delayMs) to r }
    override fun remove(r: Runnable) { posted.removeAll { it.second === r } }
    fun advance(ms: Long) {
        val end = t + ms
        while (true) {
            val next = posted.filter { it.first <= end }.minByOrNull { it.first } ?: break
            posted.remove(next); t = next.first; next.second.run()
        }
        t = end
    }
}
