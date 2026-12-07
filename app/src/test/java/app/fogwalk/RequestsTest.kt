package app.fogwalk

import app.fogwalk.data.Entry
import app.fogwalk.domain.Altars
import app.fogwalk.domain.Gear
import app.fogwalk.domain.Monuments
import app.fogwalk.geo.Grid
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
}
