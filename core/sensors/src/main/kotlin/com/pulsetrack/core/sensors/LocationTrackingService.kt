package com.pulsetrack.core.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.LiveTrackingMetrics
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.TrackingStatus
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

/**
 * Android 14+ Foreground Service (`location|health`) that collects Fused Location,
 * barometric pressure, and hardware step counter data with graceful permission
 * and missing-sensor fallbacks.
 */
@AndroidEntryPoint
class LocationTrackingService : LifecycleService(), SensorEventListener {

    @Inject
    lateinit var trackingSessionManager: TrackingSessionManager

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var sensorManager: SensorManager? = null
    private var notificationManager: NotificationManager? = null

    private var isLocationRegistered = false
    private var isSensorsRegistered = false
    private var isForegroundActive = false
    private var tickerJob: Job? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            for (location in result.locations) {
                trackingSessionManager.onGpsFix(
                    GpsSample(
                        latitude = location.latitude,
                        longitude = location.longitude,
                        altitudeMeters = if (location.hasAltitude()) location.altitude else null,
                        accuracyMeters = if (location.hasAccuracy()) location.accuracy else 0f,
                        speedMps = if (location.hasSpeed()) location.speed else null,
                        timestampEpochMs = location.time.takeIf { it > 0L },
                    ),
                )
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                val rawType = intent.getStringExtra(EXTRA_ACTIVITY_TYPE)
                val activityType = rawType
                    ?.let { runCatching { ActivityType.valueOf(it) }.getOrNull() }
                    ?: ActivityType.WALKING
                val autoTag = intent.getBooleanExtra(EXTRA_AUTO_TAG, true)
                val rawKind = intent.getStringExtra(EXTRA_SESSION_KIND)
                val sessionKind = rawKind
                    ?.let { runCatching { SessionKind.valueOf(it) }.getOrNull() }
                    ?: SessionKind.ACTIVITY_SESSION
                handleStart(activityType, autoTag, sessionKind)
            }

            ACTION_PAUSE -> {
                trackingSessionManager.pauseSession()
                updateNotification(trackingSessionManager.liveMetrics.value)
            }

            ACTION_RESUME -> {
                trackingSessionManager.resumeSession()
                updateNotification(trackingSessionManager.liveMetrics.value)
            }

            ACTION_LAP -> {
                trackingSessionManager.recordLap()
                updateNotification(trackingSessionManager.liveMetrics.value)
            }

            ACTION_FINISH_FOR_REVIEW -> {
                handleFinishForReview()
            }

