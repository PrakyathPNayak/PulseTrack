package com.pulsetrack.feature.hydration

import androidx.compose.runtime.Composable
import com.pulsetrack.core.designsystem.component.PulseEmptyState
import kotlinx.serialization.Serializable

@Serializable
data object HydrationRoute

@Composable
fun HydrationPlaceholderScreen() {
    PulseEmptyState(
        title = "Hydration",
        description = "Dynamic hydration tracking and vessel quick-log will appear here.",
    )
}
