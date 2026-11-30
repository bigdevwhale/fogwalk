package app.fogwalk.domain

import app.fogwalk.geo.Grid
import kotlin.random.Random

/**
 * An expedition set out on at [started]: [camps] to reach in order, the last the goal, before the end of epoch
 * day [until]. [reached] camps are behind.
 */
data class Expedition(val started: Long, val tier: Int, val camps: List<Pair<Double, Double>>, val reached: Int, val until: Long) {
    val next: Pair<Double, Double>? get() = camps.getOrNull(reached)

    fun encode() = listOf(started, tier, reached, until).joinToString("|") + "|" + camps.joinToString(";") { "${it.first},${it.second}" }

    companion object {
        fun decode(s: String): Expedition? = runCatching {
            val p = s.split("|")
            val camps = p[4].split(";").map { c -> c.split(",").let { it[0].toDouble() to it[1].toDouble() } }
            Expedition(p[0].toLong(), p[1].toInt(), camps, p[2].toInt(), p[3].toLong())
        }.getOrNull()
    }
}

/**
 * Expeditions: a far goal, kilometres off where the mist is thickest, with camps on the way, walked over a few
 * days. Bought with gold, they pay in what gold can't buy: a relic of a set quality, shards and experience. For
 * those who walk far or ride (#110) and for a reason to leave one's own streets.
 */
object Expeditions {
    class Tier(
        val price: Int, val km: Double, val days: Int, val rarity: Rarity,
        val xp: Int, val coins: Int, val shards: Int, val campXp: Int,
    )

    val tiers = listOf(
        Tier(150, 4.5, 3, Rarity.RARE, 300, 60, 10, 40),
        Tier(400, 7.0, 5, Rarity.EPIC, 700, 120, 25, 80),
        Tier(900, 11.0, 7, Rarity.LEGENDARY, 1500, 250, 50, 150),
    )

    /** Camps on the way, the goal the last of them. */
    const val CAMPS = 3

    /** How near a camp counts as reached, before GPS slack. */
    const val REACH_M = 40.0

    /**
     * The camps of an expedition of [tier] from ([lat], [lon]) bought at [started] on [today]: the goal [Tier.km]
     * off where [explored] finds the least walked ground, the camps between, each a little off the straight line.
     */
    fun plan(started: Long, tier: Int, lat: Double, lon: Double, today: Long, explored: (Double, Double) -> Int): Expedition {
        val t = tiers[tier]
        val rnd = Random(started)
        val base = rnd.nextDouble() * 360
        val far = t.km * 1000
        val heading = (0 until 12).map { i -> base + i * 30 }
            .minBy { b -> Grid.offset(lat, lon, far, b).let { (a, o) -> explored(a, o) } + Grid.offset(lat, lon, far / 2, b).let { (a, o) -> explored(a, o) } }
        val camps = (1..CAMPS).map { i ->
            val along = far * i / CAMPS
            val swerve = if (i == CAMPS) 0.0 else (rnd.nextDouble() - 0.5) * 30
            Grid.offset(lat, lon, along, heading + swerve)
        }
        return Expedition(started, tier, camps, 0, today + t.days - 1)
    }

    fun campRef(x: Expedition, i: Int) = "xc:${x.started}:$i"

    /** The goal's find: its relic, gold and experience. */
    fun goalKey(x: Expedition) = "x:${x.started}"

    fun shardsRef(x: Expedition) = Shards.tag("xs:${x.started}", tiers[x.tier].shards)

    /** Days left to reach the goal, counting [today]; 0 or less once it has passed. */
    fun daysLeft(x: Expedition, today: Long): Int = (x.until - today + 1).toInt()
}
