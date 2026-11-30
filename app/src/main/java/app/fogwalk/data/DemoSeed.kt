package app.fogwalk.data

import android.content.Context
import app.fogwalk.domain.Caches
import app.fogwalk.domain.Levels
import app.fogwalk.domain.Quests
import app.fogwalk.domain.Wallet
import app.fogwalk.explore.Explorer
import app.fogwalk.geo.Grid
import org.json.JSONArray
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/**
 * Screenshot data for `-Pdemo` builds: three weeks of walks along real streets (assets/demo_walks.json,
 * made from OpenStreetMap by tools/demo_walks.py), with caches, relics and quests to match.
 */
object DemoSeed {
    /** Where the demo walker stands. */
    var here: Pair<Double, Double> = 0.0 to 0.0
        private set

    suspend fun seedIfEmpty(context: Context, db: FogDatabase, settings: SettingsStore) {
        val json = runCatching { context.assets.open("demo_walks.json").use { it.readBytes().decodeToString() } }.getOrNull() ?: return
        val o = org.json.JSONObject(json)
        here = o.getDouble("lat") to o.getDouble("lon")
        val dao = db.dao()
        if (dao.cellCount() > 0) return
        val walks = o.getJSONArray("walks")
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val rnd = Random(42)
        val seen = HashSet<Long>()
        val days = HashMap<Long, Day>()
        // Spread the walks over the last three weeks, a couple of rest days in between, and today last.
        val dayOf = IntArray(walks.length()) { i -> walks.length() - 1 - i }.map { it.toLong() * 22 / walks.length() }
        for (i in 0 until walks.length()) {
            val line = walks.getJSONArray(i)
            val day = today.minusDays(dayOf[i]).toEpochDay()
            var start = LocalDate.ofEpochDay(day).atTime(8 + rnd.nextInt(11), rnd.nextInt(60)).atZone(zone).toInstant().toEpochMilli()
            // Today's walk is over by now, whatever the hour.
            if (day == today.toEpochDay()) start = minOf(start, System.currentTimeMillis() - 2 * 3_600_000L)
            val fresh = ArrayList<Cell>()
            var meters = 0.0
            var prev: Pair<Double, Double>? = null
            for (j in 0 until line.length()) {
                val p = line.getJSONArray(j)
                val pt = p.getDouble(0) to p.getDouble(1)
                val pts = ArrayList<Pair<Double, Double>>()
                prev?.let { a ->
                    val d = Grid.distance(a.first, a.second, pt.first, pt.second)
                    meters += d
                    val steps = (d / Explorer.FILL_STEP).toInt().coerceAtLeast(1)
                    for (k in 1..steps) pts += (a.first + (pt.first - a.first) * k / steps) to (a.second + (pt.second - a.second) * k / steps)
                } ?: pts.add(pt)
                pts.forEach { (lat, lon) -> Grid.around(lat, lon, Explorer.REVEAL_M) { if (seen.add(it)) fresh += Cell(it, start) } }
                prev = pt
            }
            dao.insertCells(fresh)
            val minutes = (meters / 75).toLong()
            val id = dao.insertWalk(Walk(start = start, end = start + minutes * 60_000, meters = meters, cells = fresh.size, lat = line.getJSONArray(0).getDouble(0), lon = line.getJSONArray(0).getDouble(1)))
            dao.insertWaypoints(List(line.length()) { j ->
                val p = line.getJSONArray(j)
                Waypoint(walk = id, at = start + minutes * 60_000 * j / line.length(), lat = p.getDouble(0), lon = p.getDouble(1))
            })
            val d = days[day] ?: Day(day)
            days[day] = d.copy(cells = d.cells + fresh.size, meters = d.meters + meters, beacon = d.beacon || rnd.nextInt(3) == 0)
        }

        // Caches opened along the way, with a good spread of relics.
        val relicPlan = listOf(
            "compass", "boots", "lantern", "staff", "flask", "rope", "torn_map", "sea_chart", "city_plan", "treasure_map",
            "watch", "spyglass", "hourglass", "moonstone", "amber", "pearl", "geode", "dragon_scale", "phoenix_feather", "comet_tail",
        )
        val dayKeys = days.keys.sorted()
        relicPlan.forEachIndexed { i, relic ->
            val r = app.fogwalk.domain.Relics.byId(relic)!!
            val day = dayKeys[i % dayKeys.size]
            val at = LocalDate.ofEpochDay(day).atTime(12, i).atZone(zone).toInstant().toEpochMilli()
            dao.insertFind(
                Find("c:${Caches.week(day)}:demo:$i", at, r.rarity.ordinal, relic, false, r.rarity.coins + 10, r.rarity.xp, here.first, here.second, seen = true)
            )
            days[day] = days.getValue(day).let { it.copy(caches = it.caches + 1, rare = it.rare + if (r.rarity.ordinal > 0) 1 else 0) }
        }
        // Today's walk mostly retraced old streets; give the screenshot a livelier day.
        days[today.toEpochDay()]?.let { days[it.day] = it.copy(cells = maxOf(it.cells, 164)) }
        days.values.forEach { dao.upsertDay(it) }
        // Claimed quests on the days out, and the beacons reached.
        for (day in dayKeys) {
            val at = LocalDate.ofEpochDay(day).atTime(20, 0).atZone(zone).toInstant().toEpochMilli()
            Quests.daily(day, 5).take(if (day == today.toEpochDay()) 1 else 2).forEach { dao.grant(Entry(it.ref, at, it.coins, it.xp)) }
            if (days.getValue(day).beacon) dao.grant(Entry("q:$day:2", at, 60, 120))
        }
        val xp = Wallet.xp(seen.size, dao.finds(), dao.ledger())
        val level = Levels.level(xp)
        for (l in 2..level) dao.grant(Entry("lvl:$l", System.currentTimeMillis() - 86_400_000, Levels.reward(l), 0))
        dao.grant(Entry("buy:style:parchment:0", System.currentTimeMillis() - 86_400_000, -200, 0))
        settings.update {
            it.copy(
                onboarded = true, storySeen = true, levelSeen = level, lastLat = here.first, lastLon = here.second,
                owned = it.owned + "parchment", shields = 1,
                seenBadges = app.fogwalk.domain.Badges.all.map { b -> b.id }.toSet() + app.fogwalk.domain.Relics.sets.map { s -> "set:$s" } +
                    app.fogwalk.domain.Relics.sets.flatMap { s -> (1..app.fogwalk.domain.Relics.MAX_STARS).map { n -> app.fogwalk.domain.Relics.starRef(s, n) } } +
                    (0 until app.fogwalk.domain.Arms.COUNT).map { a -> app.fogwalk.domain.Arms.ref(a) },
            )
        }
    }

