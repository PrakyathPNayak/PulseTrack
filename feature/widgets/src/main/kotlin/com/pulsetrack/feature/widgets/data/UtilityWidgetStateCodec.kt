package com.pulsetrack.feature.widgets.data

import com.pulsetrack.core.model.TimerConfig
import com.pulsetrack.core.model.TimerMode
import com.pulsetrack.core.model.UtilityItemType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

/**
 * Persisted monotonic runtime state embedded under the `"stateJson"` key inside
 * [com.pulsetrack.core.database.entity.UtilityItemEntity.configJson].
 *
 * All timing anchors strictly use `SystemClock.elapsedRealtime()` so durations remain
 * immune to NTP/DST/wall-clock jumps. Because consumers decode `TimerConfig` with
 * `ignoreUnknownKeys = true`, embedding `"stateJson"` preserves full compatibility.
 */
@Serializable
data class PersistedUtilityState(
    val isRunning: Boolean = false,
    val accumulatedElapsedMs: Long = 0L,
    val remainingMs: Long? = null,
    val totalDurationMs: Long = 0L,
    val anchorElapsedRealtimeMs: Long? = null,
    val anchorEndElapsedRealtimeMs: Long? = null,
    val isCompleted: Boolean = false,
)

/**
 * Evaluated runtime readout for a utility item at a given monotonic timestamp.
 */
data class EvaluatedUtilityState(
    val displayTimeMs: Long,
    val totalDurationMs: Long,
    val isRunning: Boolean,
    val isCompleted: Boolean,
    val stageSubtitle: String,
)

/**
 * Pure codec and monotonic Play/Pause reducer for utility widget items stored in Room.
 */
object UtilityWidgetStateCodec {

    const val STATE_JSON_KEY = "stateJson"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Parses [TimerConfig] safely from [configJson], returning defaults on malformed JSON.
     */
    fun decodeTimerConfig(configJson: String): TimerConfig =
        runCatching { json.decodeFromString<TimerConfig>(configJson) }
            .getOrDefault(TimerConfig())

    /**
     * Resolves the total primary stage duration and descriptive subtitle for a [TimerConfig].
     */
    fun resolveTimerDescriptor(config: TimerConfig): Pair<Long, String> = when (config.mode) {
        TimerMode.COUNTDOWN -> {
            val customStage = config.stages.firstOrNull { it.durationSeconds > 0 }
            val durationSec = (customStage?.durationSeconds ?: config.durationSeconds).coerceAtLeast(1)
            val label = customStage?.label?.takeIf { it.isNotBlank() } ?: "Countdown"
            durationSec * 1_000L to label
        }

        TimerMode.HIIT -> {
            val firstStage = config.stages.firstOrNull { it.durationSeconds > 0 }
            val rounds = config.rounds.coerceAtLeast(1)
            val durationSec = (firstStage?.durationSeconds ?: config.workSeconds).coerceAtLeast(1)
            val label = firstStage?.label?.takeIf { it.isNotBlank() }
                ?: "HIIT • ${config.workSeconds}s/${config.restSeconds}s × $rounds"
            durationSec * 1_000L to label
        }

        TimerMode.CHAINED -> {
            val firstStage = config.stages.firstOrNull { it.durationSeconds > 0 }
            val durationSec = (firstStage?.durationSeconds ?: config.durationSeconds).coerceAtLeast(1)
            val label = firstStage?.label?.takeIf { it.isNotBlank() } ?: "Stage 1"
            durationSec * 1_000L to label
        }
    }

    /**
     * Reads embedded [PersistedUtilityState] from [configJson], returning `null` if absent or malformed.
     */
    fun readPersistedState(configJson: String): PersistedUtilityState? {
        if (configJson.isBlank()) return null
        val root = runCatching { json.parseToJsonElement(configJson).jsonObject }.getOrNull() ?: return null
        val stateElement = root[STATE_JSON_KEY] ?: return null
        return runCatching { json.decodeFromJsonElement<PersistedUtilityState>(stateElement) }.getOrNull()
    }

    /**
     * Merges [state] into [configJson] under [STATE_JSON_KEY] while preserving all existing config keys.
     */
    fun writePersistedState(
        configJson: String,
        state: PersistedUtilityState,
    ): String {
        val existingEntries: Map<String, JsonElement> = runCatching {
            if (configJson.isBlank()) emptyMap()
            else json.parseToJsonElement(configJson).jsonObject.toMap()
        }.getOrDefault(emptyMap())

        val merged = LinkedHashMap<String, JsonElement>(existingEntries.size + 1)
        merged.putAll(existingEntries)
        merged[STATE_JSON_KEY] = json.encodeToJsonElement(state)
        return JsonObject(merged).toString()
    }

