package com.pulsetrack.feature.utility.domain

import com.pulsetrack.core.model.StopwatchLap
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.feature.utility.data.PersistedStopwatchLap
import com.pulsetrack.feature.utility.data.PersistedStopwatchState

data class LapExtrema(
    val fastestLapNumber: Int? = null,
    val slowestLapNumber: Int? = null,
)

/**
 * Pure monotonic stopwatch state transitions and reboot-resilient elapsed calculation.
 *
 * Uses [Clock.elapsedRealtimeMs] for all same-boot elapsed calculations (immune to NTP/DST jumps)
 * and falls back to wall-clock anchor delta ONLY when `nowElapsedRealtimeMs < anchorElapsedRealtimeMs`
 * (indicating a device reboot since the stopwatch was last anchored).
 */
object StopwatchEngine {

    fun computeElapsedMs(
        state: PersistedStopwatchState,
        nowElapsedRealtimeMs: Long,
        nowWallClockEpochMs: Long,
    ): Long {
        if (!state.isRunning) {
            return state.accumulatedElapsedMs.coerceAtLeast(0L)
        }
        val anchorElapsed = state.anchorElapsedRealtimeMs ?: return state.accumulatedElapsedMs.coerceAtLeast(0L)
        val deltaMs = if (nowElapsedRealtimeMs >= anchorElapsed) {
            nowElapsedRealtimeMs - anchorElapsed
        } else {
            // Monotonic clock reset below anchor => device rebooted while running.
            val anchorWall = state.anchorWallClockEpochMs
            if (anchorWall != null && nowWallClockEpochMs >= anchorWall) {
                nowWallClockEpochMs - anchorWall
            } else {
                0L
            }
        }
        return (state.accumulatedElapsedMs + deltaMs).coerceAtLeast(0L)
    }

    /**
     * Re-anchors a running stopwatch after a detected reboot so subsequent ticks
     * use the new boot's monotonic clock cleanly without losing accumulated time.
     */
    fun recoverAfterRebootIfNeeded(
        state: PersistedStopwatchState,
        clock: Clock,
    ): PersistedStopwatchState {
        if (!state.isRunning) return state
        val anchorElapsed = state.anchorElapsedRealtimeMs ?: return state
        val nowElapsed = clock.elapsedRealtimeMs()
        if (nowElapsed >= anchorElapsed) return state

        val nowWall = clock.currentTimeMs()
        val recoveredTotal = computeElapsedMs(state, nowElapsed, nowWall)
        return state.copy(
            accumulatedElapsedMs = recoveredTotal,
            anchorElapsedRealtimeMs = nowElapsed,
            anchorWallClockEpochMs = nowWall,
        )
    }

    fun start(
        state: PersistedStopwatchState,
        clock: Clock,
    ): PersistedStopwatchState {
        if (state.isRunning) return recoverAfterRebootIfNeeded(state, clock)
        return state.copy(
            isRunning = true,
            anchorElapsedRealtimeMs = clock.elapsedRealtimeMs(),
            anchorWallClockEpochMs = clock.currentTimeMs(),
        )
    }

    fun pause(
        state: PersistedStopwatchState,
        clock: Clock,
    ): PersistedStopwatchState {
        if (!state.isRunning) return state
        val total = computeElapsedMs(
            state = state,
            nowElapsedRealtimeMs = clock.elapsedRealtimeMs(),
            nowWallClockEpochMs = clock.currentTimeMs(),
        )
        return state.copy(
            accumulatedElapsedMs = total,
            isRunning = false,
            anchorElapsedRealtimeMs = null,
            anchorWallClockEpochMs = null,
        )
    }

    fun toggle(
        state: PersistedStopwatchState,
        clock: Clock,
    ): PersistedStopwatchState = if (state.isRunning) pause(state, clock) else start(state, clock)

    fun reset(state: PersistedStopwatchState): PersistedStopwatchState = state.copy(
        accumulatedElapsedMs = 0L,
        isRunning = false,
        anchorElapsedRealtimeMs = null,
        anchorWallClockEpochMs = null,
        laps = emptyList(),
    )

    fun recordLap(
        state: PersistedStopwatchState,
        clock: Clock,
    ): PersistedStopwatchState {
        val nowElapsed = clock.elapsedRealtimeMs()
        val nowWall = clock.currentTimeMs()
        val totalElapsed = computeElapsedMs(state, nowElapsed, nowWall)
        if (totalElapsed <= 0L && !state.isRunning) return state

        val previousTotal = state.laps.maxOfOrNull { it.totalElapsedMs } ?: 0L
        val lapDuration = (totalElapsed - previousTotal).coerceAtLeast(0L)
        val nextLapNumber = (state.laps.maxOfOrNull { it.lapNumber } ?: 0) + 1
        val newLap = PersistedStopwatchLap(
            lapNumber = nextLapNumber,
            lapDurationMs = lapDuration,
            totalElapsedMs = totalElapsed,
            recordedAtEpochMs = nowWall,
        )
        return state.copy(
            laps = state.laps + newLap,
        )
    }

    fun analyzeLaps(laps: List<StopwatchLap>): LapExtrema {
        if (laps.size < 2) return LapExtrema()
        val fastest = laps.minByOrNull { it.lapDurationMs } ?: return LapExtrema()
        val slowest = laps.maxByOrNull { it.lapDurationMs } ?: return LapExtrema()
        if (fastest.lapDurationMs == slowest.lapDurationMs) return LapExtrema()
        return LapExtrema(
            fastestLapNumber = fastest.lapNumber,
            slowestLapNumber = slowest.lapNumber,
        )
    }

    fun PersistedStopwatchLap.toDomain(): StopwatchLap = StopwatchLap(
        lapNumber = lapNumber,
        lapDurationMs = lapDurationMs,
        totalElapsedMs = totalElapsedMs,
        recordedAtEpochMs = recordedAtEpochMs,
    )
}
