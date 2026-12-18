package com.pulsetrack.feature.hydration

import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.UnitSystem
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Formatting and unit conversion utilities for hydration volumes, multipliers, and timestamps.
 */
object HydrationFormatters {

    const val ML_PER_FL_OZ: Double = 29.5735

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    fun mlToFlOz(ml: Int): Double = ml / ML_PER_FL_OZ

    fun flOzToMl(flOz: Double): Int = (flOz * ML_PER_FL_OZ).roundToInt()

    fun parseUserVolumeToMl(input: String, unitSystem: UnitSystem): Int? {
        val trimmed = input.trim().replace(",", ".")
        val parsed = trimmed.toDoubleOrNull() ?: return null
        if (!parsed.isFinite() || parsed <= 0.0) return null
        return when (unitSystem) {
            UnitSystem.METRIC -> parsed.roundToInt()
            UnitSystem.IMPERIAL -> flOzToMl(parsed)
        }
    }

    fun formatVolumeForInput(volumeMl: Int, unitSystem: UnitSystem): String = when (unitSystem) {
        UnitSystem.METRIC -> volumeMl.toString()
        UnitSystem.IMPERIAL -> String.format(Locale.US, "%.1f", mlToFlOz(volumeMl))
            .removeSuffix(".0")
    }

    fun volumeUnitSuffix(unitSystem: UnitSystem): String = when (unitSystem) {
        UnitSystem.METRIC -> "ml"
        UnitSystem.IMPERIAL -> "fl oz"
    }

    fun formatVolume(
        ml: Int,
        unitSystem: UnitSystem,
        compactLiters: Boolean = false,
    ): String {
        val safeMl = ml.coerceAtLeast(0)
        return when (unitSystem) {
            UnitSystem.METRIC -> {
                if (compactLiters && safeMl >= 1000) {
                    String.format(Locale.US, "%.2f L", safeMl / 1000.0)
                } else {
                    val formatted = NumberFormat.getIntegerInstance(Locale.US).format(safeMl)
                    "$formatted ml"
                }
            }
            UnitSystem.IMPERIAL -> {
                val oz = mlToFlOz(safeMl)
                if (oz >= 100.0) {
                    String.format(Locale.US, "%.0f oz", oz)
                } else {
                    String.format(Locale.US, "%.1f oz", oz)
                }
            }
        }
    }

    fun formatSignedBonus(ml: Int, unitSystem: UnitSystem): String {
        val safeMl = ml.coerceAtLeast(0)
        return "+${formatVolume(safeMl, unitSystem)}"
    }

    fun formatMultiplier(drinkType: DrinkType): String = formatMultiplier(drinkType.hydrationFactor)

    fun formatMultiplier(factor: Float): String = String.format(Locale.US, "%.1fx", factor)

    fun formatDrinkShortLabel(drinkType: DrinkType): String = when (drinkType) {
        DrinkType.WATER -> "Water"
        DrinkType.ELECTROLYTES -> "Electrolytes"
        DrinkType.TEA_COFFEE -> "Tea / Coffee"
        DrinkType.SUGARY_ALCOHOLIC -> "Sugary / Alc"
    }

    fun formatTime(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = Instant.ofEpochMilli(epochMs).atZone(zoneId).format(timeFormatter)

    fun todayEpochRange(
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Pair<Long, Long> {
        val zonedDate = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val startMs = zonedDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = zonedDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        return startMs to endMs
    }
}
