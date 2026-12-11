package app.fogwalk.domain

import java.time.LocalDate

/** A collectible found in caches. Names and lore live in [app.fogwalk.content.Content]. */
data class Relic(val id: String, val set: String, val rarity: Rarity)

/**
 * Eight sets of six that chests give all year, four seasonal sets that turn up only in their own season, and
 * twelve sets of the months (#138), each only in its own month. A full set earns a reward and a title; copies
 * found again raise a relic's stars, and a set whose every relic reaches a star earns more.
 */
object Relics {
    val core = listOf("wayfarer", "maps", "curios", "stones", "town", "myths", "mist", "stars")
    val seasonal = listOf("winter", "spring", "summer", "autumn")
    /** The months' sets, January first. */
    val monthly = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    val sets = core + seasonal + monthly

    private val setRarity = mapOf(
        "wayfarer" to Rarity.COMMON,
        "maps" to Rarity.COMMON,
        "curios" to Rarity.RARE,
        "stones" to Rarity.RARE,
        "town" to Rarity.RARE,
        "myths" to Rarity.EPIC,
        "mist" to Rarity.EPIC,
        "stars" to Rarity.LEGENDARY,
    )

    private val ids = mapOf(
        "wayfarer" to listOf("compass", "boots", "lantern", "staff", "flask", "rope"),
        "maps" to listOf("torn_map", "sea_chart", "star_chart", "city_plan", "treasure_map", "nowhere_map"),
        "curios" to listOf("watch", "spyglass", "music_box", "hourglass", "quill", "snow_globe"),
        "stones" to listOf("moonstone", "amber", "pearl", "fossil", "geode", "meteorite"),
        "town" to listOf("tram_ticket", "sealed_letter", "door_knocker", "weathervane", "cobblestone", "gargoyle"),
        "myths" to listOf("dragon_scale", "phoenix_feather", "mermaid_comb", "griffin_claw", "unicorn_hair", "kraken_ink"),
        "mist" to listOf("mist_vial", "fog_horn", "mist_moth", "mist_veil", "footprint_stone", "mist_heart"),
        "stars" to listOf("comet_tail", "star_seed", "sun_coin", "moon_key", "aurora_ribbon", "void_pearl"),
        "winter" to listOf("frost_bell", "icicle_wand", "yule_candle", "sleigh_bell", "frost_rose", "winter_crown"),
        "spring" to listOf("first_bud", "nest_egg", "rain_flute", "thaw_stone", "cuckoo_clock", "dryad_seed"),
        "summer" to listOf("sunhat", "firefly_jar", "shell_horn", "honey_jar", "midsummer_fern", "solstice_mirror"),
        "autumn" to listOf("maple_leaf", "acorn", "harvest_sickle", "lantern_gourd", "crane_feather", "hearth_ember"),
        "jan" to listOf("mittens", "tea_glass", "wolf_fang", "wooden_sled", "silver_wolf", "wolf_moon"),
        "feb" to listOf("valenki", "bagel_string", "straw_doll", "carousel_horse", "blizzard_jar", "sun_wheel"),
        "mar" to listOf("paper_boat", "mimosa", "starling_house", "thaw_drop", "lark_whistle", "equinox_scales"),
        "apr" to listOf("rubber_boots", "umbrella", "painted_egg", "tin_rocket", "jester_mask", "rainbow_prism"),
        "may" to listOf("may_beetle", "dandelion", "lily_of_valley", "nightingale_feather", "blossom_fan", "lucky_lilac"),
        "jun" to listOf("strawberry_basket", "bridge_rivet", "scarlet_sail", "sundial", "glass_swan", "dawn_locket"),
        "jul" to listOf("kite", "linden_blossom", "storm_glass", "dragonfly_brooch", "thunder_stone", "ball_lightning"),
        "aug" to listOf("sunflower", "fishing_float", "water_lily", "perseid_shard", "youth_apple", "wish_star"),
        "sep" to listOf("rowan_beads", "chestnut", "gossamer", "school_globe", "golden_spider", "summer_spindle"),
        "oct" to listOf("porcini", "thermos", "owl_feather", "hunting_horn", "will_o_wisp", "leshy_crown"),
        "nov" to listOf("woolly_scarf", "bird_feeder", "ice_skate", "titmouse", "frozen_leaf", "first_snowflake"),
        "dec" to listOf("tangerine", "glass_bauble", "nutcracker", "gingerbread_house", "midnight_clock", "tree_star"),
    )

    /** A seasonal or a month's set holds two common relics, two rare, one epic and one legendary, in that order. */
    private val seasonalRarity = listOf(Rarity.COMMON, Rarity.COMMON, Rarity.RARE, Rarity.RARE, Rarity.EPIC, Rarity.LEGENDARY)

    val all: List<Relic> = sets.flatMap { s ->
        ids.getValue(s).mapIndexed { i, id -> Relic(id, s, setRarity[s] ?: seasonalRarity[i]) }
    }

    fun byId(id: String): Relic? = all.firstOrNull { it.id == id }

    fun inSet(set: String): List<Relic> = all.filter { it.set == set }

