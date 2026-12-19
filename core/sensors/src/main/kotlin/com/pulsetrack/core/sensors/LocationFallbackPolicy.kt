package com.pulsetrack.core.sensors

import com.google.android.gms.location.Priority
import com.pulsetrack.core.model.SessionKind

data class LocationRequestConfig(
    val priority: Int,
    val intervalMs: Long,
    val minUpdateIntervalMs: Long,
    val minUpdateDistanceMeters: Float,
    val waitForAccurateLocation: Boolean,
    val maxUpdateDelayMillis: Long,
)

/**
 * Pure, JVM-testable policies for FLP request configuration, cached fix age
 * gating, and automatic platform `LocationManager` fallback decisions.
 */
object LocationFallbackPolicy {
    const val DEFAULT_FALLBACK_TIMEOUT_MS = 4_000L
    const val DEFAULT_CACHED_FIX_MAX_AGE_MS = 60_000L

    const val ACTIVE_INTERVAL_MS = 2_000L
    const val ACTIVE_MIN_INTERVAL_MS = 1_000L
    const val ACTIVE_MIN_DISTANCE_METERS = 0f

    const val HISTORY_INTERVAL_MS = 10_000L
    const val HISTORY_MIN_INTERVAL_MS = 5_000L
    const val HISTORY_MIN_DISTANCE_METERS = 0f

    const val PROVIDER_FUSED = "fused"
    const val PROVIDER_GPS = "gps"
    const val PROVIDER_NETWORK = "network"

    fun resolveLocationRequestConfig(
        sessionKind: SessionKind,
        hasFineLocationPermission: Boolean,
    ): LocationRequestConfig {
        val isPassiveHistory = sessionKind == SessionKind.LOCATION_HISTORY
        val priority = when {
            !hasFineLocationPermission -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
            isPassiveHistory -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
            else -> Priority.PRIORITY_HIGH_ACCURACY
        }
        return LocationRequestConfig(
            priority = priority,
            intervalMs = if (isPassiveHistory) HISTORY_INTERVAL_MS else ACTIVE_INTERVAL_MS,
            minUpdateIntervalMs = if (isPassiveHistory) HISTORY_MIN_INTERVAL_MS else ACTIVE_MIN_INTERVAL_MS,
            minUpdateDistanceMeters = if (isPassiveHistory) HISTORY_MIN_DISTANCE_METERS else ACTIVE_MIN_DISTANCE_METERS,
            waitForAccurateLocation = false,
            maxUpdateDelayMillis = 0L,
        )
    }

    fun shouldTriggerFallback(
        isFusedRegistered: Boolean,
        hasReceivedFix: Boolean,
        elapsedSinceRegistrationMs: Long,
        fusedFailed: Boolean,
        isSystemLocationEnabled: Boolean,
        fallbackTimeoutMs: Long = DEFAULT_FALLBACK_TIMEOUT_MS,
    ): Boolean {
        if (!isSystemLocationEnabled || hasReceivedFix) return false
        if (fusedFailed || !isFusedRegistered) return true
        return elapsedSinceRegistrationMs >= fallbackTimeoutMs
    }

    fun resolveFallbackProviders(
        availableProviders: List<String>,
        enabledProviders: List<String>,
        sdkInt: Int,
    ): List<String> {
        val enabledSet = enabledProviders.toSet()
        val availableSet = availableProviders.toSet()
        val candidates = buildList {
            if (sdkInt >= 31) add(PROVIDER_FUSED)
            add(PROVIDER_GPS)
            add(PROVIDER_NETWORK)
        }
        return candidates.filter { it in availableSet && it in enabledSet }
    }

    fun shouldFeedCachedFixIntoActiveSession(
        fixAgeMs: Long,
        maxAgeMs: Long = DEFAULT_CACHED_FIX_MAX_AGE_MS,
    ): Boolean = fixAgeMs in 0L..maxAgeMs

    fun formatProviderDisplayName(rawProvider: String?): String = when (rawProvider?.lowercase()) {
        PROVIDER_FUSED, "fused_cached" -> if (rawProvider.equals("fused_cached", ignoreCase = true)) {
            "Fused (cached)"
        } else {
            "Fused"
        }
        PROVIDER_GPS -> "GPS"
        PROVIDER_NETWORK -> "Network"
        "passive" -> "Passive"
        null, "" -> "GPS"
        else -> rawProvider.replaceFirstChar { it.uppercase() }
    }
}
