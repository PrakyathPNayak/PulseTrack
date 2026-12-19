package com.pulsetrack.feature.dashboard.model

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.database.preferences.DefaultDashboardCards
import com.pulsetrack.core.model.CalorieGoalBreakdown
import com.pulsetrack.core.model.CrossMetricInsight
import com.pulsetrack.core.model.DashboardCardConfig
import com.pulsetrack.core.model.DashboardCardType
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.HydrationGoalBreakdown
import com.pulsetrack.core.model.PrivacyZone
import com.pulsetrack.core.model.ThemeMode
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.model.WeightLog
import com.pulsetrack.feature.dashboard.domain.PersonalRecordsSummary
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class DashboardContent(
    val profile: UserProfile = UserProfile(),
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val todayActiveCaloriesKcal: Double = 0.0,
    val dailyBmrKcal: Double = 0.0,
    val dailyTdeeKcal: Double = 0.0,
    val todaySteps: Int = 0,
    val todayDistanceMeters: Double = 0.0,
    val todayElevationGainMeters: Double = 0.0,
    val weekElevationGainMeters: Double = 0.0,
    val adaptiveStrideCm: Double = 72.5,
    val hydrationBreakdown: HydrationGoalBreakdown = HydrationGoalBreakdown(baseGoalMl = 2_310),
    val calorieBreakdown: CalorieGoalBreakdown = CalorieGoalBreakdown(
        bmrKcal = 1_575.75,
        tdeeKcal = 2_166.66,
    ),
    val recentSession: TrackingSession? = null,
    val pinnedUtilityCount: Int = 0,
    val personalRecords: PersonalRecordsSummary = PersonalRecordsSummary(),
    val insights: ImmutableList<CrossMetricInsight> = persistentListOf(),
    val cardConfigs: ImmutableList<DashboardCardConfig> = DefaultDashboardCards,
    val isCustomizeSheetOpen: Boolean = false,
) {
    val visibleCards: List<DashboardCardConfig>
        get() = cardConfigs.filter { it.visible }.sortedBy { it.sortOrder }

    val caloriesProgress: Float
        get() = if (profile.dailyActiveCalorieGoal <= 0) 0f
        else (todayActiveCaloriesKcal / profile.dailyActiveCalorieGoal.toDouble()).toFloat().coerceIn(0f, 1.5f)

    val stepsProgress: Float
        get() = if (profile.dailyStepGoal <= 0) 0f
        else (todaySteps.toFloat() / profile.dailyStepGoal.toFloat()).coerceIn(0f, 1.5f)
}

@Immutable
sealed interface DashboardAction {
    data object OpenCustomizeSheet : DashboardAction
    data object CloseCustomizeSheet : DashboardAction
    data class ToggleCardVisibility(val type: DashboardCardType, val visible: Boolean) : DashboardAction
    data class MoveCardUp(val type: DashboardCardType) : DashboardAction
    data class MoveCardDown(val type: DashboardCardType) : DashboardAction
    data object ResetCardDefaults : DashboardAction
    data object Retry : DashboardAction
}

@Immutable
enum class HealthConnectAvailabilityUi {
    AVAILABLE,
    NOT_INSTALLED,
    NOT_SUPPORTED,
}

@Immutable
data class HealthConnectUiState(
    val availability: HealthConnectAvailabilityUi = HealthConnectAvailabilityUi.NOT_SUPPORTED,
    val grantedPermissionsCount: Int = 0,
    val requiredPermissionsCount: Int = 8,
    val isSyncing: Boolean = false,
    val lastSyncSummary: String? = null,
    val lastSyncError: String? = null,
) {
    val hasAllPermissions: Boolean
        get() = availability == HealthConnectAvailabilityUi.AVAILABLE &&
            grantedPermissionsCount >= requiredPermissionsCount
}

@Immutable
data class ProfileEditorForm(
    val name: String = "Athlete",
    val ageInput: String = "28",
    val heightInput: String = "175",
    val weightInput: String = "70.0",
    val gender: Gender = Gender.UNSPECIFIED,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val dailyStepGoalInput: String = "10000",
    val dailyActiveCalorieGoalInput: String = "500",
    val validationError: String? = null,
)

