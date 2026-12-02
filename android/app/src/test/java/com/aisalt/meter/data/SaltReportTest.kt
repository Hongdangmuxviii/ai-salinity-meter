package com.aisalt.meter.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaltReportTest {
    private val day = 86_400_000L
    private val now = 100 * day

    private fun rec(id: Long, food: String, pct: Double, daysAgo: Int, user: String = "a", eaters: List<String> = emptyList()) =
        CookRecord(id, food, now - daysAgo * day, pct, 0.8, userId = user, eaters = eaters)

    @Test
    fun averagesOnlyWhatThisPersonAteInThePeriod() {
        val records = listOf(
            rec(1, "된장국", 0.80, 1),
            rec(2, "김치찌개", 1.00, 3),
            rec(3, "미역국", 0.60, 2, user = "b"),                 // someone else's pot
            rec(4, "미역국", 0.70, 2, user = "b", eaters = listOf("a", "b")), // shared pot
            rec(5, "된장국", 0.90, 20),                             // outside 7 days
        )
        val r = SaltReport.build(records, "a", now, 7)
        assertEquals(3, r.meals.size)
        assertEquals((0.80 + 1.00 + 0.70) / 3, r.avgPct!!, 1e-9)
        assertEquals("김치찌개", r.saltiest!!.food)
        assertEquals("미역국", r.blandest!!.food)
    }

    @Test
    fun bowlSaltAndTrend() {
        val records = listOf(rec(1, "된장국", 0.80, 1), rec(2, "된장국", 0.70, 9))
        val r = SaltReport.build(records, "a", now, 7)
        // 250 mL at 0.8 % = 2.0 g, 40 % of 5 g.
        assertEquals(2.0, r.saltPerBowlG!!, 1e-9)
        assertEquals(0.4, r.bowlShareOfDailyLimit!!, 1e-9)
        assertEquals(0.10, r.trendPct!!, 1e-9)
    }

    @Test
    fun emptyWhenNothingEaten() {
        val r = SaltReport.build(listOf(rec(1, "된장국", 0.8, 1, user = "b")), "a", now, 7)
        assertTrue(r.meals.isEmpty())
        assertNull(r.avgPct)
    }

    @Test
    fun legacyRecordsWithoutEatersBelongToTheCook() {
        val r = CookRecord(1, "x", 0, 0.8, 0.8, userId = "a")
        assertTrue(r.eatenBy("a"))
        assertTrue(!r.eatenBy("b"))
    }
}
