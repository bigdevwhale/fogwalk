package app.fogwalk

import app.fogwalk.content.ContentEn
import app.fogwalk.content.ContentRu
import app.fogwalk.data.Day
import app.fogwalk.domain.Altars
import app.fogwalk.domain.Arms
import app.fogwalk.domain.Beacons
import app.fogwalk.domain.ShrineDay
import app.fogwalk.domain.ShrineKind
import app.fogwalk.domain.Badges
import app.fogwalk.domain.Caches
import app.fogwalk.domain.FogStore
import app.fogwalk.domain.Levels
import app.fogwalk.domain.Monuments
import app.fogwalk.domain.Quests
import app.fogwalk.domain.Relics
import app.fogwalk.domain.Seasons
import app.fogwalk.domain.Streaks
import app.fogwalk.domain.Oaths
import app.fogwalk.domain.OathGoal
import app.fogwalk.domain.Races
import app.fogwalk.domain.Rarity
import app.fogwalk.domain.Treasures
import app.fogwalk.domain.pickRelic
import app.fogwalk.explore.Fix
import app.fogwalk.explore.Track
import app.fogwalk.geo.Grid
import app.fogwalk.geo.LongIntMap
import app.fogwalk.geo.LongSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FogwalkTest {
    @Test
    fun gridRoundTrips() {
        val k = Grid.cell(55.7558, 37.6173)
        assertEquals(55.7558, Grid.centerLat(k), 0.001)
        assertEquals(37.6173, Grid.centerLon(k), 0.001)
        // Base cells are about 22 m across in Moscow.
        assertEquals(21.6, Grid.cellMeters(55.75), 0.5)
        assertEquals(Grid.key(Grid.x(k) shr 6, Grid.y(k) shr 6), Grid.sector(k))
    }

    @Test
    fun revealCircleCoversTheRadius() {
        var n = 0
        Grid.around(55.75, 37.6, 40.0) { n++ }
        // π·40² / 21.6² ≈ 10.8 cells.
        assertTrue(n in 8..14)
    }

    @Test
    fun distanceAndOffsetAgree() {
        val (lat, lon) = Grid.offset(55.75, 37.6, 1000.0, 90.0)
        assertEquals(1000.0, Grid.distance(55.75, 37.6, lat, lon), 1.0)
        assertEquals(90.0, Grid.bearing(55.75, 37.6, lat, lon), 0.5)
    }

    @Test
    fun longSetBehavesLikeASet() {
        val s = LongSet(4)
        val ref = HashSet<Long>()
        val rnd = Random(1)
        repeat(20_000) {
            val v = rnd.nextLong(5000) shl 32 or rnd.nextLong(5000)
            assertEquals(ref.add(v), s.add(v))
        }
        assertEquals(ref.size, s.size)
        ref.forEach { assertTrue(it in s) }
        val m = LongIntMap()
        m.increment(7)
        m.increment(7)
        assertEquals(2, m[7])
        assertEquals(0, m[8])
    }

    @Test
    fun fogCountsCoarserLevels() {
        val fog = FogStore()
        Grid.around(55.75, 37.6, 40.0) { fog.add(it) }
        val k = Grid.cell(55.75, 37.6)
        assertEquals(fog.size, fog.count(Grid.sector(k), Grid.SECTOR_Z))
        assertFalse(fog.add(k))
        assertTrue(fog.areaM2 > 4000)
    }

    @Test
    fun cachesAreStableWithinAWeekAndChangeAcrossWeeks() {
        val a = Caches.inTile(39_000, 20_000, 2900)
        assertEquals(a, Caches.inTile(39_000, 20_000, 2900))
        val total = (0 until 50).sumOf { Caches.inTile(39_000 + it, 20_000, 2900).size }
        assertTrue(total in 40..90)
        val weeks = (0 until 10).map { Caches.inTile(39_000, 20_000, 2900L + it) }
        assertTrue(weeks.toSet().size > 3)
        assertEquals(Caches.week(LocalDays.MONDAY), Caches.week(LocalDays.MONDAY + 6))
        assertNotEquals(Caches.week(LocalDays.MONDAY), Caches.week(LocalDays.MONDAY + 7))
    }

    @Test
    fun levelsAreMonotonic() {
        assertEquals(1, Levels.level(0))
        assertEquals(2, Levels.level(120))
        var prev = 0
        for (l in 1..60) {
            assertTrue(Levels.start(l + 1) - Levels.start(l) == Levels.need(l))
            assertTrue(Levels.start(l) >= prev)
            prev = Levels.start(l)
        }
    }

    @Test
    fun streakCountsBackFromToday() {
        val today = 20_000L
        val days = listOf(Day(today - 3, cells = 40), Day(today - 2, meters = 1500.0), Day(today - 1, beacon = true))
        val s = Streaks.of(days, emptySet(), today)
        assertEquals(3, s.current)
        assertFalse(s.todayDone)
        // One missed day, one shield: covered.
        val gap = listOf(Day(today - 3, cells = 40), Day(today - 2, cells = 40))
        assertEquals(listOf(today - 1), Streaks.toShield(gap, emptySet(), 1, today))
        assertEquals(emptyList<Long>(), Streaks.toShield(gap, emptySet(), 0, today))
    }

    @Test
    fun questsAreFixedForTheDay() {
        assertEquals(Quests.daily(20_000, 5), Quests.daily(20_000, 5))
        assertEquals(3, Quests.daily(20_000, 5).size)
        assertEquals(144, Relics.all.size)
    }

    @Test
    fun everyDeedHasWordsInBothLanguages() {
        assertTrue(Badges.all.size >= 200)
        assertEquals(Badges.all.size, Badges.all.map { it.id }.toSet().size)
        for (c in listOf(ContentEn, ContentRu)) {
            Badges.all.forEach { b ->
                assertNotEquals(b.id, c.badgeTitle(b.id))
                assertTrue(b.id, c.badgeText(b).isNotBlank())
            }
            Badges.groups.forEach { assertTrue(c.groupName(it.id).isNotBlank()) }
            Relics.all.forEach { assertNotEquals(it.id, c.relicName(it.id)) }
            assertEquals(Relics.sets.size, Relics.sets.map { c.setName(it) }.toSet().size)
            assertEquals(Arms.COUNT, (0 until Arms.COUNT).map { c.armName(it) }.toSet().size)
        }
        // Russian land names agree in gender: no masculine ending before a feminine noun.
        assertFalse((0L until 500L).map { ContentRu.sectorName(it * 7919) }.any { it.endsWith("ый Роща") || it.endsWith("ий Лощина") })
    }

    private object LocalDays {
        /** 2026-10-12, a Monday. */
        const val MONDAY = 20_738L
    }

    /** A walk east from Moscow's centre: [seconds] fixes at [speed] m/s with GPS-like noise. */
    private fun noisyWalk(seconds: Int, speed: Double, sigma: Double, spikes: Boolean, network: Boolean, doppler: Boolean): List<Fix> {
        val rnd = java.util.Random(7)
        val lat0 = 55.75
        val lon0 = 37.6
        val mLon = 111_320.0 * Math.cos(Math.toRadians(lat0))
        // GPS error drifts rather than jumping: a slowly wandering offset plus a little white noise.
        var ex = 0.0
        var ey = 0.0
        val out = ArrayList<Fix>()
        for (t in 0 until seconds) {
            ex = ex * 0.9 + rnd.nextGaussian() * sigma * 0.45
            ey = ey * 0.9 + rnd.nextGaussian() * sigma * 0.45
            var x = speed * t + ex + rnd.nextGaussian() * 2
            var y = ey + rnd.nextGaussian() * 2
            if (spikes && t % 37 == 0 && t > 0) { x += 70; y -= 50 }
            val time = 1_000_000L + t * 1000L
            out += Fix(lat0 + y / 111_320.0, lon0 + x / mLon, (sigma * 1.5).toFloat(), time, speed = if (doppler) speed.toFloat() else null)
            if (network && t % 5 == 2) {
                out += Fix(lat0 + (y + 35) / 111_320.0, lon0 + (x - 30) / mLon, 30f, time + 1, gps = false)
            }
        }
        return out
    }

    /** Indoors: the error wanders far and slowly, and the satellites still claim a walking speed. */
    private fun indoorDrift(seconds: Int): List<Fix> {
        val rnd = java.util.Random(11)
        return noisyWalk(seconds, 0.0, 15.0, spikes = false, network = true, doppler = true).map {
            if (it.gps) it.copy(accuracy = 20f, speed = 0.5f + rnd.nextFloat()) else it
        }
    }

    /** [stepsEvery] seconds between pedometer readings, or null when the pedometer doesn't listen. */
    private fun run(fixes: List<Fix>, stepsEvery: Int? = null): Triple<Double, Int, Int> {
        val track = Track()
        var meters = 0.0
        var fast = 0
        var steps = 0
        // The pedometer proved itself awake before the first fix, longer ago than a pause between steps.
        if (stepsEvery != null) track.stepped(fixes.first().time - Track.STEP_SILENCE_MS - 1)
        for (f in fixes) {
            if (stepsEvery != null && (f.time / 1000) % stepsEvery == 0L) track.stepped(f.time)
            val s = track.add(f) ?: continue
            meters += s.meters
            if (s.fast) fast++
            if (s.from != null) steps++
        }
        return Triple(meters, fast, steps)
    }

    @Test
    fun noisyWalkCountsTheRealDistance() {
        // 1.4 m/s for 12 minutes: about 1 km.
        for (doppler in listOf(true, false)) {
            val (meters, fast, _) = run(noisyWalk(720, 1.4, 8.0, spikes = true, network = true, doppler = doppler))
            assertTrue("walked $meters m (doppler=$doppler)", meters in 850.0..1150.0)
            assertEquals("never too fast (doppler=$doppler)", 0, fast)
        }
    }

    @Test
    fun standingStillAddsAlmostNothing() {
        // Satellite fixes carry their own speed; without it a slow drift can't be told from a stroll.
        val (meters, fast, _) = run(noisyWalk(900, 0.0, 10.0, spikes = true, network = true, doppler = true))
        assertTrue("drifted $meters m", meters < 60)
        assertEquals(0, fast)
    }

    @Test
    fun theSilentPedometerKeepsTheWalkerHome() {
        val drift = indoorDrift(3600)
        // Without the pedometer an hour on the sofa wanders off (the bug from issue #20).
        val (alone, _, _) = run(drift)
        assertTrue("drifted only $alone m without the pedometer", alone > 200)
        val (meters, fast, _) = run(drift, stepsEvery = Int.MAX_VALUE)
        assertEquals("drifted $meters m with a silent pedometer", 0.0, meters, 0.0)
        assertEquals(0, fast)
    }

    @Test
    fun aHeardWalkCountsAsBefore() {
        val walk = noisyWalk(720, 1.4, 8.0, spikes = true, network = true, doppler = true)
        val (meters, _, _) = run(walk, stepsEvery = 5)
        assertEquals(run(walk).first, meters, 0.01)
    }

    @Test
    fun aRideWithoutStepsStillCounts() {
        val ride = noisyWalk(600, 4.0, 4.0, spikes = false, network = false, doppler = true)
        val (meters, fast, _) = run(ride, stepsEvery = Int.MAX_VALUE)
        assertTrue("rode $meters m", meters in 2000.0..2800.0)
        assertEquals(0, fast)
    }

    @Test
    fun aCarIsTooFast() {
        for (doppler in listOf(true, false)) {
            val (meters, fast, _) = run(noisyWalk(120, 14.0, 5.0, spikes = false, network = false, doppler = doppler))
            assertTrue("fast fixes $fast (doppler=$doppler)", fast > 60)
            assertTrue("counted $meters m in a car", meters < 150)
        }
    }

    @Test
    fun aGlitchThatClaimsAStrollRevealsNothing() {
        // #53: a jammed receiver's fixes race off at 20 m/s while its Doppler says walking pace.
        val glitch = noisyWalk(120, 20.0, 4.0, spikes = false, network = false, doppler = true).map { it.copy(speed = 1.3f) }
        val (meters, _, _) = run(glitch)
        assertTrue("counted $meters m of a glitch", meters < 60)
        // Slower, under a car's speed, but faster than anyone runs while the pedometer hears steps.
        val drift = noisyWalk(180, 6.5, 4.0, spikes = false, network = false, doppler = false)
        val (heard, _, _) = run(drift, stepsEvery = 2)
        assertTrue("counted $heard m of a drift on foot", heard < 60)
    }

    @Test
    fun theMistComesBackOverWhatIsTakenAway() {
        val fog = app.fogwalk.domain.FogStore()
        val keys = LongArray(400) { Grid.cell(55.75 + it * 0.0002, 37.6) }
        keys.forEach { fog.add(it) }
        val sector = Grid.sector(keys[0])
        val before = fog.count(sector, Grid.SECTOR_Z)
        val area = fog.areaM2
        val gone = keys.copyOfRange(100, 300)
        fog.removeAll(gone)
        assertEquals(keys.toSet().size - gone.toSet().size, fog.size)
        gone.forEach { assertTrue(it !in fog) }
        assertTrue(keys[0] in fog && keys[399] in fog)
        assertTrue(fog.areaM2 < area)
        assertTrue(fog.count(sector, Grid.SECTOR_Z) <= before)
        // The rebuilt store still takes new cells.
        assertTrue(fog.add(gone[0]))
    }

    @Test
    fun goldHasPlacesToGo() {
        // #51: altars, dearer with each one in a week, three at most.
        assertEquals(listOf(1500, 3000, 6000, null), (0..3).map { app.fogwalk.domain.Shop.altarPrice(it) })
        // #46: the scroll doubles with each reading in a day.
        assertEquals(listOf(25, 50, 100, 200), (0..3).map { app.fogwalk.domain.Shop.rerollPrice(it) })
        // #46: the hook as gear throws farther, and more often from its second and fourth level.
        val hook = app.fogwalk.domain.Hook
        assertEquals(listOf(1, 1, 2, 2, 3, 3), (0..5).map { hook.throws(mapOf("hook" to it)) })
        assertEquals(120.0, hook.range(emptyMap()), 0.0)
        assertEquals(270.0, hook.range(mapOf("hook" to 5)), 0.0)
        // #50: monuments double with each level and are counted per land from the ledger.
        val m = app.fogwalk.domain.Monuments
        assertEquals(listOf(1000, 2000, 4000, 8000), (0..3).map { m.price(it) })
        val ledger = listOf(
            app.fogwalk.data.Entry("buy:${m.item(42, 1)}:1", 1, -1000), app.fogwalk.data.Entry("buy:${m.item(42, 2)}:2", 2, -2000),
            app.fogwalk.data.Entry("buy:${m.item(7, 1)}:3", 3, -1000), app.fogwalk.data.Entry("buy:altar:1:4", 4, -1500),
        )
        assertEquals(mapOf(42L to 2, 7L to 1), m.levels(ledger))
        assertEquals(listOf(1, 2, 2, 3, 3, 3, 4), (1..7).map { m.tier(it) })
        // Every companion but the token has its figure.
        app.fogwalk.domain.Companions.all.filter { it.price > 0 }.forEach { assertTrue(it.id, "companion_${it.id}" in app.fogwalk.ui.map.Sprites.ids) }
    }

    @Test
    fun aRunWithStepsStillCounts() {
        val (meters, fast, _) = run(noisyWalk(600, 3.5, 6.0, spikes = true, network = false, doppler = true), stepsEvery = 2)
        assertTrue("ran $meters m", meters in 1800.0..2400.0)
        assertEquals(0, fast)
    }

    @Test
    fun oathsAreSizedToTheWeekAndCountOnlyAfterTheVow() {
        val monday = 20_374L // a Monday: weeks start where (day + 3) % 7 == 0
        assertEquals(0, Math.floorMod(monday + 3, 7L).toInt())
        val days = (1..28).map { Day(monday - it, cells = 100, meters = 2000.0, caches = 1, beacon = it % 3 == 0) }
        val offers = Oaths.offers(monday, days)
        assertEquals(3, offers.size)
        assertEquals(3, offers.map { it.goal }.toSet().size)
        assertTrue(offers.all { it.target > 0 })
        // Thursday offers ask for less than Monday's on the same goal.
        val thursday = Oaths.offers(monday + 3, days)
        val m = offers.first { it.goal == OathGoal.METERS || it.goal == OathGoal.CELLS }
        val t = thursday.firstOrNull { it.goal == m.goal }
        if (t != null && t.level == m.level) assertTrue(t.target < m.target)

        val o = offers.first().copy(goal = OathGoal.METERS, target = 5000, stake = 250, day = monday + 1, base = 1500.0)
        val week = listOf(Day(monday + 1, meters = 3000.0), Day(monday + 2, meters = 2000.0), Day(monday + 8, meters = 9000.0), Day(monday, meters = 9000.0))
        // 3000 − 1500 already walked when sworn + 2000; the next week and the day before don't count.
        assertEquals(3500.0, Oaths.progress(o, week), 0.01)
        assertFalse(Oaths.kept(o, week))
        assertTrue(Oaths.kept(o, week + Day(monday + 6, meters = 1500.0)))
    }

    @Test
    fun biggerStakesBuyRarerRelics() {
        assertEquals(Rarity.COMMON, Oaths.rarity(100, 0))
        assertEquals(Rarity.RARE, Oaths.rarity(250, 0))
        assertEquals(Rarity.EPIC, Oaths.rarity(1000, 1))
        assertEquals(Rarity.LEGENDARY, Oaths.rarity(1000, 2))
        assertEquals(Rarity.LEGENDARY, Oaths.rarity(2000, 2))
    }

    @Test
    fun rewardRelicsPreferMissingOnes() {
        val epic = Relics.pool(Rarity.EPIC, setOf("autumn"))
        val owned = epic.dropLast(1).map { it.id }.toSet()
        repeat(20) { seed ->
            val (r, dup) = pickRelic(Rarity.EPIC, owned, seed.toLong(), setOf("autumn"))
            assertEquals(epic.last().id, r.id)
            assertFalse(dup)
        }
        assertTrue(pickRelic(Rarity.EPIC, epic.map { it.id }.toSet(), 1, setOf("autumn")).second)
    }

    @Test
    fun seasonalRelicsTurnUpOnlyInTheirSeason() {
        // 2026-10-26 is autumn up north and spring down south.
        val day = java.time.LocalDate.of(2026, 10, 26).toEpochDay()
        assertEquals("autumn", Seasons.of(day, 55.7))
        assertEquals("spring", Seasons.of(day, -33.9))
        assertEquals(java.time.LocalDate.of(2026, 12, 1).toEpochDay(), Seasons.nextStart(day))
        assertEquals(java.time.LocalDate.of(2027, 3, 1).toEpochDay(), Seasons.nextStart(java.time.LocalDate.of(2026, 12, 31).toEpochDay()))
        assertEquals(day, Seasons.startOf("autumn", day))
        assertEquals(java.time.LocalDate.of(2027, 6, 1).toEpochDay(), Seasons.startOf("summer", day))
        val pool = Rarity.entries.flatMap { Relics.pool(it, setOf("autumn")) }
        assertTrue(pool.none { Relics.isSeasonal(it.set) && it.set != "autumn" })
        assertEquals(48 + 6, pool.size)
        // Each seasonal set mixes qualities up to a legendary.
        Relics.seasonal.forEach { s -> assertEquals(Rarity.LEGENDARY, Relics.inSet(s).maxOf { it.rarity }) }
        // A chest opened in winter never gives an autumn relic.
        repeat(300) { i ->
            val cache = app.fogwalk.domain.Cache("c:1:$i:0:0", 55.7, 37.6, Rarity.LEGENDARY)
            val r = Caches.open(cache, emptySet(), setOf("winter")).relic
            assertTrue(r == null || r.set != "autumn")
        }
    }

    @Test
    fun monthsSetsTurnUpOnlyInTheirMonthAndMoreOften() {
        val day = java.time.LocalDate.of(2026, 12, 11).toEpochDay()
        assertEquals("dec", app.fogwalk.domain.Months.of(day))
        assertEquals(setOf("winter", "dec"), Relics.openOn(day, 55.7))
        assertEquals(setOf("summer", "dec"), Relics.openOn(day, -33.9))
        assertEquals(java.time.LocalDate.of(2026, 12, 31).toEpochDay(), app.fogwalk.domain.Months.lastDay(day))
        assertEquals(day, app.fogwalk.domain.Months.startOf("dec", day))
        assertEquals(java.time.LocalDate.of(2027, 1, 1).toEpochDay(), app.fogwalk.domain.Months.startOf("jan", day))
        assertEquals(java.time.LocalDate.of(2027, 11, 1).toEpochDay(), app.fogwalk.domain.Months.startOf("nov", day))
        // Each month's set: six relics, two common, two rare, an epic and a legendary.
        Relics.monthly.forEach { m ->
            assertEquals(listOf(Rarity.COMMON, Rarity.COMMON, Rarity.RARE, Rarity.RARE, Rarity.EPIC, Rarity.LEGENDARY), Relics.inSet(m).map { it.rarity })
        }
        val pool = Relics.pool(Rarity.LEGENDARY, setOf("winter", "dec"))
        assertTrue(pool.none { Relics.isMonthly(it.set) && it.set != "dec" })
        assertEquals(Relics.MONTH_WEIGHT, pool.count { it.id == "tree_star" })
        assertEquals(1, pool.count { it.id == "winter_crown" })
        // A chest opened in December never gives a January relic.
        repeat(300) { i ->
            val cache = app.fogwalk.domain.Cache("c:1:$i:0:0", 55.7, 37.6, Rarity.EPIC)
            val r = Caches.open(cache, emptySet(), setOf("winter", "dec")).relic
            assertTrue(r == null || r.set != "jan")
        }
    }

    @Test
    fun chestsSometimesHoldAThingFromTheWorkshop() {
        val gifts = (0 until 4000).map { i -> Caches.gift(app.fogwalk.domain.Cache("c:9:$i:0:0", 0.0, 0.0, Rarity.LEGENDARY)) }
        val share = gifts.count { it != null } / 4000.0
        assertTrue(share in 0.10..0.20)
        assertEquals(setOf("key", "compass", "star"), gifts.filterNotNull().toSet())
        // The same chest always holds the same, and its loot says so.
        val c = app.fogwalk.domain.Cache("c:9:1:0:0", 0.0, 0.0, Rarity.RARE)
        assertEquals(Caches.gift(c), Caches.open(c, emptySet(), setOf("winter", "dec")).item)
    }

    @Test
    fun copiesRaiseStarsAndSetsPayPerStar() {
        assertEquals(0, Relics.stars(1))
        assertEquals(1, Relics.stars(2))
        assertEquals(2, Relics.stars(7))
        assertEquals(5, Relics.stars(32))
        assertEquals(5, Relics.stars(1000))
        assertEquals(1, Relics.toNextStar(7))
        assertEquals(0, Relics.toNextStar(40))
        val copies = Relics.inSet("wayfarer").associate { it.id to 4 } + ("compass" to 9)
        assertEquals(2, Relics.setStars("wayfarer", copies))
        assertEquals(0, Relics.setStars("maps", copies))
        assertTrue(Relics.starReward("stars", 5).first > Relics.starReward("stars", 1).first)
        assertEquals(mapOf("a" to 2, "b" to 1), Relics.copies(listOf("a", "", "b", "a")))
    }

    @Test
    fun everyLandBearsArmsAndTheyAreSpreadOut() {
        val counts = IntArray(Arms.COUNT)
        for (i in 0 until 24_000L) counts[Arms.of(i * 7919 + 12345)]++
        // Roughly a thousand each.
        assertTrue(counts.joinToString(), counts.all { it in 800..1200 })
        assertEquals(Arms.of(424242), Arms.of(424242))
        val charted = Arms.raised(longArrayOf(1, 2, 3), intArrayOf(Grid.SECTOR_CELLS, 0, Grid.SECTOR_CELLS / 4))
        assertEquals(setOf(Arms.of(1), Arms.of(3)), charted)
    }

    @Test
    fun treasureLiesInsideItsCircleAtTheRightDistance() {
        for (tier in Treasures.tiers.indices) {
            val t = Treasures.tiers[tier]
            repeat(30) { n ->
                val map = Treasures.place(1_000_000L + n * 7919, tier, 55.75, 37.6) { _, _ -> 0 }
                val d = Grid.distance(55.75, 37.6, map.lat, map.lon)
                assertTrue("tier $tier at $d m", d in t.minM - 1..t.maxM + 1)
                assertTrue(Grid.distance(map.lat, map.lon, map.cLat, map.cLon) <= map.radius)
            }
        }
        assertEquals(0, Treasures.warmth(20.0))
        assertEquals(3, Treasures.warmth(400.0))
    }

    @Test
    fun aRaceFollowsTheRouteAndTheShadowKeepsTheOldPace() {
        // A straight route east, a point every 10 m, walked at 1 m/s.
        val route = (0..50).map { i -> Grid.offset(55.75, 37.6, i * 10.0, 90.0) }
        val along = Races.along(route)
        assertEquals(500.0, along.last(), 1.0)
        val times = LongArray(route.size) { it * 10_000L }
        assertEquals(250.0, Races.shadow(times, along, 250_000), 1.0)
        assertEquals(500.0, Races.shadow(times, along, 9_999_999), 0.01)

        // Walking the first 103 m passes every point up to 30 m beyond.
        val walked = (0..10).map { i -> Grid.offset(55.75, 37.6, i * 10.0 + 3, 90.0) }
        assertEquals(13, Races.advance(route, 0, walked))
        // Jumping straight to the finish from the start doesn't count.
        assertEquals(0, Races.advance(route, 0, listOf(route.last())))
    }

    @Test
    fun aRaceRouteDropsGpsLeaps() {
        // A walk east at 1 m/s, a point every 10 s, with two leaps of 400 m lasting a few seconds each.
        data class P(val lat: Double, val lon: Double, val at: Long)
        val walk = (0..20).map { i -> Grid.offset(55.75, 37.6, i * 10.0, 90.0).let { P(it.first, it.second, i * 10_000L) } }
        val leap1 = Grid.offset(55.75, 37.6, 400.0, 0.0).let { P(it.first, it.second, 55_000L) }
        val leap2 = Grid.offset(55.75, 37.6, 400.0, 180.0).let { P(it.first, it.second, 125_000L) }
        val raw = (walk + leap1 + leap2).sortedBy { it.at }
        val clean = Races.clean(raw, { it.lat }, { it.lon }, { it.at })
        assertEquals(walk, clean)
        // A pause with the GPS lost keeps the far point: 300 m in five minutes is a walk.
        val far = Grid.offset(55.75, 37.6, 500.0, 90.0).let { P(it.first, it.second, 500_000L) }
        assertEquals(far, Races.clean(walk + far, { it.lat }, { it.lon }, { it.at }).last())
    }

    @Test
    fun threeShrinesStandApart() {
        val (lat, lon) = 55.75 to 37.62
        val shrines = Beacons.place(20_000, 0, lat, lon, 5) { _, _ -> 0 }
        assertEquals(ShrineKind.entries.toSet(), shrines.map { it.kind }.toSet())
        shrines.forEach { assertTrue(Grid.distance(lat, lon, it.lat, it.lon) in 590.0..1100.0) }
        // Each in its own third of the compass, so they lie well apart.
        for (i in shrines.indices) for (j in i + 1 until shrines.size) {
            assertTrue(Grid.distance(shrines[i].lat, shrines[i].lon, shrines[j].lat, shrines[j].lon) > 300)
        }
        val day = ShrineDay(20_000, shrines, ShrineKind.GROVE)
        assertEquals(day, ShrineDay.decode(day.encode()))
        assertEquals(day.copy(chosen = null), ShrineDay.decode(day.copy(chosen = null).encode()))
        assertEquals(ShrineKind.GROVE, day.target(lat, lon)?.kind)
    }

    @Test
    fun altarRingLiftsTheMistInside() {
        val (lat, lon) = 55.75 to 37.62
        val ring = listOf(Grid.offset(lat, lon, 100.0, 0.0), Grid.offset(lat, lon, 100.0, 120.0), Grid.offset(lat, lon, 100.0, 240.0))
        assertTrue(Altars.canClose(ring))
        assertFalse(Altars.canClose(ring.take(2)))
        val cells = HashSet<Long>()
        Altars.inside(ring) { cells += it }
        // A triangle in a 100 m circle covers about 13 000 m², some 28 cells of 22 m.
        assertTrue(cells.size in 20..36)
        assertTrue(Grid.cell(lat, lon) in cells)
        assertFalse(Grid.cell(Grid.offset(lat, lon, 150.0, 0.0).first, lon) in cells)
        assertEquals(ring, Altars.decode(Altars.encode(ring)))
        val far = ring + Grid.offset(lat, lon, 900.0, 300.0)
        assertFalse(Altars.canClose(far))
    }
    @Test
    fun dotHoldsWithoutGoodGps() {
        val lat = 55.75; val lon = 37.62
        val here = Fix(lat, lon, 20f, 1_000_000L, gps = false)
        val (fLat, fLon) = Grid.offset(lat, lon, 400.0, 90.0)
        // A worse fix far away within seconds: the dot stays (#35).
        assertFalse(app.fogwalk.explore.Dot.moves(here, Fix(fLat, fLon, 150f, here.time + 2_000)))
        // A worse one inside the shown circle, a better one anywhere, or anything once the shown one is stale: it moves.
        val (nLat, nLon) = Grid.offset(lat, lon, 10.0, 90.0)
        assertTrue(app.fogwalk.explore.Dot.moves(here, Fix(nLat, nLon, 60f, here.time + 2_000)))
        assertTrue(app.fogwalk.explore.Dot.moves(here, Fix(fLat, fLon, 12f, here.time + 2_000)))
        assertTrue(app.fogwalk.explore.Dot.moves(here, Fix(fLat, fLon, 150f, here.time + 16_000)))
        assertTrue(app.fogwalk.explore.Dot.moves(null, here))
    }
    @Test
    fun knownStreetsKeepTheStreak() {
        assertTrue(Streaks.active(Day(day = 10, cells = 0, meters = 0.0, caches = 0, rare = 0, beacon = false, night = 0, dawn = 0, steps = 2500)))
        assertFalse(Streaks.active(Day(day = 10, cells = 0, meters = 0.0, caches = 0, rare = 0, beacon = false, night = 0, dawn = 0, steps = 500)))
    }

    @Test
    fun shrinesStepOntoPaths() {
        val lat = 55.9; val lon = 37.8
        // A footway 100 m east of the point, running north-south.
        val (wLat, wLon) = Grid.offset(lat, lon, 100.0, 90.0)
        val way = listOf((wLat - 0.002) to wLon, (wLat + 0.002) to wLon)
        val on = app.fogwalk.explore.Paths.snap(lat, lon, listOf(way))!!
        assertEquals(100.0, Grid.distance(lat, lon, on.first, on.second), 2.0)
        // Too far from any path: no place.
        assertEquals(null, app.fogwalk.explore.Paths.snap(lat, lon, listOf(way), maxM = 50.0))
        // The same day gives the same places as before, and every shrine lands on the path when it's near.
        val cands = Beacons.candidates(20_000, 0, lat, lon, 5)
        val placed = Beacons.place(20_000, 0, lat, lon, 5) { _, _ -> 0 }
        assertEquals(placed.map { it.kind }, cands.map { it.first })
        val near = cands.map { (_, cs) -> cs.first().let { (a, b) -> Grid.offset(a, b, 30.0, 0.0) } }.map { (a, b) -> listOf(a to b, (a + 0.001) to b) }
        val moved = Beacons.onPaths(placed, cands, near) { a, b, w -> app.fogwalk.explore.Paths.snap(a, b, w) }!!
        assertEquals(3, moved.size)
        assertEquals(null, Beacons.onPaths(placed, cands, emptyList()) { a, b, w -> app.fogwalk.explore.Paths.snap(a, b, w) })
        // A path by where a shrine stands keeps it there, a step onto the path, never another place of its kind.
        val by = placed.map { sh -> Grid.offset(sh.lat, sh.lon, 40.0, 90.0).let { (a, b) -> listOf((a - 0.001) to b, (a + 0.001) to b) } }
        val stepped = Beacons.onPaths(placed, cands, near + by) { a, b, w -> app.fogwalk.explore.Paths.snap(a, b, w) }!!
        placed.zip(stepped).forEach { (p, s) -> assertEquals(p.kind, s.kind); assertTrue(Grid.distance(p.lat, p.lon, s.lat, s.lon) < 60) }
    }

    @Test
    fun monumentSitesKeepTheirWordsAndPlace() {

        val sector = Grid.sector(Grid.cell(55.75, 37.62))
        val site = Monuments.Site(55.751, 37.621, "Здесь | начался путь")
        assertEquals(sector to site, Monuments.decode(Monuments.encode(sector, site)))
        assertEquals(sector to Monuments.Site(1.0, 2.0, ""), Monuments.decode("$sector|1.0|2.0"))
        assertEquals(null, Monuments.decode("junk"))
        // A monument from before sites stands at its land's heart, inside that land.
        val (lat, lon) = Monuments.spot(sector, null)
        assertEquals(sector, Grid.sector(Grid.cell(lat, lon)))
        assertEquals(site.lat to site.lon, Monuments.spot(sector, site))
        assertTrue(Monuments.pilgrimXp(1) < Monuments.pilgrimXp(5))
        // No ceiling, like the price (#85).
        assertTrue(Monuments.pilgrimXp(10) < Monuments.pilgrimXp(40))
    }

    @Test
    fun companionsAreNotMists() {
        val ids = Badges.groups.map { it.id }
        assertTrue("pal" in ids && "monument" in ids && "tower" in ids && "pilgrim" in ids)
    }

    @Test
    fun shrinesKeepAwayFromWhereTheyStood() {
        val (lat, lon) = 55.75 to 37.62
        val first = Beacons.place(20_000, 0, lat, lon, 5) { _, _ -> 0 }
        // The scroll read on the same spot puts every shrine at least AVOID_M from all of today's (#99).
        val avoid = first.map { it.lat to it.lon }
        val moved = Beacons.place(20_000, 1, lat, lon, 5, avoid) { _, _ -> 0 }
        moved.forEach { m -> avoid.forEach { assertTrue(Grid.distance(m.lat, m.lon, it.first, it.second) >= Beacons.AVOID_M) } }
        // With every candidate near an avoided spot, a shrine is still set.
        val cs = listOf(lat to lon, (lat + 0.0001) to lon)
        assertTrue(Beacons.choose(cs, listOf(lat to lon), 3) { _, _ -> 0 } in cs)
        // Not always the very least explored: the pick varies among the three least.
        val six = (0 until 6).map { (lat + it * 0.01) to lon }
        val picks = (0L until 40).map { Beacons.choose(six, emptyList(), it) { a, _ -> ((a - lat) * 100).toInt() } }.toSet()
        assertEquals(six.take(3).toSet(), picks)
    }

    @Test
    fun percentsRoundUpButNotOntoMarks() {
        assertEquals(100, app.fogwalk.domain.percentUp(1.0))
        assertEquals(100, app.fogwalk.domain.percentUp(0.994))
        assertEquals(43, app.fogwalk.domain.percentUp(0.421))
        assertEquals(24, app.fogwalk.domain.percentUp(0.243, app.fogwalk.domain.landMarks))
        assertEquals(25, app.fogwalk.domain.percentUp(0.25, app.fogwalk.domain.landMarks))
        assertEquals(26, app.fogwalk.domain.percentUp(0.2501, app.fogwalk.domain.landMarks))
        assertEquals(100, app.fogwalk.domain.percentUp(0.9901, app.fogwalk.domain.landMarks))
    }

    @Test
    fun monumentsPayExperienceAndMoveAfterWords() {
        assertEquals(500, Monuments.raiseXp(1))
        assertEquals(1000, Monuments.raiseXp(2))
        assertEquals(120, Monuments.pilgrimXp(10))
        assertEquals(170, Monuments.pilgrimXp(15))
        val ledger = listOf(app.fogwalk.data.Entry("buy:monument:42:1:100", 100, -1000, 0), app.fogwalk.data.Entry("buy:reroll:5", 5, -10, 0))
        assertEquals(listOf(42L to 1), Monuments.raised(ledger))
        // Words carved at the heart keep the free move (#93); a site of its own does not.
        val (la, lo) = Monuments.spot(42, null)
        assertTrue(Monuments.unsettled(42, null))
        assertTrue(Monuments.unsettled(42, Monuments.Site(la, lo, "hi")))
        assertFalse(Monuments.unsettled(42, Monuments.Site(la + 0.001, lo, "hi")))
    }
}
