package com.pulsetrack.feature.dashboard.viewmodel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulsetrack.core.sensors.HealthConnectAvailability
import com.pulsetrack.core.sensors.HealthConnectRepository
import com.pulsetrack.feature.dashboard.model.HealthConnectAvailabilityUi
import com.pulsetrack.feature.dashboard.model.PermissionStatus
import com.pulsetrack.feature.dashboard.model.RuntimePermissionSnapshot
import com.pulsetrack.feature.dashboard.model.TUTORIAL_PAGE_COUNT
import com.pulsetrack.feature.dashboard.model.TutorialPermissionsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TutorialPermissionsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val healthConnectRepository: HealthConnectRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TutorialPermissionsUiState())
    val uiState: StateFlow<TutorialPermissionsUiState> = _uiState.asStateFlow()

    init {
        refreshPermissions()
    }

    fun selectPage(pageIndex: Int) {
        val clamped = pageIndex.coerceIn(0, TUTORIAL_PAGE_COUNT - 1)
        _uiState.update { it.copy(currentPage = clamped) }
    }

    fun dismissStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun setStatusMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun getHealthConnectPermissionContract(): ActivityResultContract<Set<String>, Set<String>> =
        healthConnectRepository.createPermissionRequestContract()

    fun getRequiredHealthConnectPermissions(): Set<String> =
        healthConnectRepository.requiredPermissions

    fun refreshPermissions() {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val locationGranted = fineGranted || coarseGranted

        val activityStatus = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            PermissionStatus.GRANTED
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) PermissionStatus.GRANTED else PermissionStatus.NOT_GRANTED
        }

        val notificationsStatus = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            PermissionStatus.GRANTED
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) PermissionStatus.GRANTED else PermissionStatus.NOT_GRANTED
        }

        _uiState.update { current ->
            current.copy(
                permissions = current.permissions.copy(
                    locationGranted = locationGranted,
                    activityRecognitionStatus = activityStatus,
                    notificationsStatus = notificationsStatus,
                ),
            )
        }

        viewModelScope.launch {
            val availability = when (runCatching { healthConnectRepository.checkAvailability() }.getOrNull()) {
                HealthConnectAvailability.Available -> HealthConnectAvailabilityUi.AVAILABLE
                HealthConnectAvailability.NotInstalled -> HealthConnectAvailabilityUi.NOT_INSTALLED
                HealthConnectAvailability.NotSupported, null -> HealthConnectAvailabilityUi.NOT_SUPPORTED
            }
            val required = healthConnectRepository.requiredPermissions
            val requiredCount = required.size.coerceAtLeast(1)
            val grantedCount = if (availability == HealthConnectAvailabilityUi.AVAILABLE) {
                healthConnectRepository.getGrantedPermissions()
                    .map { granted -> granted.count { it in required } }
                    .getOrDefault(0)
            } else {
                0
            }

            _uiState.update { current ->
                current.copy(
                    permissions = current.permissions.copy(
                        healthConnectAvailability = availability,
                        healthConnectGrantedCount = grantedCount,
                        healthConnectRequiredCount = requiredCount,
                    ),
                )
            }
        }
    }

    companion object {
        fun buildMissingRuntimePermissions(
            snapshot: RuntimePermissionSnapshot,
            sdkInt: Int = Build.VERSION.SDK_INT,
        ): Array<String> = buildList {
            if (!snapshot.locationGranted) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (sdkInt >= Build.VERSION_CODES.Q &&
                snapshot.activityRecognitionStatus != PermissionStatus.GRANTED
            ) {
                add(Manifest.permission.ACTIVITY_RECOGNITION)
            }
            if (sdkInt >= Build.VERSION_CODES.TIRAMISU &&
                snapshot.notificationsStatus != PermissionStatus.GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()

        fun buildLocationPermissions(): Array<String> = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    }
}
