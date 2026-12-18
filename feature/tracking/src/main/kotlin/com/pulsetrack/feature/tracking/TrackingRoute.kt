package com.pulsetrack.feature.tracking

import androidx.compose.runtime.Composable
import com.pulsetrack.core.designsystem.component.PulseEmptyState
import kotlinx.serialization.Serializable

@Serializable
data object TrackingRoute

@Composable
fun TrackingPlaceholderScreen() {
    PulseEmptyState(
        title = "Tracking",
        description = "Live GPS and barometer workout tracking will appear here.",
    )
}
