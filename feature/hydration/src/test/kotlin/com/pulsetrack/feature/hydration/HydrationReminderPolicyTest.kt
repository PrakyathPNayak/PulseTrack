package com.pulsetrack.feature.hydration

import com.pulsetrack.core.model.HydrationGoalBreakdown
import com.pulsetrack.core.model.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HydrationReminderPolicyTest {

    private val behindTargetBreakdown = HydrationGoalBreakdown(
        baseGoalMl = 2400,
        activityBonusMl = 400,
        altitudeBonusMl = 100,
        consumedEffectiveMl = 1500,
        consumedRawMl = 1600,
    )

    private val goalMetBreakdown = behindTargetBreakdown.copy(
        consumedEffectiveMl = 2950,
        consumedRawMl = 2950,
    )

    @Test
    fun evaluateInactivityReminder_disabledReturnsNoNotification() {
        val decision = HydrationReminderPolicy.evaluateInactivityReminder(
            enabled = false,
            intervalMinutes = 90,
            nowEpochMs = 10_000_000L,
            lastLoggedAtEpochMs = null,
            breakdown = behindTargetBreakdown,
            unitSystem = UnitSystem.METRIC,
            currentHourOfDay = 14,
        )

        assertFalse(decision.shouldNotify)
        assertEquals(ReminderReason.REMINDERS_DISABLED, decision.reason)
    }

    @Test
    fun evaluateInactivityReminder_goalMetReturnsNoNotification() {
        val decision = HydrationReminderPolicy.evaluateInactivityReminder(
            enabled = true,
            intervalMinutes = 90,
            nowEpochMs = 10_000_000L,
            lastLoggedAtEpochMs = null,
            breakdown = goalMetBreakdown,
            unitSystem = UnitSystem.METRIC,
            currentHourOfDay = 14,
        )

        assertFalse(decision.shouldNotify)
        assertEquals(ReminderReason.GOAL_MET, decision.reason)
    }

    @Test
    fun evaluateInactivityReminder_quietHoursSuppressed() {
        val nightDecision = HydrationReminderPolicy.evaluateInactivityReminder(
            enabled = true,
            intervalMinutes = 60,
            nowEpochMs = 10_000_000L,
            lastLoggedAtEpochMs = null,
            breakdown = behindTargetBreakdown,
            unitSystem = UnitSystem.METRIC,
            currentHourOfDay = 23,
        )
        val earlyMorningDecision = HydrationReminderPolicy.evaluateInactivityReminder(
            enabled = true,
            intervalMinutes = 60,
            nowEpochMs = 10_000_000L,
            lastLoggedAtEpochMs = null,
            breakdown = behindTargetBreakdown,
            unitSystem = UnitSystem.METRIC,
            currentHourOfDay = 5,
        )

        assertFalse(nightDecision.shouldNotify)
        assertEquals(ReminderReason.QUIET_HOURS, nightDecision.reason)
        assertFalse(earlyMorningDecision.shouldNotify)
        assertEquals(ReminderReason.QUIET_HOURS, earlyMorningDecision.reason)
    }

    @Test
    fun evaluateInactivityReminder_recentIntakeSuppressed() {
        val nowMs = 10_000_000L
        val thirtyMinAgoMs = nowMs - 30 * 60_000L

        val decision = HydrationReminderPolicy.evaluateInactivityReminder(
            enabled = true,
            intervalMinutes = 90,
            nowEpochMs = nowMs,
            lastLoggedAtEpochMs = thirtyMinAgoMs,
            breakdown = behindTargetBreakdown,
            unitSystem = UnitSystem.METRIC,
            currentHourOfDay = 11,
        )

        assertFalse(decision.shouldNotify)
        assertEquals(ReminderReason.RECENT_INTAKE, decision.reason)
    }

    @Test
    fun evaluateInactivityReminder_inactivityExceededTriggersNotificationWithUnitFormatting() {
        val nowMs = 10_000_000L
        val twoHoursAgoMs = nowMs - 120 * 60_000L

        val metricDecision = HydrationReminderPolicy.evaluateInactivityReminder(
            enabled = true,
            intervalMinutes = 90,
            nowEpochMs = nowMs,
            lastLoggedAtEpochMs = twoHoursAgoMs,
            breakdown = behindTargetBreakdown,
            unitSystem = UnitSystem.METRIC,
            currentHourOfDay = 15,
        )
        assertTrue(metricDecision.shouldNotify)
        assertEquals(ReminderReason.INACTIVITY_DUE, metricDecision.reason)
        assertTrue(metricDecision.message.contains("1,400 ml"))

        val imperialDecision = HydrationReminderPolicy.evaluateInactivityReminder(
            enabled = true,
            intervalMinutes = 90,
            nowEpochMs = nowMs,
            lastLoggedAtEpochMs = twoHoursAgoMs,
            breakdown = behindTargetBreakdown,
            unitSystem = UnitSystem.IMPERIAL,
            currentHourOfDay = 15,
        )
        assertTrue(imperialDecision.shouldNotify)
        assertTrue(imperialDecision.message.contains("oz"))
    }

    @Test
    fun evaluatePostExertionReminder_triggersOnHighCaloriesOrElevationWhenBehindTarget() {
        val highCalories = HydrationReminderPolicy.evaluatePostExertionReminder(
            enabled = true,
            workoutCaloriesKcal = 420.0,
            workoutElevationGainMeters = 20.0,
            breakdown = behindTargetBreakdown,
            unitSystem = UnitSystem.METRIC,
        )
        assertTrue(highCalories.shouldNotify)
        assertEquals(ReminderReason.POST_EXERTION_RECOVERY, highCalories.reason)
        assertTrue(highCalories.message.contains("1,400 ml"))

        val highClimb = HydrationReminderPolicy.evaluatePostExertionReminder(
            enabled = true,
            workoutCaloriesKcal = 180.0,
            workoutElevationGainMeters = 200.0,
            breakdown = behindTargetBreakdown,
            unitSystem = UnitSystem.METRIC,
        )
        assertTrue(highClimb.shouldNotify)
        assertEquals(ReminderReason.POST_EXERTION_RECOVERY, highClimb.reason)
    }

    @Test
    fun evaluatePostExertionReminder_skipsLowExertionOrGoalMet() {
        val lowExertion = HydrationReminderPolicy.evaluatePostExertionReminder(
            enabled = true,
            workoutCaloriesKcal = 120.0,
            workoutElevationGainMeters = 30.0,
            breakdown = behindTargetBreakdown,
            unitSystem = UnitSystem.METRIC,
        )
        assertFalse(lowExertion.shouldNotify)
        assertEquals(ReminderReason.BELOW_EXERTION_THRESHOLD, lowExertion.reason)

        val goalMet = HydrationReminderPolicy.evaluatePostExertionReminder(
            enabled = true,
            workoutCaloriesKcal = 500.0,
            workoutElevationGainMeters = 250.0,
            breakdown = goalMetBreakdown,
            unitSystem = UnitSystem.METRIC,
        )
        assertFalse(goalMet.shouldNotify)
        assertEquals(ReminderReason.GOAL_MET, goalMet.reason)
    }
}
