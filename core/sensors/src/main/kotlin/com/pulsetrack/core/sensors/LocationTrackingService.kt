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
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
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
    private var locationManager: LocationManager? = null
    private var sensorManager: SensorManager? = null
    private var notificationManager: NotificationManager? = null

    private var isFusedRegistered = false
    private var isFallbackRegistered = false
    private var isSensorsRegistered = false
    private var isForegroundActive = false
    private var hasReceivedFixInSession = false
    private var fusedFailedInSession = false
    private var registeredWithFinePermission = false
    private var activeSessionKind: SessionKind = SessionKind.ACTIVITY_SESSION
    private var tickerJob: Job? = null
    private var fallbackWatchdogJob: Job? = null
    private var currentLocationCancellation: CancellationTokenSource? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            if (result.locations.isNotEmpty()) {
                hasReceivedFixInSession = true
                fallbackWatchdogJob?.cancel()
                fallbackWatchdogJob = null
            }
            for (location in result.locations) {
                val providerLabel = LocationFallbackPolicy.formatProviderDisplayName(
                    location.provider ?: LocationFallbackPolicy.PROVIDER_FUSED,
                )
                trackingSessionManager.onGpsFix(location.toGpsSample(providerLabel))
                if (isFallbackRegistered && location.hasAccuracy() &&
                    location.accuracy <= TrackingStateMachine.DEFAULT_MAX_GPS_ACCURACY_METERS
                ) {
                    unregisterFallbackLocationUpdates()
                }
            }
        }

        override fun onLocationAvailability(availability: LocationAvailability) {
            if (!availability.isLocationAvailable && !hasReceivedFixInSession && isSystemLocationEnabled()) {
                if (!isFallbackRegistered) {
                    registerLocationManagerFallback(hasFineLocationPermission())
                }
            }
        }
    }

    private val platformLocationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            hasReceivedFixInSession = true
            val providerLabel = LocationFallbackPolicy.formatProviderDisplayName(location.provider)
            trackingSessionManager.onGpsFix(location.toGpsSample(providerLabel))
        }

        override fun onProviderEnabled(provider: String) = Unit

        override fun onProviderDisabled(provider: String) {
            if (!isSystemLocationEnabled()) {
                trackingSessionManager.setLocationContext(
                    hasLocationPermission = hasLocationPermission(),
                    hasFineLocationPermission = hasFineLocationPermission(),
                    isSystemLocationEnabled = false,
                )
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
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

            ACTION_REFRESH_LOCATION -> {
                val status = trackingSessionManager.liveMetrics.value.status
                if (status == TrackingStatus.ACTIVE || status == TrackingStatus.PAUSED) {
                    val hasFine = hasFineLocationPermission()
                    if (!isForegroundActive) {
                        promoteToForegroundSafely(trackingSessionManager.liveMetrics.value)
                    }
                    if (!isFusedRegistered && !isFallbackRegistered) {
                        registerLocationUpdatesIfPermitted(activeSessionKind)
                    } else if (hasFine && !registeredWithFinePermission) {
                        unregisterLocationUpdates()
                        registerLocationUpdatesIfPermitted(activeSessionKind)
                    } else if (!hasReceivedFixInSession) {
                        warmStartLocation(hasFine, activeSessionKind)
                    }
                    if (!isSensorsRegistered) {
                        registerHardwareSensors()
                    }
                    updateNotification(trackingSessionManager.liveMetrics.value)
                }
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
            val hasFine = hasFineLocationPermission()
            if (!isForegroundActive) {
                promoteToForegroundSafely(trackingSessionManager.liveMetrics.value)
            }
            if (!isFusedRegistered && !isFallbackRegistered) {
                registerLocationUpdatesIfPermitted(activeSessionKind)
            } else if (hasFine && !registeredWithFinePermission) {
                unregisterLocationUpdates()
                registerLocationUpdatesIfPermitted(activeSessionKind)
            }
            if (!isSensorsRegistered) {
                registerHardwareSensors()
            }
            updateNotification(trackingSessionManager.liveMetrics.value)
            return
        }

        activeSessionKind = sessionKind
        hasReceivedFixInSession = false
        fusedFailedInSession = false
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
        val hasFine = hasFineLocationPermission()
        val hasLocation = hasLocationPermission()
        val locationEnabled = isSystemLocationEnabled()
        trackingSessionManager.setLocationContext(
            hasLocationPermission = hasLocation,
            hasFineLocationPermission = hasFine,
            isSystemLocationEnabled = locationEnabled,
        )

        if (!hasLocation) return
        if (!locationEnabled) {
            Log.w(TAG, "System location toggle is off; waiting for user to enable Location services")
            return
        }
        if (isFusedRegistered) return

        activeSessionKind = sessionKind
        registeredWithFinePermission = hasFine
        fusedFailedInSession = false

        val config = LocationFallbackPolicy.resolveLocationRequestConfig(
            sessionKind = sessionKind,
            hasFineLocationPermission = hasFine,
        )
        val request = LocationRequest.Builder(config.priority, config.intervalMs)
            .setMinUpdateIntervalMillis(config.minUpdateIntervalMs)
            .setMinUpdateDistanceMeters(config.minUpdateDistanceMeters)
            .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
            .setWaitForAccurateLocation(config.waitForAccurateLocation)
            .setMaxUpdateDelayMillis(config.maxUpdateDelayMillis)
            .build()

        val registrationStartMs = System.currentTimeMillis()
        try {
            isFusedRegistered = true
            fusedLocationClient.requestLocationUpdates(
                request,
                locationCallback,
                Looper.getMainLooper(),
            ).addOnSuccessListener {
                Log.d(TAG, "FLP location updates registered (fine=$hasFine, kind=$sessionKind)")
            }.addOnFailureListener { error ->
                Log.w(TAG, "FLP requestLocationUpdates failed asynchronously: ${error.message}", error)
                isFusedRegistered = false
                fusedFailedInSession = true
                if (!hasReceivedFixInSession) {
                    trackingSessionManager.updateGpsSignal(
                        GpsSignalInfo(
                            state = GpsSignalState.ERROR,
                            errorMessage = error.message ?: "Play Services location unavailable; switching to GPS fallback",
                        ),
                    )
                }
                registerLocationManagerFallback(hasFine)
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Location updates denied; degrading to step/sensor tracking", se)
            isFusedRegistered = false
            return
        } catch (e: Exception) {
            Log.w(TAG, "FLP requestLocationUpdates threw; falling back to LocationManager", e)
            isFusedRegistered = false
            fusedFailedInSession = true
            registerLocationManagerFallback(hasFine)
        }

        // Immediate warm-start via cached lastLocation + fresh getCurrentLocation.
        warmStartLocation(hasFine, sessionKind)

        // Watchdog fallback: if Play Services produces zero fixes within 4s while system
        // Location is enabled, automatically attach platform LocationManager listeners.
        fallbackWatchdogJob?.cancel()
        fallbackWatchdogJob = lifecycleScope.launch {
            delay(LocationFallbackPolicy.DEFAULT_FALLBACK_TIMEOUT_MS)
            val shouldFallback = LocationFallbackPolicy.shouldTriggerFallback(
                isFusedRegistered = isFusedRegistered,
                hasReceivedFix = hasReceivedFixInSession,
                elapsedSinceRegistrationMs = System.currentTimeMillis() - registrationStartMs,
                fusedFailed = fusedFailedInSession,
                isSystemLocationEnabled = isSystemLocationEnabled(),
            )
            if (shouldFallback && !isFallbackRegistered) {
                Log.i(TAG, "No FLP fix after ${LocationFallbackPolicy.DEFAULT_FALLBACK_TIMEOUT_MS}ms; activating LocationManager fallback")
                registerLocationManagerFallback(hasFine)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun warmStartLocation(
        hasFine: Boolean,
        sessionKind: SessionKind,
    ) {
        if (!hasLocationPermission() || !isSystemLocationEnabled()) return

        runCatching {
            fusedLocationClient.lastLocation
                .addOnSuccessListener { location ->
                    if (location != null) {
                        trackingSessionManager.onPreviewLocation(
                            sample = location.toGpsSample("Fused (cached)"),
                            provider = "Fused (cached)",
                        )
                        val ageMs = System.currentTimeMillis() - location.time
                        if (LocationFallbackPolicy.shouldFeedCachedFixIntoActiveSession(ageMs)) {
                            hasReceivedFixInSession = true
                            trackingSessionManager.onGpsFix(location.toGpsSample("Fused (cached)"))
                        }
                    }
                }
                .addOnFailureListener { error ->
                    Log.w(TAG, "FLP lastLocation failed during warm-start: ${error.message}")
                }
        }

        currentLocationCancellation?.cancel()
        val tokenSource = CancellationTokenSource()
        currentLocationCancellation = tokenSource

        val priority = if (hasFine && sessionKind != SessionKind.LOCATION_HISTORY) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val currentRequest = CurrentLocationRequest.Builder()
            .setPriority(priority)
            .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
            .setMaxUpdateAgeMillis(WARM_START_MAX_AGE_MS)
            .setDurationMillis(WARM_START_DURATION_MS)
            .build()

        runCatching {
            fusedLocationClient.getCurrentLocation(currentRequest, tokenSource.token)
                .addOnSuccessListener { location ->
                    if (location != null) {
                        hasReceivedFixInSession = true
                        fallbackWatchdogJob?.cancel()
                        fallbackWatchdogJob = null
                        val label = LocationFallbackPolicy.formatProviderDisplayName(
                            location.provider ?: LocationFallbackPolicy.PROVIDER_FUSED,
                        )
                        trackingSessionManager.onGpsFix(location.toGpsSample(label))
                    } else if (!hasReceivedFixInSession && isSystemLocationEnabled()) {
                        registerLocationManagerFallback(hasFine)
                    }
                }
                .addOnFailureListener { error ->
                    Log.w(TAG, "FLP getCurrentLocation failed during warm-start: ${error.message}")
                    if (!hasReceivedFixInSession && isSystemLocationEnabled()) {
                        registerLocationManagerFallback(hasFine)
                    }
                }
        }.onFailure { error ->
            Log.w(TAG, "FLP getCurrentLocation threw during warm-start: ${error.message}")
            if (!hasReceivedFixInSession && isSystemLocationEnabled()) {
                registerLocationManagerFallback(hasFine)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerLocationManagerFallback(hasFine: Boolean) {
        if (isFallbackRegistered || !hasLocationPermission() || !isSystemLocationEnabled()) return
        val lm = locationManager ?: return

        val available = runCatching { lm.allProviders }.getOrDefault(emptyList())
        val enabled = runCatching { lm.getProviders(true) }.getOrDefault(emptyList())
        val providers = LocationFallbackPolicy.resolveFallbackProviders(
            availableProviders = available,
            enabledProviders = enabled,
            sdkInt = Build.VERSION.SDK_INT,
        ).filter { hasFine || it != LocationFallbackPolicy.PROVIDER_GPS }

        if (providers.isEmpty()) {
            if (!hasReceivedFixInSession) {
                trackingSessionManager.updateGpsSignal(
                    GpsSignalInfo(
                        state = GpsSignalState.ERROR,
                        errorMessage = "No enabled GPS or Network location providers",
                    ),
                )
            }
            return
        }

        // Seed from platform last known location immediately while waiting for live callbacks.
        val bestLastKnown = providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.minByOrNull { it.accuracy }
        if (bestLastKnown != null) {
            val label = "${LocationFallbackPolicy.formatProviderDisplayName(bestLastKnown.provider)} (cached)"
            trackingSessionManager.onPreviewLocation(
                sample = bestLastKnown.toGpsSample(label),
                provider = label,
            )
            val ageMs = System.currentTimeMillis() - bestLastKnown.time
            if (LocationFallbackPolicy.shouldFeedCachedFixIntoActiveSession(ageMs)) {
                hasReceivedFixInSession = true
                trackingSessionManager.onGpsFix(bestLastKnown.toGpsSample(label))
            }
        }

        var registeredAny = false
        for (provider in providers) {
            try {
                lm.requestLocationUpdates(
                    provider,
                    LocationFallbackPolicy.ACTIVE_MIN_INTERVAL_MS,
                    0f,
                    platformLocationListener,
                    Looper.getMainLooper(),
                )
                registeredAny = true
            } catch (se: SecurityException) {
                Log.w(TAG, "LocationManager fallback denied for provider=$provider", se)
            } catch (iae: IllegalArgumentException) {
                Log.w(TAG, "LocationManager fallback provider unavailable: $provider", iae)
            }
        }

        isFallbackRegistered = registeredAny
        if (!registeredAny && !hasReceivedFixInSession) {
            trackingSessionManager.updateGpsSignal(
                GpsSignalInfo(
                    state = GpsSignalState.ERROR,
                    errorMessage = "Unable to start GPS or Network location fallback",
                ),
            )
        }
    }

    private fun unregisterLocationUpdates() {
        fallbackWatchdogJob?.cancel()
        fallbackWatchdogJob = null
        currentLocationCancellation?.cancel()
        currentLocationCancellation = null
        if (isFusedRegistered) {
            runCatching { fusedLocationClient.removeLocationUpdates(locationCallback) }
            isFusedRegistered = false
        }
        unregisterFallbackLocationUpdates()
        hasReceivedFixInSession = false
        fusedFailedInSession = false
    }

    private fun unregisterFallbackLocationUpdates() {
        if (!isFallbackRegistered) return
        runCatching { locationManager?.removeUpdates(platformLocationListener) }
        isFallbackRegistered = false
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

    private fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    private fun hasLocationPermission(): Boolean {
        val fine = hasFineLocationPermission()
        val coarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun isSystemLocationEnabled(): Boolean {
        val lm = locationManager ?: return false
        return runCatching { LocationManagerCompat.isLocationEnabled(lm) }.getOrDefault(false)
    }

    private fun Location.toGpsSample(providerLabel: String): GpsSample = GpsSample(
        latitude = latitude,
        longitude = longitude,
        altitudeMeters = if (hasAltitude()) altitude else null,
        accuracyMeters = if (hasAccuracy()) accuracy else 0f,
        speedMps = if (hasSpeed()) speed else null,
        timestampEpochMs = time.takeIf { it > 0L },
        provider = providerLabel,
    )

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
        const val ACTION_REFRESH_LOCATION = "com.pulsetrack.core.sensors.action.TRACKING_REFRESH_LOCATION"
        const val ACTION_STOP = "com.pulsetrack.core.sensors.action.TRACKING_STOP"

        const val EXTRA_ACTIVITY_TYPE = "extra_activity_type"
        const val EXTRA_AUTO_TAG = "extra_auto_tag"
        const val EXTRA_SESSION_KIND = "extra_session_kind"

        private const val TICK_INTERVAL_MS = 1_000L
        private const val WARM_START_MAX_AGE_MS = 15_000L
        private const val WARM_START_DURATION_MS = 8_000L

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

        fun createRefreshLocationIntent(context: Context): Intent =
            Intent(context, LocationTrackingService::class.java).apply { action = ACTION_REFRESH_LOCATION }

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
