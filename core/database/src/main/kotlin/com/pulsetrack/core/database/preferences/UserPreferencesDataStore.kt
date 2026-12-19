package com.pulsetrack.core.database.preferences

import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.DashboardCardConfig
import com.pulsetrack.core.model.DashboardCardType
import com.pulsetrack.core.model.ThemeMode
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Immutable
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.OLED_DARK,
    val dynamicColor: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val activeUtilityProfileId: Long? = null,
    val dashboardCards: ImmutableList<DashboardCardConfig> = DefaultDashboardCards,
    val hydrationReminderEnabled: Boolean = true,
    val hydrationReminderIntervalMinutes: Int = 90,
    val calorieGoalMode: CalorieGoalMode = CalorieGoalMode.MAINTAIN,
    val customDailyCalorieGoal: Int? = null,
    val macroProteinPct: Int = 30,
    val macroCarbsPct: Int = 40,
    val macroFatPct: Int = 30,
    val fatSecretClientId: String = "",
    val fatSecretClientSecret: String = "",
    val fatSecretProxyBaseUrl: String = "",
)

val DefaultDashboardCards: ImmutableList<DashboardCardConfig> = DashboardCardType.entries
    .mapIndexed { index, type ->
        DashboardCardConfig(type = type, visible = true, sortOrder = index)
    }
    .toImmutableList()

@Singleton
class UserPreferencesDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val preferences: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val themeMode = prefs[KEY_THEME_MODE]
                ?.let { raw -> runCatching { ThemeMode.valueOf(raw) }.getOrNull() }
                ?: ThemeMode.OLED_DARK

            val cards = prefs[KEY_DASHBOARD_CARDS]
                ?.let { raw ->
                    runCatching {
                        json.decodeFromString<List<DashboardCardConfig>>(raw)
                            .sortedBy { it.sortOrder }
                            .toImmutableList()
                    }.getOrNull()
                }
                ?.takeIf { it.isNotEmpty() }
                ?: DefaultDashboardCards

            val calorieGoalMode = prefs[KEY_CALORIE_GOAL_MODE]
                ?.let { raw -> runCatching { CalorieGoalMode.valueOf(raw) }.getOrNull() }
                ?: CalorieGoalMode.MAINTAIN

            UserPreferences(
                themeMode = themeMode,
                dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: false,
                onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
                activeUtilityProfileId = prefs[KEY_ACTIVE_UTILITY_PROFILE_ID],
                dashboardCards = cards,
                hydrationReminderEnabled = prefs[KEY_HYDRATION_REMINDER_ENABLED] ?: true,
                hydrationReminderIntervalMinutes = (prefs[KEY_HYDRATION_REMINDER_INTERVAL] ?: 90)
                    .coerceIn(15, 360),
                calorieGoalMode = calorieGoalMode,
                customDailyCalorieGoal = prefs[KEY_CUSTOM_DAILY_CALORIE_GOAL]?.coerceIn(1200, 10_000),
                macroProteinPct = (prefs[KEY_MACRO_PROTEIN_PCT] ?: 30).coerceIn(0, 100),
                macroCarbsPct = (prefs[KEY_MACRO_CARBS_PCT] ?: 40).coerceIn(0, 100),
                macroFatPct = (prefs[KEY_MACRO_FAT_PCT] ?: 30).coerceIn(0, 100),
                fatSecretClientId = prefs[KEY_FATSECRET_CLIENT_ID].orEmpty(),
                fatSecretClientSecret = prefs[KEY_FATSECRET_CLIENT_SECRET].orEmpty(),
                fatSecretProxyBaseUrl = prefs[KEY_FATSECRET_PROXY_BASE_URL].orEmpty(),
            )
        }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = themeMode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setActiveUtilityProfileId(profileId: Long) {
        dataStore.edit { it[KEY_ACTIVE_UTILITY_PROFILE_ID] = profileId }
    }

    suspend fun setDashboardCards(cards: List<DashboardCardConfig>) {
        val normalized = cards.mapIndexed { index, card -> card.copy(sortOrder = index) }
        dataStore.edit { it[KEY_DASHBOARD_CARDS] = json.encodeToString(normalized) }
    }

    suspend fun setHydrationReminder(enabled: Boolean, intervalMinutes: Int) {
        dataStore.edit {
            it[KEY_HYDRATION_REMINDER_ENABLED] = enabled
            it[KEY_HYDRATION_REMINDER_INTERVAL] = intervalMinutes.coerceIn(15, 360)
        }
    }

    suspend fun setCalorieGoalMode(mode: CalorieGoalMode) {
        dataStore.edit { it[KEY_CALORIE_GOAL_MODE] = mode.name }
    }

    suspend fun setCustomDailyCalorieGoal(goalKcal: Int?) {
        dataStore.edit {
            if (goalKcal == null) {
                it.remove(KEY_CUSTOM_DAILY_CALORIE_GOAL)
            } else {
                it[KEY_CUSTOM_DAILY_CALORIE_GOAL] = goalKcal.coerceIn(1200, 10_000)
            }
        }
    }

    suspend fun setMacroSplit(proteinPct: Int, carbsPct: Int, fatPct: Int) {
        dataStore.edit {
            it[KEY_MACRO_PROTEIN_PCT] = proteinPct.coerceIn(0, 100)
            it[KEY_MACRO_CARBS_PCT] = carbsPct.coerceIn(0, 100)
            it[KEY_MACRO_FAT_PCT] = fatPct.coerceIn(0, 100)
        }
    }

    suspend fun setFatSecretCredentials(
        clientId: String,
        clientSecret: String,
        proxyBaseUrl: String = "",
    ) {
        dataStore.edit {
            it[KEY_FATSECRET_CLIENT_ID] = clientId.trim()
            it[KEY_FATSECRET_CLIENT_SECRET] = clientSecret.trim()
            it[KEY_FATSECRET_PROXY_BASE_URL] = proxyBaseUrl.trim()
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_ACTIVE_UTILITY_PROFILE_ID = longPreferencesKey("active_utility_profile_id")
        private val KEY_DASHBOARD_CARDS = stringPreferencesKey("dashboard_cards")
        private val KEY_HYDRATION_REMINDER_ENABLED = booleanPreferencesKey("hydration_reminder_enabled")
        private val KEY_HYDRATION_REMINDER_INTERVAL = intPreferencesKey("hydration_reminder_interval_min")
        private val KEY_CALORIE_GOAL_MODE = stringPreferencesKey("calorie_goal_mode")
        private val KEY_CUSTOM_DAILY_CALORIE_GOAL = intPreferencesKey("custom_daily_calorie_goal")
        private val KEY_MACRO_PROTEIN_PCT = intPreferencesKey("macro_protein_pct")
        private val KEY_MACRO_CARBS_PCT = intPreferencesKey("macro_carbs_pct")
        private val KEY_MACRO_FAT_PCT = intPreferencesKey("macro_fat_pct")
        private val KEY_FATSECRET_CLIENT_ID = stringPreferencesKey("fatsecret_client_id")
        private val KEY_FATSECRET_CLIENT_SECRET = stringPreferencesKey("fatsecret_client_secret")
        private val KEY_FATSECRET_PROXY_BASE_URL = stringPreferencesKey("fatsecret_proxy_base_url")
    }
}
