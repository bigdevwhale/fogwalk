package app.fogwalk.domain

import app.fogwalk.data.Day
import app.fogwalk.geo.Grid
import kotlin.random.Random

/** Gold on top of the quest's; the grove gives a boost and experience; the azure shrine an altar. */
enum class ShrineKind { GOLD, GROVE, AZURE }

data class Shrine(val kind: ShrineKind, val lat: Double, val lon: Double)

/**
 * The day's shrines, one of each kind. [chosen] is the one the walker set out for, and after one
 * is reached, the one that was; until then any of them wakes.
 */
data class ShrineDay(val day: Long = 0, val shrines: List<Shrine> = emptyList(), val chosen: ShrineKind? = null) {
    fun of(kind: ShrineKind?): Shrine? = shrines.firstOrNull { it.kind == kind }

    /** The chosen shrine, or else the nearest to the walker. */
    fun target(lat: Double?, lon: Double?): Shrine? =
        of(chosen) ?: if (lat == null || lon == null) shrines.firstOrNull() else shrines.minByOrNull { Grid.distance(lat, lon, it.lat, it.lon) }

    fun encode() = "$day|${chosen?.name.orEmpty()}|" + shrines.joinToString(";") { "${it.kind.name},${it.lat},${it.lon}" }

    companion object {
        fun decode(s: String): ShrineDay? = runCatching {
            val p = s.split("|")
            ShrineDay(
                p[0].toLong(),
                p[2].split(";").filter { it.isNotEmpty() }.map { e -> e.split(",").let { Shrine(ShrineKind.valueOf(it[0]), it[1].toDouble(), it[2].toDouble()) } },
                p[1].takeIf { it.isNotEmpty() }?.let { ShrineKind.valueOf(it) },
            )
        }.getOrNull()
    }
}

/**
 * The shrines of the day: three points 0.6–1.7 km from where the day's walking began, each in its own
 * third of the compass and put where that third's fog is thickest, so one at least can be reached when
 * the others stand behind fences. Only one wakes a day. Reaching it is worth more than anything else in a day.
 */
object Beacons {
    const val REACH_M = 40.0
    const val COINS = 60
    const val XP = 120
    /** What each kind adds to the quest's reward. */
    const val GOLD_COINS = 60
    const val GROVE_XP = 80

    /** Places shrines stood on lately, and before the scroll was read today, are kept this far from, m (#99). */
    const val AVOID_M = 300.0
    /** Spots of past shrines remembered for that: about four days' worth. */
    const val PAST = 12

    /**
     * [explored] counts explored cells around a point. In each third, away from the [avoid]ed spots, one of
     * the three least explored of six candidates: always the very least explored drew the shrines back to the
     * same pockets of mist day after day, only their colours changing (#99).
     */
    fun place(
        day: Long, salt: Int, lat: Double, lon: Double, level: Int,
        avoid: List<Pair<Double, Double>> = emptyList(), explored: (Double, Double) -> Int,
    ): List<Shrine> = candidates(day, salt, lat, lon, level).map { (kind, cs) ->
        choose(cs, avoid, day * 31 + salt * 7L + kind.ordinal, explored).let { (a, b) -> Shrine(kind, a, b) }
    }

    /** Of [cs], those clear of [avoid] (all, if none is), and among them one of the three least explored, by [seed]. */
    fun choose(
        cs: List<Pair<Double, Double>>, avoid: List<Pair<Double, Double>>, seed: Long, explored: (Double, Double) -> Int,
    ): Pair<Double, Double> {
        val clear = cs.filter { (a, b) -> avoid.none { Grid.distance(a, b, it.first, it.second) < AVOID_M } }.ifEmpty { cs }
        val best = clear.sortedBy { (a, b) -> explored(a, b) }.take(3)
        return best[Random(seed).nextInt(best.size)]
    }

    /** Six places for each kind of shrine, a third of the compass each; the same for the same day and start. */
    fun candidates(day: Long, salt: Int, lat: Double, lon: Double, level: Int): List<Pair<ShrineKind, List<Pair<Double, Double>>>> {
        val rnd = Random(day * 7919 + salt * 104_729L)
        val reach = (900 + level * 25).coerceAtMost(1700).toDouble()
        val base = rnd.nextDouble() * 360
        return ShrineKind.entries.shuffled(rnd).mapIndexed { third, kind ->
            kind to (0 until 6).map { i ->
                val d = 600 + rnd.nextDouble() * (reach - 600)
                Grid.offset(lat, lon, d, base + third * 120 + i * 20 + rnd.nextDouble() * 10)
            }
        }
    }

