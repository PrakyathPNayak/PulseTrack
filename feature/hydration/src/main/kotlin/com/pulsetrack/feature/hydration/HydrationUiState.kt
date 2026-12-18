package com.pulsetrack.feature.hydration

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.HydrationGoalBreakdown
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.VesselPreset
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class HydrationContentState(
    val breakdown: HydrationGoalBreakdown,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val activeCaloriesKcal: Double = 0.0,
    val elevationGainMeters: Double = 0.0,
    /**
     * Optional drink-type override for one-tap vessel logging.
     * When `null`, each vessel uses its own [VesselPreset.defaultDrinkType].
     */
    val overrideDrinkType: DrinkType? = null,
    val vessels: ImmutableList<VesselPreset> = persistentListOf(),
    val todayLogs: ImmutableList<HydrationLog> = persistentListOf(),
    val reminderEnabled: Boolean = true,
    val reminderIntervalMinutes: Int = HydrationReminderPolicy.DEFAULT_INTERVAL_MINUTES,
    val vesselEditor: VesselEditorState? = null,
    val customLogModal: CustomLogModalState? = null,
)

@Immutable
data class VesselEditorState(
    val editingVesselId: Long? = null,
    val name: String = "",
    val volumeInput: String = "",
    val defaultDrinkType: DrinkType = DrinkType.WATER,
    val iconKey: String = "water_drop",
    val validationError: String? = null,
) {
    val isEditing: Boolean
        get() = editingVesselId != null
}

@Immutable
data class CustomLogModalState(
    val volumeInput: String = "350",
    val drinkType: DrinkType = DrinkType.WATER,
    val validationError: String? = null,
)

@Immutable
sealed interface HydrationSnackbarEvent {
    @Immutable
    data class LogDeleted(
        val deletedLog: HydrationLog,
        val message: String,
    ) : HydrationSnackbarEvent

    @Immutable
    data class Info(val message: String) : HydrationSnackbarEvent
}

@Immutable
sealed interface HydrationAction {
    data class ToggleDrinkTypeOverride(val drinkType: DrinkType) : HydrationAction
    data class QuickLogVessel(val vessel: VesselPreset) : HydrationAction
    data class DeleteLog(val log: HydrationLog) : HydrationAction
    data class UndoDeleteLog(val log: HydrationLog) : HydrationAction
    data object OpenAddVessel : HydrationAction
    data class OpenEditVessel(val vessel: VesselPreset) : HydrationAction
    data object DismissVesselEditor : HydrationAction
    data class UpdateVesselName(val name: String) : HydrationAction
    data class UpdateVesselVolume(val volumeInput: String) : HydrationAction
    data class UpdateVesselDrinkType(val drinkType: DrinkType) : HydrationAction
    data class UpdateVesselIcon(val iconKey: String) : HydrationAction
    data object SaveVessel : HydrationAction
    data class DeleteVessel(val vesselId: Long) : HydrationAction
    data object OpenCustomLog : HydrationAction
    data object DismissCustomLog : HydrationAction
    data class UpdateCustomVolume(val volumeInput: String) : HydrationAction
    data class UpdateCustomDrinkType(val drinkType: DrinkType) : HydrationAction
    data object ConfirmCustomLog : HydrationAction
    data class ToggleReminders(val enabled: Boolean) : HydrationAction
    data class SelectReminderInterval(val intervalMinutes: Int) : HydrationAction
    data object Retry : HydrationAction
}
