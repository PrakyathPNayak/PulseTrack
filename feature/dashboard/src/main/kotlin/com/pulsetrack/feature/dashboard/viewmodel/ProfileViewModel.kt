package com.pulsetrack.feature.dashboard.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulsetrack.core.biometrics.BmrCalculator
import com.pulsetrack.core.biometrics.HydrationCalculator
import com.pulsetrack.core.biometrics.StrideCalculator
import com.pulsetrack.core.database.dao.HydrationDao
import com.pulsetrack.core.database.dao.PrivacyZoneDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.entity.PrivacyZoneEntity
import com.pulsetrack.core.database.entity.WeightLogEntity
import com.pulsetrack.core.database.mapper.toEntity
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.database.preferences.UserPreferences
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.PrivacyZone
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.model.WeightLog
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.core.sensors.HealthConnectAvailability
import com.pulsetrack.core.sensors.HealthConnectRepository
import com.pulsetrack.feature.dashboard.domain.DashboardFormatters
import com.pulsetrack.feature.dashboard.domain.DataExportGenerator
import com.pulsetrack.feature.dashboard.domain.DataExportSharer
import com.pulsetrack.feature.dashboard.domain.ExportShareResult
import com.pulsetrack.feature.dashboard.model.HealthConnectAvailabilityUi
import com.pulsetrack.feature.dashboard.model.HealthConnectUiState
import com.pulsetrack.feature.dashboard.model.ProfileAction
import com.pulsetrack.feature.dashboard.model.ProfileEditorForm
import com.pulsetrack.feature.dashboard.model.ProfileSettingsContent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val userProfileDao: UserProfileDao,
    private val trackingDao: TrackingDao,
    private val hydrationDao: HydrationDao,
    private val privacyZoneDao: PrivacyZoneDao,
    private val preferencesDataStore: UserPreferencesDataStore,
    private val healthConnectRepository: HealthConnectRepository,
    private val dataExportSharer: DataExportSharer,
    private val clock: Clock,
) : ViewModel() {

    private data class LocalTransientState(
        val form: ProfileEditorForm? = null,
        val formInitializedFromProfile: Boolean = false,
        val lastSyncedProfileUpdatedAt: Long = -1L,
        val newWeightInput: String = "",
        val newWeightNoteInput: String = "",
        val isPrivacyZoneDialogOpen: Boolean = false,
        val editingPrivacyZone: PrivacyZone? = null,
        val selectedExportSessionId: Long? = null,
        val isExporting: Boolean = false,
        val healthConnect: HealthConnectUiState = HealthConnectUiState(),
        val statusBannerMessage: String? = null,
    )

    private data class PersistedProfileBundle(
        val profile: UserProfile,
        val weightLogs: List<WeightLog>,
        val privacyZones: List<PrivacyZone>,
        val sessions: List<TrackingSession>,
        val hydrationLogs: List<HydrationLog>,
        val prefs: UserPreferences,
    )

    private val transientState = MutableStateFlow(LocalTransientState())
    private val retryTrigger = MutableStateFlow(0)
    private var latestBundle: PersistedProfileBundle? = null

    private val persistedFlow = combine(
        userProfileDao.observeProfile(),
        userProfileDao.observeWeightLogs(),
        privacyZoneDao.observeAllZones(),
        trackingDao.observeAllSessions(),
        hydrationDao.observeAllLogs(),
        preferencesDataStore.preferences,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val profileEntity = values[0] as com.pulsetrack.core.database.entity.UserProfileEntity?
        @Suppress("UNCHECKED_CAST")
        val weightEntities = values[1] as List<WeightLogEntity>
        @Suppress("UNCHECKED_CAST")
        val zoneEntities = values[2] as List<PrivacyZoneEntity>
        @Suppress("UNCHECKED_CAST")
        val sessionEntities = values[3] as List<com.pulsetrack.core.database.entity.TrackingSessionEntity>
        @Suppress("UNCHECKED_CAST")
        val hydrationEntities = values[4] as List<com.pulsetrack.core.database.entity.HydrationLogEntity>
        val prefs = values[5] as UserPreferences

        PersistedProfileBundle(
            profile = profileEntity?.toModel() ?: UserProfile(),
            weightLogs = weightEntities.map { it.toModel() },
            privacyZones = zoneEntities.map { it.toModel() },
            sessions = sessionEntities.map { it.toModel() },
            hydrationLogs = hydrationEntities.map { it.toModel() },
            prefs = prefs,
        )
    }

    val uiState: StateFlow<UiState<ProfileSettingsContent>> = retryTrigger
        .flatMapLatest {
            combine(persistedFlow, transientState) { bundle, local ->
                latestBundle = bundle
                val activeForm = if (!local.formInitializedFromProfile || local.form == null) {
                    profileToForm(bundle.profile)
                } else {
                    local.form
                }

                // Compute live recalculated biometrics from valid form edits (or persisted fallback)
                val livePreviewProfile = buildPreviewProfile(bundle.profile, activeForm)
                val bmr = BmrCalculator.calculateBmrKcal(livePreviewProfile)
                val tdee = BmrCalculator.calculateTdeeKcal(bmr, livePreviewProfile.activityMultiplier)
                val (strideCm, isCalibrated) = computeAdaptiveStride(livePreviewProfile, bundle.sessions)
                val baseHydrationMl = livePreviewProfile.dailyHydrationBaseOverrideMl
                    ?.coerceAtLeast(500)
                    ?: HydrationCalculator.calculateBaseGoalMl(
                        weightKg = livePreviewProfile.weightKg,
                        gender = livePreviewProfile.gender,
                    )

                val selectedSessionId = local.selectedExportSessionId
                    ?.takeIf { id -> bundle.sessions.any { it.id == id } }
                    ?: bundle.sessions.firstOrNull()?.id

                UiState.Success(
                    ProfileSettingsContent(
                        profile = bundle.profile,
                        form = activeForm,
                        themeMode = bundle.prefs.themeMode,
                        dynamicColor = bundle.prefs.dynamicColor,
                        bmrKcal = bmr,
                        tdeeKcal = tdee,
                        adaptiveStrideCm = strideCm,
                        isStrideGpsCalibrated = isCalibrated,
                        baseHydrationTargetMl = baseHydrationMl,
                        weightLogs = bundle.weightLogs.toImmutableList(),
                        newWeightInput = local.newWeightInput,
                        newWeightNoteInput = local.newWeightNoteInput,
                        privacyZones = bundle.privacyZones.toImmutableList(),
                        editingPrivacyZone = local.editingPrivacyZone,
                        isPrivacyZoneDialogOpen = local.isPrivacyZoneDialogOpen,
                        exportableSessions = bundle.sessions.take(15).toImmutableList(),
                        selectedExportSessionId = selectedSessionId,
                        isExporting = local.isExporting,
                        healthConnect = local.healthConnect,
                        statusBannerMessage = local.statusBannerMessage,
                    ),
                ) as UiState<ProfileSettingsContent>
            }.catch { throwable ->
                emit(
                    UiState.Error(
                        message = throwable.message ?: "Unable to load profile settings.",
                        retryable = true,
                    ),
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading,
        )

    init {
        refreshHealthConnectStatus()
    }

    fun getHealthConnectPermissionContract() =
        healthConnectRepository.createPermissionRequestContract()

    fun getRequiredHealthConnectPermissions(): Set<String> =
        healthConnectRepository.requiredPermissions

    fun onAction(action: ProfileAction) {
        when (action) {
            is ProfileAction.UpdateName -> updateForm { it.copy(name = action.value, validationError = null) }
            is ProfileAction.UpdateAge -> updateForm { it.copy(ageInput = action.value, validationError = null) }
            is ProfileAction.UpdateHeight -> updateForm { it.copy(heightInput = action.value, validationError = null) }
            is ProfileAction.UpdateWeight -> updateForm { it.copy(weightInput = action.value, validationError = null) }
            is ProfileAction.UpdateGender -> updateForm { it.copy(gender = action.gender, validationError = null) }
            is ProfileAction.UpdateStepGoal -> updateForm { it.copy(dailyStepGoalInput = action.value, validationError = null) }
            is ProfileAction.UpdateCalorieGoal -> updateForm { it.copy(dailyActiveCalorieGoalInput = action.value, validationError = null) }
            is ProfileAction.UpdateUnitSystem -> handleUnitSystemChange(action.unitSystem)
            ProfileAction.SaveProfile -> saveProfile()

            is ProfileAction.UpdateThemeMode -> viewModelScope.launch {
                preferencesDataStore.setThemeMode(action.themeMode)
            }
            is ProfileAction.ToggleDynamicColor -> viewModelScope.launch {
                preferencesDataStore.setDynamicColor(action.enabled)
            }

            is ProfileAction.UpdateNewWeightInput -> transientState.update {
                it.copy(newWeightInput = action.value)
            }
            is ProfileAction.UpdateNewWeightNote -> transientState.update {
                it.copy(newWeightNoteInput = action.value)
            }
            ProfileAction.LogWeightEntry -> logWeightEntry()
            is ProfileAction.DeleteWeightEntry -> viewModelScope.launch {
                userProfileDao.deleteWeightLog(action.id)
                setStatusBanner("Weight entry removed.")
            }

            ProfileAction.OpenAddPrivacyZoneDialog -> transientState.update {
                it.copy(isPrivacyZoneDialogOpen = true, editingPrivacyZone = null)
            }
            is ProfileAction.OpenEditPrivacyZoneDialog -> transientState.update {
                it.copy(isPrivacyZoneDialogOpen = true, editingPrivacyZone = action.zone)
            }
            ProfileAction.DismissPrivacyZoneDialog -> transientState.update {
                it.copy(isPrivacyZoneDialogOpen = false, editingPrivacyZone = null)
            }
            is ProfileAction.SavePrivacyZone -> savePrivacyZone(action)
            is ProfileAction.TogglePrivacyZone -> viewModelScope.launch {
                privacyZoneDao.updateZone(action.zone.copy(isEnabled = action.enabled).toEntity())
            }
            is ProfileAction.DeletePrivacyZone -> viewModelScope.launch {
                privacyZoneDao.deleteZoneById(action.zoneId)
                setStatusBanner("Privacy zone deleted.")
            }

            is ProfileAction.SelectExportSession -> transientState.update {
                it.copy(selectedExportSessionId = action.sessionId)
            }
            ProfileAction.ExportSelectedSessionGpx -> exportSelectedSessionGpx()
            ProfileAction.ExportAllLogsCsv -> exportAllLogsCsv()

            ProfileAction.RefreshHealthConnect -> refreshHealthConnectStatus()
            ProfileAction.SyncHealthConnectNow -> syncHealthConnectNow()
            ProfileAction.DismissStatusBanner -> transientState.update { it.copy(statusBannerMessage = null) }
            ProfileAction.Retry -> retryTrigger.value += 1
        }
    }

    private fun handleUnitSystemChange(newUnitSystem: UnitSystem) {
        val currentProfile = latestBundle?.profile ?: UserProfile()
        updateForm { form ->
            if (form.unitSystem == newUnitSystem) {
                form
            } else {
                val parsedHeightCm = form.heightInput.toDoubleOrNull()
                    ?.let { DashboardFormatters.displayHeightToCm(it, form.unitSystem) }
                    ?: currentProfile.heightCm
                val parsedWeightKg = form.weightInput.toDoubleOrNull()
                    ?.let { DashboardFormatters.displayWeightToKg(it, form.unitSystem) }
                    ?: currentProfile.weightKg
                form.copy(
                    unitSystem = newUnitSystem,
                    heightInput = formatNumericInput(
                        DashboardFormatters.cmToDisplayHeight(parsedHeightCm, newUnitSystem),
                    ),
                    weightInput = formatNumericInput(
                        DashboardFormatters.kgToDisplayWeight(parsedWeightKg, newUnitSystem),
                    ),
                    validationError = null,
                )
            }
        }
    }

    private fun saveProfile() {
        val bundle = latestBundle ?: return
        val form = transientState.value.form ?: profileToForm(bundle.profile)

        val age = form.ageInput.trim().toIntOrNull()
        val heightRaw = form.heightInput.trim().toDoubleOrNull()
        val weightRaw = form.weightInput.trim().toDoubleOrNull()
        val stepGoal = form.dailyStepGoalInput.trim().toIntOrNull()
        val calorieGoal = form.dailyActiveCalorieGoalInput.trim().toIntOrNull()

        val heightCm = heightRaw?.let { DashboardFormatters.displayHeightToCm(it, form.unitSystem) }
        val weightKg = weightRaw?.let { DashboardFormatters.displayWeightToKg(it, form.unitSystem) }

        val error = when {
            age == null || age !in 10..120 -> "Enter a valid age between 10 and 120."
            heightCm == null || heightCm !in 80.0..260.0 -> "Enter a valid height."
            weightKg == null || weightKg !in 25.0..350.0 -> "Enter a valid weight."
            stepGoal == null || stepGoal !in 1_000..100_000 -> "Daily step goal must be 1,000–100,000."
            calorieGoal == null || calorieGoal !in 100..10_000 -> "Active calorie goal must be 100–10,000 kcal."
            else -> null
        }

        if (error != null) {
            updateForm { it.copy(validationError = error) }
            return
        }

        val nowMs = clock.currentTimeMs()
        val updatedProfile = bundle.profile.copy(
            name = form.name.trim().ifBlank { "Athlete" },
            ageYears = age!!,
            gender = form.gender,
            heightCm = heightCm!!,
            weightKg = weightKg!!,
            dailyStepGoal = stepGoal!!,
            dailyActiveCalorieGoal = calorieGoal!!,
            unitSystem = form.unitSystem,
            updatedAtEpochMs = nowMs,
        )

        viewModelScope.launch {
            userProfileDao.upsertProfile(updatedProfile.toEntity())
            if (abs(updatedProfile.weightKg - bundle.profile.weightKg) >= 0.05) {
                userProfileDao.insertWeightLog(
                    WeightLogEntity(
                        weightKg = updatedProfile.weightKg,
                        recordedAtEpochMs = nowMs,
                        note = "Profile update",
                    ),
                )
            }
            transientState.update {
                it.copy(
                    form = profileToForm(updatedProfile),
                    formInitializedFromProfile = true,
                    statusBannerMessage = "Profile saved. Biometric goals recalculated.",
                )
            }
        }
    }

    private fun logWeightEntry() {
        val bundle = latestBundle ?: return
        val local = transientState.value
        val activeUnitSystem = local.form?.unitSystem ?: bundle.profile.unitSystem
        val parsed = local.newWeightInput.trim().toDoubleOrNull()
        val weightKg = parsed?.let { DashboardFormatters.displayWeightToKg(it, activeUnitSystem) }

        if (weightKg == null || !weightKg.isFinite() || weightKg !in 25.0..350.0) {
            setStatusBanner("Enter a valid weight (${DashboardFormatters.weightUnit(activeUnitSystem)}).")
            return
        }

        val nowMs = clock.currentTimeMs()
        val note = local.newWeightNoteInput.trim()
        val updatedProfile = bundle.profile.copy(
            weightKg = weightKg,
            unitSystem = activeUnitSystem,
            updatedAtEpochMs = nowMs,
        )

        viewModelScope.launch {
            userProfileDao.insertWeightLog(
                WeightLogEntity(
                    weightKg = weightKg,
                    recordedAtEpochMs = nowMs,
                    note = note,
                ),
            )
            // Automatically update UserProfileEntity.weightKg so calories & hydration recalculate immediately
            userProfileDao.upsertProfile(updatedProfile.toEntity())
            transientState.update { current ->
                val updatedForm = (current.form ?: profileToForm(updatedProfile)).copy(
                    weightInput = formatNumericInput(
                        DashboardFormatters.kgToDisplayWeight(weightKg, activeUnitSystem),
                    ),
                    unitSystem = activeUnitSystem,
                    validationError = null,
                )
                current.copy(
                    form = updatedForm,
                    formInitializedFromProfile = true,
                    newWeightInput = "",
                    newWeightNoteInput = "",
                    statusBannerMessage = "Logged ${DashboardFormatters.formatWeight(weightKg, activeUnitSystem)} — goals updated.",
                )
            }
        }
    }

    private fun savePrivacyZone(action: ProfileAction.SavePrivacyZone) {
        val trimmedLabel = action.label.trim()
        if (trimmedLabel.isBlank() ||
            action.latitude !in -90.0..90.0 ||
            action.longitude !in -180.0..180.0 ||
            action.radiusMeters !in 25.0..5_000.0
        ) {
            setStatusBanner("Enter valid privacy zone coordinates and radius (25–5000 m).")
            return
        }

        val nowMs = clock.currentTimeMs()
        viewModelScope.launch {
            if (action.id == 0L) {
                privacyZoneDao.insertZone(
                    PrivacyZoneEntity(
                        label = trimmedLabel,
                        centerLatitude = action.latitude,
                        centerLongitude = action.longitude,
                        radiusMeters = action.radiusMeters,
                        isEnabled = action.isEnabled,
                        createdAtEpochMs = nowMs,
                    ),
                )
                setStatusBanner("Added privacy zone \"$trimmedLabel\".")
            } else {
                val existing = latestBundle?.privacyZones?.firstOrNull { it.id == action.id }
                privacyZoneDao.updateZone(
                    PrivacyZoneEntity(
                        id = action.id,
                        label = trimmedLabel,
                        centerLatitude = action.latitude,
                        centerLongitude = action.longitude,
                        radiusMeters = action.radiusMeters,
                        isEnabled = action.isEnabled,
                        createdAtEpochMs = existing?.createdAtEpochMs ?: nowMs,
                    ),
                )
                setStatusBanner("Updated privacy zone \"$trimmedLabel\".")
            }
            transientState.update {
                it.copy(isPrivacyZoneDialogOpen = false, editingPrivacyZone = null)
            }
        }
    }

    private fun exportSelectedSessionGpx() {
        val bundle = latestBundle ?: return
        val selectedId = transientState.value.selectedExportSessionId
            ?: bundle.sessions.firstOrNull()?.id
        val session = bundle.sessions.firstOrNull { it.id == selectedId }
        if (session == null) {
            setStatusBanner("No tracked route available to export as GPX.")
            return
        }

        viewModelScope.launch {
            transientState.update { it.copy(isExporting = true) }
            try {
                val points = trackingDao.getLocationPoints(session.id).map { it.toModel() }
                val gpxResult = DataExportGenerator.generateGpx(
                    session = session,
                    points = points,
                    privacyZones = bundle.privacyZones,
                )
                val fileName = "pulsetrack_${session.activityType.name.lowercase(Locale.US)}_${session.id}.gpx"
                val shareResult = dataExportSharer.shareTextFile(
                    fileName = fileName,
                    mimeType = "application/gpx+xml",
                    content = gpxResult.xml,
                    chooserTitle = "Share GPX Route",
                    trimmedPrivacyPoints = gpxResult.trimmedPointCount,
                )
                val message = when (shareResult) {
                    is ExportShareResult.Shared -> {
                        val privacyNote = if (shareResult.trimmedPrivacyPoints > 0) {
                            " (${shareResult.trimmedPrivacyPoints} privacy-zone points trimmed)"
                        } else {
                            ""
                        }
                        "Exported ${shareResult.fileName}$privacyNote."
                    }
                    is ExportShareResult.SavedWithoutShareTarget ->
                        "Saved ${shareResult.fileName} to cache (no share app available)."
                    is ExportShareResult.Failure -> "GPX export failed: ${shareResult.message}"
                }
                transientState.update { it.copy(isExporting = false, statusBannerMessage = message) }
            } catch (e: Exception) {
                transientState.update {
                    it.copy(isExporting = false, statusBannerMessage = "GPX export failed: ${e.message}")
                }
            }
        }
    }

    private fun exportAllLogsCsv() {
        val bundle = latestBundle ?: return
        viewModelScope.launch {
            transientState.update { it.copy(isExporting = true) }
            try {
                val csv = DataExportGenerator.generateTelemetryCsv(
                    sessions = bundle.sessions,
                    hydrationLogs = bundle.hydrationLogs,
                    weightLogs = bundle.weightLogs,
                )
                val fileName = "pulsetrack_telemetry_${clock.currentTimeMs()}.csv"
                val shareResult = dataExportSharer.shareTextFile(
                    fileName = fileName,
                    mimeType = "text/csv",
                    content = csv,
                    chooserTitle = "Share Telemetry CSV",
                )
                val message = when (shareResult) {
                    is ExportShareResult.Shared -> "Exported ${shareResult.fileName} (${shareResult.byteCount} bytes)."
                    is ExportShareResult.SavedWithoutShareTarget ->
                        "Saved ${shareResult.fileName} to cache (no share app available)."
                    is ExportShareResult.Failure -> "CSV export failed: ${shareResult.message}"
                }
                transientState.update { it.copy(isExporting = false, statusBannerMessage = message) }
            } catch (e: Exception) {
                transientState.update {
                    it.copy(isExporting = false, statusBannerMessage = "CSV export failed: ${e.message}")
                }
            }
        }
    }

    private fun refreshHealthConnectStatus() {
        viewModelScope.launch {
            val availability = healthConnectRepository.checkAvailability()
            val availabilityUi = when (availability) {
                HealthConnectAvailability.Available -> HealthConnectAvailabilityUi.AVAILABLE
                HealthConnectAvailability.NotInstalled -> HealthConnectAvailabilityUi.NOT_INSTALLED
                HealthConnectAvailability.NotSupported -> HealthConnectAvailabilityUi.NOT_SUPPORTED
            }
            val grantedCount = if (availability == HealthConnectAvailability.Available) {
                healthConnectRepository.getGrantedPermissions()
                    .map { granted -> granted.intersect(healthConnectRepository.requiredPermissions).size }
                    .getOrDefault(0)
            } else {
                0
            }
            transientState.update { current ->
                current.copy(
                    healthConnect = current.healthConnect.copy(
                        availability = availabilityUi,
                        grantedPermissionsCount = grantedCount,
                        requiredPermissionsCount = healthConnectRepository.requiredPermissions.size,
                    ),
                )
            }
        }
    }

    private fun syncHealthConnectNow() {
        viewModelScope.launch {
            val availability = healthConnectRepository.checkAvailability()
            if (availability != HealthConnectAvailability.Available) {
                refreshHealthConnectStatus()
                transientState.update { current ->
                    current.copy(
                        healthConnect = current.healthConnect.copy(
                            isSyncing = false,
                            lastSyncError = "Health Connect is not available on this device.",
                        ),
                    )
                }
                return@launch
            }

            transientState.update { current ->
                current.copy(
                    healthConnect = current.healthConnect.copy(
                        isSyncing = true,
                        lastSyncError = null,
                    ),
                )
            }

            val grantedResult = healthConnectRepository.getGrantedPermissions()
            val granted = grantedResult.getOrNull().orEmpty()
            val grantedRequired = granted.intersect(healthConnectRepository.requiredPermissions).size
            if (grantedRequired == 0) {
                transientState.update { current ->
                    current.copy(
                        healthConnect = current.healthConnect.copy(
                            isSyncing = false,
                            grantedPermissionsCount = 0,
                            lastSyncError = "Grant Health Connect permissions to enable two-way sync.",
                        ),
                    )
                }
                return@launch
            }

            val stepsRead = healthConnectRepository.readTodaySteps().getOrNull()
            val caloriesRead = healthConnectRepository.readTodayActiveCalories().getOrNull()
            val hydrationRead = healthConnectRepository.readTodayHydrationMl().getOrNull()
            val latestWeightRead = healthConnectRepository.readLatestWeightKg().getOrNull()

            // Two-way write of today's local telemetry when available & permitted
            val bundle = latestBundle
            var writesSucceeded = 0
            if (bundle != null) {
                val nowMs = clock.currentTimeMs()
                val zoneId = ZoneId.systemDefault()
                val startOfTodayMs = Instant.ofEpochMilli(nowMs).atZone(zoneId)
                    .toLocalDate()
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()

                if (bundle.profile.weightKg > 0.0) {
                    if (healthConnectRepository.writeWeight(bundle.profile.weightKg, nowMs).isSuccess) {
                        writesSucceeded++
                    }
                }
                val todayHydrationMl = bundle.hydrationLogs
                    .filter { it.loggedAtEpochMs >= startOfTodayMs }
                    .sumOf { it.amountMl }
                if (todayHydrationMl > 0) {
                    if (healthConnectRepository.writeHydration(todayHydrationMl, startOfTodayMs, nowMs).isSuccess) {
                        writesSucceeded++
                    }
                }
                val todaySteps = bundle.sessions
                    .filter { it.startedAtEpochMs >= startOfTodayMs }
                    .sumOf { it.steps.toLong() }
                if (todaySteps > 0L) {
                    if (healthConnectRepository.writeSteps(todaySteps, startOfTodayMs, nowMs).isSuccess) {
                        writesSucceeded++
                    }
                }
                val todayActiveKcal = bundle.sessions
                    .filter { it.startedAtEpochMs >= startOfTodayMs }
                    .sumOf { it.activeCaloriesKcal }
                if (todayActiveKcal > 0.0) {
                    if (healthConnectRepository.writeActiveCalories(todayActiveKcal, startOfTodayMs, nowMs).isSuccess) {
                        writesSucceeded++
                    }
                }
            }

            val summaryParts = buildList {
                stepsRead?.let { add("${DashboardFormatters.formatSteps(it.toInt())} steps") }
                caloriesRead?.let { add("${it.roundToInt()} kcal") }
                hydrationRead?.let { add("$it mL") }
                latestWeightRead?.let { add(String.format(Locale.US, "%.1f kg", it)) }
            }
            val readSummary = if (summaryParts.isNotEmpty()) {
                "Read: ${summaryParts.joinToString(" · ")}"
            } else {
                "No readable records"
            }
            val syncText = "$readSummary · $writesSucceeded local syncs pushed"

            transientState.update { current ->
                current.copy(
                    healthConnect = current.healthConnect.copy(
                        availability = HealthConnectAvailabilityUi.AVAILABLE,
                        grantedPermissionsCount = grantedRequired,
                        isSyncing = false,
                        lastSyncSummary = syncText,
                        lastSyncError = null,
                    ),
                    statusBannerMessage = "Health Connect sync completed.",
                )
            }
        }
    }

    private fun updateForm(transform: (ProfileEditorForm) -> ProfileEditorForm) {
        val currentProfile = latestBundle?.profile ?: UserProfile()
        transientState.update { current ->
            val baseForm = if (current.formInitializedFromProfile && current.form != null) {
                current.form
            } else {
                profileToForm(currentProfile)
            }
            current.copy(
                form = transform(baseForm),
                formInitializedFromProfile = true,
            )
        }
    }

    private fun setStatusBanner(message: String) {
        transientState.update { it.copy(statusBannerMessage = message) }
    }

    private fun profileToForm(profile: UserProfile): ProfileEditorForm = ProfileEditorForm(
        name = profile.name,
        ageInput = profile.ageYears.toString(),
        heightInput = formatNumericInput(
            DashboardFormatters.cmToDisplayHeight(profile.heightCm, profile.unitSystem),
        ),
        weightInput = formatNumericInput(
            DashboardFormatters.kgToDisplayWeight(profile.weightKg, profile.unitSystem),
        ),
        gender = profile.gender,
        unitSystem = profile.unitSystem,
        dailyStepGoalInput = profile.dailyStepGoal.toString(),
        dailyActiveCalorieGoalInput = profile.dailyActiveCalorieGoal.toString(),
    )

    private fun buildPreviewProfile(
        persisted: UserProfile,
        form: ProfileEditorForm,
    ): UserProfile {
        val age = form.ageInput.trim().toIntOrNull()?.takeIf { it in 10..120 } ?: persisted.ageYears
        val heightCm = form.heightInput.trim().toDoubleOrNull()
            ?.let { DashboardFormatters.displayHeightToCm(it, form.unitSystem) }
            ?.takeIf { it.isFinite() && it in 80.0..260.0 }
            ?: persisted.heightCm
        val weightKg = form.weightInput.trim().toDoubleOrNull()
            ?.let { DashboardFormatters.displayWeightToKg(it, form.unitSystem) }
            ?.takeIf { it.isFinite() && it in 25.0..350.0 }
            ?: persisted.weightKg
        return persisted.copy(
            ageYears = age,
            gender = form.gender,
            heightCm = heightCm,
            weightKg = weightKg,
            unitSystem = form.unitSystem,
        )
    }

    private fun computeAdaptiveStride(
        profile: UserProfile,
        sessions: List<TrackingSession>,
    ): Pair<Double, Boolean> {
        val defaultStride = StrideCalculator.defaultStrideCm(profile.heightCm, profile.gender)
        if (defaultStride <= 0.0) return 72.5 to false
        var stride = defaultStride
        var calibrated = false
        for (session in sessions.sortedBy { it.startedAtEpochMs }) {
            val next = StrideCalculator.calibrateStrideCm(
                currentStrideCm = stride,
                gpsDistanceMeters = session.distanceMeters,
                steps = session.steps,
            )
            if (abs(next - stride) > 1e-6) {
                calibrated = true
            }
            stride = next
        }
        return stride to calibrated
    }

    private fun formatNumericInput(value: Double): String =
        String.format(Locale.US, "%.1f", value).removeSuffix(".0")
}
