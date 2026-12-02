package com.aisalt.meter.data

import com.aisalt.meter.analysis.SaltGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WordingTest {
    @Test
    fun tasteBandsMatchDesign() {
        assertEquals(Taste.JUST_RIGHT, Wording.taste(0.80, 0.80))
        assertEquals(Taste.JUST_RIGHT, Wording.taste(0.85, 0.80))
        assertEquals(Taste.JUST_RIGHT, Wording.taste(0.75, 0.80))
        assertEquals(Taste.SLIGHTLY_BLAND, Wording.taste(0.62, 0.80))
        assertEquals(Taste.BLAND, Wording.taste(0.55, 0.80))
        assertEquals(Taste.SLIGHTLY_SALTY, Wording.taste(0.95, 0.80))
        assertEquals(Taste.SALTY, Wording.taste(1.10, 0.80))
    }

    @Test
    fun spoonsRoundToQuarterTeaspoons() {
        assertEquals("반 작은술", Wording.spoons(2.5, 5.0))
        assertEquals("1/4 작은술", Wording.spoons(1.3, 5.0))
        assertEquals("3/4 작은술", Wording.spoons(3.6, 5.0))
        assertEquals("1 작은술", Wording.spoons(5.0, 5.0))
        assertEquals("1과 1/2 작은술", Wording.spoons(7.4, 5.0))
        assertEquals("한 꼬집", Wording.spoons(0.6, 5.0))
        assertEquals("두 꼬집", Wording.spoons(0.9, 5.0))
    }

    @Test
    fun cupsUsePaperCupHalves() {
        assertEquals("종이컵 1컵", Wording.cups(180.0))
        assertEquals("종이컵 반 컵", Wording.cups(90.0))
        assertEquals("종이컵 1과 1/2컵", Wording.cups(260.0))
    }

    @Test
    fun instructionUsesPatentExample() {
        // Patent example: 0.6 -> 0.8 % in 1.2 L needs 2.4 g.
        val g = SaltGuide.compute(0.6, 0.8, 1200.0)
        assertEquals("소금 반 작은술", Wording.instruction(g, g.amount, 5.0))
    }

    @Test
    fun salinityProblems() {
        assertNotNull(Wording.salinityProblem("NO_CONTACT", null, false))
        assertNotNull(Wording.salinityProblem("OUTSIDE_MODEL_DOMAIN", null, false))
        assertNull(Wording.salinityProblem("IN_REFERENCE_SPAN", 0.7, true))
        assertEquals("TOF_NO_SURFACE".let { "tof: $it" }, Wording.deviceError("tof", "TOF_NO_SURFACE").code)
    }

    @Test
    fun myTasteFollowsRatings() {
        val base = CookRecord(1, "된장국", 1, 0.80, 0.8)
        assertEquals(0.80, UserStore.myTarget(listOf(base))!!, 1e-9)
        // "싱거웠어요" (-1) nudges the next target up by 0.05 %p.
        assertEquals(0.85, UserStore.myTarget(listOf(base.copy(rating = -1)))!!, 1e-9)
        assertNull(UserStore.myTarget(listOf(base.copy(measureOnly = true))))
    }

    @Test
    fun approxLiters() {
        assertEquals("약 1.2 L", Wording.approxLiters(1180.0))
        assertEquals("약 750 mL", Wording.approxLiters(760.0))
    }
}
