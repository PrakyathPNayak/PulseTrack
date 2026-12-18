package com.pulsetrack.feature.widgets.worker

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.pulsetrack.feature.widgets.ActiveUtilityWidget
import com.pulsetrack.feature.widgets.DailyTelemetryWidget
import com.pulsetrack.feature.widgets.QuickWaterWidget
import com.pulsetrack.feature.widgets.data.WidgetSnapshotLoader
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * WorkManager worker that refreshes fresh Room/DataStore snapshots and updates all 3
 * PulseTrack Jetpack Glance home-screen widgets.
 */
@HiltWorker
class WidgetRefreshWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val snapshotLoader: WidgetSnapshotLoader,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = try {
        withContext(Dispatchers.IO) {
            snapshotLoader.loadAllSnapshots()
        }
        QuickWaterWidget().updateAll(applicationContext)
        DailyTelemetryWidget().updateAll(applicationContext)
        ActiveUtilityWidget().updateAll(applicationContext)
        Result.success()
    } catch (_: Throwable) {
        if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
            Result.retry()
        } else {
            Result.failure()
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}
