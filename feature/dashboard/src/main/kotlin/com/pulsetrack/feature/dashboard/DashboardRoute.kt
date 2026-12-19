package com.pulsetrack.feature.dashboard

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.pulsetrack.feature.dashboard.ui.TutorialPermissionsScreen
import com.pulsetrack.feature.dashboard.viewmodel.DashboardViewModel
import com.pulsetrack.feature.dashboard.viewmodel.OnboardingViewModel
import com.pulsetrack.feature.dashboard.viewmodel.ProfileViewModel
import com.pulsetrack.feature.dashboard.viewmodel.TutorialPermissionsViewModel
import kotlinx.serialization.Serializable

@Serializable
data object DashboardRoute

@Serializable
data object ProfileSettingsRoute

@Serializable
data object OnboardingRoute

@Serializable
data object TutorialPermissionsRoute

fun NavGraphBuilder.dashboardNavGraph(
    onNavigateToTracking: () -> Unit,
    onNavigateToHydration: () -> Unit,
    onNavigateToUtility: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToNutrition: () -> Unit = {},
    onOnboardingFinished: () -> Unit = onNavigateBack,
    onOpenTutorial: () -> Unit = {},
    onTutorialFinished: () -> Unit = onNavigateBack,
) {
    composable<DashboardRoute> {
        DashboardScreenRoute(
            onNavigateToTracking = onNavigateToTracking,
            onNavigateToHydration = onNavigateToHydration,
            onNavigateToNutrition = onNavigateToNutrition,
            onNavigateToUtility = onNavigateToUtility,
            onNavigateToProfile = onNavigateToProfile,
        )
    }

    composable<ProfileSettingsRoute> {
        ProfileSettingsScreenRoute(
            onNavigateBack = onNavigateBack,
            onOpenTutorial = onOpenTutorial,
        )
    }

    composable<OnboardingRoute> {
        OnboardingScreenRoute(
            onFinished = onOnboardingFinished,
        )
    }

    composable<TutorialPermissionsRoute> {
        TutorialPermissionsScreenRoute(
            onFinished = onTutorialFinished,
            onNavigateBack = null,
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
    onNavigateToNutrition: () -> Unit = {},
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
        onNavigateToNutrition = onNavigateToNutrition,
        modifier = modifier,
    )
}

@Composable
fun ProfileSettingsScreenRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenTutorial: () -> Unit = {},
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
        onOpenTutorial = onOpenTutorial,
        modifier = modifier,
    )
}

@Composable
fun TutorialPermissionsScreenRoute(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
    viewModel: TutorialPermissionsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val multiplePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        viewModel.refreshPermissions()
        val deniedCount = results.values.count { !it }
        if (deniedCount > 0) {
            viewModel.setStatusMessage(
                "Some permissions were skipped. You can enable them anytime in Settings.",
            )
        } else if (results.isNotEmpty()) {
            viewModel.setStatusMessage("Permissions updated.")
        }
    }

    val singlePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshPermissions()
        if (!granted) {
            viewModel.setStatusMessage(
                "Permission skipped. You can enable it anytime in Settings.",
            )
        }
    }

    val healthConnectContract = remember(viewModel) {
        viewModel.getHealthConnectPermissionContract()
    }
    val healthConnectPermissions = remember(viewModel) {
        viewModel.getRequiredHealthConnectPermissions()
    }
    val healthConnectLauncher = rememberLauncherForActivityResult(
        contract = healthConnectContract,
    ) {
        viewModel.refreshPermissions()
    }

    TutorialPermissionsScreen(
        state = uiState,
        onSelectPage = viewModel::selectPage,
        onRequestLocation = {
            multiplePermissionsLauncher.launch(TutorialPermissionsViewModel.buildLocationPermissions())
        },
        onRequestActivityRecognition = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                singlePermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            } else {
                viewModel.refreshPermissions()
            }
        },
        onRequestNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                singlePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.refreshPermissions()
            }
        },
        onRequestHealthConnect = {
            runCatching { healthConnectLauncher.launch(healthConnectPermissions) }
                .onFailure {
                    viewModel.refreshPermissions()
                    viewModel.setStatusMessage("Health Connect is unavailable on this device.")
                }
        },
        onRequestAllRuntime = {
            val missing = TutorialPermissionsViewModel.buildMissingRuntimePermissions(uiState.permissions)
            if (missing.isNotEmpty()) {
                multiplePermissionsLauncher.launch(missing)
            } else {
                viewModel.refreshPermissions()
            }
        },
        onDismissStatusMessage = viewModel::dismissStatusMessage,
        onSkipOrFinish = onFinished,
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
