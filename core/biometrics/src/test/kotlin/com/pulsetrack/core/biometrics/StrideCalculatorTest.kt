package com.pulsetrack.core.biometrics

import com.pulsetrack.core.model.Gender
import org.junit.Assert.assertEquals
import org.junit.Test

class StrideCalculatorTest {

    @Test
    fun defaultStrideCm_matchesGenderCoefficients() {
        assertEquals(74.7, StrideCalculator.defaultStrideCm(180.0, Gender.MALE), 1e-3)
        assertEquals(68.145, StrideCalculator.defaultStrideCm(165.0, Gender.FEMALE), 1e-3)
        assertEquals(70.38, StrideCalculator.defaultStrideCm(170.0, Gender.NON_BINARY), 1e-3)
        assertEquals(70.38, StrideCalculator.defaultStrideCm(170.0, Gender.UNSPECIFIED), 1e-3)
    }

    @Test
    fun defaultStrideCm_invalidHeight_returnsZero() {
        assertEquals(0.0, StrideCalculator.defaultStrideCm(0.0, Gender.MALE), 1e-3)
        assertEquals(0.0, StrideCalculator.defaultStrideCm(-170.0, Gender.FEMALE), 1e-3)
        assertEquals(0.0, StrideCalculator.defaultStrideCm(Double.NaN, Gender.UNSPECIFIED), 1e-3)
    }

    @Test
    fun calibrateStrideCm_validSample_appliesEmaBlending() {
        // measured = (100.0 * 100) / 125 = 80.0 cm
        // blended = 0.3 * 80.0 + 0.7 * 70.0 = 73.0 cm
        val updated = StrideCalculator.calibrateStrideCm(
            currentStrideCm = 70.0,
            gpsDistanceMeters = 100.0,
            steps = 125,
        )
        assertEquals(73.0, updated, 1e-3)
    }

    @Test
    fun calibrateStrideCm_exactMinimumThresholds_calibrates() {
        // gpsDistanceMeters = 50.0, steps = 40 -> measured = 125.0 cm
        // blended = 0.5 * 125.0 + 0.5 * 75.0 = 100.0 cm
        val updated = StrideCalculator.calibrateStrideCm(
            currentStrideCm = 75.0,
            gpsDistanceMeters = 50.0,
            steps = 40,
            smoothingAlpha = 0.5,
        )
        assertEquals(100.0, updated, 1e-3)
    }

    @Test
    fun calibrateStrideCm_belowThresholds_returnsCurrentUnchanged() {
        assertEquals(72.0, StrideCalculator.calibrateStrideCm(72.0, 49.99, 100), 1e-3)
        assertEquals(72.0, StrideCalculator.calibrateStrideCm(72.0, 100.0, 39), 1e-3)
        assertEquals(72.0, StrideCalculator.calibrateStrideCm(72.0, 0.0, 0), 1e-3)
        assertEquals(72.0, StrideCalculator.calibrateStrideCm(72.0, -50.0, 100), 1e-3)
    }

    @Test
    fun calibrateStrideCm_clampsMeasuredStrideToRealisticBounds() {
        // Raw measured = (50 * 100) / 500 = 10.0 cm -> clamped to 35.0 cm
        // 0.3 * 35.0 + 0.7 * 70.0 = 10.5 + 49.0 = 59.5 cm
        val lowClamped = StrideCalculator.calibrateStrideCm(70.0, 50.0, 500, 0.3)
        assertEquals(59.5, lowClamped, 1e-3)

        // Raw measured = (500 * 100) / 50 = 1000.0 cm -> clamped to 150.0 cm
        // 0.3 * 150.0 + 0.7 * 70.0 = 45.0 + 49.0 = 94.0 cm
        val highClamped = StrideCalculator.calibrateStrideCm(70.0, 500.0, 50, 0.3)
        assertEquals(94.0, highClamped, 1e-3)
    }

    @Test
    fun calibrateStrideCm_invalidAlphaOrCurrentStride_returnsCurrentUnchanged() {
        assertEquals(70.0, StrideCalculator.calibrateStrideCm(70.0, 100.0, 100, 0.0), 1e-3)
        assertEquals(70.0, StrideCalculator.calibrateStrideCm(70.0, 100.0, 100, -0.2), 1e-3)
        assertEquals(70.0, StrideCalculator.calibrateStrideCm(70.0, 100.0, 100, 1.5), 1e-3)
        assertEquals(70.0, StrideCalculator.calibrateStrideCm(70.0, 100.0, 100, Double.NaN), 1e-3)
        assertEquals(70.0, StrideCalculator.calibrateStrideCm(70.0, Double.NaN, 100, 0.3), 1e-3)
        assertEquals(0.0, StrideCalculator.calibrateStrideCm(0.0, 100.0, 100, 0.3), 1e-3)
        assertEquals(-5.0, StrideCalculator.calibrateStrideCm(-5.0, 100.0, 100, 0.3), 1e-3)
    }

    @Test
    fun estimateDistanceMeters_computesCorrectlyAndGuardsInvalidInputs() {
        assertEquals(750.0, StrideCalculator.estimateDistanceMeters(1000, 75.0), 1e-3)
        assertEquals(0.0, StrideCalculator.estimateDistanceMeters(0, 75.0), 1e-3)
        assertEquals(0.0, StrideCalculator.estimateDistanceMeters(-10, 75.0), 1e-3)
        assertEquals(0.0, StrideCalculator.estimateDistanceMeters(1000, 0.0), 1e-3)
        assertEquals(0.0, StrideCalculator.estimateDistanceMeters(1000, -75.0), 1e-3)
        assertEquals(0.0, StrideCalculator.estimateDistanceMeters(1000, Double.NaN), 1e-3)
    }
}