    /** Something of every kind to walk toward, so the map's strip shows them all: a treasure, a rumour, a race and altars. */
    suspend fun ventures(db: FogDatabase, settings: SettingsStore, fog: app.fogwalk.domain.FogStore) {
        if (here.first == 0.0) return
        val (lat, lon) = here
        val dao = db.dao()
        val week = Caches.week(LocalDate.now().toEpochDay())
        val opened = dao.findKeys("c:$week:").toSet()
        val rumor = app.fogwalk.domain.Rumors.hear(lat, lon, week, opened)
        val raced = dao.walks().maxByOrNull { it.meters }?.id
        // Monuments on the two lands charted furthest, a tower on the first; given, not bought, so the purse stays.
        if (app.fogwalk.domain.Monuments.levels(dao.ledger()).isEmpty()) {
            val (keys, counts) = fog.sectors()
            val best = keys.indices.sortedByDescending { counts[it] }.map { keys[it] }
                .filter { fog.sectorShare(it) >= app.fogwalk.domain.Sectors.CHARTED }.take(2)
            val at = System.currentTimeMillis() - 3_600_000
            best.forEachIndexed { i, sector ->
                for (l in 1..(if (i == 0) 6 else 2)) dao.grant(Entry("buy:${app.fogwalk.domain.Monuments.item(sector, l)}:${at + l}", at + l, 0, 0))
            }
            // The tower stands a little off its land's heart, with words on it; the other waits at the heart to be moved (#78).
            best.firstOrNull()?.let { sector ->
                val (la, lo) = app.fogwalk.domain.Monuments.spot(sector, null)
                settings.update { it.copy(sites = it.sites + (sector to app.fogwalk.domain.Monuments.Site(la + 0.0012, lo - 0.0015, "Here my road began"))) }
            }
        }
        // Shards for the workshop, given once.
        dao.grant(Entry(app.fogwalk.domain.Shards.tag("demo:shards", 60), System.currentTimeMillis() - 3_600_000, 0, 0))
        // The fox walks the demo's map.
        val fox = app.fogwalk.domain.Companions.key("fox")
        settings.update {
            it.copy(
                treasure = it.treasure ?: app.fogwalk.domain.Treasures.place(System.currentTimeMillis(), 0, lat, lon) { a, b -> fog.exploredAround(a, b, 120.0) },
                rumor = it.rumor?.takeIf { r -> r.week == week } ?: rumor,
                race = it.race ?: raced?.let { w -> app.fogwalk.domain.Race(w, 0, 0) },
                // A short expedition under way, its first camp behind.
                expedition = it.expedition ?: app.fogwalk.domain.Expeditions.plan(System.currentTimeMillis(), 0, lat, lon, LocalDate.now().toEpochDay()) { a, b ->
                    fog.exploredAround(a, b, 300.0)
                }.let { x -> x.copy(reached = 1) },
                altars = maxOf(it.altars, 2),
                // Three altars standing a short walk off, ready to close, so the map shows the ring and its button (#80, #83).
                ring = it.ring.ifEmpty {
                    val k = 1 / kotlin.math.cos(Math.toRadians(lat))
                    listOf(lat + 0.0016 to lon + 0.0004 * k, lat + 0.0006 to lon + 0.0024 * k, lat - 0.0002 to lon + 0.0006 * k)
                },
                owned = it.owned + fox,
                companion = if (fox in it.owned) it.companion else "fox",
            )
        }
    }
}
