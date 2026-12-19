package com.pulsetrack.feature.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsetrack.core.designsystem.theme.PulseTrackTheme
import com.pulsetrack.core.model.CalorieGoalBreakdown
import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.FoodItem
import com.pulsetrack.core.model.FoodServing
import com.pulsetrack.core.model.FoodSource
import com.pulsetrack.core.model.MacroSplit
import com.pulsetrack.core.model.MealType
import com.pulsetrack.core.model.NutritionDailySummary
import com.pulsetrack.core.model.NutritionFacts
import com.pulsetrack.core.model.NutritionLog
import com.pulsetrack.core.model.UiState
import com.pulsetrack.feature.nutrition.data.FatSecretApiStatus
import com.pulsetrack.feature.nutrition.data.FoodSearchFilter
import com.pulsetrack.feature.nutrition.data.OfflineFoodCatalog
import com.pulsetrack.feature.nutrition.ui.FoodDetailSheetContent
import com.pulsetrack.feature.nutrition.ui.FoodSearchScreen
import com.pulsetrack.feature.nutrition.ui.NutritionScreen
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class NutritionScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun screenshotPath(name: String): String {
        val outputDir = File(System.getProperty("roborazzi.output.dir") ?: "../../artifacts/screenshots")
        outputDir.mkdirs()
        return File(outputDir, name).path
    }

    private fun sampleNutritionState(
        apiStatus: FatSecretApiStatus = FatSecretApiStatus.IpNotAllowlisted(
            detectedIp = "152.57.65.186",
            message = "Invalid IP address detected: '152.57.65.186'",
        ),
    ): UiState<NutritionContentState> {
        val today = LocalDate.of(2026, 6, 15).toEpochDay()
        val zone = ZoneId.systemDefault()
        val t0 = LocalDate.ofEpochDay(today).atTime(8, 30).atZone(zone).toInstant().toEpochMilli()

        val breakfastLogs = persistentListOf(
            NutritionLog(
                id = 1L,
                foodId = "offline_oats_dry",
                foodName = "Rolled Oats & Whey Bowl",
                mealType = MealType.BREAKFAST,
                servingDescription = "1 bowl (71g dry)",
                servingsCount = 1.0,
                nutrition = NutritionFacts(
                    caloriesKcal = 310.0,
                    proteinGrams = 29.0,
                    carbsGrams = 34.0,
                    fatGrams = 5.0,
                    fiberGrams = 5.0,
                    sugarGrams = 3.0,
                    sodiumMg = 120.0,
                    potassiumMg = 320.0,
                ),
                source = FoodSource.OFFLINE_CATALOG,
                loggedAtEpochMs = t0,
            ),
            NutritionLog(
                id = 2L,
                foodId = "33691",
                foodName = "Banana",
                mealType = MealType.BREAKFAST,
                servingDescription = "1 medium (118g)",
                servingsCount = 1.0,
                nutrition = NutritionFacts(
                    caloriesKcal = 105.0,
                    proteinGrams = 1.3,
                    carbsGrams = 27.0,
                    fatGrams = 0.4,
                    fiberGrams = 3.1,
                    sugarGrams = 14.4,
                    sodiumMg = 1.0,
                    potassiumMg = 422.0,
                ),
                source = FoodSource.FATSECRET,
                loggedAtEpochMs = t0 + 300_000L,
            ),
        )
        val lunchLogs = persistentListOf(
            NutritionLog(
                id = 3L,
                foodId = "offline_chicken_breast",
                foodName = "Grilled Chicken Breast & Rice",
                mealType = MealType.LUNCH,
                servingDescription = "1 plate (320g)",
                servingsCount = 1.0,
                nutrition = NutritionFacts(
                    caloriesKcal = 560.0,
                    proteinGrams = 52.0,
                    carbsGrams = 58.0,
                    fatGrams = 9.0,
                    fiberGrams = 3.2,
                    sugarGrams = 1.5,
                    sodiumMg = 390.0,
                    potassiumMg = 480.0,
                ),
                source = FoodSource.OFFLINE_CATALOG,
                loggedAtEpochMs = t0 + 4 * 3_600_000L,
            ),
        )
        val snackLogs = persistentListOf(
            NutritionLog(
                id = 4L,
                foodId = "offline_greek_yogurt",
                foodName = "Greek Yogurt (Nonfat)",
                mealType = MealType.SNACKS,
                servingDescription = "1 cup (170g)",
                servingsCount = 1.0,
                nutrition = NutritionFacts(
                    caloriesKcal = 100.0,
                    proteinGrams = 17.3,
                    carbsGrams = 6.1,
                    fatGrams = 0.7,
                    sugarGrams = 5.4,
                    sodiumMg = 61.0,
                    potassiumMg = 240.0,
                ),
                source = FoodSource.OFFLINE_CATALOG,
                loggedAtEpochMs = t0 + 7 * 3_600_000L,
            ),
        )

        return UiState.Success(
            NutritionContentState(
                selectedEpochDay = today,
                todayEpochDay = today,
                dateLabel = "Today",
                isToday = true,
                breakdown = CalorieGoalBreakdown(
                    bmrKcal = 1720.0,
                    tdeeKcal = 2365.0,
                    goalMode = CalorieGoalMode.LOSE,
                    targetAdjustmentKcal = -500,
                    activeCaloriesBurned = 420.0,
                    consumedKcal = 1075.0,
                    proteinGoalGrams = 171.0,
                    carbsGoalGrams = 228.0,
                    fatGoalGrams = 76.0,
                    consumedProteinGrams = 99.6,
                    consumedCarbsGrams = 125.1,
                    consumedFatGrams = 15.1,
                    consumedFiberGrams = 11.3,
                    consumedSugarGrams = 24.3,
                    consumedSodiumMg = 572.0,
                    consumedPotassiumMg = 1462.0,
                ),
                macroSplit = MacroSplit(30, 40, 30),
                mealSections = persistentListOf(
                    MealSectionUiModel(MealType.BREAKFAST, breakfastLogs, 415.0, 30.3, 61.0, 5.4),
                    MealSectionUiModel(MealType.LUNCH, lunchLogs, 560.0, 52.0, 58.0, 9.0),
                    MealSectionUiModel(MealType.DINNER, persistentListOf(), 0.0, 0.0, 0.0, 0.0),
                    MealSectionUiModel(MealType.SNACKS, snackLogs, 100.0, 17.3, 6.1, 0.7),
                ),
                weeklySummaries = persistentListOf(
                    NutritionDailySummary(today - 6, 1980.0, 145.0, 200.0, 65.0, 4),
                    NutritionDailySummary(today - 5, 2410.0, 160.0, 250.0, 82.0, 5),
                    NutritionDailySummary(today - 4, 2120.0, 152.0, 215.0, 69.0, 4),
                    NutritionDailySummary(today - 3, 1890.0, 148.0, 190.0, 60.0, 4),
                    NutritionDailySummary(today - 2, 2380.0, 170.0, 240.0, 74.0, 5),
                    NutritionDailySummary(today - 1, 2050.0, 155.0, 205.0, 66.0, 4),
                    NutritionDailySummary(today, 1075.0, 99.6, 125.1, 15.1, 4),
                ),
                weeklyAverageKcal = 1986.0,
                apiStatus = apiStatus,
            ),
        )
    }

    private fun sampleSearchState(): FoodSearchContentState {
        val sampleResults = OfflineFoodCatalog.allFoods.take(6).mapIndexed { index, food ->
            if (index == 0) {
                food.copy(foodId = "33691", source = FoodSource.FATSECRET, isFavorite = true)
            } else {
                food
            }
        }
        return FoodSearchContentState(
            query = "banana",
            isIdLookupMode = false,
            selectedFilter = FoodSearchFilter.ALL,
            preferredMealType = MealType.BREAKFAST,
            isSearching = false,
            results = sampleResults.toImmutableList(),
            favoriteIds = persistentSetOf("33691"),
            apiStatus = FatSecretApiStatus.IpNotAllowlisted(
                detectedIp = "152.57.65.186",
                message = "Invalid IP address detected: '152.57.65.186'",
            ),
        )
    }

    private fun sampleFoodDetailState(): FoodDetailSheetState {
        val bananaV5 = FoodItem(
            foodId = "33691",
            name = "Banana",
            foodType = "Generic",
            source = FoodSource.FATSECRET,
            isFavorite = true,
            allergens = persistentListOf(),
            preferences = persistentListOf("Vegan", "Vegetarian", "Gluten Free"),
            servings = persistentListOf(
                FoodServing(
                    servingId = "s_med",
                    description = "1 medium (118g)",
                    metricAmount = 118.0,
                    metricUnit = "g",
                    isDefault = true,
                    nutrition = NutritionFacts(
                        caloriesKcal = 105.0,
                        proteinGrams = 1.29,
                        carbsGrams = 26.95,
                        fatGrams = 0.39,
                        saturatedFatGrams = 0.13,
                        polyunsaturatedFatGrams = 0.09,
                        monounsaturatedFatGrams = 0.04,
                        sodiumMg = 1.0,
                        potassiumMg = 422.0,
                        fiberGrams = 3.1,
                        sugarGrams = 14.4,
                        vitaminAMcg = 4.0,
                        vitaminCMg = 10.3,
                        calciumMg = 6.0,
                        ironMg = 0.3,
                    ),
                ),
                FoodServing(
                    servingId = "s_100g",
                    description = "100 g",
                    metricAmount = 100.0,
                    metricUnit = "g",
                    nutrition = NutritionFacts(
                        caloriesKcal = 89.0,
                        proteinGrams = 1.09,
                        carbsGrams = 22.84,
                        fatGrams = 0.33,
                        fiberGrams = 2.6,
                        sugarGrams = 12.2,
                        potassiumMg = 358.0,
                        vitaminCMg = 8.7,
                    ),
                ),
                FoodServing(
                    servingId = "s_lg",
                    description = "1 large (136g)",
                    metricAmount = 136.0,
                    metricUnit = "g",
                    nutrition = NutritionFacts(
                        caloriesKcal = 121.0,
                        proteinGrams = 1.48,
                        carbsGrams = 31.06,
                        fatGrams = 0.45,
                        fiberGrams = 3.5,
                        sugarGrams = 16.6,
                        potassiumMg = 487.0,
                        vitaminCMg = 11.8,
                    ),
                ),
            ),
        )
        return FoodDetailSheetState(
            food = bananaV5,
            selectedServingIndex = 0,
            quantityText = "1",
            quantity = 1.0,
            mealType = MealType.BREAKFAST,
            isFavorite = true,
            statusNote = "Loaded live from FatSecret v5 and cached offline.",
        )
    }

    @Test
    fun captureNutritionLight() {
        val state = sampleNutritionState()
        composeRule.setContent {
            PulseTrackTheme(darkTheme = false, oledDark = false) {
                NutritionScreen(uiState = state, onAction = {})
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("nutrition_light.png"))
    }

    @Test
    fun captureNutritionOledDark() {
        val state = sampleNutritionState()
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                NutritionScreen(uiState = state, onAction = {})
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("nutrition_oled_dark.png"))
    }

    @Test
    fun captureNutritionFontScale150() {
        val state = sampleNutritionState()
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.5f,
                ),
            ) {
                PulseTrackTheme(darkTheme = true, oledDark = true) {
                    NutritionScreen(uiState = state, onAction = {})
                }
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("nutrition_font_1_5x.png"))
    }

    @Test
    fun captureFoodSearchOledDark() {
        val state = sampleSearchState()
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                FoodSearchScreen(state = state, onAction = {}, onNavigateBack = {})
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("nutrition_search_oled_dark.png"))
    }

    @Test
    fun captureFoodDetailOledDark() {
        val detail = sampleFoodDetailState()
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(top = 12.dp),
                ) {
                    FoodDetailSheetContent(
                        state = detail,
                        onDismiss = {},
                        onSelectServing = {},
                        onQuantityTextChange = {},
                        onStepQuantity = {},
                        onSelectMeal = {},
                        onToggleFavorite = {},
                        onConfirmLog = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("nutrition_food_detail_oled_dark.png"))
    }
}