    /**
     * Evaluates the live monotonic display duration and running/completed flags at [nowElapsedRealtimeMs].
     * Handles device reboot safely (if `nowElapsedRealtimeMs < anchorElapsedRealtimeMs`, falls back to stored snapshot).
     */
    fun evaluateState(
        type: UtilityItemType,
        configJson: String,
        nowElapsedRealtimeMs: Long,
    ): EvaluatedUtilityState {
        val persisted = readPersistedState(configJson)
        return when (type) {
            UtilityItemType.STOPWATCH -> {
                val baseElapsed = persisted?.accumulatedElapsedMs?.coerceAtLeast(0L) ?: 0L
                val isRunning = persisted?.isRunning == true
                val anchor = persisted?.anchorElapsedRealtimeMs
                val liveElapsed = if (isRunning && anchor != null && nowElapsedRealtimeMs >= anchor) {
                    baseElapsed + (nowElapsedRealtimeMs - anchor)
                } else {
                    baseElapsed
                }
                EvaluatedUtilityState(
                    displayTimeMs = liveElapsed,
                    totalDurationMs = 0L,
                    isRunning = isRunning,
                    isCompleted = false,
                    stageSubtitle = if (isRunning) "Stopwatch • Live" else "Stopwatch",
                )
            }

            UtilityItemType.TIMER -> {
                val config = decodeTimerConfig(configJson)
                val (resolvedDurationMs, stageLabel) = resolveTimerDescriptor(config)
                val totalDurationMs = persisted?.totalDurationMs?.takeIf { it > 0L } ?: resolvedDurationMs

                if (persisted == null) {
                    EvaluatedUtilityState(
                        displayTimeMs = totalDurationMs,
                        totalDurationMs = totalDurationMs,
                        isRunning = false,
                        isCompleted = false,
                        stageSubtitle = stageLabel,
                    )
                } else if (persisted.isRunning) {
                    val anchorStart = persisted.anchorElapsedRealtimeMs
                    val anchorEnd = persisted.anchorEndElapsedRealtimeMs
                    val storedRemaining = (persisted.remainingMs ?: totalDurationMs).coerceIn(0L, totalDurationMs)
                    val remaining = when {
                        anchorEnd == null -> storedRemaining
                        anchorStart != null && nowElapsedRealtimeMs < anchorStart -> storedRemaining
                        else -> (anchorEnd - nowElapsedRealtimeMs).coerceAtLeast(0L)
                    }
                    val completed = remaining == 0L
                    EvaluatedUtilityState(
                        displayTimeMs = remaining,
                        totalDurationMs = totalDurationMs,
                        isRunning = !completed,
                        isCompleted = completed,
                        stageSubtitle = if (completed) "Completed" else stageLabel,
                    )
                } else {
                    val remaining = (persisted.remainingMs ?: totalDurationMs).coerceIn(0L, totalDurationMs)
                    val completed = persisted.isCompleted || remaining == 0L
                    EvaluatedUtilityState(
                        displayTimeMs = if (completed) 0L else remaining,
                        totalDurationMs = totalDurationMs,
                        isRunning = false,
                        isCompleted = completed,
                        stageSubtitle = if (completed) "Completed" else stageLabel,
                    )
                }
            }

            UtilityItemType.COUNTER -> {
                EvaluatedUtilityState(
                    displayTimeMs = 0L,
                    totalDurationMs = 0L,
                    isRunning = false,
                    isCompleted = false,
                    stageSubtitle = "Counter",
                )
            }
        }
    }

    /**
     * Applies a monotonic Play/Pause toggle at [nowElapsedRealtimeMs] and returns the updated `configJson`.
     */
    fun togglePlayPause(
        type: UtilityItemType,
        configJson: String,
        nowElapsedRealtimeMs: Long,
    ): String {
        val current = evaluateState(
            type = type,
            configJson = configJson,
            nowElapsedRealtimeMs = nowElapsedRealtimeMs,
        )

        val nextState = when (type) {
            UtilityItemType.STOPWATCH -> {
                if (current.isRunning) {
                    PersistedUtilityState(
                        isRunning = false,
                        accumulatedElapsedMs = current.displayTimeMs,
                        anchorElapsedRealtimeMs = null,
                        anchorEndElapsedRealtimeMs = null,
                        isCompleted = false,
                    )
                } else {
                    PersistedUtilityState(
                        isRunning = true,
                        accumulatedElapsedMs = current.displayTimeMs,
                        anchorElapsedRealtimeMs = nowElapsedRealtimeMs,
                        anchorEndElapsedRealtimeMs = null,
                        isCompleted = false,
                    )
                }
            }

            UtilityItemType.TIMER -> {
                val totalMs = current.totalDurationMs.coerceAtLeast(1_000L)
                if (current.isRunning) {
                    val remaining = current.displayTimeMs.coerceIn(0L, totalMs)
                    PersistedUtilityState(
                        isRunning = false,
                        remainingMs = remaining,
                        totalDurationMs = totalMs,
                        anchorElapsedRealtimeMs = null,
                        anchorEndElapsedRealtimeMs = null,
                        isCompleted = remaining == 0L,
                    )
                } else {
                    val startRemaining = if (current.isCompleted || current.displayTimeMs <= 0L) {
                        totalMs
                    } else {
                        current.displayTimeMs.coerceIn(1L, totalMs)
                    }
                    PersistedUtilityState(
                        isRunning = true,
                        remainingMs = startRemaining,
                        totalDurationMs = totalMs,
                        anchorElapsedRealtimeMs = nowElapsedRealtimeMs,
                        anchorEndElapsedRealtimeMs = nowElapsedRealtimeMs + startRemaining,
                        isCompleted = false,
                    )
                }
            }

            UtilityItemType.COUNTER -> return configJson
        }

        return writePersistedState(configJson = configJson, state = nextState)
    }
}