    /**
     * The [placed] shrines moved onto walkable [ways] (#21): each steps onto the path nearest to where it
     * stands, or, with none near it, to the nearest of its kind's other places that has one. OpenStreetMap
     * can answer minutes after the shrines were shown, and choosing afresh among all six places then sent
     * a shrine already walked toward off to another part of town. Null if some kind has no path near at all.
     */
    fun onPaths(
        placed: List<Shrine>,
        cands: List<Pair<ShrineKind, List<Pair<Double, Double>>>>,
        ways: List<List<Pair<Double, Double>>>,
        snap: (Double, Double, List<List<Pair<Double, Double>>>) -> Pair<Double, Double>?,
    ): List<Shrine>? = placed.map { sh ->
        val (a, b) = snap(sh.lat, sh.lon, ways)
            ?: cands.firstOrNull { it.first == sh.kind }?.second.orEmpty().mapNotNull { (a, b) -> snap(a, b, ways) }
                .minByOrNull { (a, b) -> Grid.distance(a, b, sh.lat, sh.lon) }
            ?: return null
        Shrine(sh.kind, a, b)
    }

    /** The grove's gift on [day]: 0 a lantern, 1 a seeing stone, 2 a streak shield while there is room for one. */
    fun gift(day: Long, shields: Int): Int = Random(day * 131 + 7).nextInt(if (shields < Shop.MAX_SHIELDS) 3 else 2)

    fun ref(day: Long, kind: ShrineKind) = "shrine:$day:${kind.name.lowercase()}"
}

/**
 * Altars from the azure shrine, set one by one around ground that cannot be walked: a fenced yard, a
 * factory, a lake. Once three or more stand, the ring is closed and the mist inside it lifts; the altars
 * are spent. Each side may be [MAX_SIDE_M] at most, so a ring takes a walk around the place, not a map.
 */
object Altars {
    const val MIN = 3
    const val MAX_SIDE_M = 400.0

    fun encode(ring: List<Pair<Double, Double>>) = ring.joinToString(";") { "${it.first},${it.second}" }

    fun decode(s: String): List<Pair<Double, Double>> =
        s.split(";").filter { it.isNotEmpty() }.mapNotNull { e -> e.split(",").takeIf { it.size == 2 }?.let { (a, b) -> a.toDouble() to b.toDouble() } }

    /** The side that would close the ring, from the last altar back to the first, in metres. */
    fun closing(ring: List<Pair<Double, Double>>): Double =
        if (ring.size < 2) 0.0 else Grid.distance(ring.last().first, ring.last().second, ring.first().first, ring.first().second)

    /** The longest side the walker's altars allow: their gear lengthens it (#100). */
    fun sideM(gear: Map<String, Int>): Double = MAX_SIDE_M + Gear.bonus(gear, "altars")

    /** From this level of the altars' gear a closed ring also opens the week's chests inside it (#100). */
    const val GATHER_FROM = 3

    fun gathers(gear: Map<String, Int>): Boolean = (gear["altars"] ?: 0) >= GATHER_FROM

    fun canClose(ring: List<Pair<Double, Double>>, gear: Map<String, Int> = emptyMap()) = ring.size >= MIN && closing(ring) <= sideM(gear)

    /** True if ([lat], [lon]) lies inside the ring, by the same measure [inside] uses for cells. */
    fun contains(ring: List<Pair<Double, Double>>, lat: Double, lon: Double): Boolean {
        if (ring.size < MIN) return false
        val px = Grid.mx(lon)
        val py = Grid.my(lat)
        var inside = false
        var j = ring.lastIndex
        for (i in ring.indices) {
            val xi = Grid.mx(ring[i].second); val yi = Grid.my(ring[i].first)
            val xj = Grid.mx(ring[j].second); val yj = Grid.my(ring[j].first)
            if ((yi > py) != (yj > py) && px < xi + (py - yi) / (yj - yi) * (xj - xi)) inside = !inside
            j = i
        }
        return inside
    }