            ACTION_STOP -> {
                handleStop()
            }
        }
        return START_STICKY
    }

    private fun handleStart(
        activityType: ActivityType,
        autoTag: Boolean,
        sessionKind: SessionKind,
    ) {
        val currentStatus = trackingSessionManager.liveMetrics.value.status
        if (currentStatus == TrackingStatus.ACTIVE || currentStatus == TrackingStatus.PAUSED) {
            updateNotification(trackingSessionManager.liveMetrics.value)
            return
        }

        promoteToForegroundSafely(trackingSessionManager.liveMetrics.value)

        lifecycleScope.launch {
            trackingSessionManager.startSession(
                activityType = activityType,
                autoTagActivity = autoTag,
                sessionKind = sessionKind,
            )
            registerLocationUpdatesIfPermitted(sessionKind)
            registerHardwareSensors()
            startTickerLoop()
            updateNotification(trackingSessionManager.liveMetrics.value)
        }
    }

    private fun handleFinishForReview() {
        tickerJob?.cancel()
        tickerJob = null
        unregisterLocationUpdates()
        unregisterHardwareSensors()

        trackingSessionManager.finishSessionForReview()
        if (isForegroundActive) {
            ServiceCompat.stopForeground(
                this@LocationTrackingService,
                ServiceCompat.STOP_FOREGROUND_REMOVE,
            )
            isForegroundActive = false
        }
        stopSelf()
    }

    private fun handleStop() {
        tickerJob?.cancel()
        tickerJob = null
        unregisterLocationUpdates()
        unregisterHardwareSensors()

        lifecycleScope.launch {
            trackingSessionManager.stopAndPersistSession()
            if (isForegroundActive) {
                ServiceCompat.stopForeground(
                    this@LocationTrackingService,
                    ServiceCompat.STOP_FOREGROUND_REMOVE,
                )
                isForegroundActive = false
            }
            stopSelf()
        }
    }

    private fun startTickerLoop() {
        tickerJob?.cancel()
        tickerJob = lifecycleScope.launch {
            while (isActive) {
                delay(TICK_INTERVAL_MS)
                trackingSessionManager.tick()
                val metrics = trackingSessionManager.liveMetrics.value
                if (metrics.status == TrackingStatus.IDLE) {
                    break
                }
                updateNotification(metrics)
            }
        }
    }

    private fun promoteToForegroundSafely(metrics: LiveTrackingMetrics) {
        val notification = buildNotification(metrics)
        val serviceType = resolvePermittedForegroundServiceType()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && serviceType == 0) {
            // Neither location nor activity recognition permission is granted; degrade cleanly
            // without triggering SecurityException on Android 14+.
            Log.w(TAG, "Skipping foreground promotion: missing location and activity recognition permissions")
            return
        }

        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                serviceType,
            )
            isForegroundActive = true
        } catch (se: SecurityException) {
            Log.w(TAG, "Foreground tracking promotion denied by runtime permissions", se)
            isForegroundActive = false
        } catch (e: Exception) {
            Log.w(TAG, "Unable to promote LocationTrackingService to foreground", e)
            isForegroundActive = false
        }
    }

    private fun resolvePermittedForegroundServiceType(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        var mask = 0
        if (hasLocationPermission()) {
            mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && hasActivityRecognitionPermission()) {
            mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
        }
        return mask
    }

    @SuppressLint("MissingPermission")
    private fun registerLocationUpdatesIfPermitted(
        sessionKind: SessionKind = SessionKind.ACTIVITY_SESSION,
    ) {
        if (isLocationRegistered || !hasLocationPermission()) return

        val isPassiveHistory = sessionKind == SessionKind.LOCATION_HISTORY
        val priority = if (isPassiveHistory) {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        } else {
            Priority.PRIORITY_HIGH_ACCURACY
        }
        val intervalMs = if (isPassiveHistory) HISTORY_LOCATION_INTERVAL_MS else LOCATION_INTERVAL_MS
        val minIntervalMs = if (isPassiveHistory) HISTORY_LOCATION_MIN_INTERVAL_MS else LOCATION_MIN_INTERVAL_MS
        val minDistanceMeters = if (isPassiveHistory) HISTORY_LOCATION_MIN_DISTANCE_METERS else LOCATION_MIN_DISTANCE_METERS

        val request = LocationRequest.Builder(priority, intervalMs)
            .setMinUpdateIntervalMillis(minIntervalMs)
            .setMinUpdateDistanceMeters(minDistanceMeters)
            .build()

        try {
            fusedLocationClient.requestLocationUpdates(
                request,
                locationCallback,
                Looper.getMainLooper(),
            )
            isLocationRegistered = true
        } catch (se: SecurityException) {
            Log.w(TAG, "Location updates denied; degrading to step/sensor tracking", se)
            isLocationRegistered = false
        }
    }

    private fun unregisterLocationUpdates() {
        if (!isLocationRegistered) return
        runCatching { fusedLocationClient.removeLocationUpdates(locationCallback) }
        isLocationRegistered = false
    }

    private fun registerHardwareSensors() {
        if (isSensorsRegistered) return
        val manager = sensorManager ?: return

        val pressureSensor = manager.getDefaultSensor(Sensor.TYPE_PRESSURE)
        trackingSessionManager.onBarometerAvailabilityChanged(pressureSensor != null)
        if (pressureSensor != null) {
            manager.registerListener(this, pressureSensor, SensorManager.SENSOR_DELAY_NORMAL)
        }

        if (hasActivityRecognitionPermission()) {
            val stepSensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            if (stepSensor != null) {
                manager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_UI)
            }
        }
        isSensorsRegistered = true
    }

    private fun unregisterHardwareSensors() {
        if (!isSensorsRegistered) return
        runCatching { sensorManager?.unregisterListener(this) }
        isSensorsRegistered = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_PRESSURE -> {
                val pressureHpa = event.values.firstOrNull()?.toDouble() ?: return
                trackingSessionManager.onPressureSample(pressureHpa)
            }

            Sensor.TYPE_STEP_COUNTER -> {
                val cumulativeSteps = event.values.firstOrNull() ?: return
                trackingSessionManager.onStepCounterReading(cumulativeSteps)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor?.type == Sensor.TYPE_PRESSURE && accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
            trackingSessionManager.onBarometerAvailabilityChanged(false)
        }
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        unregisterLocationUpdates()
        unregisterHardwareSensors()
        super.onDestroy()
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun hasActivityRecognitionPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACTIVITY_RECOGNITION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureNotificationChannel() {
        val manager = notificationManager ?: return
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "Live Workout Tracking",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Displays real-time workout distance, duration, and speed"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun updateNotification(metrics: LiveTrackingMetrics) {
        if (!isForegroundActive) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            notificationManager?.notify(NOTIFICATION_ID, buildNotification(metrics))
        }
    }

    private fun buildNotification(metrics: LiveTrackingMetrics): Notification {
        val isPaused = metrics.status == TrackingStatus.PAUSED
        val statusSuffix = when {
            isPaused -> " (Paused)"
            metrics.isAutoPaused -> " (Auto-Paused)"
            else -> ""
        }
        val baseTitle = if (metrics.sessionKind == SessionKind.LOCATION_HISTORY) {
            metrics.sessionKind.displayName
        } else {
            metrics.activityType.displayName
        }
        val title = "$baseTitle$statusSuffix"

        val distanceKm = metrics.distanceMeters / 1000.0
        val speedKmh = metrics.currentSpeedMps * 3.6
        val durationText = formatElapsedDuration(metrics.elapsedActiveMs)
        val contentText = String.format(
            Locale.US,
            "%.2f km  •  %s  •  %.1f km/h",
            distanceKm,
            durationText,
            speedKmh,
        )

        val toggleActionIntent = if (isPaused) createResumeIntent(this) else createPauseIntent(this)
        val toggleLabel = if (isPaused) "Resume" else "Pause"

        val builder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                0,
                toggleLabel,
                servicePendingIntent(REQ_TOGGLE, toggleActionIntent),
            )
            .addAction(
                0,
                "Lap",
                servicePendingIntent(REQ_LAP, createLapIntent(this)),
            )
            .addAction(
                0,
                "Stop",
                servicePendingIntent(REQ_STOP, createStopIntent(this)),
            )

        packageManager.getLaunchIntentForPackage(packageName)?.let { launchIntent ->
            val contentPi = PendingIntent.getActivity(
                this,
                REQ_CONTENT,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.setContentIntent(contentPi)
        }

        return builder.build()
    }

    private fun servicePendingIntent(requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        private const val TAG = "LocationTrackingService"

        const val NOTIFICATION_CHANNEL_ID = "pulsetrack_live_tracking"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.pulsetrack.core.sensors.action.TRACKING_START"
        const val ACTION_PAUSE = "com.pulsetrack.core.sensors.action.TRACKING_PAUSE"
        const val ACTION_RESUME = "com.pulsetrack.core.sensors.action.TRACKING_RESUME"
        const val ACTION_LAP = "com.pulsetrack.core.sensors.action.TRACKING_LAP"
        const val ACTION_FINISH_FOR_REVIEW = "com.pulsetrack.core.sensors.action.TRACKING_FINISH_FOR_REVIEW"
        const val ACTION_STOP = "com.pulsetrack.core.sensors.action.TRACKING_STOP"

        const val EXTRA_ACTIVITY_TYPE = "extra_activity_type"
        const val EXTRA_AUTO_TAG = "extra_auto_tag"
        const val EXTRA_SESSION_KIND = "extra_session_kind"

        private const val LOCATION_INTERVAL_MS = 2_000L
        private const val LOCATION_MIN_INTERVAL_MS = 1_000L
        private const val LOCATION_MIN_DISTANCE_METERS = 2f
        private const val HISTORY_LOCATION_INTERVAL_MS = 10_000L
        private const val HISTORY_LOCATION_MIN_INTERVAL_MS = 5_000L
        private const val HISTORY_LOCATION_MIN_DISTANCE_METERS = 10f
        private const val TICK_INTERVAL_MS = 1_000L

        private const val REQ_CONTENT = 100
        private const val REQ_TOGGLE = 101
        private const val REQ_LAP = 102
        private const val REQ_STOP = 103

        fun createStartIntent(
            context: Context,
            activityType: ActivityType = ActivityType.WALKING,
            autoTagActivity: Boolean = true,
            sessionKind: SessionKind = SessionKind.ACTIVITY_SESSION,
        ): Intent = Intent(context, LocationTrackingService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_ACTIVITY_TYPE, activityType.name)
            putExtra(EXTRA_AUTO_TAG, autoTagActivity)
            putExtra(EXTRA_SESSION_KIND, sessionKind.name)
        }

        fun createPauseIntent(context: Context): Intent =
            Intent(context, LocationTrackingService::class.java).apply { action = ACTION_PAUSE }

        fun createResumeIntent(context: Context): Intent =
            Intent(context, LocationTrackingService::class.java).apply { action = ACTION_RESUME }

        fun createLapIntent(context: Context): Intent =
            Intent(context, LocationTrackingService::class.java).apply { action = ACTION_LAP }

        fun createFinishForReviewIntent(context: Context): Intent =
            Intent(context, LocationTrackingService::class.java).apply { action = ACTION_FINISH_FOR_REVIEW }

        fun createStopIntent(context: Context): Intent =
            Intent(context, LocationTrackingService::class.java).apply { action = ACTION_STOP }

        internal fun formatElapsedDuration(elapsedMs: Long): String {
            val totalSeconds = (elapsedMs / 1000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
    }
}
