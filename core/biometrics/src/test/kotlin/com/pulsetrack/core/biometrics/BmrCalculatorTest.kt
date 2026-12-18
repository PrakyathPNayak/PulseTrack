package com.pulsetrack.core.biometrics

import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class BmrCalculatorTest {

    @Test
    fun calculateBmrKcal_male_matchesMifflinStJeor() {
        // 10*70 + 6.25*175 - 5*30 + 5 = 700 + 1093.75 - 150 + 5 = 1648.75
        val bmr = BmrCalculator.calculateBmrKcal(
            weightKg = 70.0,
            heightCm = 175.0,
            ageYears = 30,
            gender = Gender.MALE,
        )
        assertEquals(1648.75, bmr, 1e-3)
    }

    @Test
    fun calculateBmrKcal_female_matchesMifflinStJeor() {
        // 10*60 + 6.25*165 - 5*25 - 161 = 600 + 1031.25 - 125 - 161 = 1345.25
        val bmr = BmrCalculator.calculateBmrKcal(
            weightKg = 60.0,
            heightCm = 165.0,
            ageYears = 25,
            gender = Gender.FEMALE,
        )
        assertEquals(1345.25, bmr, 1e-3)
    }

    @Test
    fun calculateBmrKcal_nonBinaryAndUnspecified_usesMidpointOffset() {
        // 10*70 + 6.25*175 - 5*30 - 78 = 1565.75
        val nonBinary = BmrCalculator.calculateBmrKcal(70.0, 175.0, 30, Gender.NON_BINARY)
        val unspecified = BmrCalculator.calculateBmrKcal(70.0, 175.0, 30, Gender.UNSPECIFIED)
        assertEquals(1565.75, nonBinary, 1e-3)
        assertEquals(1565.75, unspecified, 1e-3)
    }

    @Test
    fun calculateBmrKcal_userProfileOverload_delegatesCorrectly() {
        val profile = UserProfile(
            ageYears = 28,
            gender = Gender.MALE,
            heightCm = 180.0,
            weightKg = 75.0,
        )
        val expected = BmrCalculator.calculateBmrKcal(75.0, 180.0, 28, Gender.MALE)
        assertEquals(expected, BmrCalculator.calculateBmrKcal(profile), 1e-3)
    }

    @Test
    fun calculateBmrKcal_nonPositiveOrNonFiniteInputs_returnsZero() {
        assertEquals(0.0, BmrCalculator.calculateBmrKcal(0.0, 175.0, 30, Gender.MALE), 1e-3)
        assertEquals(0.0, BmrCalculator.calculateBmrKcal(-70.0, 175.0, 30, Gender.MALE), 1e-3)
        assertEquals(0.0, BmrCalculator.calculateBmrKcal(70.0, 0.0, 30, Gender.MALE), 1e-3)
        assertEquals(0.0, BmrCalculator.calculateBmrKcal(70.0, -175.0, 30, Gender.MALE), 1e-3)
        assertEquals(0.0, BmrCalculator.calculateBmrKcal(70.0, 175.0, 0, Gender.MALE), 1e-3)
        assertEquals(0.0, BmrCalculator.calculateBmrKcal(70.0, 175.0, -5, Gender.MALE), 1e-3)
        assertEquals(0.0, BmrCalculator.calculateBmrKcal(Double.NaN, 175.0, 30, Gender.MALE), 1e-3)
        assertEquals(0.0, BmrCalculator.calculateBmrKcal(70.0, Double.POSITIVE_INFINITY, 30, Gender.MALE), 1e-3)
    }

    @Test
    fun calculateBmrKcal_extremeNegativeEquationResult_coercedToZero() {
        // 10*5 + 6.25*50 - 5*120 - 161 = 50 + 312.5 - 600 - 161 = -398.5 -> 0.0
        val bmr = BmrCalculator.calculateBmrKcal(5.0, 50.0, 120, Gender.FEMALE)
        assertEquals(0.0, bmr, 1e-3)
    }

    @Test
    fun calculateTdeeKcal_defaultAndCustomMultipliers() {
        assertEquals(1800.0, BmrCalculator.calculateTdeeKcal(1500.0), 1e-3)
        assertEquals(2325.0, BmrCalculator.calculateTdeeKcal(1500.0, 1.55), 1e-3)
    }

    @Test
    fun calculateTdeeKcal_invalidInputs_returnsZero() {
        assertEquals(0.0, BmrCalculator.calculateTdeeKcal(0.0, 1.5), 1e-3)
        assertEquals(0.0, BmrCalculator.calculateTdeeKcal(-1500.0, 1.5), 1e-3)
        assertEquals(0.0, BmrCalculator.calculateTdeeKcal(1500.0, 0.0), 1e-3)
        assertEquals(0.0, BmrCalculator.calculateTdeeKcal(1500.0, -1.2), 1e-3)
        assertEquals(0.0, BmrCalculator.calculateTdeeKcal(Double.NaN, 1.2), 1e-3)
        assertEquals(0.0, BmrCalculator.calculateTdeeKcal(1500.0, Double.POSITIVE_INFINITY), 1e-3)
    }
}
