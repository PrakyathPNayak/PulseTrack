package com.pulsetrack.feature.nutrition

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
import com.pulsetrack.core.model.MealType
import com.pulsetrack.feature.nutrition.ui.FoodSearchScreen
import com.pulsetrack.feature.nutrition.ui.NutritionScreen
import kotlinx.serialization.Serializable

@Serializable
data object NutritionRoute

@Serializable
data class FoodSearchRoute(val mealType: String? = null)

fun NavGraphBuilder.nutritionNavGraph(
    onNavigateToSearch: (MealType?) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    composable<NutritionRoute> {
        NutritionRouteScreen(
            onNavigateToSearch = onNavigateToSearch,
            modifier = modifier,
        )
    }
    composable<FoodSearchRoute> {
        FoodSearchRouteScreen(
            onNavigateBack = onNavigateBack,
            modifier = modifier,
        )
    }
}

@Composable
fun NutritionRouteScreen(
    onNavigateToSearch: (MealType?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NutritionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val onAction: (NutritionAction) -> Unit = remember(viewModel, onNavigateToSearch) {
        { action ->
            if (action is NutritionAction.OpenSearch) {
                onNavigateToSearch(action.mealType)
            } else {
                viewModel.onAction(action)
            }
        }
    }

    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.snackbarEvents.collect { event ->
            when (event) {
                is NutritionSnackbarEvent.LogDeleted -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = "Undo",
                        withDismissAction = true,
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.onAction(NutritionAction.UndoDeleteLog(event.deletedLog))
                    }
                }
                is NutritionSnackbarEvent.Info -> {
                    snackbarHostState.showSnackbar(
                        message = event.message,
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }

    NutritionScreen(
        uiState = uiState,
        onAction = onAction,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

@Composable
fun FoodSearchRouteScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FoodSearchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val onAction: (FoodSearchAction) -> Unit = remember(viewModel) { viewModel::onAction }

    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.snackbarEvents.collect { event ->
            when (event) {
                is NutritionSnackbarEvent.Info -> {
                    snackbarHostState.showSnackbar(
                        message = event.message,
                        duration = SnackbarDuration.Short,
                    )
                }
                is NutritionSnackbarEvent.LogDeleted -> Unit
            }
        }
    }

    FoodSearchScreen(
        state = uiState,
        onAction = onAction,
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}
