package com.pulsetrack.feature.hydration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulsetrack.core.biometrics.HydrationCalculator
import com.pulsetrack.core.database.dao.HydrationDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.entity.HydrationLogEntity
import com.pulsetrack.core.database.entity.VesselPresetEntity
import com.pulsetrack.core.database.mapper.toEntity
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.model.VesselPreset
import com.pulsetrack.core.sensors.Clock
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class LocalHydrationControls(
    val overrideDrinkType: DrinkType? = null,
    val vesselEditor: VesselEditorState? = null,
    val customLogModal: CustomLogModalState? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HydrationViewModel @Inject constructor(
    private val userProfileDao: UserProfileDao,
    private val hydrationDao: HydrationDao,
    private val trackingDao: TrackingDao,
    private val preferencesRepository: HydrationPreferencesRepository,
    private val healthSync: HydrationHealthSync,
    private val reminderScheduler: HydrationReminderScheduling,
    private val clock: Clock,
) : ViewModel() {

    private val localControls = MutableStateFlow(LocalHydrationControls())
    private val retryTrigger = MutableStateFlow(0)

    private val _snackbarEvents = Channel<HydrationSnackbarEvent>(Channel.BUFFERED)
    val snackbarEvents: Flow<HydrationSnackbarEvent> = _snackbarEvents.receiveAsFlow()

    val uiState: StateFlow<UiState<HydrationContentState>> = retryTrigger
        .flatMapLatest {
            val (startOfDayMs, endOfDayMs) = HydrationFormatters.todayEpochRange(clock.currentTimeMs())
            val dataFlow = combine(
                userProfileDao.observeProfile(),
                hydrationDao.observeLogsInRange(startOfDayMs, endOfDayMs),
                hydrationDao.observeVesselPresets(),
                trackingDao.observeSessionsInRange(startOfDayMs, endOfDayMs),
                preferencesRepository.preferences,
            ) { profileEntity, logEntities, vesselEntities, sessionEntities, prefs ->
                val profile = profileEntity?.toModel() ?: UserProfile()
                val logs = logEntities.map { it.toModel() }.toImmutableList()
                val vessels = vesselEntities.map { it.toModel() }.toImmutableList()
                val activeCaloriesKcal = sessionEntities.sumOf { it.activeCaloriesKcal.coerceAtLeast(0.0) }
                val elevationGainMeters = sessionEntities.sumOf { it.elevationGainMeters.coerceAtLeast(0.0) }
                val consumedEffectiveMl = logs.sumOf { it.effectiveMl.coerceAtLeast(0) }
                val consumedRawMl = logs.sumOf { it.amountMl.coerceAtLeast(0) }

                val calculated = HydrationCalculator.calculateDynamicGoal(
                    weightKg = profile.weightKg,
                    gender = profile.gender,
                    activeKcalBurned = activeCaloriesKcal,
                    elevationGainMeters = elevationGainMeters,
                    consumedEffectiveMl = consumedEffectiveMl,
                    consumedRawMl = consumedRawMl,
                )
                val breakdown = profile.dailyHydrationBaseOverrideMl
                    ?.takeIf { it >= MIN_BASE_OVERRIDE_ML }
                    ?.let { overrideMl -> calculated.copy(baseGoalMl = overrideMl) }
                    ?: calculated

                HydrationContentState(
                    breakdown = breakdown,
                    unitSystem = profile.unitSystem,
                    activeCaloriesKcal = activeCaloriesKcal,
                    elevationGainMeters = elevationGainMeters,
                    vessels = vessels,
                    todayLogs = logs,
                    reminderEnabled = prefs.hydrationReminderEnabled,
                    reminderIntervalMinutes = prefs.hydrationReminderIntervalMinutes,
                )
            }

            combine(dataFlow, localControls) { content, controls ->
                UiState.Success(
                    content.copy(
                        overrideDrinkType = controls.overrideDrinkType,
                        vesselEditor = controls.vesselEditor,
                        customLogModal = controls.customLogModal,
                    ),
                ) as UiState<HydrationContentState>
            }.catch { throwable ->
                emit(
                    UiState.Error(
                        message = throwable.message ?: "Unable to load hydration data.",
                        retryable = true,
                    ),
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UiState.Loading,
        )

    fun onAction(action: HydrationAction) {
        when (action) {
            is HydrationAction.ToggleDrinkTypeOverride -> toggleDrinkTypeOverride(action.drinkType)
            is HydrationAction.QuickLogVessel -> quickLogVessel(action.vessel)
            is HydrationAction.DeleteLog -> deleteLog(action.log)
            is HydrationAction.UndoDeleteLog -> undoDeleteLog(action.log)
            HydrationAction.OpenAddVessel -> openAddVessel()
            is HydrationAction.OpenEditVessel -> openEditVessel(action.vessel)
            HydrationAction.DismissVesselEditor -> dismissVesselEditor()
            is HydrationAction.UpdateVesselName -> updateVesselEditor { it.copy(name = action.name, validationError = null) }
            is HydrationAction.UpdateVesselVolume -> updateVesselEditor {
                it.copy(volumeInput = action.volumeInput, validationError = null)
            }
            is HydrationAction.UpdateVesselDrinkType -> updateVesselEditor {
                it.copy(defaultDrinkType = action.drinkType)
            }
            is HydrationAction.UpdateVesselIcon -> updateVesselEditor {
                it.copy(iconKey = action.iconKey)
            }
            HydrationAction.SaveVessel -> saveVessel()
            is HydrationAction.DeleteVessel -> deleteVessel(action.vesselId)
            HydrationAction.OpenCustomLog -> openCustomLog()
            HydrationAction.DismissCustomLog -> dismissCustomLog()
            is HydrationAction.UpdateCustomVolume -> updateCustomLog {
                it.copy(volumeInput = action.volumeInput, validationError = null)
            }
            is HydrationAction.UpdateCustomDrinkType -> updateCustomLog {
                it.copy(drinkType = action.drinkType)
            }
            HydrationAction.ConfirmCustomLog -> confirmCustomLog()
            is HydrationAction.ToggleReminders -> toggleReminders(action.enabled)
            is HydrationAction.SelectReminderInterval -> selectReminderInterval(action.intervalMinutes)
            HydrationAction.Retry -> retryTrigger.update { it + 1 }
        }
    }

    /**
     * Schedules a one-shot post-exertion hydration reminder if the completed workout meets
     * high-exertion thresholds and hydration is currently behind the live target.
     */
    fun notifyWorkoutCompleted(
        activeCaloriesKcal: Double,
        elevationGainMeters: Double,
    ) {
        val current = currentSuccessState() ?: return
        if (!current.reminderEnabled) return
        if (current.breakdown.remainingMl <= 0) return
        reminderScheduler.schedulePostExertionReminder(
            workoutCaloriesKcal = activeCaloriesKcal,
            workoutElevationGainMeters = elevationGainMeters,
        )
    }

    private fun toggleDrinkTypeOverride(drinkType: DrinkType) {
        localControls.update { current ->
            val next = if (current.overrideDrinkType == drinkType) null else drinkType
            current.copy(overrideDrinkType = next)
        }
    }

    private fun quickLogVessel(vessel: VesselPreset) {
        val effectiveDrinkType = localControls.value.overrideDrinkType ?: vessel.defaultDrinkType
        logIntake(
            amountMl = vessel.volumeMl,
            drinkType = effectiveDrinkType,
            vesselName = vessel.name,
        )
    }

    private fun logIntake(
        amountMl: Int,
        drinkType: DrinkType,
        vesselName: String?,
    ) {
        if (amountMl <= 0) return
        val nowMs = clock.currentTimeMs()
        val effectiveMl = HydrationCalculator.calculateNetHydrationMl(
            volumeMl = amountMl,
            drinkType = drinkType,
        )
        viewModelScope.launch {
            hydrationDao.insertLog(
                HydrationLogEntity(
                    amountMl = amountMl,
                    effectiveMl = effectiveMl,
                    drinkType = drinkType.name,
                    vesselName = vesselName,
                    loggedAtEpochMs = nowMs,
                ),
            )
            healthSync.writeHydrationIfAuthorized(
                volumeMl = amountMl,
                loggedAtEpochMs = nowMs,
            )
        }
    }

    private fun deleteLog(log: HydrationLog) {
        val unitSystem = currentSuccessState()?.unitSystem ?: UnitSystem.METRIC
        val label = log.vesselName ?: HydrationFormatters.formatDrinkShortLabel(log.drinkType)
        val formatted = HydrationFormatters.formatVolume(log.effectiveMl, unitSystem)
        viewModelScope.launch {
            hydrationDao.deleteLog(log.id)
            _snackbarEvents.send(
                HydrationSnackbarEvent.LogDeleted(
                    deletedLog = log,
                    message = "Removed $label ($formatted net)",
                ),
            )
        }
    }

    private fun undoDeleteLog(log: HydrationLog) {
        viewModelScope.launch {
            hydrationDao.insertLog(log.toEntity())
        }
    }

    private fun openAddVessel() {
        val unitSystem = currentSuccessState()?.unitSystem ?: UnitSystem.METRIC
        val defaultVolume = HydrationFormatters.formatVolumeForInput(350, unitSystem)
        localControls.update {
            it.copy(
                vesselEditor = VesselEditorState(
                    editingVesselId = null,
                    name = "",
                    volumeInput = defaultVolume,
                    defaultDrinkType = it.overrideDrinkType ?: DrinkType.WATER,
                    iconKey = "water_drop",
                ),
            )
        }
    }

    private fun openEditVessel(vessel: VesselPreset) {
        val unitSystem = currentSuccessState()?.unitSystem ?: UnitSystem.METRIC
        localControls.update {
            it.copy(
                vesselEditor = VesselEditorState(
                    editingVesselId = vessel.id,
                    name = vessel.name,
                    volumeInput = HydrationFormatters.formatVolumeForInput(vessel.volumeMl, unitSystem),
                    defaultDrinkType = vessel.defaultDrinkType,
                    iconKey = vessel.iconKey,
                ),
            )
        }
    }

    private fun dismissVesselEditor() {
        localControls.update { it.copy(vesselEditor = null) }
    }

    private fun updateVesselEditor(transform: (VesselEditorState) -> VesselEditorState) {
        localControls.update { controls ->
            val current = controls.vesselEditor ?: return@update controls
            controls.copy(vesselEditor = transform(current))
        }
    }

    private fun saveVessel() {
        val editor = localControls.value.vesselEditor ?: return
        val unitSystem = currentSuccessState()?.unitSystem ?: UnitSystem.METRIC
        val trimmedName = editor.name.trim()
        if (trimmedName.isEmpty()) {
            updateVesselEditor { it.copy(validationError = "Enter a vessel name.") }
            return
        }

        val volumeMl = HydrationFormatters.parseUserVolumeToMl(editor.volumeInput, unitSystem)
        if (volumeMl == null || volumeMl !in MIN_VESSEL_ML..MAX_VESSEL_ML) {
            val suffix = HydrationFormatters.volumeUnitSuffix(unitSystem)
            updateVesselEditor {
                it.copy(validationError = "Enter a valid volume in $suffix.")
            }
            return
        }

        val currentVessels = currentSuccessState()?.vessels.orEmpty()
        viewModelScope.launch {
            val editingId = editor.editingVesselId
            if (editingId == null) {
                val nextSortOrder = (currentVessels.maxOfOrNull { it.sortOrder } ?: -1) + 1
                hydrationDao.insertVesselPreset(
                    VesselPresetEntity(
                        name = trimmedName,
                        volumeMl = volumeMl,
                        defaultDrinkType = editor.defaultDrinkType.name,
                        iconKey = editor.iconKey,
                        sortOrder = nextSortOrder,
                    ),
                )
            } else {
                val existingSortOrder = currentVessels.firstOrNull { it.id == editingId }?.sortOrder ?: 0
                hydrationDao.updateVesselPreset(
                    VesselPresetEntity(
                        id = editingId,
                        name = trimmedName,
                        volumeMl = volumeMl,
                        defaultDrinkType = editor.defaultDrinkType.name,
                        iconKey = editor.iconKey,
                        sortOrder = existingSortOrder,
                    ),
                )
            }
            dismissVesselEditor()
        }
    }

    private fun deleteVessel(vesselId: Long) {
        viewModelScope.launch {
            hydrationDao.deleteVesselPreset(vesselId)
            dismissVesselEditor()
        }
    }

    private fun openCustomLog() {
        val unitSystem = currentSuccessState()?.unitSystem ?: UnitSystem.METRIC
        val defaultVolume = HydrationFormatters.formatVolumeForInput(350, unitSystem)
        localControls.update {
            it.copy(
                customLogModal = CustomLogModalState(
                    volumeInput = defaultVolume,
                    drinkType = it.overrideDrinkType ?: DrinkType.WATER,
                ),
            )
        }
    }

    private fun dismissCustomLog() {
        localControls.update { it.copy(customLogModal = null) }
    }

    private fun updateCustomLog(transform: (CustomLogModalState) -> CustomLogModalState) {
        localControls.update { controls ->
            val current = controls.customLogModal ?: return@update controls
            controls.copy(customLogModal = transform(current))
        }
    }

    private fun confirmCustomLog() {
        val modal = localControls.value.customLogModal ?: return
        val unitSystem = currentSuccessState()?.unitSystem ?: UnitSystem.METRIC
        val volumeMl = HydrationFormatters.parseUserVolumeToMl(modal.volumeInput, unitSystem)
        if (volumeMl == null || volumeMl !in MIN_VESSEL_ML..MAX_VESSEL_ML) {
            val suffix = HydrationFormatters.volumeUnitSuffix(unitSystem)
            updateCustomLog { it.copy(validationError = "Enter a valid amount in $suffix.") }
            return
        }

        logIntake(
            amountMl = volumeMl,
            drinkType = modal.drinkType,
            vesselName = "Custom ${HydrationFormatters.formatDrinkShortLabel(modal.drinkType)}",
        )
        dismissCustomLog()
    }

    private fun toggleReminders(enabled: Boolean) {
        val interval = currentSuccessState()?.reminderIntervalMinutes
            ?: HydrationReminderPolicy.DEFAULT_INTERVAL_MINUTES
        viewModelScope.launch {
            preferencesRepository.setHydrationReminder(
                enabled = enabled,
                intervalMinutes = interval,
            )
            reminderScheduler.syncReminderSchedule(
                enabled = enabled,
                intervalMinutes = interval,
            )
        }
    }

    private fun selectReminderInterval(intervalMinutes: Int) {
        val enabled = currentSuccessState()?.reminderEnabled ?: true
        viewModelScope.launch {
            preferencesRepository.setHydrationReminder(
                enabled = enabled,
                intervalMinutes = intervalMinutes,
            )
            reminderScheduler.syncReminderSchedule(
                enabled = enabled,
                intervalMinutes = intervalMinutes,
            )
        }
    }

    private fun currentSuccessState(): HydrationContentState? =
        (uiState.value as? UiState.Success)?.data

    companion object {
        private const val MIN_BASE_OVERRIDE_ML: Int = 500
        private const val MIN_VESSEL_ML: Int = 10
        private const val MAX_VESSEL_ML: Int = 10_000
    }
}
