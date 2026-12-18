package com.pulsetrack.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelContractsTest {

    @Test
    fun `hydration goal breakdown computes totals and remaining accurately`() {
        val breakdown = HydrationGoalBreakdown(
            baseGoalMl = 2400,
            activityBonusMl = 450,
            climateBonusMl = 150,
            altitudeBonusMl = 0,
            consumedEffectiveMl = 1800,
            consumedRawMl = 1900,
        )

        assertEquals(3000, breakdown.totalGoalMl)
        assertEquals(1200, breakdown.remainingMl)
        assertEquals(0.6f, breakdown.progressFraction, 1e-4f)
    }

    @Test
    fun `drink types expose expected hydration factors`() {
        assertEquals(1.0f, DrinkType.WATER.hydrationFactor, 1e-4f)
        assertEquals(1.1f, DrinkType.ELECTROLYTES.hydrationFactor, 1e-4f)
        assertEquals(0.8f, DrinkType.TEA_COFFEE.hydrationFactor, 1e-4f)
        assertEquals(0.5f, DrinkType.SUGARY_ALCOHOLIC.hydrationFactor, 1e-4f)
    }
}
