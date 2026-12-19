package com.pulsetrack.feature.tracking.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.sensors.CurrentLocationFetcher
import com.pulsetrack.core.sensors.LocationTrackingService
import com.pulsetrack.core.sensors.TrackingSessionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Abstraction for dispatching live tracking controls to [LocationTrackingService]
 * with graceful Android 14+ foreground-service permission degradation.
 */
interface TrackingServiceController {
    fun start(
        activityType: ActivityType,
        autoTagActivity: Boolean,
        sessionKind: SessionKind = SessionKind.ACTIVITY_SESSION,
    )

    fun pause()
    fun resume()
    fun lap()
    fun finishForReview()
    fun stop()
    fun refreshCurrentLocation() = Unit
    fun refreshLocationUpdates() = Unit
}

@Singleton
class AndroidTrackingServiceController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackingSessionManager: TrackingSessionManager,
    private val currentLocationFetcher: CurrentLocationFetcher,
) : TrackingServiceController {

    private val fallbackScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun start(
        activityType: ActivityType,
        autoTagActivity: Boolean,
        sessionKind: SessionKind,
    ) {
        val intent = LocationTrackingService.createStartIntent(
            context = context,
            activityType = activityType,
            autoTagActivity = autoTagActivity,
            sessionKind = sessionKind,
        )

        val canPromoteForeground = canSafelyStartForegroundService()
        val dispatched = runCatching {
            if (canPromoteForeground) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                // On Android 14+, avoid startForegroundService when neither location nor
                // activity recognition permission is granted so the system does not throw
                // ForegroundServiceDidNotStartInTimeException when service skips promotion.
                context.startService(intent)
            }
        }.isSuccess

        if (!dispatched) {
            fallbackScope.launch {
                trackingSessionManager.startSession(
                    activityType = activityType,
                    autoTagActivity = autoTagActivity,
                    sessionKind = sessionKind,
                )
            }
        }
    }

    override fun pause() {
        val dispatched = runCatching {
            context.startService(LocationTrackingService.createPauseIntent(context))
        }.isSuccess
        if (!dispatched) {
            trackingSessionManager.pauseSession()
        }
    }

    override fun resume() {
        val dispatched = runCatching {
            context.startService(LocationTrackingService.createResumeIntent(context))
        }.isSuccess
        if (!dispatched) {
            trackingSessionManager.resumeSession()
        }
    }

    override fun lap() {
        val dispatched = runCatching {
            context.startService(LocationTrackingService.createLapIntent(context))
        }.isSuccess
        if (!dispatched) {
            trackingSessionManager.recordLap()
        }
    }

    override fun finishForReview() {
        val dispatched = runCatching {
            context.startService(LocationTrackingService.createFinishForReviewIntent(context))
        }.isSuccess
        if (!dispatched) {
            trackingSessionManager.finishSessionForReview()
        }
    }

    override fun stop() {
        val dispatched = runCatching {
            context.startService(LocationTrackingService.createStopIntent(context))
        }.isSuccess
        if (!dispatched) {
            fallbackScope.launch {
                trackingSessionManager.stopAndPersistSession()
            }
        }
    }

    override fun refreshCurrentLocation() {
        currentLocationFetcher.fetchPreviewLocation()
    }

    override fun refreshLocationUpdates() {
        runCatching {
            context.startService(LocationTrackingService.createRefreshLocationIntent(context))
        }
    }

    private fun canSafelyStartForegroundService(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return true
        }
        val fineLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarseLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val activityRecognition = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACTIVITY_RECOGNITION,
        ) == PackageManager.PERMISSION_GRANTED
        return fineLocation || coarseLocation || activityRecognition
    }
}
