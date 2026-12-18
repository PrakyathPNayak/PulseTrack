package com.pulsetrack.feature.widgets

import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.feature.widgets.model.WidgetFormatters
import com.pulsetrack.feature.widgets.worker.WidgetRefreshWorker
import com.pulsetrack.feature.widgets.worker.WidgetUpdateScheduler
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetUpdateSchedulerTest {

    @Test
    fun periodicWorkRequest_clampsMinimumTo15MinutesAndTargetsWidgetRefreshWorker() {
        val request = WidgetUpdateScheduler.buildPeriodicWorkRequest(intervalMinutes = 5L)

        assertEquals(WidgetRefreshWorker::class.java.name, request.workSpec.workerClassName)
        assertEquals(TimeUnit.MINUTES.toMillis(15L), request.workSpec.intervalDuration)
        assertTrue(request.tags.contains(WidgetUpdateScheduler.WORK_TAG))
    }

    @Test
    fun immediateWorkRequest_targetsWidgetRefreshWorkerWithExpectedTag() {
        val request = WidgetUpdateScheduler.buildImmediateWorkRequest()

        assertEquals(WidgetRefreshWorker::class.java.name, request.workSpec.workerClassName)
        assertTrue(request.tags.contains(WidgetUpdateScheduler.WORK_TAG))
    }

    @Test
    fun widgetFormatters_handlesMetricImperialAndClockDurations() {
        assertEquals("1,750 / 2,750 mL", WidgetFormatters.formatHydrationRatio(1_750, 2_750, UnitSystem.METRIC))
        assertEquals("59 / 93 oz", WidgetFormatters.formatHydrationRatio(1_750, 2_750, UnitSystem.IMPERIAL))
        assertEquals("164 m", WidgetFormatters.formatElevation(164.2, UnitSystem.METRIC))
        assertEquals("538 ft", WidgetFormatters.formatElevation(164.0, UnitSystem.IMPERIAL))
        assertEquals("01:30", WidgetFormatters.formatUtilityDuration(90_000L, isCountdown = true))
        assertEquals("00:01", WidgetFormatters.formatUtilityDuration(100L, isCountdown = true))
        assertEquals("00:00", WidgetFormatters.formatUtilityDuration(0L, isCountdown = true))
        assertEquals("1:02:05", WidgetFormatters.formatUtilityDuration(3_725_000L, isCountdown = false))
    }
}
