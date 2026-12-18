package com.pulsetrack.feature.dashboard

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.pulsetrack.core.designsystem.component.PulseEmptyState
import com.pulsetrack.feature.dashboard.model.ProfileAction
import com.pulsetrack.feature.dashboard.ui.DashboardScreen
import com.pulsetrack.feature.dashboard.ui.OnboardingScreen
import com.pulsetrack.feature.dashboard.ui.ProfileSettingsScreen
import com.pulsetrack.feature.dashboard.viewmodel.DashboardViewModel
import com.pulsetrack.feature.dashboard.viewmodel.OnboardingViewModel
import com.pulsetrack.feature.dashboard.viewmodel.ProfileViewModel
import kotlinx.serialization.Serializable

@Serializable
data object DashboardRoute

@Serializable
data object ProfileSettingsRoute

@Serializable
data object OnboardingRoute

fun NavGraphBuilder.dashboardNavGraph(
    onNavigateToTracking: () -> Unit,
    onNavigateToHydration: () -> Unit,
    onNavigateToUtility: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateBack: () -> Unit,
    onOnboardingFinished: () -> Unit = onNavigateBack,
) {
    composable<DashboardRoute> {
        DashboardScreenRoute(
            onNavigateToTracking = onNavigateToTracking,
            onNavigateToHydration = onNavigateToHydration,
            onNavigateToUtility = onNavigateToUtility,
            onNavigateToProfile = onNavigateToProfile,
        )
    }

    composable<ProfileSettingsRoute> {
        ProfileSettingsScreenRoute(
            onNavigateBack = onNavigateBack,
        )
    }

    composable<OnboardingRoute> {
        OnboardingScreenRoute(
            onFinished = onOnboardingFinished,
        )
    }
}

@Composable
fun DashboardScreenRoute(
    onNavigateToTracking: () -> Unit,
    onNavigateToHydration: () -> Unit,
    onNavigateToUtility: () -> Unit,
    onNavigateToProfile: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    DashboardScreen(
        state = uiState,
        onAction = viewModel::onAction,
        onNavigateToTracking = onNavigateToTracking,
        onNavigateToHydration = onNavigateToHydration,
        onNavigateToUtility = onNavigateToUtility,
        onNavigateToProfile = onNavigateToProfile,
        modifier = modifier,
    )
}

@Composable
fun ProfileSettingsScreenRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionContract = remember(viewModel) {
        viewModel.getHealthConnectPermissionContract()
    }
    val requiredPermissions = remember(viewModel) {
        viewModel.getRequiredHealthConnectPermissions()
    }
    val healthConnectPermissionLauncher = rememberLauncherForActivityResult(
        contract = permissionContract,
    ) {
        viewModel.onAction(ProfileAction.RefreshHealthConnect)
    }

    ProfileSettingsScreen(
        state = uiState,
        onAction = viewModel::onAction,
        onRequestHealthConnectPermissions = {
            runCatching { healthConnectPermissionLauncher.launch(requiredPermissions) }
                .onFailure { viewModel.onAction(ProfileAction.RefreshHealthConnect) }
        },
        onNavigateBack = onNavigateBack,
        modifier = modifier,
    )
}

@Composable
fun OnboardingScreenRoute(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isCompleted) {
        if (uiState.isCompleted) {
            onFinished()
        }
    }

    OnboardingScreen(
        state = uiState,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}

@Deprecated("Use dashboardNavGraph / DashboardScreenRoute when wiring :app navigation.")
@Composable
fun DashboardPlaceholderScreen() {
    PulseEmptyState(
        title = "Dashboard",
        description = "Daily telemetry overview will appear here.",
    )
}
