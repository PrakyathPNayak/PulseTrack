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
}
