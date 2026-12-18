package com.pulsetrack.feature.utility.data

import com.pulsetrack.core.model.TimerConfig
import com.pulsetrack.core.model.TimerMode
import com.pulsetrack.core.model.TimerStage
import com.pulsetrack.core.sensors.TimerConfigFactory
import com.pulsetrack.feature.utility.model.UtilityAccentColor
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PersistedStopwatchLap(
    val lapNumber: Int,
    val lapDurationMs: Long,
    val totalElapsedMs: Long,
    val recordedAtEpochMs: Long = 0L,
)

@Serializable
data class PersistedStopwatchState(
    val accentColorKey: String = UtilityAccentColor.VIOLET.name,
    val accumulatedElapsedMs: Long = 0L,
    val isRunning: Boolean = false,
    val anchorElapsedRealtimeMs: Long? = null,
    val anchorWallClockEpochMs: Long? = null,
    val laps: List<PersistedStopwatchLap> = emptyList(),
)

@Serializable
data class PersistedTimerPayload(
    val mode: TimerMode = TimerMode.COUNTDOWN,
    val durationSeconds: Int = 60,
    val workSeconds: Int = 40,
    val restSeconds: Int = 20,
    val rounds: Int = 8,
    val warmupSeconds: Int = 0,
    val cooldownSeconds: Int = 0,
    val stages: List<TimerStage> = emptyList(),
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val accentColorKey: String = UtilityAccentColor.AMBER.name,
) {
    fun toTimerConfig(): TimerConfig = when (mode) {
        TimerMode.COUNTDOWN -> TimerConfigFactory.countdown(
            durationSeconds = durationSeconds.coerceAtLeast(1),
            soundEnabled = soundEnabled,
            vibrationEnabled = vibrationEnabled,
        )

        TimerMode.HIIT -> {
            if (warmupSeconds > 0 || cooldownSeconds > 0 || stages.isEmpty()) {
                TimerConfigFactory.hiit(
                    workSeconds = workSeconds.coerceAtLeast(1),
                    restSeconds = restSeconds.coerceAtLeast(0),
                    rounds = rounds.coerceAtLeast(1),
                    warmupSeconds = warmupSeconds.coerceAtLeast(0),
                    cooldownSeconds = cooldownSeconds.coerceAtLeast(0),
                    soundEnabled = soundEnabled,
                    vibrationEnabled = vibrationEnabled,
                )
            } else {
                TimerConfig(
                    mode = TimerMode.HIIT,
                    workSeconds = workSeconds.coerceAtLeast(1),
                    restSeconds = restSeconds.coerceAtLeast(0),
                    rounds = rounds.coerceAtLeast(1),
                    stages = stages.filter { it.durationSeconds > 0 },
                    soundEnabled = soundEnabled,
                    vibrationEnabled = vibrationEnabled,
                )
            }
        }

        TimerMode.CHAINED -> TimerConfigFactory.chained(
            stages = stages.ifEmpty {
                listOf(TimerStage(label = "Stage 1", durationSeconds = durationSeconds.coerceAtLeast(1)))
            },
            soundEnabled = soundEnabled,
            vibrationEnabled = vibrationEnabled,
        )
    }
}

@Serializable
data class PersistedCounterPayload(
    val stepSize: Int = 1,
    val targetCount: Int? = null,
    val allowNegative: Boolean = false,
    val resetDaily: Boolean = false,
    val unitLabel: String = "reps",
    val currentCount: Int = 0,
    val lastResetEpochDay: Long? = null,
    val accentColorKey: String = UtilityAccentColor.CYAN.name,
)

/**
 * Backward-compatible codec for reading and writing Utility item configurations and
 * persisted monotonic state inside `UtilityItemEntity.configJson`.
 */
object UtilityItemPayloadCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun decodeStopwatch(rawJson: String): PersistedStopwatchState =
        runCatching {
            if (rawJson.isBlank() || rawJson == "{}") {
                PersistedStopwatchState()
            } else {
                json.decodeFromString<PersistedStopwatchState>(rawJson)
            }
        }.getOrDefault(PersistedStopwatchState())

    fun encodeStopwatch(state: PersistedStopwatchState): String =
        json.encodeToString(state)

    fun decodeTimer(rawJson: String): PersistedTimerPayload =
        runCatching {
            if (rawJson.isBlank() || rawJson == "{}") {
                PersistedTimerPayload()
            } else {
                json.decodeFromString<PersistedTimerPayload>(rawJson)
            }
        }.getOrDefault(PersistedTimerPayload())

    fun encodeTimer(payload: PersistedTimerPayload): String =
        json.encodeToString(payload)

    fun decodeCounter(rawJson: String): PersistedCounterPayload =
        runCatching {
            if (rawJson.isBlank() || rawJson == "{}") {
                PersistedCounterPayload()
            } else {
                json.decodeFromString<PersistedCounterPayload>(rawJson)
            }
        }.getOrDefault(PersistedCounterPayload())

    fun encodeCounter(payload: PersistedCounterPayload): String =
        json.encodeToString(payload)
}
