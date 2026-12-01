package app.fogwalk.domain

/**
 * Walks stamped by a receiver whose satellite clock ran ahead (a walk once landed in March 2028). Fixes now
 * take the phone's own clock; this finds what such a clock wrote before, to move it back where it belongs.
 */
object Skew {
    /** A stamp this far past the phone's clock was never true. */
    const val SLACK_MS = 10 * 60_000L

    /** Everything stamped in [from]..[to] belongs [by] milliseconds earlier. */
    data class Shift(val walk: Long, val from: Long, val to: Long, val by: Long)

    /**
     * One walk's run of stamps ahead of [now]: [bad] are their times, [anchor] the first true time written
     * after them (the next point recorded, or the walk's own end once the clock was right again), or null.
     * The run is moved back to end at the anchor, or at [now] when nothing true came after it.
     */
    fun shift(walk: Long, bad: List<Long>, anchor: Long?, now: Long): Shift? {
        val limit = now + SLACK_MS
        val ahead = bad.filter { it > limit }
        if (ahead.isEmpty()) return null
        val to = ahead.max()
        val end = minOf(anchor ?: now, now)
        return Shift(walk, ahead.min(), to, to - end)
    }
}
