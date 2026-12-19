package com.pulsetrack.feature.tracking

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.pulsetrack.feature.tracking.model.PermissionStatus
import com.pulsetrack.feature.tracking.model.TrackingAction
import com.pulsetrack.feature.tracking.ui.SessionDetailScreen
import com.pulsetrack.feature.tracking.ui.TrackingScreen
import com.pulsetrack.feature.tracking.viewmodel.SessionDetailViewModel
import com.pulsetrack.feature.tracking.viewmodel.TrackingViewModel
import kotlinx.serialization.Serializable

@Serializable
data object TrackingRoute

@Serializable
data class SessionDetailRoute(val sessionId: Long)

fun NavGraphBuilder.trackingNavGraph(
    onNavigateToSessionDetail: (Long) -> Unit,
    onNavigateBack: () -> Unit,
) {
    composable<TrackingRoute> {
        TrackingScreenRoute(
            onNavigateToSessionDetail = onNavigateToSessionDetail,
        )
    }

    composable<SessionDetailRoute> {
        SessionDetailScreenRoute(
            onNavigateBack = onNavigateBack,
        )
    }
}

@Composable
fun TrackingScreenRoute(
    onNavigateToSessionDetail: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TrackingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val requiredPermissions = remember { requiredTrackingPermissions() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val updated = evaluatePermissionStatus(
            context = context,
            deniedAfterRequest = results.values.any { granted -> !granted },
        )
        viewModel.onAction(TrackingAction.UpdatePermissions(updated))
        if (updated.hasLocationPermission && updated.isSystemLocationEnabled) {
            if (uiState.liveMetrics.status != com.pulsetrack.core.model.TrackingStatus.IDLE) {
                viewModel.onAction(TrackingAction.RefreshLocationUpdates)
            } else {
                viewModel.onAction(TrackingAction.RefreshLocation)
            }
        }
    }

    LaunchedEffect(Unit) {
        val status = evaluatePermissionStatus(context, deniedAfterRequest = false)
        viewModel.onAction(TrackingAction.UpdatePermissions(status))
        if (status.hasLocationPermission && status.isSystemLocationEnabled) {
            viewModel.onAction(TrackingAction.RefreshLocation)
        }
    }

    LaunchedEffect(uiState.lastSavedSessionId) {
        val savedId = uiState.lastSavedSessionId
        if (savedId != null && savedId > 0L) {
            viewModel.onAction(TrackingAction.ConsumeSavedSessionNavigation)
            onNavigateToSessionDetail(savedId)
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val status = evaluatePermissionStatus(context, deniedAfterRequest = false)
                viewModel.onAction(TrackingAction.UpdatePermissions(status))
                if (status.hasLocationPermission && status.isSystemLocationEnabled) {
                    if (uiState.liveMetrics.status != com.pulsetrack.core.model.TrackingStatus.IDLE) {
                        viewModel.onAction(TrackingAction.RefreshLocationUpdates)
                    } else {
                        viewModel.onAction(TrackingAction.RefreshLocation)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    TrackingScreen(
        state = uiState,
        onAction = viewModel::onAction,
        onNavigateToSessionDetail = onNavigateToSessionDetail,
        onRequestPermissions = {
            permissionLauncher.launch(requiredPermissions)
        },
        onRequestPreciseLocation = {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        },
        onOpenLocationSettings = {
            val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        },
        onOpenAppSettings = {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        },
        modifier = modifier,
    )
}

@Composable
fun SessionDetailScreenRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SessionDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    SessionDetailScreen(
        state = uiState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        modifier = modifier,
    )
}

internal fun requiredTrackingPermissions(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        add(Manifest.permission.ACTIVITY_RECOGNITION)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
}.toTypedArray()

internal fun evaluatePermissionStatus(
    context: Context,
    deniedAfterRequest: Boolean,
): PermissionStatus {
    val hasFine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val hasCoarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val hasActivity = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACTIVITY_RECOGNITION,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    val hasNotification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    val isSystemLocationEnabled = locationManager != null && runCatching {
        LocationManagerCompat.isLocationEnabled(locationManager)
    }.getOrDefault(false)
    val hasLocation = hasFine || hasCoarse
    return PermissionStatus(
        hasLocationPermission = hasLocation,
        hasFineLocationPermission = hasFine,
        isSystemLocationEnabled = isSystemLocationEnabled,
        hasActivityRecognitionPermission = hasActivity,
        hasNotificationPermission = hasNotification,
        isPermanentlyDenied = deniedAfterRequest && (!hasLocation || !hasActivity),
    )
}
