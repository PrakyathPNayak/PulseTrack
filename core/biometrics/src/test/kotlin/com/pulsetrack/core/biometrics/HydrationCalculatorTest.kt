package com.pulsetrack.core.biometrics

import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.Gender
import org.junit.Assert.assertEquals
import org.junit.Test

class HydrationCalculatorTest {

    @Test
    fun calculateBaseGoalMl_matchesGenderFormulas() {
        assertEquals(2800, HydrationCalculator.calculateBaseGoalMl(80.0, Gender.MALE))
        assertEquals(1860, HydrationCalculator.calculateBaseGoalMl(60.0, Gender.FEMALE))
        assertEquals(2310, HydrationCalculator.calculateBaseGoalMl(70.0, Gender.NON_BINARY))
        assertEquals(2310, HydrationCalculator.calculateBaseGoalMl(70.0, Gender.UNSPECIFIED))
        // Rounding check: 70.5 * 35 = 2467.5 -> 2468
        assertEquals(2468, HydrationCalculator.calculateBaseGoalMl(70.5, Gender.MALE))
    }

    @Test
    fun calculateBaseGoalMl_enforcesMinimumFloorOf500Ml() {
        assertEquals(500, HydrationCalculator.calculateBaseGoalMl(10.0, Gender.FEMALE))
        assertEquals(500, HydrationCalculator.calculateBaseGoalMl(0.0, Gender.MALE))
        assertEquals(500, HydrationCalculator.calculateBaseGoalMl(-50.0, Gender.UNSPECIFIED))
        assertEquals(500, HydrationCalculator.calculateBaseGoalMl(Double.NaN, Gender.MALE))
    }

    @Test
    fun calculateDynamicGoal_addsExertionAndElevationBonuses() {
        val breakdown = HydrationCalculator.calculateDynamicGoal(
            weightKg = 80.0,
            gender = Gender.MALE,
            activeKcalBurned = 500.0,
            elevationGainMeters = 200.0,
            consumedEffectiveMl = 1500,
            consumedRawMl = 1600,
        )

        assertEquals(2800, breakdown.baseGoalMl)
        assertEquals(500, breakdown.activityBonusMl)
        assertEquals(0, breakdown.climateBonusMl)
        assertEquals(400, breakdown.altitudeBonusMl)
        assertEquals(3700, breakdown.totalGoalMl)
        assertEquals(1500, breakdown.consumedEffectiveMl)
        assertEquals(1600, breakdown.consumedRawMl)
        assertEquals(2200, breakdown.remainingMl)
    }

    @Test
    fun calculateDynamicGoal_defaultParametersAndNegativeGuards() {
        val defaults = HydrationCalculator.calculateDynamicGoal(70.0, Gender.NON_BINARY)
        assertEquals(2310, defaults.baseGoalMl)
        assertEquals(0, defaults.activityBonusMl)
        assertEquals(0, defaults.altitudeBonusMl)
        assertEquals(2310, defaults.totalGoalMl)

        val negativeInputs = HydrationCalculator.calculateDynamicGoal(
            weightKg = 70.0,
            gender = Gender.FEMALE,
            activeKcalBurned = -200.0,
            elevationGainMeters = Double.NaN,
            consumedEffectiveMl = -100,
            consumedRawMl = -50,
        )
        assertEquals(2170, negativeInputs.baseGoalMl)
        assertEquals(0, negativeInputs.activityBonusMl)
        assertEquals(0, negativeInputs.altitudeBonusMl)
        assertEquals(0, negativeInputs.consumedEffectiveMl)
        assertEquals(0, negativeInputs.consumedRawMl)
    }

    @Test
    fun calculateNetHydrationMl_appliesDrinkTypeFactors() {
        assertEquals(500, HydrationCalculator.calculateNetHydrationMl(500, DrinkType.WATER))
        assertEquals(550, HydrationCalculator.calculateNetHydrationMl(500, DrinkType.ELECTROLYTES))
        assertEquals(200, HydrationCalculator.calculateNetHydrationMl(250, DrinkType.TEA_COFFEE))
        assertEquals(165, HydrationCalculator.calculateNetHydrationMl(330, DrinkType.SUGARY_ALCOHOLIC))
        assertEquals(0, HydrationCalculator.calculateNetHydrationMl(0, DrinkType.WATER))
        assertEquals(0, HydrationCalculator.calculateNetHydrationMl(-250, DrinkType.ELECTROLYTES))
    }
}
