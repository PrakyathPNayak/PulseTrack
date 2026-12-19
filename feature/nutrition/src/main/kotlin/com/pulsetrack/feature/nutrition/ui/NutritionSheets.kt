package com.pulsetrack.feature.nutrition.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.MealType
import com.pulsetrack.core.model.NutritionFacts
import com.pulsetrack.feature.nutrition.CustomFoodSheetState
import com.pulsetrack.feature.nutrition.EditNutritionLogState
import com.pulsetrack.feature.nutrition.FoodDetailSheetState
import com.pulsetrack.feature.nutrition.IdLookupDialogState
import com.pulsetrack.feature.nutrition.NutritionFormatters
import com.pulsetrack.feature.nutrition.NutritionSettingsSheetState
import com.pulsetrack.feature.nutrition.QuickAddSheetState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodDetailBottomSheet(
    state: FoodDetailSheetState,
    onDismiss: () -> Unit,
    onSelectServing: (Int) -> Unit,
    onQuantityTextChange: (String) -> Unit,
    onStepQuantity: (Double) -> Unit,
    onSelectMeal: (MealType) -> Unit,
    onToggleFavorite: () -> Unit,
    onConfirmLog: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PulseTheme.colors.cardSurface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        FoodDetailSheetContent(
            state = state,
            onDismiss = onDismiss,
            onSelectServing = onSelectServing,
            onQuantityTextChange = onQuantityTextChange,
            onStepQuantity = onStepQuantity,
            onSelectMeal = onSelectMeal,
            onToggleFavorite = onToggleFavorite,
            onConfirmLog = onConfirmLog,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        )
    }
}

