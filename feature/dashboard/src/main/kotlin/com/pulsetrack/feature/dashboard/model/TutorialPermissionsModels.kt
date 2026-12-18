package com.pulsetrack.feature.dashboard.model

import androidx.compose.runtime.Immutable

const val TUTORIAL_PAGE_COUNT = 5
const val PERMISSIONS_PAGE_INDEX = 4

@Immutable
enum class PermissionStatus(val label: String) {
    GRANTED("Granted"),
    NOT_GRANTED("Not granted"),
    UNAVAILABLE("Unavailable"),
}

@Immutable
data class RuntimePermissionSnapshot(
    val locationGranted: Boolean = false,
    val activityRecognitionStatus: PermissionStatus = PermissionStatus.NOT_GRANTED,
    val notificationsStatus: PermissionStatus = PermissionStatus.NOT_GRANTED,
    val healthConnectAvailability: HealthConnectAvailabilityUi = HealthConnectAvailabilityUi.NOT_SUPPORTED,
    val healthConnectGrantedCount: Int = 0,
    val healthConnectRequiredCount: Int = 8,
) {
    val locationStatus: PermissionStatus
        get() = if (locationGranted) PermissionStatus.GRANTED else PermissionStatus.NOT_GRANTED

    val healthConnectStatus: PermissionStatus
        get() = when {
            healthConnectAvailability != HealthConnectAvailabilityUi.AVAILABLE -> PermissionStatus.UNAVAILABLE
            healthConnectGrantedCount >= healthConnectRequiredCount -> PermissionStatus.GRANTED
            else -> PermissionStatus.NOT_GRANTED
        }

    val runtimeGrantedCount: Int
        get() = listOf(
            locationStatus,
            activityRecognitionStatus,
            notificationsStatus,
        ).count { it == PermissionStatus.GRANTED }

    val allRuntimeGranted: Boolean
        get() = runtimeGrantedCount == 3
}

@Immutable
data class TutorialPermissionsUiState(
    val currentPage: Int = 0,
    val permissions: RuntimePermissionSnapshot = RuntimePermissionSnapshot(),
    val statusMessage: String? = null,
)
