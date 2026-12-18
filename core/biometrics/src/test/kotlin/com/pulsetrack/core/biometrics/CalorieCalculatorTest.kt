package com.pulsetrack.core.biometrics

import com.pulsetrack.core.model.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalorieCalculatorTest {

    @Test
    fun calculateAcsmKcalPerMinute_walkingFlat() {
        // speed = 1.5 m/s -> 90 m/min; VO2 = 0.1*90 + 0 + 3.5 = 12.5; kcal/min = 12.5 * 70 / 200 = 4.375
        val kcalPerMin = CalorieCalculator.calculateAcsmKcalPerMinute(
            speedMps = 1.5,
            fractionalGrade = 0.0,
            weightKg = 70.0,
        )
        assertEquals(4.375, kcalPerMin, 1e-3)
    }

    @Test
    fun calculateAcsmKcalPerMinute_walkingUphill() {
        // speed = 1.4 m/s -> 84 m/min; VO2 = 0.1*84 + 1.8*84*0.10 + 3.5 = 8.4 + 15.12 + 3.5 = 27.02
        // kcal/min = 27.02 * 75 / 200 = 10.1325
        val kcalPerMin = CalorieCalculator.calculateAcsmKcalPerMinute(
            speedMps = 1.4,
            fractionalGrade = 0.10,
            weightKg = 75.0,
        )
        assertEquals(10.1325, kcalPerMin, 1e-3)
    }

    @Test
    fun calculateAcsmKcalPerMinute_walkingModerateDownhill() {
        // speed = 1.4 m/s -> 84 m/min; VO2 = 8.4 + 1.8*84*(-0.05) + 3.5 = 8.4 - 7.56 + 3.5 = 4.34
        // kcal/min = 4.34 * 70 / 200 = 1.519
        val kcalPerMin = CalorieCalculator.calculateAcsmKcalPerMinute(
            speedMps = 1.4,
            fractionalGrade = -0.05,
            weightKg = 70.0,
        )
        assertEquals(1.519, kcalPerMin, 1e-3)
    }

    @Test
    fun calculateAcsmKcalPerMinute_steepNegativeGrade_clampsVo2FloorAtOne() {
        // speed = 1.5 m/s -> 90 m/min; raw VO2 = 9.0 - 48.6 + 3.5 = -36.1 -> clamped to 1.0
        // kcal/min = 1.0 * 80 / 200 = 0.4
        val walkingSteepDown = CalorieCalculator.calculateAcsmKcalPerMinute(1.5, -0.30, 80.0)
        assertEquals(0.4, walkingSteepDown, 1e-3)

        // Running steep descent: speed = 2.5 m/s -> 150 m/min; raw VO2 = 30 - 54 + 3.5 = -20.5 -> clamped to 1.0
        // kcal/min = 1.0 * 70 / 200 = 0.35
        val runningSteepDown = CalorieCalculator.calculateAcsmKcalPerMinute(2.5, -0.40, 70.0)
        assertEquals(0.35, runningSteepDown, 1e-3)
    }

    @Test
    fun calculateAcsmKcalPerMinute_runningBoundaryAndUphill() {
        // speed = 2.0 m/s -> running formula (>= 2.0): 120 m/min; VO2 = 0.2*120 + 0 + 3.5 = 27.5
        // kcal/min = 27.5 * 70 / 200 = 9.625
        val boundaryRun = CalorieCalculator.calculateAcsmKcalPerMinute(2.0, 0.0, 70.0)
        assertEquals(9.625, boundaryRun, 1e-3)

        // speed = 3.0 m/s -> 180 m/min; grade = 0.05 -> VO2 = 36.0 + 8.1 + 3.5 = 47.6
        // kcal/min = 47.6 * 65 / 200 = 15.47
        val uphillRun = CalorieCalculator.calculateAcsmKcalPerMinute(3.0, 0.05, 65.0)
        assertEquals(15.47, uphillRun, 1e-3)
    }

    @Test
    fun calculateAcsmKcalPerMinute_invalidInputs_returnsZero() {
        assertEquals(0.0, CalorieCalculator.calculateAcsmKcalPerMinute(0.0, 0.0, 70.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateAcsmKcalPerMinute(-1.0, 0.0, 70.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateAcsmKcalPerMinute(1.5, 0.0, 0.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateAcsmKcalPerMinute(1.5, 0.0, -70.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateAcsmKcalPerMinute(Double.NaN, 0.0, 70.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateAcsmKcalPerMinute(1.5, Double.NaN, 70.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateAcsmKcalPerMinute(1.5, 0.0, Double.POSITIVE_INFINITY), 1e-3)
    }

    @Test
    fun calculateIntervalActiveKcal_scalesByDurationSeconds() {
        val perMin = CalorieCalculator.calculateAcsmKcalPerMinute(2.5, 0.02, 70.0)
        assertEquals(perMin * 0.5, CalorieCalculator.calculateIntervalActiveKcal(2.5, 0.02, 70.0, 30.0), 1e-3)
        assertEquals(perMin * 5.0, CalorieCalculator.calculateIntervalActiveKcal(2.5, 0.02, 70.0, 300.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateIntervalActiveKcal(2.5, 0.02, 70.0, 0.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateIntervalActiveKcal(2.5, 0.02, 70.0, -10.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateIntervalActiveKcal(2.5, 0.02, 70.0, Double.NaN), 1e-3)
    }

    @Test
    fun calculateMetKcal_matchesStandardFormula() {
        // 8.0 * 3.5 * 70 / 200 * 30 = 294.0
        assertEquals(294.0, CalorieCalculator.calculateMetKcal(8.0, 70.0, 30.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateMetKcal(0.0, 70.0, 30.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateMetKcal(-3.0, 70.0, 30.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateMetKcal(8.0, 0.0, 30.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateMetKcal(8.0, 70.0, 0.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.calculateMetKcal(Double.NaN, 70.0, 30.0), 1e-3)
    }

    @Test
    fun estimateCaloriesFromSteps_allActivitiesAndScaling() {
        val walkKcal = CalorieCalculator.estimateCaloriesFromSteps(
            steps = 10_000,
            weightKg = 70.0,
            strideLengthCm = 72.0,
        )
        val runKcal = CalorieCalculator.estimateCaloriesFromSteps(
            steps = 10_000,
            weightKg = 70.0,
            strideLengthCm = 72.0,
            activityType = ActivityType.RUNNING,
        )
        val hikeKcal = CalorieCalculator.estimateCaloriesFromSteps(
            steps = 10_000,
            weightKg = 70.0,
            strideLengthCm = 72.0,
            activityType = ActivityType.HIKING,
        )
        val cycleKcal = CalorieCalculator.estimateCaloriesFromSteps(
            steps = 10_000,
            weightKg = 70.0,
            strideLengthCm = 72.0,
            activityType = ActivityType.CYCLING,
        )

        assertTrue(walkKcal > 250.0 && walkKcal < 550.0)
        assertTrue(runKcal > walkKcal)
        assertTrue(hikeKcal > walkKcal)
        assertTrue(cycleKcal > 0.0)

        // Linear scaling with steps
        val halfStepsWalk = CalorieCalculator.estimateCaloriesFromSteps(5_000, 70.0, 72.0, ActivityType.WALKING)
        assertEquals(walkKcal / 2.0, halfStepsWalk, 1e-3)
    }

    @Test
    fun estimateCaloriesFromSteps_invalidInputs_returnsZero() {
        assertEquals(0.0, CalorieCalculator.estimateCaloriesFromSteps(0, 70.0, 72.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.estimateCaloriesFromSteps(-100, 70.0, 72.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.estimateCaloriesFromSteps(1000, 0.0, 72.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.estimateCaloriesFromSteps(1000, 70.0, 0.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.estimateCaloriesFromSteps(1000, Double.NaN, 72.0), 1e-3)
        assertEquals(0.0, CalorieCalculator.estimateCaloriesFromSteps(1000, 70.0, Double.POSITIVE_INFINITY), 1e-3)
    }
}
