package com.pulsetrack.core.sensors

import com.pulsetrack.core.model.TimerConfig
import com.pulsetrack.core.model.TimerMode
import com.pulsetrack.core.model.TimerStage
import com.pulsetrack.core.model.TimerState

sealed interface TimerCueEvent {
    data class StageChanged(
        val stageIndex: Int,
        val stageLabel: String,
        val isRest: Boolean,
        val speechText: String,
    ) : TimerCueEvent

    data class CountdownWarning(
        val secondsRemaining: Int,
        val speechText: String,
    ) : TimerCueEvent

    data class CountdownTick(
        val secondsRemaining: Int,
    ) : TimerCueEvent

    data class Completed(
        val speechText: String = "Timer complete",
    ) : TimerCueEvent
}

/**
 * Convenience builders for standard Countdown, HIIT, Tabata, EMOM, and Chained timers.
 */
object TimerConfigFactory {

    fun countdown(
        durationSeconds: Int,
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true,
    ): TimerConfig = TimerConfig(
        mode = TimerMode.COUNTDOWN,
        durationSeconds = durationSeconds.coerceAtLeast(1),
        soundEnabled = soundEnabled,
        vibrationEnabled = vibrationEnabled,
    )

    fun hiit(
        workSeconds: Int,
        restSeconds: Int,
        rounds: Int,
        warmupSeconds: Int = 0,
        cooldownSeconds: Int = 0,
        includeFinalRest: Boolean = false,
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true,
    ): TimerConfig {
        val safeRounds = rounds.coerceAtLeast(1)
        val safeWork = workSeconds.coerceAtLeast(1)
        val safeRest = restSeconds.coerceAtLeast(0)
        val stages = buildList {
            if (warmupSeconds > 0) {
                add(TimerStage(label = "Warmup", durationSeconds = warmupSeconds, isRest = true))
            }
            for (round in 1..safeRounds) {
                add(TimerStage(label = "Work $round/$safeRounds", durationSeconds = safeWork, isRest = false))
                val shouldAddRest = safeRest > 0 && (round < safeRounds || includeFinalRest)
                if (shouldAddRest) {
                    add(TimerStage(label = "Rest $round/$safeRounds", durationSeconds = safeRest, isRest = true))
                }
            }
            if (cooldownSeconds > 0) {
                add(TimerStage(label = "Cooldown", durationSeconds = cooldownSeconds, isRest = true))
            }
        }
        return TimerConfig(
            mode = TimerMode.HIIT,
            workSeconds = safeWork,
            restSeconds = safeRest,
            rounds = safeRounds,
            stages = stages,
            soundEnabled = soundEnabled,
            vibrationEnabled = vibrationEnabled,
        )
    }

    fun tabata(
        rounds: Int = 8,
        warmupSeconds: Int = 0,
        cooldownSeconds: Int = 0,
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true,
    ): TimerConfig = hiit(
        workSeconds = 20,
        restSeconds = 10,
        rounds = rounds,
        warmupSeconds = warmupSeconds,
        cooldownSeconds = cooldownSeconds,
        soundEnabled = soundEnabled,
        vibrationEnabled = vibrationEnabled,
    )

    fun emom(
        rounds: Int = 10,
        intervalSeconds: Int = 60,
        warmupSeconds: Int = 0,
        cooldownSeconds: Int = 0,
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true,
    ): TimerConfig = hiit(
        workSeconds = intervalSeconds.coerceAtLeast(1),
        restSeconds = 0,
        rounds = rounds,
        warmupSeconds = warmupSeconds,
        cooldownSeconds = cooldownSeconds,
        soundEnabled = soundEnabled,
        vibrationEnabled = vibrationEnabled,
    )

    fun chained(
        stages: List<TimerStage>,
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true,
    ): TimerConfig = TimerConfig(
        mode = TimerMode.CHAINED,
        stages = stages.filter { it.durationSeconds > 0 },
        soundEnabled = soundEnabled,
        vibrationEnabled = vibrationEnabled,
    )
}

/**
 * Pure monotonic timer engine supporting Countdown, HIIT/Tabata/EMOM, and
 * Chained multi-stage timers with voice/haptic cue emission.
 */
