package com.pulsetrack.feature.dashboard

import androidx.compose.runtime.Composable
import com.pulsetrack.core.designsystem.component.PulseEmptyState
import kotlinx.serialization.Serializable

@Serializable
data object DashboardRoute

@Composable
fun DashboardPlaceholderScreen() {
    PulseEmptyState(
        title = "Dashboard",
        description = "Daily telemetry overview will appear here.",
    )
}
