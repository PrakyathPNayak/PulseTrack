package com.pulsetrack.feature.utility.domain

import com.pulsetrack.feature.utility.data.PersistedCounterPayload
import java.time.Instant
import java.time.ZoneId

data class CounterApplyResult(
    val updatedPayload: PersistedCounterPayload,
    val appliedDelta: Int,
    val didChange: Boolean,
)

/**
 * Pure domain logic for tally counter step arithmetic, target progress,
 * and midnight daily auto-reset evaluation.
 */
object CounterLogic {

    fun epochDayFor(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate().toEpochDay()

    fun applyDelta(
        payload: PersistedCounterPayload,
        requestedDelta: Int,
        todayEpochDay: Long,
    ): CounterApplyResult {
        val rawNext = payload.currentCount + requestedDelta
        val clampedNext = if (payload.allowNegative) rawNext else rawNext.coerceAtLeast(0)
        val actualDelta = clampedNext - payload.currentCount
        val normalizedDay = payload.lastResetEpochDay ?: todayEpochDay
        val updated = payload.copy(
            currentCount = clampedNext,
            lastResetEpochDay = normalizedDay,
        )
        return CounterApplyResult(
            updatedPayload = updated,
            appliedDelta = actualDelta,
            didChange = actualDelta != 0,
        )
    }

    fun resetCount(
        payload: PersistedCounterPayload,
        todayEpochDay: Long,
    ): CounterApplyResult {
        val actualDelta = -payload.currentCount
        val updated = payload.copy(
            currentCount = 0,
            lastResetEpochDay = todayEpochDay,
        )
        return CounterApplyResult(
            updatedPayload = updated,
            appliedDelta = actualDelta,
            didChange = actualDelta != 0,
        )
    }

    fun shouldAutoResetForDay(
        payload: PersistedCounterPayload,
        todayEpochDay: Long,
    ): Boolean {
        if (!payload.resetDaily) return false
        val lastDay = payload.lastResetEpochDay ?: return false
        return lastDay < todayEpochDay
    }

    fun applyDailyAutoResetIfNeeded(
        payload: PersistedCounterPayload,
        todayEpochDay: Long,
    ): PersistedCounterPayload? {
        if (!payload.resetDaily) return null
        val lastDay = payload.lastResetEpochDay
        if (lastDay == null) {
            // Stamp initial tracking day without wiping existing count on first observation.
            return payload.copy(lastResetEpochDay = todayEpochDay)
        }
        if (lastDay >= todayEpochDay) return null
        return payload.copy(
            currentCount = 0,
            lastResetEpochDay = todayEpochDay,
        )
    }

    fun computeGoalProgress(count: Int, targetCount: Int?): Float? {
        val target = targetCount?.takeIf { it > 0 } ?: return null
        return (count.toFloat() / target.toFloat()).coerceIn(0f, 1f)
    }

    fun quickStepValues(customStepSize: Int): List<Int> {
        val safeCustom = customStepSize.coerceAtLeast(1)
        val base = listOf(1, 5, 10)
        return if (safeCustom in base) {
            base
        } else {
            (base + safeCustom).distinct().sorted()
        }
    }
}
