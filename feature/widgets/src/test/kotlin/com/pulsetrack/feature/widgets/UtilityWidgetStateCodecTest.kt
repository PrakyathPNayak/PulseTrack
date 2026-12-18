package com.pulsetrack.feature.widgets

import com.pulsetrack.core.model.TimerConfig
import com.pulsetrack.core.model.TimerMode
import com.pulsetrack.core.model.TimerStage
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.feature.widgets.data.UtilityWidgetStateCodec
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UtilityWidgetStateCodecTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun countdownTimer_playPauseResumeAndRestart_usesMonotonicAnchors() {
        val baseConfig = json.encodeToString(
            TimerConfig(mode = TimerMode.COUNTDOWN, durationSeconds = 90),
        )

        // Initial untouched state
        val initial = UtilityWidgetStateCodec.evaluateState(
            type = UtilityItemType.TIMER,
            configJson = baseConfig,
            nowElapsedRealtimeMs = 10_000L,
        )
        assertFalse(initial.isRunning)
        assertFalse(initial.isCompleted)
        assertEquals(90_000L, initial.displayTimeMs)
        assertEquals(90_000L, initial.totalDurationMs)

        // Tap Play at t = 10s
        val runningJson = UtilityWidgetStateCodec.togglePlayPause(
            type = UtilityItemType.TIMER,
            configJson = baseConfig,
            nowElapsedRealtimeMs = 10_000L,
        )
        // Advance 25s -> 65s remaining
        val midRun = UtilityWidgetStateCodec.evaluateState(
            type = UtilityItemType.TIMER,
            configJson = runningJson,
            nowElapsedRealtimeMs = 35_000L,
        )
        assertTrue(midRun.isRunning)
        assertEquals(65_000L, midRun.displayTimeMs)

        // Tap Pause at t = 35s
        val pausedJson = UtilityWidgetStateCodec.togglePlayPause(
            type = UtilityItemType.TIMER,
            configJson = runningJson,
            nowElapsedRealtimeMs = 35_000L,
        )
        // Advance 60s while paused -> remaining must stay frozen at 65s
        val whilePaused = UtilityWidgetStateCodec.evaluateState(
            type = UtilityItemType.TIMER,
            configJson = pausedJson,
            nowElapsedRealtimeMs = 95_000L,
        )
        assertFalse(whilePaused.isRunning)
        assertEquals(65_000L, whilePaused.displayTimeMs)

        // Resume at t = 95s, then advance 70s -> completed (0ms)
        val resumedJson = UtilityWidgetStateCodec.togglePlayPause(
            type = UtilityItemType.TIMER,
            configJson = pausedJson,
            nowElapsedRealtimeMs = 95_000L,
        )
        val completed = UtilityWidgetStateCodec.evaluateState(
            type = UtilityItemType.TIMER,
            configJson = resumedJson,
            nowElapsedRealtimeMs = 165_000L,
        )
        assertFalse(completed.isRunning)
        assertTrue(completed.isCompleted)
        assertEquals(0L, completed.displayTimeMs)

        // Tapping Play when completed restarts from full 90s
        val restartedJson = UtilityWidgetStateCodec.togglePlayPause(
            type = UtilityItemType.TIMER,
            configJson = resumedJson,
            nowElapsedRealtimeMs = 170_000L,
        )
        val restarted = UtilityWidgetStateCodec.evaluateState(
            type = UtilityItemType.TIMER,
            configJson = restartedJson,
            nowElapsedRealtimeMs = 175_000L,
        )
        assertTrue(restarted.isRunning)
        assertFalse(restarted.isCompleted)
        assertEquals(85_000L, restarted.displayTimeMs)
    }

    @Test
    fun stopwatch_playPauseAccumulatesMonotonically() {
        val initialJson = "{}"

        // Start at t = 1_000ms
        val running1 = UtilityWidgetStateCodec.togglePlayPause(
            type = UtilityItemType.STOPWATCH,
            configJson = initialJson,
            nowElapsedRealtimeMs = 1_000L,
        )
        val eval1 = UtilityWidgetStateCodec.evaluateState(
            type = UtilityItemType.STOPWATCH,
            configJson = running1,
            nowElapsedRealtimeMs = 13_500L,
        )
        assertTrue(eval1.isRunning)
        assertEquals(12_500L, eval1.displayTimeMs)

        // Pause at t = 13_500ms
        val paused1 = UtilityWidgetStateCodec.togglePlayPause(
            type = UtilityItemType.STOPWATCH,
            configJson = running1,
            nowElapsedRealtimeMs = 13_500L,
        )
        // Wait 50s while paused -> elapsed remains 12_500ms
        val evalPaused = UtilityWidgetStateCodec.evaluateState(
            type = UtilityItemType.STOPWATCH,
            configJson = paused1,
            nowElapsedRealtimeMs = 63_500L,
        )
        assertFalse(evalPaused.isRunning)
        assertEquals(12_500L, evalPaused.displayTimeMs)

        // Resume at t = 63_500ms, check at t = 70_000ms -> 12_500 + 6_500 = 19_000ms
        val running2 = UtilityWidgetStateCodec.togglePlayPause(
            type = UtilityItemType.STOPWATCH,
            configJson = paused1,
            nowElapsedRealtimeMs = 63_500L,
        )
        val eval2 = UtilityWidgetStateCodec.evaluateState(
            type = UtilityItemType.STOPWATCH,
            configJson = running2,
            nowElapsedRealtimeMs = 70_000L,
        )
        assertTrue(eval2.isRunning)
        assertEquals(19_000L, eval2.displayTimeMs)
    }

    @Test
    fun writePersistedState_preservesOriginalTimerConfigFields() {
        val originalConfig = TimerConfig(
            mode = TimerMode.HIIT,
            workSeconds = 40,
            restSeconds = 20,
            rounds = 8,
            stages = listOf(TimerStage(label = "Sprint", durationSeconds = 40, isRest = false)),
            soundEnabled = true,
            vibrationEnabled = false,
        )
        val originalJson = json.encodeToString(originalConfig)

        val updatedJson = UtilityWidgetStateCodec.togglePlayPause(
            type = UtilityItemType.TIMER,
            configJson = originalJson,
            nowElapsedRealtimeMs = 50_000L,
        )

        val decodedBack = json.decodeFromString<TimerConfig>(updatedJson)
        assertEquals(originalConfig, decodedBack)
        assertTrue(updatedJson.contains(UtilityWidgetStateCodec.STATE_JSON_KEY))
    }

    @Test
    fun rebootSafety_nowLessThanAnchorDoesNotProduceNegativeOrOverflow() {
        val baseConfig = json.encodeToString(
            TimerConfig(mode = TimerMode.COUNTDOWN, durationSeconds = 60),
        )
        val runningTimerJson = UtilityWidgetStateCodec.togglePlayPause(
            type = UtilityItemType.TIMER,
            configJson = baseConfig,
            nowElapsedRealtimeMs = 500_000L,
        )
        // Simulate reboot where elapsedRealtime reset to 5_000ms (< 500_000ms)
        val timerAfterReboot = UtilityWidgetStateCodec.evaluateState(
            type = UtilityItemType.TIMER,
            configJson = runningTimerJson,
            nowElapsedRealtimeMs = 5_000L,
        )
        assertEquals(60_000L, timerAfterReboot.displayTimeMs)

        val runningStopwatchJson = UtilityWidgetStateCodec.togglePlayPause(
            type = UtilityItemType.STOPWATCH,
            configJson = "{}",
            nowElapsedRealtimeMs = 500_000L,
        )
        val stopwatchAfterReboot = UtilityWidgetStateCodec.evaluateState(
            type = UtilityItemType.STOPWATCH,
            configJson = runningStopwatchJson,
            nowElapsedRealtimeMs = 5_000L,
        )
        assertEquals(0L, stopwatchAfterReboot.displayTimeMs)
    }
}
