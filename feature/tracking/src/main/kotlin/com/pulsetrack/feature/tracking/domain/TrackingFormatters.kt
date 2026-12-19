package com.pulsetrack.feature.tracking.domain

import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.sensors.GpsSignalInfo
import com.pulsetrack.core.sensors.GpsSignalState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure formatting utilities for live tracking HUD, splits, and session summaries.
 * Designed for use with `fontFeatureSettings = "tnum"` styles.
 */
object TrackingFormatters {

    const val METERS_PER_KM = 1000.0
    const val METERS_PER_MILE = 1609.344
    private const val FEET_PER_METER = 3.28084
    private const val MPS_TO_KMH = 3.6
    private const val MPS_TO_MPH = 2.23693629

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDistanceValueAndUnit(
        distanceMeters: Double,
        unitSystem: UnitSystem,
    ): Pair<String, String> {
        val safeMeters = if (distanceMeters.isFinite() && distanceMeters > 0.0) distanceMeters else 0.0
        return when (unitSystem) {
            UnitSystem.METRIC -> {
                val km = safeMeters / METERS_PER_KM
                String.format(Locale.US, "%.2f", km) to "km"
            }

            UnitSystem.IMPERIAL -> {
                val miles = safeMeters / METERS_PER_MILE
                String.format(Locale.US, "%.2f", miles) to "mi"
            }
        }
    }

    fun formatCompactDistance(
        distanceMeters: Double,
        unitSystem: UnitSystem,
    ): String {
        val (value, unit) = formatDistanceValueAndUnit(distanceMeters, unitSystem)
        return "$value $unit"
    }

    fun formatSpeedValueAndUnit(
        speedMps: Double,
        unitSystem: UnitSystem,
    ): Pair<String, String> {
        val safeSpeed = if (speedMps.isFinite() && speedMps > 0.0) speedMps else 0.0
        return when (unitSystem) {
            UnitSystem.METRIC -> {
                String.format(Locale.US, "%.1f", safeSpeed * MPS_TO_KMH) to "km/h"
            }

            UnitSystem.IMPERIAL -> {
                String.format(Locale.US, "%.1f", safeSpeed * MPS_TO_MPH) to "mph"
            }
        }
    }

    fun formatPaceValueAndUnit(
        paceSecPerKm: Double,
        unitSystem: UnitSystem,
    ): Pair<String, String> {
        val unit = if (unitSystem == UnitSystem.METRIC) "/km" else "/mi"
        if (!paceSecPerKm.isFinite() || paceSecPerKm <= 0.0) {
            return "--:--" to unit
        }
        val secondsPerUnit = when (unitSystem) {
            UnitSystem.METRIC -> paceSecPerKm
            UnitSystem.IMPERIAL -> paceSecPerKm * (METERS_PER_MILE / METERS_PER_KM)
        }
        return formatPaceSeconds(secondsPerUnit) to unit
    }

    fun formatPaceSeconds(paceSecondsPerUnit: Double): String {
        if (!paceSecondsPerUnit.isFinite() || paceSecondsPerUnit <= 0.0) {
            return "--:--"
        }
        val rounded = paceSecondsPerUnit.roundToInt().coerceIn(1, 5999)
        val minutes = rounded / 60
        val seconds = rounded % 60
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }

    fun formatElevationValueAndUnit(
        meters: Double,
        unitSystem: UnitSystem,
        signed: Boolean = false,
    ): Pair<String, String> {
        val safeMeters = if (meters.isFinite()) meters else 0.0
        val converted = when (unitSystem) {
            UnitSystem.METRIC -> safeMeters
            UnitSystem.IMPERIAL -> safeMeters * FEET_PER_METER
        }
        val rounded = converted.roundToInt()
        val unit = if (unitSystem == UnitSystem.METRIC) "m" else "ft"
        val formatted = if (signed) {
            when {
                rounded > 0 -> "+$rounded"
                rounded < 0 -> "$rounded"
                else -> "0"
            }
        } else {
            rounded.toString()
        }
        return formatted to unit
    }