    /** Base cells whose centres lie inside the ring. */
    fun inside(ring: List<Pair<Double, Double>>, out: (Long) -> Unit) {
        if (ring.size < MIN) return
        val xs = DoubleArray(ring.size) { Grid.mx(ring[it].second) * Grid.N }
        val ys = DoubleArray(ring.size) { Grid.my(ring[it].first) * Grid.N }
        for (x in xs.min().toInt()..xs.max().toInt()) for (y in ys.min().toInt()..ys.max().toInt()) {
            val px = x + 0.5
            val py = y + 0.5
            var inside = false
            var j = ring.lastIndex
            for (i in ring.indices) {
                if ((ys[i] > py) != (ys[j] > py) && px < xs[i] + (py - ys[i]) / (ys[j] - ys[i]) * (xs[j] - xs[i])) inside = !inside
                j = i
            }
            if (inside) out(Grid.key(x, y))
        }
    }
}

enum class Goal { CELLS, METERS, CACHES, RARE, BEACON }

/** A quest; [ref] doubles as the ledger key, so claiming twice is impossible. */
data class Quest(val ref: String, val goal: Goal, val target: Int, val coins: Int, val xp: Int)

/**
 * Three quests a day (new ground, a second goal that changes, and the beacon) and one for the week.
 * Targets grow gently with level and are fixed for the day once generated.
 */
object Quests {
    fun daily(day: Long, level: Int): List<Quest> {
        val rnd = Random(day * 31 + 17)
        val l = level.coerceIn(1, 30)
        val cells = round10(60 + l * 8 + rnd.nextInt(40))
        val second = when (rnd.nextInt(3)) {
            0 -> Quest("q:$day:1", Goal.METERS, round100(1500 + l * 80 + rnd.nextInt(1500)), 40, 60)
            1 -> Quest("q:$day:1", Goal.CACHES, 1 + rnd.nextInt(if (l < 5) 2 else 3), 40, 60)
            else -> if (l >= 6) Quest("q:$day:1", Goal.RARE, 1, 60, 90)
            else Quest("q:$day:1", Goal.METERS, round100(2000 + rnd.nextInt(1000)), 40, 60)
        }
        return listOf(
            Quest("q:$day:0", Goal.CELLS, cells, 30, 50),
            second,
            Quest("q:$day:2", Goal.BEACON, 1, Beacons.COINS, Beacons.XP),
        )
    }

    fun weekly(week: Long, level: Int): Quest {
        val l = level.coerceIn(1, 30)
        return when (Math.floorMod(week, 3L).toInt()) {
            0 -> Quest("w:$week", Goal.CELLS, round10(600 + l * 60).coerceAtMost(2500), 250, 400)
            1 -> Quest("w:$week", Goal.METERS, round100(12_000 + l * 600).coerceAtMost(30_000), 250, 400)
            else -> Quest("w:$week", Goal.CACHES, (6 + l / 3).coerceAtMost(15), 250, 400)
        }
    }

    fun progress(q: Quest, days: List<Day>): Int {
        val cells = days.sumOf { it.cells }
        return when (q.goal) {
            Goal.CELLS -> cells
            Goal.METERS -> days.sumOf { it.meters }.toInt()
            Goal.CACHES -> days.sumOf { it.caches }
            Goal.RARE -> days.sumOf { it.rare }
            Goal.BEACON -> days.count { it.beacon }
        }
    }

    private fun round10(v: Int) = (v + 5) / 10 * 10
    private fun round100(v: Int) = (v + 50) / 100 * 100
}

/** Rewards for clearing a share of a sector: (share, sparks, xp). */
object Sectors {
    val milestones = listOf(
        Triple(0.05, 20, 50),
        Triple(0.15, 50, 120),
        Triple(0.25, 100, 250),
        Triple(0.40, 250, 500),
    )

    /** A sector counts as charted from this share on. */
    const val CHARTED = 0.25

    fun ref(sector: Long, share: Double) = "sec:$sector:${(share * 100).toInt()}"
}

/**
 * The arms of the lands: every land bears one of [COUNT] charges, the same for everyone, and charting it
 * raises its banner. The first banner of each charge pays; a full roll of arms takes lands far and wide.
 */
object Arms {
    const val COUNT = 24
    const val COINS = 100
    const val XP = 200

    fun of(sector: Long): Int {
        var h = sector * 0x2545F4914F6CDD1DL
        h = h xor (h ushr 31)
        return ((h and Long.MAX_VALUE) % COUNT).toInt()
    }

