package app.fogwalk.domain

import app.fogwalk.data.Day
import app.fogwalk.data.Entry
import java.time.LocalDate

/**
 * Winter lights, the New Year's feast of December 2026: every day of it that keeps the streak lights a light on
 * the tree, and each light gives a gift; every fifth brings shards too. The last day, New Year's Eve, the mist
 * parts wider all day, and a walk of [NIGHT_M] metres that day earns the night's gift: gold and experience, a
 * legendary relic and two looks no one sells, the garland trail and the fireworks burst. Gifts not yet taken
 * wait until [LAST_CLAIM].
 */
object Holiday {
    val FIRST: Long = LocalDate.of(2026, 12, 1).toEpochDay()
    /** New Year's Eve. */
    val NIGHT: Long = LocalDate.of(2026, 12, 31).toEpochDay()
    /** The last day the feast's card shows, for gifts not yet taken. */
    val LAST_CLAIM: Long = LocalDate.of(2027, 1, 7).toEpochDay()

    /** The days that light a light: the first to the eve's day before. */
    val LIGHTS: Int = (NIGHT - FIRST).toInt()

    const val LIGHT_COINS = 60
    const val LIGHT_XP = 80
    /** Every this many lights taken bring shards as well. */
    const val SHARDS_EVERY = 5
    const val LIGHT_SHARDS = 5

    /** The eve's walk, in metres: the year to come. */
    const val NIGHT_M = 2027.0
    const val NIGHT_COINS = 2027
    const val NIGHT_XP = 1500
    /** On the eve the mist parts this much wider. */
    const val NIGHT_FACTOR = 1.5

    const val GARLAND = "trail:garland"
    const val FIREWORKS = "burst:fireworks"

    fun on(day: Long) = day in FIRST..NIGHT
    fun shown(day: Long) = day in FIRST..LAST_CLAIM

    fun lightRef(day: Long) = "ny:light:$day"
    const val NIGHT_REF = "ny:night"

    /** Days of the feast lit so far: those before the eve that kept the streak, up to [today]. */
    fun lit(days: List<Day>, today: Long): List<Long> =
        days.filter { it.day in FIRST until NIGHT && it.day <= today && Streaks.active(it) }.map { it.day }.distinct().sorted()

    /** Lights whose gift was taken, by day. */
    fun taken(ledger: List<Entry>): Set<Long> =
        ledger.mapNotNullTo(HashSet()) { e -> e.ref.takeIf { it.startsWith("ny:light:") }?.substringAfter("ny:light:")?.substringBefore('#')?.toLongOrNull() }

    /** The ledger entry for the gift of the [n]th light taken (from 1) on [day]: every fifth carries shards. */
    fun gift(day: Long, n: Int, at: Long): Entry {
        val ref = if (n % SHARDS_EVERY == 0) Shards.tag(lightRef(day), LIGHT_SHARDS) else lightRef(day)
        return Entry(ref, at, LIGHT_COINS, LIGHT_XP)
    }

    /** Whether the eve's gift may be taken: the eve's walk was long enough, and it is not taken yet. */
    fun nightReady(days: List<Day>, ledger: List<Entry>, today: Long): Boolean =
        today in NIGHT..LAST_CLAIM && (days.firstOrNull { it.day == NIGHT }?.meters ?: 0.0) >= NIGHT_M && ledger.none { it.ref == NIGHT_REF }
}
