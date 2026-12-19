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

    @Test
    fun `tracking models preserve backwards compatible defaults for Strava and history fields`() {
        val session = TrackingSession(
            activityType = ActivityType.RUNNING,
            startedAtEpochMs = 1_000L,
            activeDurationMs = 45_000L,
        )
        assertEquals("", session.title)
        assertEquals(SessionKind.ACTIVITY_SESSION, session.sessionKind)
        assertEquals(45_000L, session.movingDurationMs)
        assertEquals(null, session.perceivedEffort)

        val live = LiveTrackingMetrics()
        assertEquals(SessionKind.ACTIVITY_SESSION, live.sessionKind)
        assertEquals(0L, live.movingDurationMs)
        assertEquals(true, live.autoPauseEnabled)
        assertEquals(false, live.isAutoPaused)

        val draft = PendingSessionDraft(
            suggestedTitle = "Morning Run",
            activityType = ActivityType.RUNNING,
            startedAtEpochMs = 1_000L,
            endedAtEpochMs = 61_000L,
            activeDurationMs = 60_000L,
        )
        assertEquals(60_000L, draft.movingDurationMs)
        assertEquals(SessionKind.ACTIVITY_SESSION, draft.sessionKind)
        assertEquals("Topo & Trails", MapLayerStyle.TOPO.displayName)
        assertEquals("Location History", SessionKind.LOCATION_HISTORY.displayName)
    }

    @Test
    fun `nutrition models scale sum and compute goal breakdown accurately`() {
        val base = NutritionFacts(
            caloriesKcal = 200.0,
            proteinGrams = 20.0,
            carbsGrams = 10.0,
            fatGrams = 8.0,
            fiberGrams = 3.0,
            sodiumMg = 150.0,
        )
        val scaled = base.scale(1.5)
        assertEquals(300.0, scaled.caloriesKcal, 1e-6)
        assertEquals(30.0, scaled.proteinGrams, 1e-6)
        assertEquals(15.0, scaled.carbsGrams, 1e-6)
        assertEquals(12.0, scaled.fatGrams, 1e-6)
        assertEquals(0.0, base.scale(-2.0).caloriesKcal, 1e-6)
        assertEquals(0.0, base.scale(Double.NaN).caloriesKcal, 1e-6)

        val combined = base + scaled
        assertEquals(500.0, combined.caloriesKcal, 1e-6)
        assertEquals(375.0, combined.sodiumMg, 1e-6)

        val breakdown = CalorieGoalBreakdown(
            bmrKcal = 1600.0,
            tdeeKcal = 2200.0,
            goalMode = CalorieGoalMode.LOSE,
            targetAdjustmentKcal = CalorieGoalMode.LOSE.adjustmentKcal,
            activeCaloriesBurned = 300.0,
            consumedKcal = 2250.0,
        )
        assertEquals(1700.0, breakdown.baseBudgetKcal, 1e-6)
        assertEquals(2000.0, breakdown.totalGoalKcal, 1e-6)
        assertEquals(-250.0, breakdown.remainingKcal, 1e-6)
        assertEquals(1.125f, breakdown.progressFraction, 1e-4f)
        assertEquals(1950.0, breakdown.netCaloriesKcal, 1e-6)

        val floored = CalorieGoalBreakdown(
            bmrKcal = 800.0,
            tdeeKcal = 1000.0,
            goalMode = CalorieGoalMode.LOSE,
            targetAdjustmentKcal = -500,
        )
        assertEquals(1200.0, floored.baseBudgetKcal, 1e-6)
        assertEquals(1200.0, floored.totalGoalKcal, 1e-6)

        assertEquals(DashboardCardType.NUTRITION, DashboardCardType.entries.last())
        assertEquals(listOf(0, 1, 2, 3), MealType.entries.map { it.sortOrder })
        assertEquals(FoodSource.FATSECRET, FoodSource.entries.first())
    }
}
