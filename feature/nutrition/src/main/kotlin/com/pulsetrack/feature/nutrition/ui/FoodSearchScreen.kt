package com.pulsetrack.feature.nutrition.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.component.PulseEmptyState
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.FoodItem
import com.pulsetrack.feature.nutrition.FoodSearchAction
import com.pulsetrack.feature.nutrition.FoodSearchContentState
import com.pulsetrack.feature.nutrition.NutritionFormatters
import com.pulsetrack.feature.nutrition.data.FatSecretApiStatus
import com.pulsetrack.feature.nutrition.data.FoodSearchFilter

@Composable
fun FoodSearchScreen(
    state: FoodSearchContentState,
    onAction: (FoodSearchAction) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PulseSpacing.xs, vertical = PulseSpacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isIdLookupMode) "Lookup by Food ID" else "Search Foods",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Adding to ${state.preferredMealType.displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseTheme.colors.mutedText,
                        maxLines = 1,
                    )
                }
                ApiStatusPill(
                    status = state.apiStatus,
                    modifier = Modifier.padding(end = PulseSpacing.xs),
                )
            }

            // Search input + ID Lookup toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PulseSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = { onAction(FoodSearchAction.UpdateQuery(it)) },
                    placeholder = {
                        Text(
                            if (state.isIdLookupMode) "e.g. 33691" else "Search foods, brands, meals...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (state.isIdLookupMode) Icons.Outlined.Tag else Icons.Outlined.Search,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(
                                onClick = { onAction(FoodSearchAction.ClearQuery) },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Outlined.Clear, contentDescription = "Clear query")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (state.isIdLookupMode) KeyboardType.Number else KeyboardType.Text,
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = { onAction(FoodSearchAction.SubmitSearchOrLookup) },
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )

                if (state.isIdLookupMode) {
                    Button(
                        onClick = { onAction(FoodSearchAction.SubmitSearchOrLookup) },
                        modifier = Modifier.heightIn(min = 52.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PulseTheme.colors.calories,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        Text("Lookup", maxLines = 1)
                    }
                }
            }

            Spacer(modifier = Modifier.height(PulseSpacing.xs))

            // Filter & ID Lookup chip row
            LazyRow(
                contentPadding = PaddingValues(horizontal = PulseSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                item(key = "id_lookup_chip", contentType = "filter_chip") {
                    FilterChip(
                        selected = state.isIdLookupMode,
                        onClick = { onAction(FoodSearchAction.ToggleIdLookupMode(!state.isIdLookupMode)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Tag,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text("ID Lookup", maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
                items(
                    items = FoodSearchFilter.entries,
                    key = { it.name },
                    contentType = { "filter_chip" },
                ) { filter ->
                    FilterChip(
                        selected = !state.isIdLookupMode && state.selectedFilter == filter,
                        onClick = { onAction(FoodSearchAction.SelectFilter(filter)) },
                        label = { Text(filter.displayName, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            if (state.isSearching) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PulseSpacing.md, vertical = 4.dp),
                    color = PulseTheme.colors.calories,
                )
            }

            // Results list
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = PulseSpacing.md,
                    vertical = PulseSpacing.xs,
                ),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                val showBanner = state.apiStatus is FatSecretApiStatus.IpNotAllowlisted ||
                    state.apiStatus is FatSecretApiStatus.InvalidCredentials ||
                    state.apiStatus is FatSecretApiStatus.RateLimited ||
                    state.apiStatus is FatSecretApiStatus.Offline
                if (showBanner) {
                    item(key = "search_api_banner", contentType = "api_banner") {
                        FatSecretStatusBanner(
                            status = state.apiStatus,
                            onCopyIp = { ip -> onAction(FoodSearchAction.IpCopied(ip)) },
                            onRetry = { onAction(FoodSearchAction.RetryApi) },
                        )
                    }
                }

                if (!state.infoMessage.isNullOrBlank()) {
                    item(key = "info_note", contentType = "info_note") {
                        Surface(
                            color = PulseTheme.colors.elevatedSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, PulseTheme.colors.cardBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.infoMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = PulseTheme.colors.mutedText,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                if (state.results.isEmpty() && !state.isSearching) {
                    item(key = "empty_results", contentType = "empty_state") {
                        PulseEmptyState(
                            title = if (state.selectedFilter == FoodSearchFilter.FAVORITES) {
                                "No favorite foods yet"
                            } else {
                                "No matching foods"
                            },
                            description = "Try a broader term, look up a FatSecret food ID (e.g. 33691), or create a custom food.",
                            icon = Icons.Outlined.Search,
                            actionLabel = "Create Custom Food",
                            onAction = { onAction(FoodSearchAction.OpenCustomFood) },
                        )
                    }
                } else {
                    items(
                        items = state.results,
                        key = { it.foodId },
                        contentType = { "food_result" },
                    ) { food ->
                        FoodSearchResultRow(
                            food = food,
                            onClick = { onAction(FoodSearchAction.SelectFood(food)) },
                            onToggleFavorite = { onAction(FoodSearchAction.ToggleFavorite(food)) },
                        )
                    }
                }

                item(key = "create_custom_footer", contentType = "custom_footer") {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        onClick = { onAction(FoodSearchAction.OpenCustomFood) },
                        color = PulseTheme.colors.cardSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, PulseTheme.colors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PulseSpacing.sm, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                tint = PulseTheme.colors.calories,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Create Custom Food",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(PulseSpacing.md))
                }
            }
        }
    }

    state.selectedFoodDetail?.let { detailState ->
        FoodDetailBottomSheet(
            state = detailState,
            onDismiss = { onAction(FoodSearchAction.DismissFoodDetail) },
            onSelectServing = { onAction(FoodSearchAction.SelectFoodDetailServing(it)) },
            onQuantityTextChange = { onAction(FoodSearchAction.UpdateFoodDetailQuantity(it)) },
            onStepQuantity = { onAction(FoodSearchAction.StepFoodDetailQuantity(it)) },
            onSelectMeal = { onAction(FoodSearchAction.SelectFoodDetailMeal(it)) },
            onToggleFavorite = { onAction(FoodSearchAction.ToggleFoodDetailFavorite) },
            onConfirmLog = { onAction(FoodSearchAction.ConfirmLogFoodDetail) },
        )
    }

    state.customFoodSheet?.let { sheet ->
        CustomFoodBottomSheet(
            state = sheet,
            onUpdate = { onAction(FoodSearchAction.UpdateCustomFood(it)) },
            onDismiss = { onAction(FoodSearchAction.DismissCustomFood) },
            onSubmit = { onAction(FoodSearchAction.SubmitCustomFood) },
        )
    }
}

@Composable
private fun FoodSearchResultRow(
    food: FoodItem,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val defaultServing = remember(food) { NutritionFormatters.defaultServingOf(food) }
    val nf = defaultServing?.nutrition

    PulseCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = PulseSpacing.sm, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FoodSourceBadge(source = food.source)
                    if (!food.brandName.isNullOrBlank()) {
                        Text(
                            text = food.brandName.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = PulseTheme.colors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = food.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (defaultServing != null && nf != null) {
                    Text(
                        text = "${defaultServing.description} · P ${NutritionFormatters.formatGrams(nf.proteinGrams, false)} · C ${NutritionFormatters.formatGrams(nf.carbsGrams, false)} · F ${NutritionFormatters.formatGrams(nf.fatGrams, false)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseTheme.colors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (nf != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = NutritionFormatters.formatKcal(nf.caloriesKcal),
                        style = PulseTheme.metricTypography.metricTitle,
                        color = PulseTheme.colors.calories,
                        maxLines = 1,
                    )
                    Text(
                        text = "kcal",
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseTheme.colors.mutedText,
                        maxLines = 1,
                    )
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .size(48.dp)
                    .semantics {
                        contentDescription = if (food.isFavorite) "Remove ${food.name} from favorites" else "Favorite ${food.name}"
                    },
            ) {
                Icon(
                    imageVector = if (food.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                    contentDescription = null,
                    tint = if (food.isFavorite) PulseTheme.colors.utilityAmber else PulseTheme.colors.mutedText,
                )
            }
        }
    }
}
