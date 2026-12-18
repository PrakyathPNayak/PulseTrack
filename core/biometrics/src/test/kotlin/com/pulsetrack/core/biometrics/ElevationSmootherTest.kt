package com.pulsetrack.core.biometrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class ElevationSmootherTest {

    @Test
    fun pressureToAltitudeMeters_matchesStandardBarometricFormula() {
        assertEquals(0.0, ElevationSmoother.pressureToAltitudeMeters(1013.25), 1e-3)

        val expectedAt900 = 44330.0 * (1.0 - (900.0 / 1013.25).pow(1.0 / 5.255))
        assertEquals(expectedAt900, ElevationSmoother.pressureToAltitudeMeters(900.0), 1e-3)

        // Custom reference sea level
        assertEquals(0.0, ElevationSmoother.pressureToAltitudeMeters(1005.0, 1005.0), 1e-3)

        // Higher pressure than sea level -> negative altitude
        assertTrue(ElevationSmoother.pressureToAltitudeMeters(1030.0) < 0.0)
    }

    @Test
    fun pressureToAltitudeMeters_invalidPressure_returnsZero() {
        assertEquals(0.0, ElevationSmoother.pressureToAltitudeMeters(0.0), 1e-3)
        assertEquals(0.0, ElevationSmoother.pressureToAltitudeMeters(-100.0), 1e-3)
        assertEquals(0.0, ElevationSmoother.pressureToAltitudeMeters(1013.25, 0.0), 1e-3)
        assertEquals(0.0, ElevationSmoother.pressureToAltitudeMeters(Double.NaN), 1e-3)
        assertEquals(0.0, ElevationSmoother.pressureToAltitudeMeters(1013.25, Double.POSITIVE_INFINITY), 1e-3)
    }

    @Test
    fun calculateFractionalGrade_normalNegativeClampedAndShortHorizontalDistance() {
        assertEquals(0.10, ElevationSmoother.calculateFractionalGrade(10.0, 100.0), 1e-4)
        assertEquals(-0.15, ElevationSmoother.calculateFractionalGrade(-15.0, 100.0), 1e-4)
        assertEquals(0.45, ElevationSmoother.calculateFractionalGrade(100.0, 100.0), 1e-4)
        assertEquals(-0.45, ElevationSmoother.calculateFractionalGrade(-80.0, 100.0), 1e-4)

        // Horizontal distance < 1.0 -> 0.0
        assertEquals(0.0, ElevationSmoother.calculateFractionalGrade(5.0, 0.99), 1e-4)
        assertEquals(0.0, ElevationSmoother.calculateFractionalGrade(5.0, 0.0), 1e-4)
        assertEquals(0.0, ElevationSmoother.calculateFractionalGrade(5.0, -10.0), 1e-4)
        // Exact boundary 1.0 -> valid
        assertEquals(0.20, ElevationSmoother.calculateFractionalGrade(0.20, 1.0), 1e-4)
        // Non-finite inputs
        assertEquals(0.0, ElevationSmoother.calculateFractionalGrade(Double.NaN, 100.0), 1e-4)
        assertEquals(0.0, ElevationSmoother.calculateFractionalGrade(10.0, Double.POSITIVE_INFINITY), 1e-4)
    }

    @Test
    fun addAltitudeSample_rejectsJitterBelow2_5mDeadband() {
        val smoother = ElevationSmoother()
        assertEquals(2.5, smoother.deadbandMeters, 1e-4)

        val first = smoother.addAltitudeSample(100.0)
        assertEquals(0.0, first.gainDeltaMeters, 1e-4)
        assertEquals(0.0, first.lossDeltaMeters, 1e-4)
        assertEquals(100.0, first.acceptedAltitudeMeters, 1e-4)

        val noisySamples = listOf(101.2, 98.5, 102.4, 97.6, 100.8, 99.1, 102.49)
        for (sample in noisySamples) {
            val delta = smoother.addAltitudeSample(sample)
            assertEquals(0.0, delta.gainDeltaMeters, 1e-4)
            assertEquals(0.0, delta.lossDeltaMeters, 1e-4)
            assertEquals(0.0, delta.totalGainMeters, 1e-4)
            assertEquals(0.0, delta.totalLossMeters, 1e-4)
            assertEquals(100.0, delta.acceptedAltitudeMeters, 1e-4)
        }
        assertEquals(0.0, smoother.totalGainMeters, 1e-4)
        assertEquals(0.0, smoother.totalLossMeters, 1e-4)
        assertEquals(100.0, smoother.lastAcceptedAltitudeMeters!!, 1e-4)
    }

    @Test
    fun addAltitudeSample_accumulatesSustainedClimbAndDescent() {
        val smoother = ElevationSmoother(deadbandMeters = 2.5)
        smoother.addAltitudeSample(100.0)

        // Gradual climb: 101, 102 ignored; 102.5 triggers +2.5m gain
        assertEquals(0.0, smoother.addAltitudeSample(101.0).gainDeltaMeters, 1e-4)
        assertEquals(0.0, smoother.addAltitudeSample(102.0).gainDeltaMeters, 1e-4)

        val climb1 = smoother.addAltitudeSample(102.5)
        assertEquals(2.5, climb1.gainDeltaMeters, 1e-4)
        assertEquals(0.0, climb1.lossDeltaMeters, 1e-4)
        assertEquals(2.5, climb1.totalGainMeters, 1e-4)
        assertEquals(102.5, climb1.acceptedAltitudeMeters, 1e-4)

        // Continue climbing to 106.0 -> +3.5m gain (total 6.0m)
        val climb2 = smoother.addAltitudeSample(106.0)
        assertEquals(3.5, climb2.gainDeltaMeters, 1e-4)
        assertEquals(6.0, climb2.totalGainMeters, 1e-4)
        assertEquals(106.0, climb2.acceptedAltitudeMeters, 1e-4)

        // Small dip to 104.0 ignored (|diff| = 2.0 < 2.5)
        val dip = smoother.addAltitudeSample(104.0)
        assertEquals(0.0, dip.lossDeltaMeters, 1e-4)
        assertEquals(106.0, dip.acceptedAltitudeMeters, 1e-4)

        // Sustained descent to 103.0 -> -3.0m loss
        val descent = smoother.addAltitudeSample(103.0)
        assertEquals(0.0, descent.gainDeltaMeters, 1e-4)
        assertEquals(3.0, descent.lossDeltaMeters, 1e-4)
        assertEquals(6.0, descent.totalGainMeters, 1e-4)
        assertEquals(3.0, descent.totalLossMeters, 1e-4)
        assertEquals(103.0, descent.acceptedAltitudeMeters, 1e-4)
    }

    @Test
    fun addPressureSample_filtersNoiseAndTracksRealClimb() {
        val smoother = ElevationSmoother(deadbandMeters = 2.5)
        smoother.addPressureSample(1013.25) // ~0m

        // ~0.1 hPa jitter (~0.83m) -> ignored
        val jitter = smoother.addPressureSample(1013.15)
        assertEquals(0.0, jitter.gainDeltaMeters, 1e-4)

        // 1.0 hPa drop (~8.3m climb) -> accepted
        val climb = smoother.addPressureSample(1012.25)
        assertTrue(climb.gainDeltaMeters > 7.5)
        assertEquals(climb.gainDeltaMeters, smoother.totalGainMeters, 1e-4)
    }

    @Test
    fun resetAndInvalidSamples_preserveSafety() {
        val smoother = ElevationSmoother()
        smoother.addAltitudeSample(50.0)
        smoother.addAltitudeSample(55.0)
        assertEquals(5.0, smoother.totalGainMeters, 1e-4)

        // Non-finite altitude and invalid pressure do not corrupt state
        val badAlt = smoother.addAltitudeSample(Double.NaN)
        assertEquals(0.0, badAlt.gainDeltaMeters, 1e-4)
        assertEquals(55.0, badAlt.acceptedAltitudeMeters, 1e-4)

        val badPress = smoother.addPressureSample(-10.0)
        assertEquals(0.0, badPress.gainDeltaMeters, 1e-4)
        assertEquals(55.0, badPress.acceptedAltitudeMeters, 1e-4)

        smoother.reset()
        assertEquals(0.0, smoother.totalGainMeters, 1e-4)
        assertEquals(0.0, smoother.totalLossMeters, 1e-4)
        assertNull(smoother.lastAcceptedAltitudeMeters)
    }

    @Test
    fun zeroDeadbandAndInitialInvalidSample_handledSafely() {
        val smoother = ElevationSmoother(deadbandMeters = 0.0)
        val initialBad = smoother.addAltitudeSample(Double.NaN)
        assertEquals(0.0, initialBad.acceptedAltitudeMeters, 1e-4)
        assertNull(smoother.lastAcceptedAltitudeMeters)

        smoother.addAltitudeSample(100.0)
        val sameAlt = smoother.addAltitudeSample(100.0)
        assertEquals(0.0, sameAlt.gainDeltaMeters, 1e-4)
        assertEquals(0.0, sameAlt.lossDeltaMeters, 1e-4)
        assertEquals(100.0, sameAlt.acceptedAltitudeMeters, 1e-4)
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeDeadband_throwsIllegalArgumentException() {
        ElevationSmoother(deadbandMeters = -1.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun nanDeadband_throwsIllegalArgumentException() {
        ElevationSmoother(deadbandMeters = Double.NaN)
    }
}
