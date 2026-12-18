package com.pulsetrack.feature.dashboard

import android.Manifest
import android.os.Build
import com.pulsetrack.feature.dashboard.model.HealthConnectAvailabilityUi
import com.pulsetrack.feature.dashboard.model.PermissionStatus
import com.pulsetrack.feature.dashboard.model.RuntimePermissionSnapshot
import com.pulsetrack.feature.dashboard.viewmodel.TutorialPermissionsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorialPermissionsTest {

    @Test
    fun runtimePermissionSnapshotComputesStatusesAndCounts() {
        val noneGranted = RuntimePermissionSnapshot()
        assertEquals(PermissionStatus.NOT_GRANTED, noneGranted.locationStatus)
        assertEquals(PermissionStatus.UNAVAILABLE, noneGranted.healthConnectStatus)
        assertEquals(0, noneGranted.runtimeGrantedCount)
        assertFalse(noneGranted.allRuntimeGranted)

        val allGranted = RuntimePermissionSnapshot(
            locationGranted = true,
            activityRecognitionStatus = PermissionStatus.GRANTED,
            notificationsStatus = PermissionStatus.GRANTED,
            healthConnectAvailability = HealthConnectAvailabilityUi.AVAILABLE,
            healthConnectGrantedCount = 8,
            healthConnectRequiredCount = 8,
        )
        assertEquals(PermissionStatus.GRANTED, allGranted.locationStatus)
        assertEquals(PermissionStatus.GRANTED, allGranted.healthConnectStatus)
        assertEquals(3, allGranted.runtimeGrantedCount)
        assertTrue(allGranted.allRuntimeGranted)
    }

    @Test
    fun buildMissingRuntimePermissionsRespectsSdkVersion() {
        val missing = RuntimePermissionSnapshot()

        val api34 = TutorialPermissionsViewModel.buildMissingRuntimePermissions(
            snapshot = missing,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
        ).toSet()
        assertTrue(Manifest.permission.ACCESS_FINE_LOCATION in api34)
        assertTrue(Manifest.permission.ACCESS_COARSE_LOCATION in api34)
        assertTrue(Manifest.permission.ACTIVITY_RECOGNITION in api34)
        assertTrue(Manifest.permission.POST_NOTIFICATIONS in api34)

        val api28 = TutorialPermissionsViewModel.buildMissingRuntimePermissions(
            snapshot = missing,
            sdkInt = Build.VERSION_CODES.P,
        ).toSet()
        assertTrue(Manifest.permission.ACCESS_FINE_LOCATION in api28)
        assertTrue(Manifest.permission.ACCESS_COARSE_LOCATION in api28)
        assertFalse(Manifest.permission.ACTIVITY_RECOGNITION in api28)
        assertFalse(Manifest.permission.POST_NOTIFICATIONS in api28)
    }
}