    /** Charges whose banner flies over at least one charted land. */
    fun raised(sectors: LongArray, cells: IntArray): Set<Int> =
        sectors.indices.filter { cells[it].toDouble() / Grid.SECTOR_CELLS >= Sectors.CHARTED }.mapTo(HashSet()) { of(sectors[it]) }

    fun ref(arm: Int) = "arms:$arm"
}

/** What sparks buy. Fog styles are kept forever; the rest are used up. */
object Shop {
    data class Style(val id: String, val price: Int)

    val styles = listOf(
        Style("mist", 0),
        Style("parchment", 200),
        Style("snow", 250),
        Style("midnight", 300),
        Style("ember", 400),
        Style("aurora", 500),
    )

    const val LANTERN = 60
    const val RADAR = 40
    const val SHIELD = 120
    const val REROLL = 25
    const val MAX_SHIELDS = 3
    const val BOOST_MS = 60 * 60_000L

    /** The lantern widens the reveal circle by this much. */
    const val LANTERN_FACTOR = 1.6

    /**
     * An altar from the merchant (#51), for those whose gold has nothing left to buy. Dear on purpose, and
     * dearer with each one in a week: a ring of three costs 1500 + 3000 + 6000, and the azure shrine stays
     * the usual way to get them.
     */
    const val ALTAR = 1500
    const val ALTARS_A_WEEK = 3

    /** The price of the week's altar after [bought] of them, or null once the week's are sold. */
    fun altarPrice(bought: Int): Int? = if (bought >= ALTARS_A_WEEK) null else ALTAR shl bought

    /** The scroll of wandering may be read again the same day (#46), each time at twice the price. */
    fun rerollPrice(read: Int): Int = REROLL shl read.coerceIn(0, 10)

    /** How many times the scroll was read on [day]. */
    fun rerollsOn(day: Long, ledger: List<app.fogwalk.data.Entry>, zone: java.time.ZoneId): Int = ledger.count {
        it.ref.startsWith("buy:reroll:") && java.time.Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate().toEpochDay() == day
    }

    /** Altars bought from the merchant in [week]. */
    fun altarsBought(week: Long, ledger: List<app.fogwalk.data.Entry>): Int = ledger.count { it.ref.startsWith("buy:altar:$week:") }
}

/**
 * Who walks the map in the walker's place (#41): the gilt token, or a companion bought for good. Looks only;
 * owned ones sit in [app.fogwalk.data.Settings.owned] as [key], next to the fog styles.
 */
object Companions {
    data class Companion(val id: String, val price: Int)

    const val TOKEN = "token"

    val all = listOf(
        Companion(TOKEN, 0),
        Companion("hedgehog", 400),
        Companion("cat", 600),
        Companion("fox", 800),
        Companion("owl", 1200),
        Companion("elder", 2000),
        Companion("granny", 3000),
    )

    fun key(id: String) = "pal:$id"
}

/**
 * A monument raised on a charted land, gold with no end to spend it on (#50): each level costs twice the
 * last, with no ceiling, and the stone grows grander on the map. Worth nothing but the sight of it. The
 * levels live in the ledger as purchases, so they ride along in a backup.
 */
object Monuments {
    const val PRICE = 1000

    /** The price of raising a monument from [level] to the next. */
    fun price(level: Int): Int = PRICE shl level.coerceIn(0, 20)

    fun item(sector: Long, level: Int) = "monument:$sector:$level"

    /** Each land's monument level, from its purchases. */
    fun levels(ledger: List<app.fogwalk.data.Entry>): Map<Long, Int> {
        val out = HashMap<Long, Int>()
        for (e in ledger) {
            if (!e.ref.startsWith("buy:monument:")) continue
            val sector = e.ref.split(":").getOrNull(2)?.toLongOrNull() ?: continue
            out[sector] = (out[sector] ?: 0) + 1
        }
        return out
    }

    /**
     * Where a monument stands and what is carved on it. A new one stands where the walker stood when they
     * raised it (#78); those from before stand at their land's heart until moved there once.
     */
    data class Site(val lat: Double, val lon: Double, val words: String = "")

    /** How close counts as having come to a monument, m (plus some of the fix's own doubt). */
    const val REACH_M = 30.0
    /** Metres the day must already hold for a pilgrimage to count: it is walked to, not stood beside at home. */
    const val PILGRIM_DAY_M = 1000.0
    const val WORDS_MAX = 80

