package com.pulsetrack.feature.utility

import com.pulsetrack.feature.utility.data.PersistedStopwatchState
import com.pulsetrack.feature.utility.data.UtilityItemPayloadCodec
import com.pulsetrack.feature.utility.domain.StopwatchEngine
import com.pulsetrack.feature.utility.domain.StopwatchEngine.toDomain
import com.pulsetrack.feature.utility.domain.UtilityFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StopwatchEngineTest {

    @Test
    fun multipleStopwatchesRunSimultaneouslyAndSurviveSerialization() {
        val clock = FakeClock(elapsedMs = 50_000L, wallMs = 1_735_000_000_000L)

        // Start Stopwatch A at t=0
        var swA = StopwatchEngine.start(PersistedStopwatchState(), clock)
        clock.advanceBy(12_500L)

        // Start Stopwatch B at t=12.5s while A keeps running
        var swB = StopwatchEngine.start(PersistedStopwatchState(), clock)
        clock.advanceBy(7_500L)

        // Simulate app kill by serializing both to JSON and restoring later
        val rawA = UtilityItemPayloadCodec.encodeStopwatch(swA)
        val rawB = UtilityItemPayloadCodec.encodeStopwatch(swB)

        // 10 more seconds pass while app is killed
        clock.advanceBy(10_000L)

        val restoredA = UtilityItemPayloadCodec.decodeStopwatch(rawA)
        val restoredB = UtilityItemPayloadCodec.decodeStopwatch(rawB)

        val elapsedA = StopwatchEngine.computeElapsedMs(restoredA, clock.elapsedRealtimeMs(), clock.currentTimeMs())
        val elapsedB = StopwatchEngine.computeElapsedMs(restoredB, clock.elapsedRealtimeMs(), clock.currentTimeMs())

        assertEquals(30_000L, elapsedA)
        assertEquals(17_500L, elapsedB)
        assertTrue(restoredA.isRunning)
        assertTrue(restoredB.isRunning)
    }

    @Test
    fun runningStopwatchIsImmuneToWallClockNtpJumpsWithinSameBoot() {
        val clock = FakeClock(elapsedMs = 200_000L, wallMs = 1_735_000_000_000L)
        val started = StopwatchEngine.start(PersistedStopwatchState(), clock)

        // Advance monotonic clock by 5s, but jump wall clock backwards by 1 hour (DST/NTP adjustment)
        clock.elapsedMs += 5_000L
        clock.wallMs -= 3_600_000L

        val elapsed = StopwatchEngine.computeElapsedMs(started, clock.elapsedRealtimeMs(), clock.currentTimeMs())
        assertEquals(5_000L, elapsed)
    }

    @Test
    fun runningStopwatchRecoversAcrossDeviceRebootAndReanchorsMonotonically() {
        val clock = FakeClock(elapsedMs = 900_000L, wallMs = 1_735_000_000_000L)
        var sw = StopwatchEngine.start(PersistedStopwatchState(), clock)
        clock.advanceBy(15_000L)
        sw = StopwatchEngine.pause(sw, clock)
        assertEquals(15_000L, sw.accumulatedElapsedMs)

        // Restart running
        sw = StopwatchEngine.start(sw, clock)
        clock.advanceBy(10_000L)

        // Device reboots: elapsedRealtime resets to 3_000ms while 45_000ms wall-clock passed since anchor
        clock.simulateReboot(newBootElapsedMs = 3_000L, wallTimePassedMs = 35_000L)

        val recovered = StopwatchEngine.recoverAfterRebootIfNeeded(sw, clock)
        assertTrue(recovered.isRunning)
        assertEquals(3_000L, recovered.anchorElapsedRealtimeMs)
        // 15_000 accumulated + (10_000 + 35_000) wall delta since anchor = 60_000ms
        assertEquals(60_000L, recovered.accumulatedElapsedMs)

        // Subsequent ticks are strictly monotonic on the new boot
        clock.advanceBy(4_250L)
        val finalElapsed = StopwatchEngine.computeElapsedMs(
            recovered,
            clock.elapsedRealtimeMs(),
            clock.currentTimeMs(),
        )
        assertEquals(64_250L, finalElapsed)
    }

    @Test
    fun lapRecordingDetectsFastestAndSlowestSplitsAccurately() {
        val clock = FakeClock(elapsedMs = 10_000L, wallMs = 1_735_000_000_000L)
        var sw = StopwatchEngine.start(PersistedStopwatchState(), clock)

        // Lap 1: 42.10s
        clock.advanceBy(42_100L)
        sw = StopwatchEngine.recordLap(sw, clock)

        // Single lap should not highlight fastest/slowest
        val singleExtrema = StopwatchEngine.analyzeLaps(sw.laps.map { it.toDomain() })
        assertNull(singleExtrema.fastestLapNumber)
        assertNull(singleExtrema.slowestLapNumber)

        // Lap 2: 38.50s (Fastest)
        clock.advanceBy(38_500L)
        sw = StopwatchEngine.recordLap(sw, clock)

        // Lap 3: 51.20s (Slowest)
        clock.advanceBy(51_200L)
        sw = StopwatchEngine.recordLap(sw, clock)

        // Lap 4: 44.00s
        clock.advanceBy(44_000L)
        sw = StopwatchEngine.recordLap(sw, clock)

        val domainLaps = sw.laps.map { it.toDomain() }
        assertEquals(4, domainLaps.size)
        assertEquals(42_100L, domainLaps[0].lapDurationMs)
        assertEquals(38_500L, domainLaps[1].lapDurationMs)
        assertEquals(51_200L, domainLaps[2].lapDurationMs)
        assertEquals(44_000L, domainLaps[3].lapDurationMs)
        assertEquals(175_800L, domainLaps[3].totalElapsedMs)

        val extrema = StopwatchEngine.analyzeLaps(domainLaps)
        assertEquals(2, extrema.fastestLapNumber)
        assertEquals(3, extrema.slowestLapNumber)

        // Reset clears elapsed time and laps
        val reset = StopwatchEngine.reset(sw)
        assertEquals(0L, reset.accumulatedElapsedMs)
        assertFalse(reset.isRunning)
        assertTrue(reset.laps.isEmpty())
    }

    @Test
    fun formattersRenderTabularTimestampsCorrectly() {
        assertEquals("00:00.00", UtilityFormatters.formatStopwatchMs(0L))
        assertEquals("04:27.84", UtilityFormatters.formatStopwatchMs(267_849L))
        assertEquals("1:05:09.03", UtilityFormatters.formatStopwatchMs(3_909_030L))
        assertEquals("01:30", UtilityFormatters.formatTimerRemainingMs(90_000L))
        assertEquals("00:01", UtilityFormatters.formatTimerRemainingMs(1L))
        assertEquals("00:00", UtilityFormatters.formatTimerRemainingMs(0L))
    }
}