    fun formatGrade(gradePercent: Double): String {
        val safe = if (gradePercent.isFinite()) gradePercent else 0.0
        return when {
            abs(safe) < 0.05 -> "0.0%"
            safe > 0.0 -> String.format(Locale.US, "+%.1f%%", safe)
            else -> String.format(Locale.US, "%.1f%%", safe)
        }
    }

    fun formatCadence(cadenceSpm: Double): String {
        if (!cadenceSpm.isFinite() || cadenceSpm <= 0.5) return "--"
        return cadenceSpm.roundToInt().toString()
    }

    fun formatCalories(kcal: Double): String {
        val safe = if (kcal.isFinite() && kcal > 0.0) kcal else 0.0
        return safe.roundToInt().toString()
    }

    fun formatSteps(steps: Int): String =
        String.format(Locale.US, "%,d", steps.coerceAtLeast(0))

    fun formatSessionDate(epochMs: Long): String {
        if (epochMs <= 0L) return "Recent Session"
        val formatter = SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.US)
        return formatter.format(Date(epochMs))
    }

    fun elevationSourceLabel(
        source: ElevationSource,
        hasBarometer: Boolean,
    ): String = when (source) {
        ElevationSource.BAROMETER -> "Barometer"
        ElevationSource.GPS -> if (hasBarometer) "GPS Altitude" else "GPS Fallback"
        ElevationSource.NONE -> if (hasBarometer) "Baro Ready" else "GPS Fallback"
    }

    fun splitDistanceUnitLabel(unitSystem: UnitSystem): String =
        if (unitSystem == UnitSystem.METRIC) "km" else "mi"

    fun formatSessionTitle(session: com.pulsetrack.core.model.TrackingSession): String =
        session.title.trim().ifBlank { session.activityType.displayName }

    fun formatCompactDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0L -> "${hours}h ${minutes}m"
            minutes > 0L -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    fun rpeLabel(effort: Int): String = when (effort.coerceIn(1, 10)) {
        in 1..2 -> "Recovery"
        in 3..4 -> "Easy"
        in 5..6 -> "Moderate"
        in 7..8 -> "Hard"
        else -> "Max Effort"
    }

    fun formatAccuracy(accuracyMeters: Float): String {
        val safe = if (accuracyMeters.isFinite() && accuracyMeters >= 0f) accuracyMeters else 0f
        return if (safe >= 1000f) {
            String.format(Locale.US, "%.1fkm", safe / 1000f)
        } else {
            "${safe.roundToInt()}m"
        }
    }

    fun formatGpsSignalPill(
        signal: GpsSignalInfo,
        hasLocationPermission: Boolean,
        hasFineLocationPermission: Boolean,
        isSystemLocationEnabled: Boolean,
    ): String {
        if (!hasLocationPermission) {
            return "Location off • Step-only tracking mode"
        }
        if (!isSystemLocationEnabled || signal.state == GpsSignalState.DISABLED) {
            return "Location services off"
        }
        val accuracy = signal.lastFixAccuracyMeters
        val providerSuffix = signal.lastFixProvider?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
        return when (signal.state) {
            GpsSignalState.PERMISSION_DENIED -> "Location off • Step-only tracking mode"
            GpsSignalState.DISABLED -> "Location services off"
            GpsSignalState.ERROR -> signal.errorMessage?.takeIf { it.isNotBlank() } ?: "GPS error • Retrying..."
            GpsSignalState.APPROXIMATE_ONLY -> if (accuracy != null) {
                "Approximate • ±${formatAccuracy(accuracy)}"
            } else {
                "Approximate location only"
            }
            GpsSignalState.LOCKED -> if (accuracy != null) {
                "GPS locked • ±${formatAccuracy(accuracy)}$providerSuffix"
            } else {
                "GPS locked"
            }
            GpsSignalState.ACQUIRING_COARSE -> if (accuracy != null) {
                "Refining GPS • ±${formatAccuracy(accuracy)}"
            } else {
                "Refining GPS..."
            }
            GpsSignalState.SEARCHING, GpsSignalState.UNKNOWN -> {
                if (!hasFineLocationPermission) {
                    "Approximate location • Searching..."
                } else {
                    "Acquiring GPS fix..."
                }
            }
        }
    }
}
