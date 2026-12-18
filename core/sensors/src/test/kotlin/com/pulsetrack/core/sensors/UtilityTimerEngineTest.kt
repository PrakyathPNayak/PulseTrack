package com.pulsetrack.core.sensors

import com.pulsetrack.core.model.TimerConfig
import com.pulsetrack.core.model.TimerMode
import com.pulsetrack.core.model.TimerStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UtilityTimerEngineTest {

    private lateinit var clock: FakeClock
    private lateinit var engine: UtilityTimerEngine

    @Before
    fun setUp() {
        clock = FakeClock()
        engine = UtilityTimerEngine(clock = clock)
    }

    @Test
    fun countdownTimer_firesVoiceCuesAt30s10sAndCompletion() {
        engine.configure(itemId = 1L, config = TimerConfigFactory.countdown(durationSeconds = 45))

        val startCues = engine.start()
        assertEquals(1, startCues.size)
        assertTrue(startCues.first() is TimerCueEvent.StageChanged)

        // Advance 10s -> 35s left (no warning yet)
        clock.advanceBy(10_000L)
        assertTrue(engine.tick().isEmpty())
        assertEquals(35_000L, engine.state.remainingMs)

        // Advance 5s -> 30s left -> "30 seconds left" cue fires once
        clock.advanceBy(5_000L)
        val cuesAt30 = engine.tick()
        assertTrue(cuesAt30.any { it is TimerCueEvent.CountdownWarning && it.secondsRemaining == 30 && it.speechText == "30 seconds left" })

        // Next tick at 29s should NOT repeat 30s warning
        clock.advanceBy(1_000L)
        assertTrue(engine.tick().isEmpty())

        // Advance 19s -> 10s left -> "10 seconds left" cue fires once
        clock.advanceBy(19_000L)
        val cuesAt10 = engine.tick()
        assertTrue(cuesAt10.any { it is TimerCueEvent.CountdownWarning && it.secondsRemaining == 10 && it.speechText == "10 seconds left" })

        // Advance 7s -> 3s left -> CountdownTick(3)
        clock.advanceBy(7_000L)
        val cuesAt3 = engine.tick()
        assertTrue(cuesAt3.any { it is TimerCueEvent.CountdownTick && it.secondsRemaining == 3 })

        // Advance remaining 3s -> Completed ("Timer complete")
        clock.advanceBy(3_000L)
        val doneCues = engine.tick()
        assertTrue(doneCues.any { it is TimerCueEvent.Completed && it.speechText == "Timer complete" })
        assertTrue(engine.state.isCompleted)
        assertFalse(engine.state.isRunning)
        assertEquals(0L, engine.state.remainingMs)
    }

    @Test
    fun hiitMultiRound_transitionsWarmupWorkRestCooldownCorrectly() {
        val hiitConfig = TimerConfigFactory.hiit(
            warmupSeconds = 10,
            workSeconds = 20,
            restSeconds = 10,
            rounds = 2,
            cooldownSeconds = 15,
        )
        // Stages: Warmup(10) -> Work 1/2(20) -> Rest 1/2(10) -> Work 2/2(20) -> Cooldown(15)
        val initial = engine.configure(itemId = 2L, config = hiitConfig)
        assertEquals(5, initial.totalStages)
        assertEquals("Warmup", initial.currentStageLabel)

        val startCues = engine.start()
        assertEquals("Warmup", (startCues.first() as TimerCueEvent.StageChanged).speechText)

        // Finish Warmup -> enter Work 1/2
        clock.advanceBy(10_000L)
        val work1Cues = engine.tick()
        val work1Event = work1Cues.filterIsInstance<TimerCueEvent.StageChanged>().single()
        assertEquals("Work", work1Event.speechText)
        assertFalse(work1Event.isRest)
        assertEquals(1, engine.state.currentStageIndex)

        // Finish Work 1/2 -> enter Rest 1/2
        clock.advanceBy(20_000L)
        val rest1Cues = engine.tick()
        val rest1Event = rest1Cues.filterIsInstance<TimerCueEvent.StageChanged>().single()
        assertEquals("Rest", rest1Event.speechText)
        assertTrue(rest1Event.isRest)
        assertEquals(2, engine.state.currentStageIndex)

        // Finish Rest 1/2 -> enter Work 2/2
        clock.advanceBy(10_000L)
        val work2Cues = engine.tick()
        assertEquals("Work", work2Cues.filterIsInstance<TimerCueEvent.StageChanged>().single().speechText)
        assertEquals(3, engine.state.currentStageIndex)

        // Finish Work 2/2 -> enter Cooldown
        clock.advanceBy(20_000L)
        val cooldownCues = engine.tick()
        assertEquals("Cooldown", cooldownCues.filterIsInstance<TimerCueEvent.StageChanged>().single().speechText)
        assertEquals(4, engine.state.currentStageIndex)

        // Finish Cooldown -> Completed
        clock.advanceBy(15_000L)
        val doneCues = engine.tick()
        assertTrue(doneCues.any { it is TimerCueEvent.Completed })
        assertTrue(engine.state.isCompleted)
    }

    @Test
    fun hiitDefaultConfigWithoutExplicitStages_expandsRoundsAutomatically() {
        val config = TimerConfig(
            mode = TimerMode.HIIT,
            workSeconds = 30,
            restSeconds = 15,
            rounds = 3,
            stages = emptyList(),
        )
        val state = engine.configure(config = config)
        // Work 1, Rest 1, Work 2, Rest 2, Work 3 = 5 stages
        assertEquals(5, state.totalStages)
        assertEquals("Work 1/3", state.currentStageLabel)
        assertEquals(30_000L, state.remainingMs)
    }

    @Test
    fun chainedMultiStage_supportsTransitionsAndSkipStage() {
        val config = TimerConfigFactory.chained(
            stages = listOf(
                TimerStage(label = "Plank", durationSeconds = 45, isRest = false),
                TimerStage(label = "Transition", durationSeconds = 15, isRest = true),
                TimerStage(label = "Push-ups", durationSeconds = 30, isRest = false),
            ),
        )
        engine.configure(itemId = 3L, config = config)
        engine.start()

        // Skip Plank -> immediately enters Transition
        val skip1 = engine.skipStage()
        val stage1 = skip1.filterIsInstance<TimerCueEvent.StageChanged>().single()
        assertEquals("Transition", stage1.stageLabel)
        assertEquals(1, engine.state.currentStageIndex)
        assertEquals(15_000L, engine.state.remainingMs)

        // Advance through Transition into Push-ups with 2s overshoot carried over
        clock.advanceBy(17_000L)
        val cues = engine.tick()
        val stage2 = cues.filterIsInstance<TimerCueEvent.StageChanged>().single()
        assertEquals("Push-ups", stage2.stageLabel)
        assertEquals(2, engine.state.currentStageIndex)
        assertEquals(28_000L, engine.state.remainingMs)

        // Skip final stage -> completes cleanly
        val skipFinal = engine.skipStage()
        assertTrue(skipFinal.single() is TimerCueEvent.Completed)
        assertTrue(engine.state.isCompleted)
        assertFalse(engine.state.isRunning)
    }

    @Test
    fun monotonicPauseResume_preservesRemainingTimeAcrossLongPausesAndWallClockJumps() {
        engine.configure(config = TimerConfigFactory.countdown(durationSeconds = 60))
        engine.start()

        clock.advanceBy(15_000L)
        clock.jumpWallClockBy(-600_000L) // Wall clock jumped backward 10 min
        engine.tick()
        assertEquals(45_000L, engine.state.remainingMs)

        engine.pause()
        assertFalse(engine.state.isRunning)
        assertEquals(45_000L, engine.state.remainingMs)

        // Pause for 5 minutes
        clock.advanceBy(300_000L)
        assertTrue(engine.tick().isEmpty())
        assertEquals(45_000L, engine.state.remainingMs)

        // Resume and advance 5s -> exactly 40s left
        engine.resume()
        assertTrue(engine.state.isRunning)
        clock.advanceBy(5_000L)
        engine.tick()
        assertEquals(40_000L, engine.state.remainingMs)
    }

    @Test
    fun shortStage_doesNotFireBogus30sWarning_andTabataEmomFactoriesProduceExpectedStages() {
        engine.configure(config = TimerConfigFactory.tabata(rounds = 4))
        // 4 rounds of 20s work / 10s rest (no rest after final round) = 7 stages
        assertEquals(7, engine.state.totalStages)
        engine.start()

        // 20s stage should NOT fire 30s warning at 19s, SHOULD fire 10s warning at 10s
        clock.advanceBy(1_000L)
        assertTrue(engine.tick().isEmpty())

        clock.advanceBy(9_000L)
        val cuesAt10 = engine.tick()
        assertTrue(cuesAt10.any { it is TimerCueEvent.CountdownWarning && it.secondsRemaining == 10 })
        assertFalse(cuesAt10.any { it is TimerCueEvent.CountdownWarning && it.secondsRemaining == 30 })

        val emomState = engine.configure(config = TimerConfigFactory.emom(rounds = 5, intervalSeconds = 60))
        assertEquals(5, emomState.totalStages)
        assertEquals(60_000L, emomState.totalStageMs)
    }
}
