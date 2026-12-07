package app.fogwalk

import app.fogwalk.data.Day
import app.fogwalk.data.Entry
import app.fogwalk.domain.Gear
import app.fogwalk.domain.Holiday
import app.fogwalk.domain.Looks
import app.fogwalk.domain.Shards
import app.fogwalk.domain.Workshop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Winter lights, one star a day (#132), the altars' seal's prices (#100) and the given looks. */
class HolidayTest {
    private val dec = { d: Int -> LocalDate.of(2026, 12, d).toEpochDay() }

    @Test
    fun daysThatKeepTheStreakLightLightsUpToTheEve() {
        val days = listOf(
            Day(dec(1) - 1, meters = 5000.0), // November: not the feast
            Day(dec(2), meters = 1500.0),
            Day(dec(3), meters = 100.0), // too little
            Day(dec(5), cells = 40),
            Day(dec(31), meters = 3000.0), // the eve lights no light
        )
        assertEquals(listOf(dec(2), dec(5)), Holiday.lit(days, dec(31)))
        // Days to come don't count yet.
        assertEquals(listOf(dec(2)), Holiday.lit(days, dec(4)))
        assertEquals(30, Holiday.LIGHTS)
    }

    @Test
    fun everyFifthLightBringsShardsAndEachIsTakenOnce() {
        assertEquals(0, Shards.inRef(Holiday.gift(dec(2), 4, 0).ref))
        val fifth = Holiday.gift(dec(9), 5, 0)
        assertEquals(Holiday.LIGHT_SHARDS, Shards.inRef(fifth.ref))
        assertEquals(setOf(dec(2), dec(9)), Holiday.taken(listOf(Holiday.gift(dec(2), 1, 0), fifth, Entry("q:1:0", 0))))
    }

    @Test
    fun theEvesGiftNeedsTheEvesWalk() {
        val short = listOf(Day(dec(31), meters = Holiday.NIGHT_M - 1))
        val long = listOf(Day(dec(31), meters = Holiday.NIGHT_M))
        assertFalse(Holiday.nightReady(long, emptyList(), dec(30)))
        assertFalse(Holiday.nightReady(short, emptyList(), dec(31)))
        assertTrue(Holiday.nightReady(long, emptyList(), dec(31)))
        assertTrue(Holiday.nightReady(long, emptyList(), Holiday.LAST_CLAIM))
        assertFalse(Holiday.nightReady(long, emptyList(), Holiday.LAST_CLAIM + 1))
        assertFalse(Holiday.nightReady(long, listOf(Entry(Holiday.NIGHT_REF, 0)), dec(31)))
    }

    @Test
    fun oneStarFallsADay() {
        val zone = ZoneOffset.UTC
        val noon = { d: Long -> d * 86_400_000 + 43_200_000 }
        val ledger = listOf(Entry("use:star:${noon(dec(10))}", noon(dec(10))), Entry("use:key:${noon(dec(11))}", noon(dec(11))))
        assertEquals(1, Workshop.starsOn(dec(10), ledger, zone))
        assertEquals(0, Workshop.starsOn(dec(11), ledger, zone))
        assertEquals(1, Workshop.STARS_A_DAY)
    }

    @Test
    fun theAltarsSealCostsMoreThanOtherGear() {
        assertEquals(300, Gear.price("boots", 0))
        assertEquals(1000, Gear.price("altars", 0))
        assertEquals(20_000, Gear.price("altars", 4))
        assertEquals(null, Gear.price("altars", 5))
    }

    @Test
    fun giftLooksAreOwnedOnlyOnceGiven() {
        val garland = Looks.all.first { it.key == Holiday.GARLAND }
        val fireworks = Looks.all.first { it.key == Holiday.FIREWORKS }
        assertFalse(Looks.owns(garland, emptySet()))
        assertTrue(Looks.owns(garland, setOf(Holiday.GARLAND)))
        assertFalse(Looks.owns(fireworks, setOf(Holiday.GARLAND)))
        assertTrue(Looks.owns(Looks.all.first { it.key == "trail:ink" }, emptySet()))
    }
}
