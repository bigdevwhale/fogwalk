package app.fogwalk

import app.fogwalk.data.Backup
import app.fogwalk.data.Entry
import app.fogwalk.data.Find
import app.fogwalk.data.Settings
import app.fogwalk.domain.Caches
import app.fogwalk.domain.Expedition
import app.fogwalk.domain.Expeditions
import app.fogwalk.domain.Looks
import app.fogwalk.domain.Rarity
import app.fogwalk.domain.Shards
import app.fogwalk.domain.WeekEvent
import app.fogwalk.domain.WeekEvents
import app.fogwalk.domain.Workshop
import app.fogwalk.geo.Grid
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The workshop's shards, the weeks' events, expeditions and looks. */
class VenturesTest {
    private fun find(key: String, relic: String, duplicate: Boolean) = Find(key, 0, 0, relic, duplicate, 0, 0, 0.0, 0.0)

    @Test
    fun shardsComeFromCopiesAndTheLedger() {
        val finds = listOf(
            find("c:1", "compass", false),
            find("c:2", "compass", true),
            find("c:3", "dragon_scale", true),
            find("c:4", "", false),
        )
        val ledger = listOf(
            Entry(Workshop.craftRef("star", 5, 12), 5, -150, 0),
            Entry(Shards.tag("xs:9", 25), 9, 0, 0),
            Entry("q:1:0", 1, 30, 40),
        )
        // A common copy gives 1, an epic one 4; the expedition 25, the star took 12.
        assertEquals(1 + 4 + 25 - 12, Shards.of(finds, ledger))
        assertEquals(0, Shards.inRef("buy:style:mist:123"))
    }

    @Test
    fun eventsGoRoundFromTheFirstWeek() {
        val first = WeekEvents.START
        assertNull(WeekEvents.of(first - 1))
        assertEquals(WeekEvent.CLEAR_SKY, WeekEvents.of(first))
        assertEquals(WeekEvent.entries.map { it }, (0 until WeekEvent.entries.size).map { WeekEvents.of(first + it) })
        assertEquals(WeekEvent.CLEAR_SKY, WeekEvents.of(first + WeekEvent.entries.size))
        // Monday has the whole week ahead, Sunday its last day.
        val monday = LocalDate.of(2026, 11, 30).toEpochDay()
        assertEquals(7, WeekEvents.daysLeft(monday))
        assertEquals(1, WeekEvents.daysLeft(monday + 6))
        assertEquals(first, WeekEvents.weekOf("c:$first:1:2:0"))
        assertNull(WeekEvents.weekOf("t:123"))
    }

    @Test
    fun theStarfallBringsRarerChestsToTheSamePlaces() {
        val week = (WeekEvents.START until WeekEvents.START + 6).first { WeekEvents.of(it) == WeekEvent.STARFALL }
        var usual = 0
        var starfall = 0
        for (tx in 0 until 60) for (ty in 0 until 60) {
            val a = Caches.inTile(40_000 + tx, 20_000 + ty, week - 6)
            val b = Caches.inTile(40_000 + tx, 20_000 + ty, week)
            usual += a.count { it.rarity >= Rarity.EPIC }
            starfall += b.count { it.rarity >= Rarity.EPIC }
        }
        assertTrue("$usual vs $starfall", starfall > usual * 1.5)
    }

    @Test
    fun theCraftsmenHalveTheWorkshop() {
        val r = Workshop.recipe("star")
        val week = (WeekEvents.START until WeekEvents.START + 6).first { WeekEvents.of(it) == WeekEvent.CRAFTSMEN }
        assertEquals(r.shards to r.gold, Workshop.cost(r, WeekEvents.START))
        assertEquals((r.shards + 1) / 2 to r.gold / 2, Workshop.cost(r, week))
    }

    @Test
    fun anExpeditionGoesFarAndKeepsItsCamps() {
        val today = LocalDate.of(2026, 12, 1).toEpochDay()
        Expeditions.tiers.indices.forEach { tier ->
            val x = Expeditions.plan(1_000L + tier, tier, 55.75, 37.62, today) { _, _ -> 0 }
            assertEquals(Expeditions.CAMPS, x.camps.size)
            val far = Grid.distance(55.75, 37.62, x.camps.last().first, x.camps.last().second)
            assertEquals(Expeditions.tiers[tier].km * 1000, far, 50.0)
            assertEquals(Expeditions.tiers[tier].days, Expeditions.daysLeft(x, today))
            assertEquals(x, Expedition.decode(x.encode()))
        }
    }

    @Test
    fun looksAreKeptAndCarriedInTheKit() {
        val trail = Looks.of(Looks.Kind.TRAIL).first { it.id == "gold" }
        assertTrue(Looks.owns(Looks.of(Looks.Kind.TRAIL).first { it.price == 0 }, emptySet()))
        assertTrue(!Looks.owns(trail, emptySet()))
        assertEquals("ink", Settings().look(Looks.Kind.TRAIL))
        val kit = JSONObject()
            .put("owned", JSONArray(listOf(trail.key)))
            .put("looks", JSONObject().put("trail", "gold").put("stone", "gold"))
            .put("bag", JSONObject().put("star", 2))
            .put("luck", 1)
        val s = Backup.mergeKit(Settings(), kit)
        assertEquals("gold", s.look(Looks.Kind.TRAIL))
        // A look not owned doesn't come along.
        assertEquals("stone", s.look(Looks.Kind.STONE))
        assertEquals(mapOf("star" to 2), s.bag)
        assertEquals(1, s.luck)
        assertEquals(1, Looks.bought(s.owned))
    }
}
