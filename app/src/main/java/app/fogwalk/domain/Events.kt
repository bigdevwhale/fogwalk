package app.fogwalk.domain

import java.time.LocalDate

/** What a week changes: one rule bent for everyone, Monday to Sunday. */
enum class WeekEvent {
    /** Clear skies: the walker sees farther, the mist lifts wider. */
    CLEAR_SKY,
    /** The gold rush: chests hold more gold. */
    GOLD_RUSH,
    /** The starfall: rarer chests lie about. */
    STARFALL,
    /** The pilgrims' week: shrines give twice as much. */
    PILGRIMS,
    /** The week of curios: relics turn up in chests more often. */
    CURIOS,
    /** The craftsmen's week: the workshop asks half. */
    CRAFTSMEN,
}

/**
 * The event of the week, the same for every walker and known ahead: they follow one another in a fixed round
 * from the first week, so a week never changes its event under the walker's feet.
 */
object WeekEvents {
    /** The week of Monday 30 November 2026, the first with an event. */
    val START: Long = Caches.week(LocalDate.of(2026, 11, 30).toEpochDay())

    fun of(week: Long): WeekEvent? =
        if (week < START) null else WeekEvent.entries[Math.floorMod(week - START, WeekEvent.entries.size.toLong()).toInt()]

    /** Clear skies widen the reveal by this much. */
    const val CLEAR_FACTOR = 1.25

    /** The gold rush: chest gold times this. */
    const val GOLD_FACTOR = 1.5

    /** The week of curios: a chest's chance of a relic times this, at most certain. */
    const val RELIC_FACTOR = 1.5

    /** The pilgrims' week: what a shrine gives, times this. */
    const val SHRINE_FACTOR = 2

    /** Chest qualities' weights in the starfall, common to legendary; the usual ones are in [Rarity]. */
    val STARFALL_WEIGHTS = intArrayOf(50, 26, 18, 6)

    /** The week [epochDay] falls in, by its event. */
    fun on(epochDay: Long): WeekEvent? = of(Caches.week(epochDay))

    /** Days left of the week after [epochDay], counting it. */
    fun daysLeft(epochDay: Long): Int = 7 - Math.floorMod(epochDay + 3, 7L).toInt()

    /** The week a chest's key ("c:week:x:y:i") was hidden in, or null for a find that is no chest. */
    fun weekOf(chestKey: String): Long? = if (chestKey.startsWith("c:")) chestKey.split(":").getOrNull(1)?.toLongOrNull() else null
}
