package com.pulsetrack.feature.utility

import androidx.compose.runtime.Composable
import com.pulsetrack.core.designsystem.component.PulseEmptyState
import kotlinx.serialization.Serializable

@Serializable
data object UtilityRoute

@Composable
fun UtilityPlaceholderScreen() {
    PulseEmptyState(
        title = "Utility",
        description = "Stopwatches, HIIT/chained timers, and counters will appear here.",
    )
}
