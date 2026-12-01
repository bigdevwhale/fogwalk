package app.fogwalk

import app.fogwalk.domain.Skew
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SkewTest {
    private val now = 1_800_000_000_000L
    private val ahead = 500L * 24 * 3600_000 // some 16 months

    @Test fun trueStampsStay() {
        assertNull(Skew.shift(1, listOf(now - 60_000, now), null, now))
    }

    @Test fun aRunAheadEndsWhereTheTrueClockPicksUp() {
        // Started ahead, then the clock came right at now - 5 min and the walk went on.
        val bad = listOf(now + ahead, now + ahead + 30 * 60_000)
        val x = Skew.shift(7, bad + (now - 60_000), now - 5 * 60_000, now)!!
        assertEquals(now + ahead, x.from)
        assertEquals(now + ahead + 30 * 60_000, x.to)
        assertEquals(now - 5 * 60_000, x.to - x.by)
        assertEquals(now - 35 * 60_000, x.from - x.by)
    }

    @Test fun nothingTrueAfterEndsAtNow() {
        val x = Skew.shift(7, listOf(now + ahead, now + ahead + 60_000), null, now)!!
        assertEquals(now, x.to - x.by)
        // An anchor written ahead too is no anchor.
        assertEquals(now, Skew.shift(7, listOf(now + ahead), now + ahead, now)!!.let { it.to - it.by })
    }
}