/**
 * Stateless inner content of [FoodDetailBottomSheet] so it can be deterministically rendered
 * in Roborazzi screenshot tests as well as inside the modal sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoodDetailSheetContent(
    state: FoodDetailSheetState,
    onDismiss: () -> Unit,
    onSelectServing: (Int) -> Unit,
    onQuantityTextChange: (String) -> Unit,
    onStepQuantity: (Double) -> Unit,
    onSelectMeal: (MealType) -> Unit,
    onToggleFavorite: () -> Unit,
    onConfirmLog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scaled = state.scaledNutrition

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PulseSpacing.md)
            .padding(bottom = PulseSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FoodSourceBadge(source = state.food.source)
                    Text(
                        text = "ID ${state.food.foodId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseTheme.colors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = state.food.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!state.food.brandName.isNullOrBlank()) {
                    Text(
                        text = state.food.brandName.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = PulseTheme.colors.mutedText,
                    )
                }
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .size(48.dp)
                    .semantics {
                        contentDescription = if (state.isFavorite) "Remove favorite" else "Add favorite"
                    },
            ) {
                Icon(
                    imageVector = if (state.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                    contentDescription = null,
                    tint = if (state.isFavorite) PulseTheme.colors.utilityAmber else PulseTheme.colors.mutedText,
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close",
                    tint = PulseTheme.colors.mutedText,
                )
            }
        }

        if (state.isLoadingDetail) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = PulseTheme.colors.calories,
            )
        }

        if (!state.statusNote.isNullOrBlank()) {
            Surface(
                color = PulseTheme.colors.elevatedSurface,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, PulseTheme.colors.cardBorder),
            ) {
                Text(
                    text = state.statusNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseTheme.colors.mutedText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // Scaled Calorie & Macro Summary Card
        Surface(
            color = PulseTheme.colors.elevatedSurface,
            shape = RoundedCornerShape(PulseSpacing.cardRadius),
            border = BorderStroke(1.dp, PulseTheme.colors.cardBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(PulseSpacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = NutritionFormatters.formatKcal(scaled.caloriesKcal),
                        style = PulseTheme.metricTypography.metricDisplayMedium,
                        color = PulseTheme.colors.calories,
                    )
                    Text(
                        text = "kcal total",
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseTheme.colors.mutedText,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(PulseSpacing.md)) {
                    MacroMiniStat("Protein", NutritionFormatters.formatGrams(scaled.proteinGrams), PulseTheme.colors.hydration)
                    MacroMiniStat("Carbs", NutritionFormatters.formatGrams(scaled.carbsGrams), PulseTheme.colors.utilityAmber)
                    MacroMiniStat("Fat", NutritionFormatters.formatGrams(scaled.fatGrams), PulseTheme.colors.utilityViolet)
                }
            }
        }

        // Serving Size Selector
        Text(
            text = "Serving Size",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            state.food.servings.forEachIndexed { index, serving ->
                FilterChip(
                    selected = index == state.selectedServingIndex,
                    onClick = { onSelectServing(index) },
                    label = {
                        Text(
                            text = serving.description,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        // Quantity Stepper + Preset Chips
        Text(
            text = "Quantity",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            OutlinedButton(
                onClick = { onStepQuantity(-0.5) },
                modifier = Modifier.size(48.dp),
                contentPadding = PaddingValues(0.dp),
                border = BorderStroke(1.dp, PulseTheme.colors.cardBorder),
            ) {
                Icon(Icons.Outlined.Remove, contentDescription = "Decrease quantity")
            }
            OutlinedTextField(
                value = state.quantityText,
                onValueChange = onQuantityTextChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                label = { Text("Servings") },
                textStyle = PulseTheme.metricTypography.metricTitle,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = { onStepQuantity(0.5) },
                modifier = Modifier.size(48.dp),
                contentPadding = PaddingValues(0.dp),
                border = BorderStroke(1.dp, PulseTheme.colors.cardBorder),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Increase quantity")
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            listOf(0.5, 1.0, 1.5, 2.0).forEach { preset ->
                val label = if (preset % 1.0 == 0.0) preset.toInt().toString() else preset.toString()
                FilterChip(
                    selected = kotlin.math.abs(state.quantity - preset) < 0.01,
                    onClick = { onQuantityTextChange(label) },
                    label = { Text("${label}×") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        // Meal Selector
        Text(
            text = "Meal",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            MealType.entries.forEach { meal ->
                FilterChip(
                    selected = meal == state.mealType,
                    onClick = { onSelectMeal(meal) },
                    label = { Text(meal.displayName, maxLines = 1) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        // Allergens & Preferences chips (FatSecret v5 food_attributes)
        if (state.food.allergens.isNotEmpty() || state.food.preferences.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                state.food.allergens.forEach { allergen ->
                    AttributeChip(
                        text = "Contains $allergen",
                        color = PulseTheme.colors.calories,
                    )
                }
                state.food.preferences.forEach { pref ->
                    AttributeChip(
                        text = pref,
                        color = PulseTheme.colors.elevation,
                    )
                }
            }
        }

        // Nutrition Facts Grid (full v5 breakdown)
        NutritionFactsCard(nutrition = scaled)

        // Primary CTA
        Button(
            onClick = onConfirmLog,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PulseTheme.colors.calories,
                contentColor = Color.Black,
            ),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(
                text = "Add ${NutritionFormatters.formatKcal(scaled.caloriesKcal)} kcal to ${state.mealType.displayName}",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MacroMiniStat(
    label: String,
    value: String,
    color: Color,
) {
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = value,
            style = PulseTheme.metricTypography.metricTitle,
            color = color,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = PulseTheme.colors.mutedText,
            maxLines = 1,
        )
    }
}

@Composable
private fun AttributeChip(
    text: String,
    color: Color,
) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun NutritionFactsCard(nutrition: NutritionFacts) {
    val rows = buildList {
        add("Calories" to NutritionFormatters.formatKcalWithUnit(nutrition.caloriesKcal))
        add("Protein" to NutritionFormatters.formatGrams(nutrition.proteinGrams))
        add("Total Carbs" to NutritionFormatters.formatGrams(nutrition.carbsGrams))
        if (nutrition.fiberGrams > 0.0) add("Dietary Fiber" to NutritionFormatters.formatGrams(nutrition.fiberGrams))
        if (nutrition.sugarGrams > 0.0) add("Total Sugars" to NutritionFormatters.formatGrams(nutrition.sugarGrams))
        if (nutrition.addedSugarsGrams > 0.0) add("Added Sugars" to NutritionFormatters.formatGrams(nutrition.addedSugarsGrams))
        add("Total Fat" to NutritionFormatters.formatGrams(nutrition.fatGrams))
        if (nutrition.saturatedFatGrams > 0.0) add("Saturated Fat" to NutritionFormatters.formatGrams(nutrition.saturatedFatGrams))
        if (nutrition.monounsaturatedFatGrams > 0.0) add("Monounsaturated Fat" to NutritionFormatters.formatGrams(nutrition.monounsaturatedFatGrams))
        if (nutrition.polyunsaturatedFatGrams > 0.0) add("Polyunsaturated Fat" to NutritionFormatters.formatGrams(nutrition.polyunsaturatedFatGrams))
        if (nutrition.transFatGrams > 0.0) add("Trans Fat" to NutritionFormatters.formatGrams(nutrition.transFatGrams))
        if (nutrition.cholesterolMg > 0.0) add("Cholesterol" to NutritionFormatters.formatMilligrams(nutrition.cholesterolMg))
        if (nutrition.sodiumMg > 0.0) add("Sodium" to NutritionFormatters.formatMilligrams(nutrition.sodiumMg))
        if (nutrition.potassiumMg > 0.0) add("Potassium" to NutritionFormatters.formatMilligrams(nutrition.potassiumMg))
        if (nutrition.vitaminAMcg > 0.0) add("Vitamin A" to NutritionFormatters.formatMicrograms(nutrition.vitaminAMcg))
        if (nutrition.vitaminCMg > 0.0) add("Vitamin C" to NutritionFormatters.formatMilligrams(nutrition.vitaminCMg))
        if (nutrition.vitaminDMcg > 0.0) add("Vitamin D" to NutritionFormatters.formatMicrograms(nutrition.vitaminDMcg))
        if (nutrition.calciumMg > 0.0) add("Calcium" to NutritionFormatters.formatMilligrams(nutrition.calciumMg))
        if (nutrition.ironMg > 0.0) add("Iron" to NutritionFormatters.formatMilligrams(nutrition.ironMg))
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(PulseSpacing.cardRadius),
        border = BorderStroke(1.dp, PulseTheme.colors.cardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(PulseSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Nutrition Facts",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            HorizontalDivider(color = PulseTheme.colors.cardBorder)
            rows.forEachIndexed { index, (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (index < 3 || label == "Total Fat") {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            PulseTheme.colors.mutedText
                        },
                    )
                    Text(
                        text = value,
                        style = PulseTheme.metricTypography.metricLabel.copy(
                            fontWeight = if (index < 3 || label == "Total Fat") {
                                FontWeight.SemiBold
                            } else {
                                FontWeight.Normal
                            },
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (index < rows.lastIndex) {
                    HorizontalDivider(color = PulseTheme.colors.cardBorder.copy(alpha = 0.5f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAddBottomSheet(
    state: QuickAddSheetState,
    onUpdate: (QuickAddSheetState) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = PulseTheme.colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PulseSpacing.md)
                .padding(bottom = PulseSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            Text(
                text = "Quick Add Calories",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedTextField(
                value = state.name,
                onValueChange = { onUpdate(state.copy(name = it)) },
                label = { Text("Description (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.caloriesText,
                onValueChange = { onUpdate(state.copy(caloriesText = it)) },
                label = { Text("Calories (kcal) *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                OutlinedTextField(
                    value = state.proteinText,
                    onValueChange = { onUpdate(state.copy(proteinText = it)) },
                    label = { Text("P (g)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = state.carbsText,
                    onValueChange = { onUpdate(state.copy(carbsText = it)) },
                    label = { Text("C (g)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = state.fatText,
                    onValueChange = { onUpdate(state.copy(fatText = it)) },
                    label = { Text("F (g)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
                MealType.entries.forEach { meal ->
                    FilterChip(
                        selected = meal == state.mealType,
                        onClick = { onUpdate(state.copy(mealType = meal)) },
                        label = { Text(meal.displayName) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            state.errorMessage?.let { msg ->
                Text(text = msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = onSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PulseTheme.colors.calories,
                    contentColor = Color.Black,
                ),
            ) {
                Text("Add to ${state.mealType.displayName}")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomFoodBottomSheet(
    state: CustomFoodSheetState,
    onUpdate: (CustomFoodSheetState) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = PulseTheme.colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PulseSpacing.md)
                .padding(bottom = PulseSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            Text(
                text = "Create Custom Food",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedTextField(
                value = state.name,
                onValueChange = { onUpdate(state.copy(name = it)) },
                label = { Text("Food Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.brandName,
                onValueChange = { onUpdate(state.copy(brandName = it)) },
                label = { Text("Brand (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                OutlinedTextField(
                    value = state.servingDescription,
                    onValueChange = { onUpdate(state.copy(servingDescription = it)) },
                    label = { Text("Serving Label") },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f),
                )
                OutlinedTextField(
                    value = state.metricAmountText,
                    onValueChange = { onUpdate(state.copy(metricAmountText = it)) },
                    label = { Text("Amount (g/ml)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = state.caloriesText,
                onValueChange = { onUpdate(state.copy(caloriesText = it)) },
                label = { Text("Calories (kcal) *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                OutlinedTextField(
                    value = state.proteinText,
                    onValueChange = { onUpdate(state.copy(proteinText = it)) },
                    label = { Text("Protein (g)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = state.carbsText,
                    onValueChange = { onUpdate(state.copy(carbsText = it)) },
                    label = { Text("Carbs (g)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = state.fatText,
                    onValueChange = { onUpdate(state.copy(fatText = it)) },
                    label = { Text("Fat (g)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                OutlinedTextField(
                    value = state.fiberText,
                    onValueChange = { onUpdate(state.copy(fiberText = it)) },
                    label = { Text("Fiber (g)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = state.sugarText,
                    onValueChange = { onUpdate(state.copy(sugarText = it)) },
                    label = { Text("Sugar (g)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = state.sodiumText,
                    onValueChange = { onUpdate(state.copy(sodiumText = it)) },
                    label = { Text("Sodium (mg)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Checkbox(
                    checked = state.logImmediately,
                    onCheckedChange = { onUpdate(state.copy(logImmediately = it)) },
                )
                Text(
                    text = "Log immediately to meal",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (state.logImmediately) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
                    MealType.entries.forEach { meal ->
                        FilterChip(
                            selected = meal == state.mealType,
                            onClick = { onUpdate(state.copy(mealType = meal)) },
                            label = { Text(meal.displayName) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
            state.errorMessage?.let { msg ->
                Text(text = msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = onSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PulseTheme.colors.calories,
                    contentColor = Color.Black,
                ),
            ) {
                Text(if (state.logImmediately) "Save & Log Food" else "Save Custom Food")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditNutritionLogBottomSheet(
    state: EditNutritionLogState,
    onUpdate: (servingsText: String?, mealType: MealType?) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    val preview = state.previewNutrition
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = PulseTheme.colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PulseSpacing.md)
                .padding(bottom = PulseSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            Text(
                text = "Edit Entry",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${state.log.foodName} · ${state.log.servingDescription}",
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTheme.colors.mutedText,
            )
            OutlinedTextField(
                value = state.servingsCountText,
                onValueChange = { onUpdate(it, null) },
                label = { Text("Servings") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
                MealType.entries.forEach { meal ->
                    FilterChip(
                        selected = meal == state.mealType,
                        onClick = { onUpdate(null, meal) },
                        label = { Text(meal.displayName) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text(
                text = "Preview: ${NutritionFormatters.formatKcalWithUnit(preview.caloriesKcal)} · P ${NutritionFormatters.formatGrams(preview.proteinGrams)} · C ${NutritionFormatters.formatGrams(preview.carbsGrams)} · F ${NutritionFormatters.formatGrams(preview.fatGrams)}",
                style = PulseTheme.metricTypography.metricLabel,
                color = PulseTheme.colors.calories,
            )
            state.errorMessage?.let { msg ->
                Text(text = msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = onSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PulseTheme.colors.calories,
                    contentColor = Color.Black,
                ),
            ) {
                Text("Save Changes")
            }
        }
    }
}

@Composable
fun IdLookupDialog(
    state: IdLookupDialogState,
    onTextChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PulseTheme.colors.cardSurface,
        title = { Text("Lookup FatSecret Food ID") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
                Text(
                    text = "Queries GET /rest/food/v5?food_id={id}&format=json directly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseTheme.colors.mutedText,
                )
                OutlinedTextField(
                    value = state.foodIdText,
                    onValueChange = onTextChange,
                    label = { Text("Food ID (e.g. 33691)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Fetching from FatSecret v5...", style = MaterialTheme.typography.bodySmall)
                    }
                }
                state.errorMessage?.let { msg ->
                    Text(text = msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSubmit,
                enabled = !state.isLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PulseTheme.colors.calories,
                    contentColor = Color.Black,
                ),
            ) {
                Text("Lookup")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NutritionSettingsBottomSheet(
    state: NutritionSettingsSheetState,
    onUpdate: (NutritionSettingsSheetState) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    val macroPresets = listOf(
        Triple("Balanced", Triple(30, 40, 30), "30/40/30"),
        Triple("High Protein", Triple(40, 35, 25), "40/35/25"),
        Triple("Low Carb", Triple(35, 20, 45), "35/20/45"),
        Triple("Endurance", Triple(25, 55, 20), "25/55/20"),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = PulseTheme.colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PulseSpacing.md)
                .padding(bottom = PulseSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            Text(
                text = "Nutrition & FatSecret Settings",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text("Calorie Goal Mode", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
                CalorieGoalMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.goalMode == mode,
                        onClick = { onUpdate(state.copy(goalMode = mode)) },
                        label = {
                            Text("${mode.displayName} ${if (mode.adjustmentKcal != 0) NutritionFormatters.formatSignedKcal(mode.adjustmentKcal) else ""}".trim())
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            OutlinedTextField(
                value = state.customCalorieOverrideText,
                onValueChange = { onUpdate(state.copy(customCalorieOverrideText = it)) },
                label = { Text("Custom Daily Goal Override (optional kcal)") },
                placeholder = { Text("Leave blank to use TDEE + goal mode") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "Macro Split (${state.proteinPct}% P / ${state.carbsPct}% C / ${state.fatPct}% F)",
                style = MaterialTheme.typography.titleSmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
                macroPresets.forEach { (name, split, ratio) ->
                    val (p, c, f) = split
                    FilterChip(
                        selected = state.proteinPct == p && state.carbsPct == c && state.fatPct == f,
                        onClick = { onUpdate(state.copy(proteinPct = p, carbsPct = c, fatPct = f)) },
                        label = { Text("$name $ratio") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            HorizontalDivider(color = PulseTheme.colors.cardBorder)

            Text("FatSecret Platform API v5", style = MaterialTheme.typography.titleSmall)
            Text(
                text = buildString {
                    append("Direct mobile calls may hit FatSecret code 21 unless your current IP is allowlisted in the FatSecret developer portal. ")
                    append("Use a static-IP proxy Base URL for reliable access from mobile networks. ")
                    if (state.hasBuildConfigCredentials) {
                        append("Build-time default credentials are present and used when fields below are blank.")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = PulseTheme.colors.mutedText,
            )

            OutlinedTextField(
                value = state.fatSecretClientId,
                onValueChange = { onUpdate(state.copy(fatSecretClientId = it)) },
                label = { Text("Client ID Override") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.fatSecretClientSecret,
                onValueChange = { onUpdate(state.copy(fatSecretClientSecret = it)) },
                label = { Text("Client Secret Override") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.fatSecretProxyBaseUrl,
                onValueChange = { onUpdate(state.copy(fatSecretProxyBaseUrl = it)) },
                label = { Text("Proxy Base URL (optional)") },
                placeholder = { Text("https://your-proxy.example.com") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )

            state.errorMessage?.let { msg ->
                Text(text = msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = onSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PulseTheme.colors.calories,
                    contentColor = Color.Black,
                ),
            ) {
                Text("Save Settings")
            }
        }
    }
}
