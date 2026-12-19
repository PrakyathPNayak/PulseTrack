package com.pulsetrack.feature.nutrition

import com.pulsetrack.core.model.FoodItem
import com.pulsetrack.core.model.FoodServing
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object NutritionFormatters {
    private val integerFormatter: NumberFormat = NumberFormat.getIntegerInstance(Locale.US)
    private val dayLabelFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
    private val shortDayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.US)

    fun formatKcal(kcal: Double): String = integerFormatter.format(kcal.roundToInt())

    fun formatKcalWithUnit(kcal: Double): String = "${formatKcal(kcal)} kcal"

    fun formatSignedKcal(kcal: Int): String = when {
        kcal > 0 -> "+${integerFormatter.format(kcal)}"
        kcal < 0 -> integerFormatter.format(kcal)
        else -> "0"
    }

    fun formatGrams(grams: Double, showDecimalWhenSmall: Boolean = true): String {
        val safe = if (grams.isFinite() && grams >= 0.0) grams else 0.0
        return if (showDecimalWhenSmall && safe > 0.0 && safe < 10.0 && (abs(safe - safe.roundToInt()) >= 0.05)) {
            String.format(Locale.US, "%.1fg", safe)
        } else {
            "${safe.roundToInt()}g"
        }
    }

    fun formatMilligrams(mg: Double): String {
        val safe = if (mg.isFinite() && mg >= 0.0) mg else 0.0
        return if (safe >= 1000.0) {
            "${integerFormatter.format(safe.roundToInt())}mg"
        } else {
            "${safe.roundToInt()}mg"
        }
    }

    fun formatMicrograms(mcg: Double): String {
        val safe = if (mcg.isFinite() && mcg >= 0.0) mcg else 0.0
        return "${safe.roundToInt()}mcg"
    }

    fun formatMultiplier(count: Double): String {
        val safe = if (count.isFinite() && count > 0.0) count else 1.0
        return if (abs(safe - safe.roundToInt()) < 0.01) {
            "${safe.roundToInt()}×"
        } else {
            String.format(Locale.US, "%.2f", safe).trimEnd('0').trimEnd('.') + "×"
        }
    }

    fun formatDateLabel(epochDay: Long, todayEpochDay: Long): String = when (epochDay) {
        todayEpochDay -> "Today"
        todayEpochDay - 1L -> "Yesterday"
        todayEpochDay + 1L -> "Tomorrow"
        else -> LocalDate.ofEpochDay(epochDay).format(dayLabelFormatter)
    }

    fun formatShortDay(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(shortDayFormatter).take(3)

    fun defaultServingOf(food: FoodItem): FoodServing? =
        food.servings.firstOrNull { it.isDefault } ?: food.servings.firstOrNull()
}
