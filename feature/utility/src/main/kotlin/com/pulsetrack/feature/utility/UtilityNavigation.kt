package com.pulsetrack.feature.utility

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.pulsetrack.feature.utility.ui.UtilityStudioRouteScreen
import kotlinx.serialization.Serializable

/**
 * Navigation Compose 2.8+ type-safe route for the Utility Studio feature.
 */
@Serializable
data object UtilityStudioRoute

fun NavGraphBuilder.utilityNavGraph() {
    composable<UtilityStudioRoute> {
        UtilityStudioRouteScreen()
    }
}
