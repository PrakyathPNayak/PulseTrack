package com.pulsetrack.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class Gender(val displayName: String) {
    MALE("Male"),
    FEMALE("Female"),
    NON_BINARY("Non-binary"),
    UNSPECIFIED("Unspecified"),
}

@Serializable
enum class UnitSystem(val displayName: String) {
    METRIC("Metric (km, kg, ml)"),
    IMPERIAL("Imperial (mi, lb, oz)"),
}

@Serializable
enum class ThemeMode(val displayName: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    OLED_DARK("OLED Dark"),
}

@Serializable
enum class ActivityType(
    val displayName: String,
    val baseMet: Double,
) {
    WALKING("Walking", 3.5),
    RUNNING("Running", 9.8),
    HIKING("Hiking", 6.0),
    CYCLING("Cycling", 7.5),
}

@Serializable
enum class DrinkType(
    val displayName: String,
    val hydrationFactor: Float,
) {
    WATER("Water", 1.0f),
    ELECTROLYTES("Electrolytes", 1.1f),
    TEA_COFFEE("Tea / Coffee", 0.8f),
    SUGARY_ALCOHOLIC("Sugary / Alcoholic", 0.5f),
}

@Serializable
enum class UtilityItemType(val displayName: String) {
    STOPWATCH("Stopwatch"),
    TIMER("Timer"),
    COUNTER("Counter"),
}

@Serializable
enum class TimerMode(val displayName: String) {
    COUNTDOWN("Countdown"),
    HIIT("HIIT"),
    CHAINED("Chained"),
}

@Serializable
enum class DashboardCardType(val displayName: String) {
    CALORIES("Calories"),
    STEPS("Steps"),
    HYDRATION("Hydration"),
    ELEVATION("Elevation"),
    RECENT_WORKOUT("Recent Workout"),
    PERSONAL_RECORDS("Personal Records"),
    INSIGHTS("Insights"),
    QUICK_UTILITY("Quick Utility"),
    NUTRITION("Nutrition"),
}

@Serializable
enum class ElevationSource {
    BAROMETER,
    GPS,
    NONE,
}

@Serializable
enum class TrackingStatus {
    IDLE,
    ACTIVE,
    PAUSED,
}

@Serializable
enum class InsightSeverity {
    INFO,
    POSITIVE,
    WARNING,
}

@Serializable
enum class SessionKind(val displayName: String) {
    ACTIVITY_SESSION("Activity"),
    LOCATION_HISTORY("Location History"),
}

@Serializable
enum class MapLayerStyle(val displayName: String) {
    STREETS("Roads"),
    DARK_ROADS("Dark Roads"),
    TOPO("Topo & Trails"),
    OFFLINE_CANVAS("Offline Grid"),
}

@Serializable
enum class MealType(
    val displayName: String,
    val sortOrder: Int,
) {
    BREAKFAST("Breakfast", 0),
    LUNCH("Lunch", 1),
    DINNER("Dinner", 2),
    SNACKS("Snacks", 3),
}

@Serializable
enum class CalorieGoalMode(
    val displayName: String,
    val adjustmentKcal: Int,
) {
    LOSE("Lose", -500),
    MAINTAIN("Maintain", 0),
    GAIN("Gain", 300),
}

@Serializable
enum class FoodSource(val displayName: String) {
    FATSECRET("FatSecret"),
    CUSTOM("Custom"),
    OFFLINE_CATALOG("Offline"),
}
