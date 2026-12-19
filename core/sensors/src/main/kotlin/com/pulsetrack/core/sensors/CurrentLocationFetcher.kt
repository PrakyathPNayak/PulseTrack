package com.pulsetrack.core.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fetches an immediate preview location before (or alongside) active recording using:
 * 1. `fusedLocationClient.lastLocation`
 * 2. `LocationManager.getLastKnownLocation(...)` across enabled providers
 * 3. `fusedLocationClient.getCurrentLocation(...)` with `CancellationTokenSource`
 * 4. One-shot `LocationManager` fallback if FLP fails or returns null / times out.
 */
@Singleton
class CurrentLocationFetcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackingSessionManager: TrackingSessionManager,
) {
    private val fusedLocationClient by lazy { LocationServices.getFusedLocationProviderClient(context) }
    private val locationManager: LocationManager? by lazy {
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var activeCancellation: CancellationTokenSource? = null
    private var activeFallbackJob: Job? = null
    private var activeFallbackListener: LocationListener? = null

    @SuppressLint("MissingPermission")
    fun fetchPreviewLocation() {
        val hasFine = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        val hasCoarse = hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        val hasLocation = hasFine || hasCoarse
        val lm = locationManager
        val isLocationEnabled = lm != null && runCatching {
            LocationManagerCompat.isLocationEnabled(lm)
        }.getOrDefault(false)

        trackingSessionManager.setLocationContext(
            hasLocationPermission = hasLocation,
            hasFineLocationPermission = hasFine,
            isSystemLocationEnabled = isLocationEnabled,
        )

        if (!hasLocation || !isLocationEnabled) {
            cancelPending()
            return
        }

        cancelPending()
        var deliveredFreshFix = false

        // 1. Seed immediately from FLP lastLocation if available.
        runCatching {
            fusedLocationClient.lastLocation
                .addOnSuccessListener { location ->
                    if (location != null) {
                        deliveredFreshFix = deliveredFreshFix || isFresh(location)
                        trackingSessionManager.onPreviewLocation(
                            sample = location.toGpsSample("Fused (cached)"),
                            provider = "Fused (cached)",
                        )
                    } else {
                        seedFromPlatformLastKnown(hasFine)
                    }
                }
                .addOnFailureListener { error ->
                    Log.w(TAG, "FLP lastLocation failed: ${error.message}")
                    seedFromPlatformLastKnown(hasFine)
                }
        }.onFailure { error ->
            Log.w(TAG, "FLP lastLocation threw: ${error.message}")
            seedFromPlatformLastKnown(hasFine)
        }

        // 2. Request a fresh current location from FLP.
        val tokenSource = CancellationTokenSource()
        activeCancellation = tokenSource
        val priority = if (hasFine) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val request = CurrentLocationRequest.Builder()
            .setPriority(priority)
            .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
            .setMaxUpdateAgeMillis(MAX_CURRENT_LOCATION_AGE_MS)
            .setDurationMillis(CURRENT_LOCATION_DURATION_MS)
            .build()

        runCatching {
            fusedLocationClient.getCurrentLocation(request, tokenSource.token)
                .addOnSuccessListener { location ->
                    if (location != null) {
                        deliveredFreshFix = true
                        cancelFallbackListener()
                        activeFallbackJob?.cancel()
                        val providerLabel = LocationFallbackPolicy.formatProviderDisplayName(
                            location.provider ?: LocationFallbackPolicy.PROVIDER_FUSED,
                        )
                        trackingSessionManager.onPreviewLocation(
                            sample = location.toGpsSample(providerLabel),
                            provider = providerLabel,
                        )
                    } else if (!deliveredFreshFix) {
                        requestSinglePlatformFallback(hasFine)
                    }
                }
                .addOnFailureListener { error ->
                    Log.w(TAG, "FLP getCurrentLocation failed: ${error.message}")
                    if (!deliveredFreshFix) {
                        requestSinglePlatformFallback(hasFine)
                    }
                }
        }.onFailure { error ->
            Log.w(TAG, "FLP getCurrentLocation threw: ${error.message}")
            if (!deliveredFreshFix) {
                requestSinglePlatformFallback(hasFine)
            }
        }

        // 3. Watchdog fallback if Play Services stalls silently on Android 16.
        activeFallbackJob = scope.launch {
            delay(LocationFallbackPolicy.DEFAULT_FALLBACK_TIMEOUT_MS)
            if (!deliveredFreshFix) {
                requestSinglePlatformFallback(hasFine)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun seedFromPlatformLastKnown(hasFine: Boolean) {
        val lm = locationManager ?: return
        val available = runCatching { lm.allProviders }.getOrDefault(emptyList())
        val enabled = runCatching { lm.getProviders(true) }.getOrDefault(emptyList())
        val providers = LocationFallbackPolicy.resolveFallbackProviders(
            availableProviders = available,
            enabledProviders = enabled,
            sdkInt = Build.VERSION.SDK_INT,
        ).filter { hasFine || it != LocationFallbackPolicy.PROVIDER_GPS }

        val best = providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.minByOrNull { loc ->
            val agePenalty = if (isFresh(loc)) 0f else 1_000f
            loc.accuracy + agePenalty
        }

        if (best != null) {
            val label = "${LocationFallbackPolicy.formatProviderDisplayName(best.provider)} (cached)"
            trackingSessionManager.onPreviewLocation(
                sample = best.toGpsSample(label),
                provider = label,
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestSinglePlatformFallback(hasFine: Boolean) {
        if (activeFallbackListener != null) return
        val lm = locationManager ?: return
        val isEnabled = runCatching { LocationManagerCompat.isLocationEnabled(lm) }.getOrDefault(false)
        if (!isEnabled) return

        val available = runCatching { lm.allProviders }.getOrDefault(emptyList())
        val enabled = runCatching { lm.getProviders(true) }.getOrDefault(emptyList())
        val providers = LocationFallbackPolicy.resolveFallbackProviders(
            availableProviders = available,
            enabledProviders = enabled,
            sdkInt = Build.VERSION.SDK_INT,
        ).filter { hasFine || it != LocationFallbackPolicy.PROVIDER_GPS }

        if (providers.isEmpty()) {
            if (trackingSessionManager.previewLocation.value == null) {
                trackingSessionManager.updateGpsSignal(
                    GpsSignalInfo(
                        state = GpsSignalState.ERROR,
                        errorMessage = "No location providers available on this device",
                    ),
                )
            }
            return
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                cancelFallbackListener()
                activeFallbackJob?.cancel()
                val label = LocationFallbackPolicy.formatProviderDisplayName(location.provider)
                trackingSessionManager.onPreviewLocation(
                    sample = location.toGpsSample(label),
                    provider = label,
                )
            }

            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }

        var registeredAny = false
        for (provider in providers) {
            val ok = runCatching {
                lm.requestLocationUpdates(
                    provider,
                    0L,
                    0f,
                    listener,
                    Looper.getMainLooper(),
                )
            }.isSuccess
            if (ok) {
                registeredAny = true
            }
        }
        if (registeredAny) {
            activeFallbackListener = listener
            scope.launch {
                delay(FALLBACK_LISTENER_TIMEOUT_MS)
                if (activeFallbackListener === listener) {
                    cancelFallbackListener()
                }
            }
        } else if (trackingSessionManager.previewLocation.value == null) {
            trackingSessionManager.updateGpsSignal(
                GpsSignalInfo(
                    state = GpsSignalState.ERROR,
                    errorMessage = "Unable to register GPS/Network location fallback",
                ),
            )
        }
    }

    fun cancelPending() {
        activeCancellation?.cancel()
        activeCancellation = null
        activeFallbackJob?.cancel()
        activeFallbackJob = null
        cancelFallbackListener()
    }

    private fun cancelFallbackListener() {
        val listener = activeFallbackListener ?: return
        activeFallbackListener = null
        runCatching { locationManager?.removeUpdates(listener) }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun isFresh(location: Location): Boolean {
        val ageMs = System.currentTimeMillis() - location.time
        return LocationFallbackPolicy.shouldFeedCachedFixIntoActiveSession(ageMs)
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

    companion object {
        private const val TAG = "CurrentLocationFetcher"
        private const val MAX_CURRENT_LOCATION_AGE_MS = 15_000L
        private const val CURRENT_LOCATION_DURATION_MS = 10_000L
        private const val FALLBACK_LISTENER_TIMEOUT_MS = 12_000L
    }
}