class UtilityTimerEngine(
    private val clock: Clock,
) {
    private var currentConfigInternal: TimerConfig = TimerConfig()
    private var resolvedStages: List<TimerStage> = resolveStages(currentConfigInternal)
    private var currentStateInternal: TimerState = buildInitialState(itemId = 0L)

    private var warned30s: Boolean = false
    private var warned10s: Boolean = false
    private var lastTickCueSecond: Int? = null
    private var hasStartedOnce: Boolean = false

    val state: TimerState
        get() = currentStateInternal

    val config: TimerConfig
        get() = currentConfigInternal

    val stages: List<TimerStage>
        get() = resolvedStages

    fun configure(
        itemId: Long = 0L,
        config: TimerConfig,
    ): TimerState {
        currentConfigInternal = config
        resolvedStages = resolveStages(config)
        resetStageCueFlags()
        hasStartedOnce = false
        currentStateInternal = buildInitialState(itemId = itemId)
        return currentStateInternal
    }

    fun start(): List<TimerCueEvent> {
        if (currentStateInternal.isRunning) return emptyList()

        if (currentStateInternal.isCompleted) {
            resetStageCueFlags()
            hasStartedOnce = false
            currentStateInternal = buildInitialState(itemId = currentStateInternal.itemId)
        }

        val now = clock.elapsedRealtimeMs()
        val remaining = currentStateInternal.remainingMs.coerceAtLeast(1L)
        val firstStart = !hasStartedOnce
        hasStartedOnce = true

        currentStateInternal = currentStateInternal.copy(
            isRunning = true,
            isCompleted = false,
            anchorEndElapsedRealtimeMs = now + remaining,
        )

        return if (firstStart) {
            val stage = resolvedStages[currentStateInternal.currentStageIndex]
            listOf(
                TimerCueEvent.StageChanged(
                    stageIndex = currentStateInternal.currentStageIndex,
                    stageLabel = stage.label,
                    isRest = stage.isRest,
                    speechText = resolveStageSpeech(stage),
                ),
            )
        } else {
            emptyList()
        }
    }

    fun pause(): TimerState {
        if (!currentStateInternal.isRunning) return currentStateInternal
        val now = clock.elapsedRealtimeMs()
        val anchorEnd = currentStateInternal.anchorEndElapsedRealtimeMs ?: now
        val remaining = (anchorEnd - now).coerceAtLeast(0L)
        currentStateInternal = currentStateInternal.copy(
            remainingMs = remaining,
            isRunning = false,
            anchorEndElapsedRealtimeMs = null,
        )
        return currentStateInternal
    }

    fun resume(): List<TimerCueEvent> = start()

    fun skipStage(): List<TimerCueEvent> {
        if (currentStateInternal.isCompleted) return emptyList()
        val nextIndex = currentStateInternal.currentStageIndex + 1
        if (nextIndex >= resolvedStages.size) {
            return listOf(completeTimer())
        }

        val nextStage = resolvedStages[nextIndex]
        val nextDurationMs = nextStage.durationSeconds * 1_000L
        resetStageCueFlags()
        val anchorEnd = if (currentStateInternal.isRunning) {
            clock.elapsedRealtimeMs() + nextDurationMs
        } else {
            null
        }
        currentStateInternal = currentStateInternal.copy(
            currentStageIndex = nextIndex,
            currentStageLabel = nextStage.label,
            isRestStage = nextStage.isRest,
            totalStageMs = nextDurationMs,
            remainingMs = nextDurationMs,
            anchorEndElapsedRealtimeMs = anchorEnd,
            isCompleted = false,
        )
        return listOf(
            TimerCueEvent.StageChanged(
                stageIndex = nextIndex,
                stageLabel = nextStage.label,
                isRest = nextStage.isRest,
                speechText = resolveStageSpeech(nextStage),
            ),
        )
    }

    fun reset(): TimerState {
        resetStageCueFlags()
        hasStartedOnce = false
        currentStateInternal = buildInitialState(itemId = currentStateInternal.itemId)
        return currentStateInternal
    }

    fun stop(): TimerState = reset()

    fun tick(): List<TimerCueEvent> {
        if (!currentStateInternal.isRunning || currentStateInternal.isCompleted) {
            return emptyList()
        }

        val now = clock.elapsedRealtimeMs()
        val anchorEnd = currentStateInternal.anchorEndElapsedRealtimeMs ?: return emptyList()
        val rawRemaining = anchorEnd - now
        val events = mutableListOf<TimerCueEvent>()

        if (rawRemaining > 0L) {
            currentStateInternal = currentStateInternal.copy(remainingMs = rawRemaining)
            collectInStageCues(
                totalStageMs = currentStateInternal.totalStageMs,
                remainingMs = rawRemaining,
                events = events,
            )
            return events
        }

        // Current stage finished; carry over any monotonic overshoot into subsequent stage(s).
        var overflowMs = -rawRemaining
        var stageIndex = currentStateInternal.currentStageIndex

        while (true) {
            stageIndex += 1
            if (stageIndex >= resolvedStages.size) {
                events.add(completeTimer())
                return events
            }

            val nextStage = resolvedStages[stageIndex]
            val nextDurationMs = nextStage.durationSeconds * 1_000L
            resetStageCueFlags()
            events.add(
                TimerCueEvent.StageChanged(
                    stageIndex = stageIndex,
                    stageLabel = nextStage.label,
                    isRest = nextStage.isRest,
                    speechText = resolveStageSpeech(nextStage),
                ),
            )

            if (overflowMs < nextDurationMs) {
                val remainingInStage = nextDurationMs - overflowMs
                currentStateInternal = currentStateInternal.copy(
                    currentStageIndex = stageIndex,
                    currentStageLabel = nextStage.label,
                    isRestStage = nextStage.isRest,
                    totalStageMs = nextDurationMs,
                    remainingMs = remainingInStage,
                    anchorEndElapsedRealtimeMs = now + remainingInStage,
                    isRunning = true,
                    isCompleted = false,
                )
                collectInStageCues(
                    totalStageMs = nextDurationMs,
                    remainingMs = remainingInStage,
                    events = events,
                )
                return events
            } else {
                overflowMs -= nextDurationMs
            }
        }
    }

    private fun collectInStageCues(
        totalStageMs: Long,
        remainingMs: Long,
        events: MutableList<TimerCueEvent>,
    ) {
        if (totalStageMs > WARNING_30S_MS && remainingMs <= WARNING_30S_MS && !warned30s) {
            warned30s = true
            events.add(
                TimerCueEvent.CountdownWarning(
                    secondsRemaining = 30,
                    speechText = "30 seconds left",
                ),
            )
        }
        if (totalStageMs > WARNING_10S_MS && remainingMs <= WARNING_10S_MS && !warned10s) {
            warned10s = true
            events.add(
                TimerCueEvent.CountdownWarning(
                    secondsRemaining = 10,
                    speechText = "10 seconds left",
                ),
            )
        }

        val wholeSecondsRemaining = ((remainingMs + 999L) / 1000L).toInt()
        if (wholeSecondsRemaining in 1..3 && lastTickCueSecond != wholeSecondsRemaining) {
            lastTickCueSecond = wholeSecondsRemaining
            events.add(TimerCueEvent.CountdownTick(secondsRemaining = wholeSecondsRemaining))
        }
    }

    private fun completeTimer(): TimerCueEvent.Completed {
        resetStageCueFlags()
        currentStateInternal = currentStateInternal.copy(
            remainingMs = 0L,
            isRunning = false,
            isCompleted = true,
            anchorEndElapsedRealtimeMs = null,
        )
        return TimerCueEvent.Completed()
    }

    private fun buildInitialState(itemId: Long): TimerState {
        val firstStage = resolvedStages.first()
        val firstStageMs = firstStage.durationSeconds * 1_000L
        return TimerState(
            itemId = itemId,
            mode = currentConfigInternal.mode,
            remainingMs = firstStageMs,
            totalStageMs = firstStageMs,
            currentStageIndex = 0,
            totalStages = resolvedStages.size,
            currentStageLabel = firstStage.label,
            isRestStage = firstStage.isRest,
            isRunning = false,
            isCompleted = false,
            anchorEndElapsedRealtimeMs = null,
        )
    }

    private fun resetStageCueFlags() {
        warned30s = false
        warned10s = false
        lastTickCueSecond = null
    }

    companion object {
        private const val WARNING_30S_MS = 30_000L
        private const val WARNING_10S_MS = 10_000L

        fun resolveStages(config: TimerConfig): List<TimerStage> = when (config.mode) {
            TimerMode.COUNTDOWN -> {
                val custom = config.stages.firstOrNull { it.durationSeconds > 0 }
                listOf(
                    custom ?: TimerStage(
                        label = "Countdown",
                        durationSeconds = config.durationSeconds.coerceAtLeast(1),
                        isRest = false,
                    ),
                )
            }

            TimerMode.HIIT -> {
                val explicit = config.stages.filter { it.durationSeconds > 0 }
                if (explicit.isNotEmpty()) {
                    explicit
                } else {
                    val rounds = config.rounds.coerceAtLeast(1)
                    val workSec = config.workSeconds.coerceAtLeast(1)
                    val restSec = config.restSeconds.coerceAtLeast(0)
                    buildList {
                        for (round in 1..rounds) {
                            add(TimerStage(label = "Work $round/$rounds", durationSeconds = workSec, isRest = false))
                            if (restSec > 0 && round < rounds) {
                                add(TimerStage(label = "Rest $round/$rounds", durationSeconds = restSec, isRest = true))
                            }
                        }
                    }
                }
            }

            TimerMode.CHAINED -> {
                val valid = config.stages.filter { it.durationSeconds > 0 }
                if (valid.isNotEmpty()) {
                    valid
                } else {
                    listOf(
                        TimerStage(
                            label = "Stage 1",
                            durationSeconds = config.durationSeconds.coerceAtLeast(1),
                            isRest = false,
                        ),
                    )
                }
            }
        }

        internal fun resolveStageSpeech(stage: TimerStage): String {
            val trimmed = stage.label.trim()
            return when {
                trimmed.startsWith("Work", ignoreCase = true) -> "Work"
                trimmed.startsWith("Rest", ignoreCase = true) -> "Rest"
                trimmed.isEmpty() -> if (stage.isRest) "Rest" else "Work"
                else -> trimmed
            }
        }
    }
}
