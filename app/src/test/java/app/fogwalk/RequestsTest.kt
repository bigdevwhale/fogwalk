package app.fogwalk

import app.fogwalk.data.Day
import app.fogwalk.data.Settings
import app.fogwalk.data.Backup
import app.fogwalk.domain.Shards
import app.fogwalk.domain.Marks
import app.fogwalk.domain.Mark
import app.fogwalk.domain.Levels
import app.fogwalk.domain.Badges
import app.fogwalk.data.Entry
import app.fogwalk.domain.Altars
import app.fogwalk.domain.Gear
import app.fogwalk.domain.Monuments
import app.fogwalk.domain.Skew
import app.fogwalk.domain.Streaks
import app.fogwalk.explore.Journey
import app.fogwalk.geo.Grid
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The altars' gear (#100) and moving a monument for gold (#130). */
class RequestsTest {
    @Test
    fun altarGearLengthensTheSideAndGathersChestsFromItsThirdLevel() {
        assertEquals(Altars.MAX_SIDE_M, Altars.sideM(emptyMap()), 0.0)
        assertEquals(Altars.MAX_SIDE_M + 200, Altars.sideM(mapOf("altars" to 2)), 0.0)
        assertEquals(Altars.MAX_SIDE_M + 500, Altars.sideM(mapOf("altars" to 9)), 0.0)
        assertFalse(Altars.gathers(mapOf("altars" to Altars.GATHER_FROM - 1)))
        assertTrue(Altars.gathers(mapOf("altars" to Altars.GATHER_FROM)))
        assertTrue(Gear.pieces.any { it.id == "altars" })
    }

    @Test
    fun aLongerRingClosesOnlyWithTheGear() {
        val (la, lo) = 55.75 to 37.62
        val far = Grid.offset(la, lo, 600.0, 90.0)
        val ring = listOf(la to lo, Grid.offset(la, lo, 300.0, 0.0), far)
        assertFalse(Altars.canClose(ring))
        assertTrue(Altars.canClose(ring, mapOf("altars" to 3)))
    }

    @Test
    fun aPointIsInsideTheRingOrNot() {
        val (la, lo) = 55.75 to 37.62
        val ring = listOf(la to lo, Grid.offset(la, lo, 200.0, 0.0), Grid.offset(la, lo, 283.0, 45.0), Grid.offset(la, lo, 200.0, 90.0))
        val (ia, io) = Grid.offset(la, lo, 100.0, 45.0)
        assertTrue(Altars.contains(ring, ia, io))
        val (oa, oo) = Grid.offset(la, lo, 100.0, 225.0)
        assertFalse(Altars.contains(ring, oa, oo))
    }

    @Test
    fun eachMoveOfAMonumentCostsTwiceTheLast() {
        assertEquals(Monuments.MOVE, Monuments.movePrice(0))
        assertEquals(Monuments.MOVE * 2, Monuments.movePrice(1))
        assertEquals(Monuments.MOVE * 8, Monuments.movePrice(3))
        val ledger = listOf(
            Entry("buy:${Monuments.moveItem(12)}:1", 1, -250),
            Entry("buy:${Monuments.moveItem(12)}:2", 2, -500),
            Entry("buy:${Monuments.moveItem(123)}:3", 3, -250),
            Entry("buy:${Monuments.item(12, 1)}:4", 4, -1000),
        )
        assertEquals(2, Monuments.moves(12, ledger))
        assertEquals(1, Monuments.moves(123, ledger))
        // Moves are not levels.
        assertEquals(mapOf(12L to 1), Monuments.levels(ledger))
    }

    /** #152, #162: a clock set back by a little must not cut a walk in two. */
    @Test
    fun aWalkGoesOnThroughAClockSetBackALittle() {
        val end = 1_800_000_000_000L
        assertTrue(Journey.goesOn(end, end + 1000))
        assertTrue(Journey.goesOn(end, end - 1000))
        assertTrue(Journey.goesOn(end, end + Journey.GAP_MS))
        assertFalse(Journey.goesOn(end, end + Journey.GAP_MS + 1))
        assertFalse(Journey.goesOn(end, end - Skew.SLACK_MS - 1))
    }

    /** #158: a day that kept the streak on known streets is a day on the road. */
    @Test
    fun aDayWithoutNewGroundIsStillADayOnTheRoad() {
        assertTrue(Streaks.walked(Day(1, cells = 1)))
        assertTrue(Streaks.walked(Day(1, beacon = true)))
        assertTrue(Streaks.walked(Day(1, meters = Streaks.METERS)))
        assertFalse(Streaks.walked(Day(1, steps = 10)))
    }

    /** #128: whatever is written on a mark comes back whole, and a list never grows past its limit. */
    @Test
    fun marksKeepTheirWordsAndTheirLimit() {
        val m = Mark(7, 55.75, 37.62, 3, "Кафе | вход со двора")
        assertEquals(m, Mark.decode(m.encode()))
        assertEquals(null, Mark.decode("nonsense"))
        val full = (1L..Marks.MAX).map { Mark(it, 0.0, 0.0) }
        assertEquals(full, Marks.put(full, m.copy(id = 9_999)))
        assertEquals("new", Marks.put(full, Mark(5, 0.0, 0.0, 0, "new"))[4].words)
        assertEquals(1, Marks.put(emptyList(), m).size)
    }

    @Test
    fun marksOfABackupJoinThoseHere() {
        val mine = Mark(1, 1.0, 1.0, 0, "mine")
        val theirs = Mark(2, 2.0, 2.0, 1, "theirs")
        val kit = JSONObject().put("marks", JSONArray(listOf(theirs.encode(), mine.copy(words = "old").encode())))
        assertEquals(listOf(mine, theirs), Backup.mergeKit(Settings(marks = listOf(mine)), kit).marks)
    }

    /** #165: a gift every ten levels, a great one every fifty; its shards ride in the ledger's ref. */
    @Test
    fun roundLevelsBringGifts() {
        assertEquals(null, Levels.gift(0))
        assertEquals(null, Levels.gift(49))
        assertFalse(Levels.gift(40)!!.relic)
        for (l in listOf(50, 100, 150)) assertTrue(Levels.gift(l)!!.relic)
        val g = Levels.gift(50)!!
        assertEquals(g.shards, Shards.inRef(Levels.giftRef(50, g)))
    }

    /** #168: a higher tier gives more, and an old deed gives less than the least new one. */
    @Test
    fun deedsGiveMoreTheHigherTheyStand() {
        val km = Badges.all.filter { it.group == "km" }
        assertTrue(km.zipWithNext().all { (a, b) -> b.coins > a.coins && b.xp > a.xp })
        assertTrue(Badges.all.all { it.coins > Badges.OLD_COINS })
        assertEquals(Badges.all.size, Badges.all.map { it.ref }.toSet().size)
        println("all deeds: ${Badges.all.sumOf { it.coins }} gold, ${Badges.all.sumOf { it.xp }} xp")
    }
}
