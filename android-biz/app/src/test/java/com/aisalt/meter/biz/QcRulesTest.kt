package com.aisalt.meter.biz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QcRulesTest {
    private val pork = Brand.menu("pork") // 0.85 ± 0.05, 550 mL

    @Test fun inBandPasses() {
        assertEquals(Verdict.PASS, QcRules.judge(0.85, pork).verdict)
        assertEquals(Verdict.PASS, QcRules.judge(0.80, pork).verdict)
        assertEquals(Verdict.PASS, QcRules.judge(0.90, pork).verdict)
        assertNull(QcRules.judge(0.87, pork).fix)
    }

    @Test fun cautionThenFail() {
        assertEquals(Verdict.CAUTION, QcRules.judge(0.94, pork).verdict)
        assertEquals(Verdict.CAUTION, QcRules.judge(0.76, pork).verdict)
        assertEquals(Verdict.FAIL, QcRules.judge(0.98, pork).verdict)
        assertEquals(Verdict.FAIL, QcRules.judge(0.70, pork).verdict)
    }

    @Test fun blandBowlGetsSaltInHalfSpoons() {
        // 0.71 % → 0.85 %: 0.14 % of 550 mL = 0.77 g → 1 spoon (half-spoon steps)
        val f = QcRules.judge(0.71, pork).fix as Fix.AddSalt
        assertEquals(0.77, f.grams, 0.01)
        assertEquals(1.0, f.spoons, 0.0)
        // tiny shortfalls still get at least half a spoon
        assertEquals(0.5, (QcRules.fix(0.84, pork) as Fix.AddSalt).spoons, 0.0)
    }

    @Test fun saltyBowlReplacesBroth() {
        // 0.98 % → 0.85 %: remove 550·(1 − 0.85/0.98) = 73 mL → rounded up to 80 mL
        val f = QcRules.judge(0.98, pork).fix as Fix.Replace
        assertEquals(80.0, f.ml, 0.0)
        assertTrue(0.98 * (pork.brothMl - f.ml) / pork.brothMl <= pork.targetPct + 1e-9)
    }

    @Test fun wording() {
        assertEquals("반 스푼", QcRules.spoonText(0.5))
        assertEquals("2스푼", QcRules.spoonText(2.0))
        assertEquals("1스푼 반", QcRules.spoonText(1.5))
        assertEquals("0.80–0.90%", QcRules.range(pork))
    }
}
