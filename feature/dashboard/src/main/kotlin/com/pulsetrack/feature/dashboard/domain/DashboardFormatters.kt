package com.pulsetrack.feature.dashboard.domain

import com.pulsetrack.core.model.UnitSystem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure unit-aware formatting helpers for Metric and Imperial display in `:feature:dashboard`.
 */
object DashboardFormatters {

    private const val METERS_PER_MILE = 1609.344
    private const val FEET_PER_METER = 3.28084
    private const val LB_PER_KG = 2.2046226218
    private const val CM_PER_INCH = 2.54
    private const val ML_PER_FL_OZ = 29.5735296
    private const val KM_PER_MILE = 1.609344

    private val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)

    fun kgToDisplayWeight(kg: Double, unitSystem: UnitSystem): Double =
        if (unitSystem == UnitSystem.METRIC) kg else kg * LB_PER_KG

    fun displayWeightToKg(displayWeight: Double, unitSystem: UnitSystem): Double =
        if (unitSystem == UnitSystem.METRIC) displayWeight else displayWeight / LB_PER_KG

    fun cmToDisplayHeight(cm: Double, unitSystem: UnitSystem): Double =
        if (unitSystem == UnitSystem.METRIC) cm else cm / CM_PER_INCH

    fun displayHeightToCm(displayHeight: Double, unitSystem: UnitSystem): Double =
        if (unitSystem == UnitSystem.METRIC) displayHeight else displayHeight * CM_PER_INCH

    fun formatWeight(weightKg: Double, unitSystem: UnitSystem): String = when (unitSystem) {
        UnitSystem.METRIC -> String.format(Locale.US, "%.1f kg", weightKg)
        UnitSystem.IMPERIAL -> String.format(Locale.US, "%.1f lb", weightKg * LB_PER_KG)
    }

    fun formatWeightValue(weightKg: Double, unitSystem: UnitSystem): String = when (unitSystem) {
        UnitSystem.METRIC -> String.format(Locale.US, "%.1f", weightKg)
        UnitSystem.IMPERIAL -> String.format(Locale.US, "%.1f", weightKg * LB_PER_KG)
    }

    fun weightUnit(unitSystem: UnitSystem): String =
        if (unitSystem == UnitSystem.METRIC) "kg" else "lb"

    fun heightUnit(unitSystem: UnitSystem): String =
        if (unitSystem == UnitSystem.METRIC) "cm" else "in"

    fun formatHeight(heightCm: Double, unitSystem: UnitSystem): String = when (unitSystem) {
        UnitSystem.METRIC -> String.format(Locale.US, "%.0f cm", heightCm)
        UnitSystem.IMPERIAL -> {
            val totalInches = (heightCm / CM_PER_INCH).roundToInt()
            val feet = totalInches / 12
            val inches = totalInches % 12
            "${feet}ft ${inches}in"
        }
    }

    fun formatStride(strideCm: Double, unitSystem: UnitSystem): String = when (unitSystem) {
        UnitSystem.METRIC -> String.format(Locale.US, "%.1f cm", strideCm)
        UnitSystem.IMPERIAL -> String.format(Locale.US, "%.1f in", strideCm / CM_PER_INCH)
    }

    fun formatDistance(distanceMeters: Double, unitSystem: UnitSystem): String {
        val safe = distanceMeters.coerceAtLeast(0.0)
        return when (unitSystem) {
            UnitSystem.METRIC -> String.format(Locale.US, "%.2f km", safe / 1_000.0)
            UnitSystem.IMPERIAL -> String.format(Locale.US, "%.2f mi", safe / METERS_PER_MILE)
        }
    }

    fun formatDistanceCompact(distanceMeters: Double, unitSystem: UnitSystem): Pair<String, String> {
        val safe = distanceMeters.coerceAtLeast(0.0)
        return when (unitSystem) {
            UnitSystem.METRIC -> String.format(Locale.US, "%.2f", safe / 1_000.0) to "km"
            UnitSystem.IMPERIAL -> String.format(Locale.US, "%.2f", safe / METERS_PER_MILE) to "mi"
        }
    }

    fun formatElevation(elevationMeters: Double, unitSystem: UnitSystem): String {
        val safe = elevationMeters.coerceAtLeast(0.0)
        return when (unitSystem) {
            UnitSystem.METRIC -> String.format(Locale.US, "%d m", safe.roundToInt())
            UnitSystem.IMPERIAL -> String.format(Locale.US, "%d ft", (safe * FEET_PER_METER).roundToInt())
        }
    }

    fun formatElevationCompact(elevationMeters: Double, unitSystem: UnitSystem): Pair<String, String> {
        val safe = elevationMeters.coerceAtLeast(0.0)
        return when (unitSystem) {
            UnitSystem.METRIC -> String.format(Locale.US, "%,d", safe.roundToInt()) to "m"
            UnitSystem.IMPERIAL -> String.format(Locale.US, "%,d", (safe * FEET_PER_METER).roundToInt()) to "ft"
        }
    }

    fun formatVolume(ml: Int, unitSystem: UnitSystem): String {
        val safe = ml.coerceAtLeast(0)
        return when (unitSystem) {
            UnitSystem.METRIC -> String.format(Locale.US, "%,d mL", safe)
            UnitSystem.IMPERIAL -> String.format(Locale.US, "%.0f fl oz", safe / ML_PER_FL_OZ)
        }
    }

    fun formatVolumeShort(ml: Int, unitSystem: UnitSystem): String {
        val safe = ml.coerceAtLeast(0)
        return when (unitSystem) {
            UnitSystem.METRIC -> if (safe >= 1000) {
                String.format(Locale.US, "%.1fL", safe / 1000.0)
            } else {
                "${safe}mL"
            }
            UnitSystem.IMPERIAL -> String.format(Locale.US, "%.0foz", safe / ML_PER_FL_OZ)
        }
    }

    fun formatPace(secPerKm: Double?, unitSystem: UnitSystem): String {
        if (secPerKm == null || !secPerKm.isFinite() || secPerKm <= 0.0) {
            return "--:--"
        }
        val seconds = when (unitSystem) {
            UnitSystem.METRIC -> secPerKm.roundToInt()
            UnitSystem.IMPERIAL -> (secPerKm * KM_PER_MILE).roundToInt()
        }
        val mins = seconds / 60
        val secs = seconds % 60
        val unit = if (unitSystem == UnitSystem.METRIC) "/km" else "/mi"
        return String.format(Locale.US, "%d:%02d %s", mins, secs, unit)
    }

    fun formatSpeed(speedMps: Double, unitSystem: UnitSystem): String {
        val safe = speedMps.coerceAtLeast(0.0)
        return when (unitSystem) {
            UnitSystem.METRIC -> String.format(Locale.US, "%.1f km/h", safe * 3.6)
            UnitSystem.IMPERIAL -> String.format(Locale.US, "%.1f mph", safe * 2.236936)
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1_000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatSteps(steps: Int): String = String.format(Locale.US, "%,d", steps.coerceAtLeast(0))

    fun formatKcal(kcal: Double): String = String.format(Locale.US, "%,d", kcal.coerceAtLeast(0.0).roundToInt())

    fun formatShortDate(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        shortDateFormatter.format(Instant.ofEpochMilli(epochMs).atZone(zoneId))

    fun formatDateTime(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        dateTimeFormatter.format(Instant.ofEpochMilli(epochMs).atZone(zoneId))

    fun formatCoordinates(lat: Double, lng: Double): String =
        String.format(Locale.US, "%.4f, %.4f", lat, lng)
}