@Immutable
data class ProfileSettingsContent(
    val profile: UserProfile = UserProfile(),
    val form: ProfileEditorForm = ProfileEditorForm(),
    val themeMode: ThemeMode = ThemeMode.OLED_DARK,
    val dynamicColor: Boolean = false,
    val bmrKcal: Double = 0.0,
    val tdeeKcal: Double = 0.0,
    val adaptiveStrideCm: Double = 72.5,
    val isStrideGpsCalibrated: Boolean = false,
    val baseHydrationTargetMl: Int = 2_310,
    val weightLogs: ImmutableList<WeightLog> = persistentListOf(),
    val newWeightInput: String = "",
    val newWeightNoteInput: String = "",
    val privacyZones: ImmutableList<PrivacyZone> = persistentListOf(),
    val editingPrivacyZone: PrivacyZone? = null,
    val isPrivacyZoneDialogOpen: Boolean = false,
    val exportableSessions: ImmutableList<TrackingSession> = persistentListOf(),
    val selectedExportSessionId: Long? = null,
    val isExporting: Boolean = false,
    val healthConnect: HealthConnectUiState = HealthConnectUiState(),
    val statusBannerMessage: String? = null,
)

@Immutable
sealed interface ProfileAction {
    data class UpdateName(val value: String) : ProfileAction
    data class UpdateAge(val value: String) : ProfileAction
    data class UpdateHeight(val value: String) : ProfileAction
    data class UpdateWeight(val value: String) : ProfileAction
    data class UpdateGender(val gender: Gender) : ProfileAction
    data class UpdateUnitSystem(val unitSystem: UnitSystem) : ProfileAction
    data class UpdateStepGoal(val value: String) : ProfileAction
    data class UpdateCalorieGoal(val value: String) : ProfileAction
    data object SaveProfile : ProfileAction

    data class UpdateThemeMode(val themeMode: ThemeMode) : ProfileAction
    data class ToggleDynamicColor(val enabled: Boolean) : ProfileAction

    data class UpdateNewWeightInput(val value: String) : ProfileAction
    data class UpdateNewWeightNote(val value: String) : ProfileAction
    data object LogWeightEntry : ProfileAction
    data class DeleteWeightEntry(val id: Long) : ProfileAction

    data object OpenAddPrivacyZoneDialog : ProfileAction
    data class OpenEditPrivacyZoneDialog(val zone: PrivacyZone) : ProfileAction
    data object DismissPrivacyZoneDialog : ProfileAction
    data class SavePrivacyZone(
        val id: Long,
        val label: String,
        val latitude: Double,
        val longitude: Double,
        val radiusMeters: Double,
        val isEnabled: Boolean,
    ) : ProfileAction
    data class TogglePrivacyZone(val zone: PrivacyZone, val enabled: Boolean) : ProfileAction
    data class DeletePrivacyZone(val zoneId: Long) : ProfileAction

    data class SelectExportSession(val sessionId: Long) : ProfileAction
    data object ExportSelectedSessionGpx : ProfileAction
    data object ExportAllLogsCsv : ProfileAction

    data object RefreshHealthConnect : ProfileAction
    data object SyncHealthConnectNow : ProfileAction
    data object DismissStatusBanner : ProfileAction
    data object Retry : ProfileAction
}

@Immutable
data class OnboardingUiState(
    val name: String = "Athlete",
    val ageInput: String = "28",
    val heightInput: String = "175",
    val weightInput: String = "70.0",
    val gender: Gender = Gender.UNSPECIFIED,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val previewStrideCm: Double = 72.45,
    val previewBmrKcal: Double = 1_575.75,
    val previewHydrationMl: Int = 2_310,
    val isSaving: Boolean = false,
    val validationError: String? = null,
    val isCompleted: Boolean = false,
)

@Immutable
sealed interface OnboardingAction {
    data class UpdateName(val value: String) : OnboardingAction
    data class UpdateAge(val value: String) : OnboardingAction
    data class UpdateHeight(val value: String) : OnboardingAction
    data class UpdateWeight(val value: String) : OnboardingAction
    data class UpdateGender(val gender: Gender) : OnboardingAction
    data class UpdateUnitSystem(val unitSystem: UnitSystem) : OnboardingAction
    data object CompleteOnboarding : OnboardingAction
    data object SkipOnboarding : OnboardingAction
}