    /** Experience for coming on foot to a monument of [level], once a day each: a pilgrimage. It has no ceiling, like the price (#85). */
    fun pilgrimXp(level: Int): Int = 20 + 10 * level.coerceAtLeast(1)

    /**
     * Experience for raising a monument to [level]: half its price, the oath's rate for gold staked, so a dearer
     * level is worth as much more as it costs (#85), and gold still never breeds gold.
     */
    fun raiseXp(level: Int): Int = price(level - 1) / 2

    fun raiseRef(sector: Long, level: Int) = "monxp:$sector:$level"

    /** Every level ever bought, as (sector, level), so its experience is granted once, those from before #85 too. */
    fun raised(ledger: List<app.fogwalk.data.Entry>): List<Pair<Long, Int>> = ledger.mapNotNull { e ->
        if (!e.ref.startsWith("buy:monument:")) return@mapNotNull null
        val p = e.ref.split(":")
        val sector = p.getOrNull(2)?.toLongOrNull() ?: return@mapNotNull null
        val level = p.getOrNull(3)?.toIntOrNull() ?: return@mapNotNull null
        sector to level
    }

    fun pilgrimRef(day: Long, sector: Long) = "pilgrim:$day:$sector"

    /** Where the monument on [sector] stands: its site, else the land's heart. */
    fun spot(sector: Long, site: Site?): Pair<Double, Double> =
        if (site != null) site.lat to site.lon
        else app.fogwalk.geo.Grid.centerLat(sector, app.fogwalk.geo.Grid.SECTOR_Z) to app.fogwalk.geo.Grid.centerLon(sector, app.fogwalk.geo.Grid.SECTOR_Z)

    /**
     * Whether the monument on [sector] still stands at its land's heart and may be moved once: words carved on
     * one there keep its site at the heart, and must not take the move away (#93).
     */
    fun unsettled(sector: Long, site: Site?): Boolean {
        if (site == null) return true
        val (la, lo) = spot(sector, null)
        return app.fogwalk.geo.Grid.distance(site.lat, site.lon, la, lo) < 1.0
    }

    /**
     * Moving a raised monument to where the walker stands, in its own land (#130): for gold, each move of the same
     * monument twice the last, so it is chosen with care rather than carried along on every walk.
     */
    const val MOVE = 250

    fun moveItem(sector: Long) = "monmove:$sector"

    /** How many times the monument on [sector] was moved for gold. */
    fun moves(sector: Long, ledger: List<app.fogwalk.data.Entry>): Int = ledger.count { it.ref.startsWith("buy:${moveItem(sector)}:") }

    /** The price of the next move after [moves] of them. */
    fun movePrice(moves: Int): Int = MOVE shl moves.coerceIn(0, 20)

    /** When the monument on [sector] was first raised, from its purchases. */
    fun raisedAt(sector: Long, ledger: List<app.fogwalk.data.Entry>): Long? =
        ledger.filter { it.ref.startsWith("buy:monument:$sector:") }.minOfOrNull { it.at }

    fun encode(sector: Long, s: Site) = "$sector|${s.lat}|${s.lon}|${s.words}"

    fun decode(text: String): Pair<Long, Site>? {
        val p = text.split("|", limit = 4)
        if (p.size < 3) return null
        val sector = p[0].toLongOrNull() ?: return null
        val lat = p[1].toDoubleOrNull() ?: return null
        val lon = p[2].toDoubleOrNull() ?: return null
        return sector to Site(lat, lon, p.getOrElse(3) { "" })
    }

    /** Which of the four looks a monument of [level] wears: a standing stone, an obelisk, a column, a tower. */
    fun tier(level: Int): Int = when {
        level <= 1 -> 1
        level <= 3 -> 2
        level <= 6 -> 3
        else -> 4
    }
}

/**
 * A share as whole per cent, rounded up (#96): 99.4% of a land reads 100, not 99. Only never up onto a mark of
 * [marks] not yet reached, so 24.3% of a land whose banner needs 25 still reads 24.
 */
fun percentUp(share: Double, marks: List<Double> = emptyList()): Int {
    val up = kotlin.math.ceil(share * 100 - 1e-9).toInt()
    val mark = marks.filter { share < it }.minOrNull() ?: return up
    return minOf(up, kotlin.math.round(mark * 100).toInt() - 1)
}

/** The marks a land's share is read against: its milestones, the banner among them. */
val landMarks: List<Double> get() = Sectors.milestones.map { it.first }
