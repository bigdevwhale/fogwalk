package app.fogwalk.domain

import app.fogwalk.data.Entry
import app.fogwalk.data.Find
import app.fogwalk.geo.Grid

/**
 * Shards: what a relic found again leaves behind besides its star, more from a rarer one, and what expeditions
 * bring home. They are counted, not stored: every copy ever found counts, and ledger entries carry the rest
 * in their ref as "#s" and a number, spent ones below zero, so a backup brings them along.
 */
object Shards {
    private val PER = intArrayOf(1, 2, 4, 8)

    fun per(r: Rarity) = PER[r.ordinal]

    fun of(finds: List<Find>, ledger: List<Entry>): Int =
        finds.sumOf { f -> if (f.duplicate && f.relic.isNotEmpty()) per(Relics.byId(f.relic)?.rarity ?: Rarity.COMMON) else 0 } +
            ledger.sumOf { inRef(it.ref) }

    /** Shards a ledger entry gave (or took, below zero). */
    fun inRef(ref: String): Int {
        val i = ref.lastIndexOf("#s")
        return if (i < 0) 0 else ref.substring(i + 2).toIntOrNull() ?: 0
    }

    fun tag(ref: String, shards: Int) = "$ref#s$shards"
}

/**
 * The workshop (#58, #81, #109): shards and gold made into things the merchant doesn't sell, kept in the walker's
 * bag until used. A falling star clears the mist where one stands, the seeker's compass points to a great chest
 * nearby, and the golden key doubles what the next chest gives.
 */
object Workshop {
    data class Recipe(val id: String, val shards: Int, val gold: Int)

    val recipes = listOf(
        Recipe("star", 12, 150),
        Recipe("compass", 8, 100),
        Recipe("key", 10, 120),
    )

    /** No more than this of each in the bag. */
    const val MAX = 5

    /** The falling star clears the mist this far around where it falls. */
    const val STAR_M = 120.0

    /** Stars that may fall in a day (#132): chosen where to fall, they must not clear a whole land in an evening. */
    const val STARS_A_DAY = 1

    /** Stars that fell on epoch day [day], by the ledger's notes of their use. */
    fun starsOn(day: Long, ledger: List<Entry>, zone: java.time.ZoneId): Int = ledger.count {
        it.ref.startsWith("use:star:") && java.time.Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate().toEpochDay() == day
    }

    /** The compass looks this far for a chest. */
    const val COMPASS_M = 3000.0

    /** What the golden key does to the next chest's gold and experience. */
    const val KEY_FACTOR = 2

    fun recipe(id: String) = recipes.first { it.id == id }

    /** Shards and gold [r] costs in [week]: half in the week of the craftsmen. */
    fun cost(r: Recipe, week: Long): Pair<Int, Int> =
        if (WeekEvents.of(week) == WeekEvent.CRAFTSMEN) (r.shards + 1) / 2 to r.gold / 2 else r.shards to r.gold

    fun craftRef(id: String, at: Long, shards: Int) = Shards.tag("craft:$id:$at", -shards)

    /** Notes that chest [key] gave double already, by a key turned before or in its own lock. */
    fun keyedRef(key: String) = "keyed:$key"

    fun useRef(id: String, at: Long) = "use:$id:$at"

    /** The chest the compass points to: the nearest epic or legendary one not opened, else the nearest rare. */
    fun seek(lat: Double, lon: Double, week: Long, skip: Set<String>): Rumor? {
        val near = Caches.near(lat, lon, COMPASS_M, week).filter { it.key !in skip }
        val pick = near.filter { it.rarity >= Rarity.EPIC }.minByOrNull { Grid.distance(lat, lon, it.lat, it.lon) }
            ?: near.filter { it.rarity == Rarity.RARE }.minByOrNull { Grid.distance(lat, lon, it.lat, it.lon) }
        return pick?.let { Rumor(week, it.key, it.lat, it.lon, it.rarity) }
    }

    fun encodeBag(bag: Map<String, Int>): Set<String> = bag.filterValues { it > 0 }.map { (k, v) -> "$k:$v" }.toSet()

    fun decodeBag(set: Set<String>): Map<String, Int> =
        set.mapNotNull { e -> e.split(":").takeIf { it.size == 2 }?.let { (k, v) -> v.toIntOrNull()?.let { k to it } } }.toMap()
}
