package com.pulsetrack.feature.utility

import com.pulsetrack.core.database.entity.UtilityItemEntity
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.feature.utility.data.PersistedCounterPayload
import com.pulsetrack.feature.utility.data.UtilityItemPayloadCodec
import com.pulsetrack.feature.utility.domain.CounterLogic
import com.pulsetrack.feature.utility.worker.DailyCounterResetProcessor
import com.pulsetrack.feature.utility.worker.WorkManagerDailyCounterResetScheduler
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CounterLogicTest {

    @Test
    fun stepIncrementsAndNegativeClampWorkCorrectly() {
        val day = 20_000L
        val payload = PersistedCounterPayload(
            stepSize = 10,
            targetCount = 100,
            allowNegative = false,
            currentCount = 5,
        )

        val plus10 = CounterLogic.applyDelta(payload, +10, day)
        assertTrue(plus10.didChange)
        assertEquals(10, plus10.appliedDelta)
        assertEquals(15, plus10.updatedPayload.currentCount)

        // Subtracting below 0 clamps to 0 when allowNegative == false
        val minus20 = CounterLogic.applyDelta(plus10.updatedPayload, -20, day)
        assertTrue(minus20.didChange)
        assertEquals(-15, minus20.appliedDelta)
        assertEquals(0, minus20.updatedPayload.currentCount)

        // Further decrement at 0 does not change count
        val minusAtZero = CounterLogic.applyDelta(minus20.updatedPayload, -1, day)
        assertFalse(minusAtZero.didChange)
        assertEquals(0, minusAtZero.appliedDelta)

        // When allowNegative == true, negative counts are permitted
        val negativeAllowed = payload.copy(allowNegative = true, currentCount = 0)
        val minus1 = CounterLogic.applyDelta(negativeAllowed, -1, day)
        assertTrue(minus1.didChange)
        assertEquals(-1, minus1.updatedPayload.currentCount)
    }

    @Test
    fun goalProgressAndQuickStepValuesCalculateAccurately() {
        assertNull(CounterLogic.computeGoalProgress(50, null))
        assertEquals(0.5f, CounterLogic.computeGoalProgress(50, 100)!!, 0.0001f)
        assertEquals(1.0f, CounterLogic.computeGoalProgress(140, 100)!!, 0.0001f)

        assertEquals(listOf(1, 5, 10), CounterLogic.quickStepValues(5))
        assertEquals(listOf(1, 5, 10, 25), CounterLogic.quickStepValues(25))
    }

    @Test
    fun dailyCounterResetProcessorResetsOnlyDueDailyCounters() = runTest {
        val zone = ZoneId.of("UTC")
        val day1Ms = ZonedDateTime.of(2026, 6, 10, 14, 0, 0, 0, zone).toInstant().toEpochMilli()
        val day2Ms = ZonedDateTime.of(2026, 6, 11, 0, 5, 0, 0, zone).toInstant().toEpochMilli()
        val day1EpochDay = CounterLogic.epochDayFor(day1Ms, zone)
        val day2EpochDay = CounterLogic.epochDayFor(day2Ms, zone)

        val dao = FakeUtilityDao()
        val clock = FakeClock(wallMs = day2Ms)

        val dailyCounterId = dao.insertItem(
            UtilityItemEntity(
                profileId = 1L,
                name = "Push-ups",
                type = UtilityItemType.COUNTER.name,
                sortOrder = 0,
                configJson = UtilityItemPayloadCodec.encodeCounter(
                    PersistedCounterPayload(
                        stepSize = 10,
                        targetCount = 100,
                        resetDaily = true,
                        currentCount = 80,
                        lastResetEpochDay = day1EpochDay,
                    ),
                ),
                isPinned = false,
                createdAtEpochMs = day1Ms,
            ),
        )

        val permanentCounterId = dao.insertItem(
            UtilityItemEntity(
                profileId = 1L,
                name = "Lifetime PRs",
                type = UtilityItemType.COUNTER.name,
                sortOrder = 1,
                configJson = UtilityItemPayloadCodec.encodeCounter(
                    PersistedCounterPayload(
                        stepSize = 1,
                        resetDaily = false,
                        currentCount = 42,
                        lastResetEpochDay = day1EpochDay,
                    ),
                ),
                isPinned = false,
                createdAtEpochMs = day1Ms,
            ),
        )

        val processor = DailyCounterResetProcessor(dao, clock)
        val resetCount = processor.resetDueCounters(zone)

        assertEquals(1, resetCount)

        val updatedDaily = UtilityItemPayloadCodec.decodeCounter(dao.getItemById(dailyCounterId)!!.configJson)
        assertEquals(0, updatedDaily.currentCount)
        assertEquals(day2EpochDay, updatedDaily.lastResetEpochDay)

        val unchangedPermanent = UtilityItemPayloadCodec.decodeCounter(dao.getItemById(permanentCounterId)!!.configJson)
        assertEquals(42, unchangedPermanent.currentCount)
    }

    @Test
    fun initialDelayToNextMidnightMatchesExpectedDuration() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 6, 10, 22, 30, 0, 0, zone).toInstant().toEpochMilli()
        // 1 hour 30 minutes to midnight + 1 minute grace = 91 minutes
        val expectedMs = 91L * 60_000L
        val actualMs = WorkManagerDailyCounterResetScheduler.computeInitialDelayToNextMidnightMs(now, zone)
        assertEquals(expectedMs, actualMs)
    }
}
