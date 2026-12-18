package com.pulsetrack.feature.dashboard.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulsetrack.core.biometrics.BmrCalculator
import com.pulsetrack.core.biometrics.HydrationCalculator
import com.pulsetrack.core.biometrics.StrideCalculator
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.entity.WeightLogEntity
import com.pulsetrack.core.database.mapper.toEntity
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.feature.dashboard.domain.DashboardFormatters
import com.pulsetrack.feature.dashboard.model.OnboardingAction
import com.pulsetrack.feature.dashboard.model.OnboardingUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val userProfileDao: UserProfileDao,
    private val preferencesDataStore: UserPreferencesDataStore,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(recomputePreview(OnboardingUiState()))
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun onAction(action: OnboardingAction) {
        when (action) {
            is OnboardingAction.UpdateName -> updateAndRecompute {
                it.copy(name = action.value, validationError = null)
            }
            is OnboardingAction.UpdateAge -> updateAndRecompute {
                it.copy(ageInput = action.value, validationError = null)
            }
            is OnboardingAction.UpdateHeight -> updateAndRecompute {
                it.copy(heightInput = action.value, validationError = null)
            }
            is OnboardingAction.UpdateWeight -> updateAndRecompute {
                it.copy(weightInput = action.value, validationError = null)
            }
            is OnboardingAction.UpdateGender -> updateAndRecompute {
                it.copy(gender = action.gender, validationError = null)
            }
            is OnboardingAction.UpdateUnitSystem -> handleUnitSwitch(action.unitSystem)
            OnboardingAction.CompleteOnboarding -> completeOnboarding()
            OnboardingAction.SkipOnboarding -> skipWithDefaults()
        }
    }

    private fun handleUnitSwitch(newUnit: UnitSystem) {
        updateAndRecompute { current ->
            if (current.unitSystem == newUnit) {
                current
            } else {
                val heightCm = current.heightInput.trim().toDoubleOrNull()
                    ?.let { DashboardFormatters.displayHeightToCm(it, current.unitSystem) }
                    ?: 175.0
                val weightKg = current.weightInput.trim().toDoubleOrNull()
                    ?.let { DashboardFormatters.displayWeightToKg(it, current.unitSystem) }
                    ?: 70.0
                current.copy(
                    unitSystem = newUnit,
                    heightInput = formatInput(DashboardFormatters.cmToDisplayHeight(heightCm, newUnit)),
                    weightInput = formatInput(DashboardFormatters.kgToDisplayWeight(weightKg, newUnit)),
                    validationError = null,
                )
            }
        }
    }

    private fun completeOnboarding() {
        val state = _uiState.value
        if (state.isSaving) return

        val age = state.ageInput.trim().toIntOrNull()
        val heightCm = state.heightInput.trim().toDoubleOrNull()
            ?.let { DashboardFormatters.displayHeightToCm(it, state.unitSystem) }
        val weightKg = state.weightInput.trim().toDoubleOrNull()
            ?.let { DashboardFormatters.displayWeightToKg(it, state.unitSystem) }

        val error = when {
            age == null || age !in 10..120 -> "Enter a valid age (10–120)."
            heightCm == null || heightCm !in 80.0..260.0 -> "Enter a valid height."
            weightKg == null || weightKg !in 25.0..350.0 -> "Enter a valid weight."
            else -> null
        }

        if (error != null) {
            _uiState.update { it.copy(validationError = error) }
            return
        }

        val nowMs = clock.currentTimeMs()
        val profile = UserProfile(
            id = 1L,
            name = state.name.trim().ifBlank { "Athlete" },
            ageYears = age!!,
            gender = state.gender,
            heightCm = heightCm!!,
            weightKg = weightKg!!,
            unitSystem = state.unitSystem,
            updatedAtEpochMs = nowMs,
        )
        persistAndComplete(profile, nowMs)
    }

    private fun skipWithDefaults() {
        if (_uiState.value.isSaving) return
        val nowMs = clock.currentTimeMs()
        val defaultProfile = UserProfile(
            id = 1L,
            unitSystem = _uiState.value.unitSystem,
            updatedAtEpochMs = nowMs,
        )
        persistAndComplete(defaultProfile, nowMs)
    }

    private fun persistAndComplete(profile: UserProfile, nowMs: Long) {
        _uiState.update { it.copy(isSaving = true, validationError = null) }
        viewModelScope.launch {
            userProfileDao.upsertProfile(profile.toEntity())
            userProfileDao.insertWeightLog(
                WeightLogEntity(
                    weightKg = profile.weightKg,
                    recordedAtEpochMs = nowMs,
                    note = "Initial profile",
                ),
            )
            preferencesDataStore.setOnboardingCompleted(true)
            _uiState.update { it.copy(isSaving = false, isCompleted = true) }
        }
    }

    private fun updateAndRecompute(transform: (OnboardingUiState) -> OnboardingUiState) {
        _uiState.update { current -> recomputePreview(transform(current)) }
    }

    private fun recomputePreview(state: OnboardingUiState): OnboardingUiState {
        val age = state.ageInput.trim().toIntOrNull()?.takeIf { it in 10..120 } ?: 28
        val heightCm = state.heightInput.trim().toDoubleOrNull()
            ?.let { DashboardFormatters.displayHeightToCm(it, state.unitSystem) }
            ?.takeIf { it.isFinite() && it in 80.0..260.0 }
            ?: 175.0
        val weightKg = state.weightInput.trim().toDoubleOrNull()
            ?.let { DashboardFormatters.displayWeightToKg(it, state.unitSystem) }
            ?.takeIf { it.isFinite() && it in 25.0..350.0 }
            ?: 70.0

        val stride = StrideCalculator.defaultStrideCm(heightCm, state.gender)
        val bmr = BmrCalculator.calculateBmrKcal(weightKg, heightCm, age, state.gender)
        val hydration = HydrationCalculator.calculateBaseGoalMl(weightKg, state.gender)

        return state.copy(
            previewStrideCm = stride,
            previewBmrKcal = bmr,
            previewHydrationMl = hydration,
        )
    }

    private fun formatInput(value: Double): String =
        String.format(Locale.US, "%.1f", value).removeSuffix(".0")
}
