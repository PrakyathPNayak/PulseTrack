package com.pulsetrack.feature.hydration

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object HydrationRoute

fun NavGraphBuilder.hydrationNavGraph(
    modifier: Modifier = Modifier,
) {
    composable<HydrationRoute> {
        HydrationRouteScreen(modifier = modifier)
    }
}

@Composable
fun HydrationRouteScreen(
    modifier: Modifier = Modifier,
    viewModel: HydrationViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val onAction: (HydrationAction) -> Unit = remember(viewModel) { viewModel::onAction }

    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.snackbarEvents.collect { event ->
            when (event) {
                is HydrationSnackbarEvent.LogDeleted -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = "Undo",
                        withDismissAction = true,
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.onAction(HydrationAction.UndoDeleteLog(event.deletedLog))
                    }
                }
                is HydrationSnackbarEvent.Info -> {
                    snackbarHostState.showSnackbar(
                        message = event.message,
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }

    HydrationScreen(
        uiState = uiState,
        onAction = onAction,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}