    fun isSeasonal(set: String) = set in seasonal

    fun isMonthly(set: String) = set in monthly

    /** A set found only at its own time of year: a season's or a month's. */
    fun isTimed(set: String) = isSeasonal(set) || isMonthly(set)

    /** The colour a set is shown in; seasonal and monthly sets mix qualities and count as epic. */
    fun setRarity(set: String): Rarity = setRarity[set] ?: Rarity.EPIC

    /** The timed sets on offer on [epochDay] where the walker is: the season's (turned around in the south) and the month's. */
    fun openOn(epochDay: Long, lat: Double = 0.0): Set<String> = setOf(Seasons.of(epochDay, lat), Months.of(epochDay))

    /** How many times over a relic of the month's set is put in the pool, so a month is enough to gather it. */
    const val MONTH_WEIGHT = 3

    /**
     * Relics of [rarity] that chests and rewards can give while the timed sets [open] are on; the month's relics
     * stand in it [MONTH_WEIGHT] times, which makes them that much likelier to come up.
     */
    fun pool(rarity: Rarity, open: Set<String>): List<Relic> =
        all.filter { it.rarity == rarity && (!isTimed(it.set) || it.set in open) }
            .flatMap { if (isMonthly(it.set)) List(MONTH_WEIGHT) { _ -> it } else listOf(it) }

    /** Sparks paid for a relic already in the collection. */
    fun dupeCoins(r: Relic): Int = 10 + r.rarity.ordinal * 25

    /** Reward for completing [set], granted once. */
    fun setReward(set: String): Pair<Int, Int> = if (isSeasonal(set)) 800 to 1000 else if (isMonthly(set)) 500 to 600 else when (setRarity(set)) {
        Rarity.COMMON -> 150 to 200
        Rarity.RARE -> 300 to 400
        Rarity.EPIC -> 600 to 800
        Rarity.LEGENDARY -> 1500 to 2000
    }

    fun completeSets(owned: Set<String>): List<String> = sets.filter { s -> inSet(s).all { it.id in owned } }

    /** Copies needed for each star: the second copy gives the first star, the thirty-second the fifth. */
    val STARS = intArrayOf(2, 4, 8, 16, 32)
    const val MAX_STARS = 5

    fun stars(copies: Int): Int = STARS.count { copies >= it }

    /** Copies still needed for the next star, or 0 at the top. */
    fun toNextStar(copies: Int): Int = STARS.firstOrNull { it > copies }?.minus(copies) ?: 0

    /** How many times each relic has been found. */
    fun copies(found: Iterable<String>): Map<String, Int> = found.filter { it.isNotEmpty() }.groupingBy { it }.eachCount()

    /** The stars every relic of [set] has reached: the set's own star level. */
    fun setStars(set: String, copies: Map<String, Int>): Int = inSet(set).minOf { stars(copies[it.id] ?: 0) }

    /** Reward for raising every relic of [set] to [star] stars, granted once per star. */
    fun starReward(set: String, star: Int): Pair<Int, Int> = setReward(set).let { (c, x) -> c * star / 2 to x * star / 2 }

    fun starRef(set: String, star: Int) = "star:$set:$star"
}

/** The twelve months' sets: the same month everywhere, as a calendar is. */
object Months {
    fun of(epochDay: Long): String = Relics.monthly[LocalDate.ofEpochDay(epochDay).monthValue - 1]

    /** The last day of the month [epochDay] falls in. */
    fun lastDay(epochDay: Long): Long = LocalDate.ofEpochDay(epochDay).let { it.withDayOfMonth(it.lengthOfMonth()) }.toEpochDay()

    /** When [set] next begins, counting from [epochDay]; [epochDay] itself while it is on. */
    fun startOf(set: String, epochDay: Long): Long {
        val d = LocalDate.ofEpochDay(epochDay)
        val month = Relics.monthly.indexOf(set) + 1
        if (d.monthValue == month) return epochDay
        val start = LocalDate.of(d.year, month, 1)
        return (if (start.isAfter(d)) start else start.plusYears(1)).toEpochDay()
    }
}

/** The four seasons by month, turned around south of the equator. */
object Seasons {
    fun of(epochDay: Long, lat: Double = 0.0): String {
        val month = LocalDate.ofEpochDay(epochDay).monthValue
        val north = (month % 12) / 3
        val i = if (lat < 0) (north + 2) % 4 else north
        return listOf("winter", "spring", "summer", "autumn")[i]
    }

    /** The first day of the season after the one [epochDay] falls in. */
    fun nextStart(epochDay: Long): Long {
        val d = LocalDate.ofEpochDay(epochDay)
        val start = LocalDate.of(d.year, (d.monthValue % 12) / 3 * 3 + 3, 1)
        return (if (start.isAfter(d)) start else start.plusYears(1)).toEpochDay()
    }

    /** When [set] next begins, counting from [epochDay]; [epochDay] itself while it is on. */
    fun startOf(set: String, epochDay: Long, lat: Double = 0.0): Long {
        var d = epochDay
        repeat(5) {
            if (of(d, lat) == set) return d
            d = nextStart(d)
        }
        return d
    }
}
