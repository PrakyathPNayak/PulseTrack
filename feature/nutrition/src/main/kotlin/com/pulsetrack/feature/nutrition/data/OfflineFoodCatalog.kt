package com.pulsetrack.feature.nutrition.data

import com.pulsetrack.core.model.FoodItem
import com.pulsetrack.core.model.FoodServing
import com.pulsetrack.core.model.FoodSource
import com.pulsetrack.core.model.NutritionFacts
import kotlinx.collections.immutable.persistentListOf

/**
 * Curated offline-first catalog of 60 whole foods, gym staples, and global/Indian everyday foods.
 * All entries are tagged [FoodSource.OFFLINE_CATALOG] so their provenance stays explicit.
 */
object OfflineFoodCatalog {

    val allFoods: List<FoodItem> by lazy { buildCatalog() }

    fun search(query: String, limit: Int = 60): List<FoodItem> {
        val clean = query.trim().lowercase()
        if (clean.isEmpty()) return allFoods.take(limit)
        val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }

        return allFoods
            .mapNotNull { food ->
                val name = food.name.lowercase()
                val brand = food.brandName?.lowercase().orEmpty()
                val type = food.foodType.lowercase()
                val haystack = "$name $brand $type"
                if (!tokens.all { haystack.contains(it) }) return@mapNotNull null
                val score = when {
                    name == clean -> 0
                    name.startsWith(clean) -> 1
                    name.split(" ", "(", "-", "/").any { it.startsWith(clean) } -> 2
                    name.contains(clean) -> 3
                    else -> 4
                }
                score to food
            }
            .sortedWith(compareBy<Pair<Int, FoodItem>> { it.first }.thenBy { it.second.name })
            .map { it.second }
            .take(limit)
    }

    fun findById(foodId: String): FoodItem? = allFoods.firstOrNull { it.foodId == foodId }

    private fun food(
        id: String,
        name: String,
        category: String = "Generic",
        servings: List<FoodServing>,
        allergens: List<String> = emptyList(),
        preferences: List<String> = emptyList(),
    ): FoodItem = FoodItem(
        foodId = "offline_$id",
        name = name,
        foodType = category,
        source = FoodSource.OFFLINE_CATALOG,
        servings = persistentListOf<FoodServing>().addAll(servings),
        allergens = persistentListOf<String>().addAll(allergens),
        preferences = persistentListOf<String>().addAll(preferences),
    )

    private fun serving(
        id: String,
        description: String,
        metricAmount: Double?,
        metricUnit: String?,
        kcal: Double,
        protein: Double,
        carbs: Double,
        fat: Double,
        satFat: Double = 0.0,
        fiber: Double = 0.0,
        sugar: Double = 0.0,
        sodium: Double = 0.0,
        potassium: Double = 0.0,
        cholesterol: Double = 0.0,
        calcium: Double = 0.0,
        iron: Double = 0.0,
        vitC: Double = 0.0,
        vitA: Double = 0.0,
        vitD: Double = 0.0,
        isDefault: Boolean = false,
        units: Double = 1.0,
        unitLabel: String = description,
    ): FoodServing = FoodServing(
        servingId = id,
        description = description,
        metricAmount = metricAmount,
        metricUnit = metricUnit,
        numberOfUnits = units,
        measurementDescription = unitLabel,
        isDefault = isDefault,
        nutrition = NutritionFacts(
            caloriesKcal = kcal,
            proteinGrams = protein,
            carbsGrams = carbs,
            fatGrams = fat,
            saturatedFatGrams = satFat,
            fiberGrams = fiber,
            sugarGrams = sugar,
            sodiumMg = sodium,
            potassiumMg = potassium,
            cholesterolMg = cholesterol,
            calciumMg = calcium,
            ironMg = iron,
            vitaminCMg = vitC,
            vitaminAMcg = vitA,
            vitaminDMcg = vitD,
        ),
    )

    private fun per100gScaled(
        idPrefix: String,
        base100g: NutritionFacts,
        defaultLabel: String,
        defaultGrams: Double,
        altLabel: String,
        altGrams: Double,
    ): List<FoodServing> = listOf(
        FoodServing(
            servingId = "${idPrefix}_def",
            description = defaultLabel,
            metricAmount = defaultGrams,
            metricUnit = "g",
            numberOfUnits = 1.0,
            measurementDescription = defaultLabel,
            nutrition = base100g.scale(defaultGrams / 100.0),
            isDefault = true,
        ),
        FoodServing(
            servingId = "${idPrefix}_100g",
            description = "100 g",
            metricAmount = 100.0,
            metricUnit = "g",
            numberOfUnits = 100.0,
            measurementDescription = "g",
            nutrition = base100g,
            isDefault = false,
        ),
        FoodServing(
            servingId = "${idPrefix}_alt",
            description = altLabel,
            metricAmount = altGrams,
            metricUnit = "g",
            numberOfUnits = 1.0,
            measurementDescription = altLabel,
            nutrition = base100g.scale(altGrams / 100.0),
            isDefault = false,
        ),
    )

    private fun nf(
        kcal: Double,
        p: Double,
        c: Double,
        f: Double,
        satFat: Double = 0.0,
        fiber: Double = 0.0,
        sugar: Double = 0.0,
        sodium: Double = 0.0,
        potassium: Double = 0.0,
        chol: Double = 0.0,
        calc: Double = 0.0,
        iron: Double = 0.0,
        vitC: Double = 0.0,
        vitA: Double = 0.0,
        vitD: Double = 0.0,
    ) = NutritionFacts(
        caloriesKcal = kcal,
        proteinGrams = p,
        carbsGrams = c,
        fatGrams = f,
        saturatedFatGrams = satFat,
        fiberGrams = fiber,
        sugarGrams = sugar,
        sodiumMg = sodium,
        potassiumMg = potassium,
        cholesterolMg = chol,
        calciumMg = calc,
        ironMg = iron,
        vitaminCMg = vitC,
        vitaminAMcg = vitA,
        vitaminDMcg = vitD,
    )

    private fun buildCatalog(): List<FoodItem> = listOf(
        // Fruits (1-7)
        food(
            id = "banana",
            name = "Banana",
            servings = per100gScaled(
                "banana",
                nf(89.0, 1.1, 22.8, 0.3, satFat = 0.1, fiber = 2.6, sugar = 12.2, sodium = 1.0, potassium = 358.0, calc = 5.0, iron = 0.3, vitC = 8.7),
                "1 medium (118g)",
                118.0,
                "1 large (136g)",
                136.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "apple",
            name = "Apple (with skin)",
            servings = per100gScaled(
                "apple",
                nf(52.0, 0.3, 13.8, 0.2, fiber = 2.4, sugar = 10.4, sodium = 1.0, potassium = 107.0, calc = 6.0, iron = 0.1, vitC = 4.6),
                "1 medium (182g)",
                182.0,
                "1 cup sliced (109g)",
                109.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "orange",
            name = "Orange",
            servings = per100gScaled(
                "orange",
                nf(47.0, 0.9, 11.8, 0.1, fiber = 2.4, sugar = 9.4, potassium = 181.0, calc = 40.0, iron = 0.1, vitC = 53.2),
                "1 medium (131g)",
                131.0,
                "1 large (184g)",
                184.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "blueberries",
            name = "Blueberries",
            servings = per100gScaled(
                "blueberries",
                nf(57.0, 0.7, 14.5, 0.3, fiber = 2.4, sugar = 10.0, sodium = 1.0, potassium = 77.0, calc = 6.0, iron = 0.3, vitC = 9.7),
                "1 cup (148g)",
                148.0,
                "1/2 cup (74g)",
                74.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "strawberries",
            name = "Strawberries",
            servings = per100gScaled(
                "strawberries",
                nf(32.0, 0.7, 7.7, 0.3, fiber = 2.0, sugar = 4.9, sodium = 1.0, potassium = 153.0, calc = 16.0, iron = 0.4, vitC = 58.8),
                "1 cup sliced (166g)",
                166.0,
                "1 cup whole (144g)",
                144.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "mango",
            name = "Mango",
            servings = per100gScaled(
                "mango",
                nf(60.0, 0.8, 15.0, 0.4, fiber = 1.6, sugar = 13.7, sodium = 1.0, potassium = 168.0, calc = 11.0, iron = 0.2, vitC = 36.4, vitA = 54.0),
                "1 cup pieces (165g)",
                165.0,
                "1 medium (207g)",
                207.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "avocado",
            name = "Avocado",
            servings = per100gScaled(
                "avocado",
                nf(160.0, 2.0, 8.5, 14.7, satFat = 2.1, fiber = 6.7, sugar = 0.7, sodium = 7.0, potassium = 485.0, calc = 12.0, iron = 0.6, vitC = 10.0),
                "1/2 medium (75g)",
                75.0,
                "1 medium (150g)",
                150.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),

        // Proteins & Eggs (8-21)
        food(
            id = "whole_egg",
            name = "Egg (Boiled / Whole)",
            servings = per100gScaled(
                "egg",
                nf(155.0, 12.6, 1.1, 10.6, satFat = 3.3, sugar = 1.1, sodium = 124.0, potassium = 126.0, chol = 373.0, calc = 50.0, iron = 1.2, vitD = 2.2),
                "1 large (50g)",
                50.0,
                "2 large (100g)",
                100.0,
            ),
            allergens = listOf("Egg"),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "egg_whites",
            name = "Egg Whites (Cooked)",
            servings = per100gScaled(
                "egg_white",
                nf(52.0, 10.9, 0.7, 0.2, sodium = 166.0, potassium = 163.0, calc = 7.0, iron = 0.1),
                "3 large whites (99g)",
                99.0,
                "1 large white (33g)",
                33.0,
            ),
            allergens = listOf("Egg"),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "chicken_breast",
            name = "Chicken Breast (Grilled)",
            servings = per100gScaled(
                "chicken_breast",
                nf(165.0, 31.0, 0.0, 3.6, satFat = 1.0, sodium = 74.0, potassium = 256.0, chol = 85.0, calc = 15.0, iron = 1.0),
                "1 cooked breast (150g)",
                150.0,
                "1 cup diced (140g)",
                140.0,
            ),
            preferences = listOf("Gluten Free", "Dairy Free"),
        ),
        food(
            id = "chicken_thigh",
            name = "Chicken Thigh (Skinless, Cooked)",
            servings = per100gScaled(
                "chicken_thigh",
                nf(209.0, 26.0, 0.0, 10.9, satFat = 3.0, sodium = 84.0, potassium = 240.0, chol = 95.0, calc = 13.0, iron = 1.3),
                "1 thigh (115g)",
                115.0,
                "150 g cooked",
                150.0,
            ),
            preferences = listOf("Gluten Free", "Dairy Free"),
        ),
        food(
            id = "salmon",
            name = "Atlantic Salmon (Baked)",
            servings = per100gScaled(
                "salmon",
                nf(206.0, 22.1, 0.0, 12.4, satFat = 2.5, sodium = 61.0, potassium = 384.0, chol = 63.0, calc = 15.0, iron = 0.3, vitD = 11.1),
                "1 fillet (154g)",
                154.0,
                "4 oz (113g)",
                113.0,
            ),
            allergens = listOf("Fish"),
            preferences = listOf("Gluten Free", "Dairy Free"),
        ),
        food(
            id = "tuna_canned",
            name = "Tuna (Canned in Water)",
            servings = per100gScaled(
                "tuna",
                nf(116.0, 25.5, 0.0, 0.8, satFat = 0.2, sodium = 247.0, potassium = 237.0, chol = 42.0, calc = 11.0, iron = 1.5, vitD = 1.7),
                "1 can drained (142g)",
                142.0,
                "3 oz (85g)",
                85.0,
            ),
            allergens = listOf("Fish"),
            preferences = listOf("Gluten Free", "Dairy Free"),
        ),
        food(
            id = "turkey_breast",
            name = "Turkey Breast (Roasted)",
            servings = per100gScaled(
                "turkey",
                nf(135.0, 30.1, 0.0, 0.7, satFat = 0.2, sodium = 55.0, potassium = 249.0, chol = 80.0, calc = 12.0, iron = 0.7),
                "4 oz (113g)",
                113.0,
                "150 g cooked",
                150.0,
            ),
            preferences = listOf("Gluten Free", "Dairy Free"),
        ),
        food(
            id = "lean_beef",
            name = "Ground Beef (90% Lean, Cooked)",
            servings = per100gScaled(
                "beef",
                nf(217.0, 26.1, 0.0, 11.8, satFat = 4.5, sodium = 72.0, potassium = 318.0, chol = 88.0, calc = 18.0, iron = 2.6),
                "4 oz cooked (113g)",
                113.0,
                "150 g cooked",
                150.0,
            ),
            preferences = listOf("Gluten Free", "Dairy Free"),
        ),
        food(
            id = "shrimp",
            name = "Shrimp / Prawns (Cooked)",
            servings = per100gScaled(
                "shrimp",
                nf(99.0, 24.0, 0.2, 0.3, satFat = 0.1, sodium = 111.0, potassium = 259.0, chol = 189.0, calc = 70.0, iron = 0.5),
                "4 oz (113g)",
                113.0,
                "12 large (75g)",
                75.0,
            ),
            allergens = listOf("Shellfish"),
            preferences = listOf("Gluten Free", "Dairy Free"),
        ),
        food(
            id = "tofu_firm",
            name = "Tofu (Firm)",
            servings = per100gScaled(
                "tofu",
                nf(144.0, 17.3, 2.8, 8.7, satFat = 1.3, fiber = 2.3, sugar = 0.6, sodium = 14.0, potassium = 237.0, calc = 683.0, iron = 2.7),
                "1/2 block (150g)",
                150.0,
                "1 cup cubed (126g)",
                126.0,
            ),
            allergens = listOf("Soy"),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "paneer",
            name = "Paneer (Cottage Cheese Cube)",
            servings = per100gScaled(
                "paneer",
                nf(265.0, 18.3, 3.4, 20.8, satFat = 13.0, sugar = 2.6, sodium = 18.0, potassium = 85.0, chol = 65.0, calc = 480.0, iron = 0.2),
                "1 cup cubes (100g)",
                100.0,
                "2 slices (50g)",
                50.0,
            ),
            allergens = listOf("Milk"),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "whey_protein",
            name = "Whey Protein Powder",
            servings = per100gScaled(
                "whey",
                nf(387.0, 77.4, 9.7, 4.8, satFat = 2.5, sugar = 4.8, sodium = 240.0, potassium = 500.0, chol = 110.0, calc = 420.0),
                "1 scoop (31g)",
                31.0,
                "2 scoops (62g)",
                62.0,
            ),
            allergens = listOf("Milk"),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "chickpeas",
            name = "Chickpeas / Chana (Cooked)",
            servings = per100gScaled(
                "chickpeas",
                nf(164.0, 8.9, 27.4, 2.6, satFat = 0.3, fiber = 7.6, sugar = 4.8, sodium = 7.0, potassium = 291.0, calc = 49.0, iron = 2.9),
                "1 cup cooked (164g)",
                164.0,
                "1/2 cup cooked (82g)",
                82.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "lentils_cooked",
            name = "Lentils / Moong Dal (Cooked)",
            servings = per100gScaled(
                "lentils",
                nf(116.0, 9.0, 20.1, 0.4, fiber = 7.9, sugar = 1.8, sodium = 2.0, potassium = 369.0, calc = 19.0, iron = 3.3),
                "1 bowl / cup (198g)",
                198.0,
                "1/2 cup (99g)",
                99.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),

        // Indian & Global Everyday Meals (22-30)
        food(
            id = "dal_tadka",
            name = "Dal Tadka (Cooked)",
            servings = per100gScaled(
                "dal_tadka",
                nf(122.0, 5.8, 15.2, 4.3, satFat = 1.5, fiber = 3.9, sugar = 1.4, sodium = 310.0, potassium = 240.0, calc = 28.0, iron = 2.1),
                "1 katori (150g)",
                150.0,
                "1 large bowl (250g)",
                250.0,
            ),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "roti_chapati",
            name = "Whole Wheat Roti / Chapati",
            servings = per100gScaled(
                "roti",
                nf(264.0, 9.0, 48.0, 3.7, satFat = 0.7, fiber = 7.5, sugar = 1.2, sodium = 190.0, potassium = 210.0, calc = 24.0, iron = 2.5),
                "1 medium roti (40g)",
                40.0,
                "2 medium rotis (80g)",
                80.0,
            ),
            allergens = listOf("Gluten", "Wheat"),
            preferences = listOf("Vegetarian", "Vegan"),
        ),
        food(
            id = "idli",
            name = "Idli (Steamed Rice Cake)",
            servings = per100gScaled(
                "idli",
                nf(146.0, 4.5, 30.0, 0.8, fiber = 1.8, sugar = 0.6, sodium = 240.0, potassium = 85.0, calc = 15.0, iron = 1.1),
                "2 idlis (80g)",
                80.0,
                "1 idli (40g)",
                40.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "dosa_plain",
            name = "Plain Dosa",
            servings = per100gScaled(
                "dosa",
                nf(168.0, 3.9, 29.0, 3.9, satFat = 0.9, fiber = 1.6, sugar = 0.9, sodium = 280.0, potassium = 95.0, calc = 18.0, iron = 1.3),
                "1 medium dosa (80g)",
                80.0,
                "1 large crisp dosa (120g)",
                120.0,
            ),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "sambar",
            name = "Sambar (South Indian Lentil Stew)",
            servings = per100gScaled(
                "sambar",
                nf(68.0, 2.8, 10.6, 1.5, satFat = 0.3, fiber = 2.6, sugar = 2.2, sodium = 290.0, potassium = 195.0, calc = 25.0, iron = 1.2),
                "1 katori (150g)",
                150.0,
                "1 bowl (240g)",
                240.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "poha",
            name = "Poha (Flattened Rice Upma)",
            servings = per100gScaled(
                "poha",
                nf(130.0, 2.6, 23.0, 3.2, satFat = 0.6, fiber = 2.1, sugar = 1.4, sodium = 260.0, potassium = 120.0, calc = 16.0, iron = 1.8),
                "1 bowl (180g)",
                180.0,
                "1 katori (120g)",
                120.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "rajma_curry",
            name = "Rajma Masala (Kidney Bean Curry)",
            servings = per100gScaled(
                "rajma",
                nf(127.0, 6.2, 16.8, 3.8, satFat = 0.8, fiber = 5.4, sugar = 2.1, sodium = 310.0, potassium = 320.0, calc = 34.0, iron = 2.3),
                "1 bowl (200g)",
                200.0,
                "1 katori (150g)",
                150.0,
            ),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "paneer_bhurji",
            name = "Paneer Bhurji",
            servings = per100gScaled(
                "paneer_bhurji",
                nf(210.0, 12.6, 5.2, 15.6, satFat = 8.4, fiber = 1.2, sugar = 2.4, sodium = 290.0, potassium = 175.0, calc = 280.0, iron = 0.8),
                "1 katori (120g)",
                120.0,
                "1 bowl (180g)",
                180.0,
            ),
            allergens = listOf("Milk"),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "chicken_curry",
            name = "Home-Style Chicken Curry",
            servings = per100gScaled(
                "chicken_curry",
                nf(148.0, 14.2, 4.8, 8.0, satFat = 2.1, fiber = 1.0, sugar = 1.8, sodium = 340.0, potassium = 240.0, chol = 48.0, calc = 24.0, iron = 1.1),
                "1 bowl (220g)",
                220.0,
                "1 katori (150g)",
                150.0,
            ),
            preferences = listOf("Gluten Free"),
        ),

        // Grains, Carbs & Bread (31-39)
        food(
            id = "white_rice",
            name = "Cooked White Rice (Steamed)",
            servings = per100gScaled(
                "white_rice",
                nf(130.0, 2.7, 28.2, 0.3, fiber = 0.4, sugar = 0.1, sodium = 1.0, potassium = 35.0, calc = 10.0, iron = 0.2),
                "1 cup cooked (158g)",
                158.0,
                "1 katori (120g)",
                120.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "brown_rice",
            name = "Cooked Brown Rice",
            servings = per100gScaled(
                "brown_rice",
                nf(112.0, 2.6, 23.5, 0.9, satFat = 0.2, fiber = 1.8, sugar = 0.4, sodium = 5.0, potassium = 43.0, calc = 10.0, iron = 0.4),
                "1 cup cooked (195g)",
                195.0,
                "1/2 cup cooked (98g)",
                98.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "oats_dry",
            name = "Rolled Oats (Dry)",
            servings = per100gScaled(
                "oats",
                nf(379.0, 13.2, 67.7, 6.5, satFat = 1.2, fiber = 10.1, sugar = 1.0, sodium = 6.0, potassium = 362.0, calc = 52.0, iron = 4.3),
                "1/2 cup dry (40g)",
                40.0,
                "1 cup dry (81g)",
                81.0,
            ),
            preferences = listOf("Vegan", "Vegetarian"),
        ),
        food(
            id = "quinoa_cooked",
            name = "Quinoa (Cooked)",
            servings = per100gScaled(
                "quinoa",
                nf(120.0, 4.4, 21.3, 1.9, satFat = 0.2, fiber = 2.8, sugar = 0.9, sodium = 7.0, potassium = 172.0, calc = 17.0, iron = 1.5),
                "1 cup cooked (185g)",
                185.0,
                "1/2 cup cooked (93g)",
                93.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "sweet_potato",
            name = "Sweet Potato (Baked)",
            servings = per100gScaled(
                "sweet_potato",
                nf(90.0, 2.0, 20.7, 0.2, fiber = 3.3, sugar = 6.5, sodium = 36.0, potassium = 475.0, calc = 38.0, iron = 0.7, vitC = 19.6, vitA = 961.0),
                "1 medium (114g)",
                114.0,
                "1 cup cubed (133g)",
                133.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "potato_boiled",
            name = "Potato (Boiled)",
            servings = per100gScaled(
                "potato",
                nf(87.0, 1.9, 20.1, 0.1, fiber = 1.8, sugar = 0.9, sodium = 4.0, potassium = 379.0, calc = 5.0, iron = 0.3, vitC = 13.0),
                "1 medium (150g)",
                150.0,
                "1 cup diced (156g)",
                156.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "whole_wheat_bread",
            name = "Whole Wheat Bread",
            servings = per100gScaled(
                "ww_bread",
                nf(247.0, 12.5, 41.3, 3.4, satFat = 0.7, fiber = 6.8, sugar = 5.6, sodium = 440.0, potassium = 250.0, calc = 107.0, iron = 2.5),
                "1 slice (32g)",
                32.0,
                "2 slices (64g)",
                64.0,
            ),
            allergens = listOf("Gluten", "Wheat"),
            preferences = listOf("Vegetarian"),
        ),
        food(
            id = "pasta_cooked",
            name = "Pasta (Cooked)",
            servings = per100gScaled(
                "pasta",
                nf(158.0, 5.8, 30.9, 0.9, satFat = 0.2, fiber = 1.8, sugar = 0.6, sodium = 1.0, potassium = 44.0, calc = 7.0, iron = 1.3),
                "1 cup cooked (140g)",
                140.0,
                "2 cups cooked (280g)",
                280.0,
            ),
            allergens = listOf("Gluten", "Wheat"),
            preferences = listOf("Vegan", "Vegetarian"),
        ),
        food(
            id = "corn_tortilla",
            name = "Whole Wheat Tortilla / Wrap",
            servings = per100gScaled(
                "tortilla",
                nf(304.0, 9.5, 50.0, 7.2, satFat = 1.8, fiber = 6.0, sugar = 2.0, sodium = 520.0, potassium = 180.0, calc = 95.0, iron = 2.6),
                "1 medium wrap (45g)",
                45.0,
                "1 large wrap (65g)",
                65.0,
            ),
            allergens = listOf("Gluten", "Wheat"),
            preferences = listOf("Vegetarian"),
        ),

        // Dairy & Alternatives (40-44)
        food(
            id = "greek_yogurt",
            name = "Greek Yogurt (Plain, Nonfat)",
            servings = per100gScaled(
                "greek_yogurt",
                nf(59.0, 10.2, 3.6, 0.4, satFat = 0.1, sugar = 3.2, sodium = 36.0, potassium = 141.0, chol = 5.0, calc = 110.0),
                "1 cup (170g)",
                170.0,
                "1/2 cup (85g)",
                85.0,
            ),
            allergens = listOf("Milk"),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "curd_dahi",
            name = "Plain Curd / Dahi (Whole Milk)",
            servings = per100gScaled(
                "dahi",
                nf(61.0, 3.5, 4.7, 3.3, satFat = 2.1, sugar = 4.7, sodium = 46.0, potassium = 155.0, chol = 13.0, calc = 121.0),
                "1 katori (150g)",
                150.0,
                "1 cup (245g)",
                245.0,
            ),
            allergens = listOf("Milk"),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "whole_milk",
            name = "Whole Milk",
            servings = per100gScaled(
                "whole_milk",
                nf(61.0, 3.2, 4.8, 3.3, satFat = 1.9, sugar = 5.1, sodium = 43.0, potassium = 132.0, chol = 10.0, calc = 113.0, vitD = 1.3),
                "1 cup (244g)",
                244.0,
                "1 glass (200g)",
                200.0,
            ),
            allergens = listOf("Milk"),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "skim_milk",
            name = "Skim Milk",
            servings = per100gScaled(
                "skim_milk",
                nf(34.0, 3.4, 5.0, 0.1, satFat = 0.1, sugar = 5.1, sodium = 42.0, potassium = 156.0, chol = 2.0, calc = 122.0, vitD = 1.2),
                "1 cup (245g)",
                245.0,
                "1 glass (200g)",
                200.0,
            ),
            allergens = listOf("Milk"),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "cottage_cheese",
            name = "Cottage Cheese (Low-Fat 2%)",
            servings = per100gScaled(
                "cottage_cheese",
                nf(81.0, 10.4, 4.8, 2.3, satFat = 1.2, sugar = 4.0, sodium = 308.0, potassium = 120.0, chol = 12.0, calc = 103.0),
                "1/2 cup (113g)",
                113.0,
                "1 cup (226g)",
                226.0,
            ),
            allergens = listOf("Milk"),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),

        // Nuts, Seeds & Fats (45-50)
        food(
            id = "almonds",
            name = "Almonds (Raw)",
            servings = per100gScaled(
                "almonds",
                nf(579.0, 21.2, 21.6, 49.9, satFat = 3.8, fiber = 12.5, sugar = 4.4, sodium = 1.0, potassium = 733.0, calc = 269.0, iron = 3.7),
                "1 oz / ~23 almonds (28g)",
                28.0,
                "10 almonds (12g)",
                12.0,
            ),
            allergens = listOf("Tree Nuts"),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "walnuts",
            name = "Walnuts",
            servings = per100gScaled(
                "walnuts",
                nf(654.0, 15.2, 13.7, 65.2, satFat = 6.1, fiber = 6.7, sugar = 2.6, sodium = 2.0, potassium = 441.0, calc = 98.0, iron = 2.9),
                "1 oz / 7 halves (28g)",
                28.0,
                "1/4 cup (30g)",
                30.0,
            ),
            allergens = listOf("Tree Nuts"),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "peanut_butter",
            name = "Peanut Butter (Natural)",
            servings = per100gScaled(
                "peanut_butter",
                nf(588.0, 25.1, 20.0, 50.4, satFat = 10.3, fiber = 6.0, sugar = 9.2, sodium = 17.0, potassium = 649.0, calc = 49.0, iron = 1.9),
                "1 tbsp (16g)",
                16.0,
                "2 tbsp (32g)",
                32.0,
            ),
            allergens = listOf("Peanuts"),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "chia_seeds",
            name = "Chia Seeds",
            servings = per100gScaled(
                "chia",
                nf(486.0, 16.5, 42.1, 30.7, satFat = 3.3, fiber = 34.4, sodium = 16.0, potassium = 407.0, calc = 631.0, iron = 7.7),
                "1 tbsp (12g)",
                12.0,
                "1 oz (28g)",
                28.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "olive_oil",
            name = "Extra Virgin Olive Oil",
            servings = per100gScaled(
                "olive_oil",
                nf(884.0, 0.0, 0.0, 100.0, satFat = 13.8, sodium = 2.0, potassium = 1.0, calc = 1.0, iron = 0.6),
                "1 tbsp (14g)",
                14.0,
                "1 tsp (4.5g)",
                4.5,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "ghee",
            name = "Ghee (Clarified Butter)",
            servings = per100gScaled(
                "ghee",
                nf(900.0, 0.0, 0.0, 99.5, satFat = 61.9, chol = 256.0, vitA = 840.0),
                "1 tsp (5g)",
                5.0,
                "1 tbsp (14g)",
                14.0,
            ),
            allergens = listOf("Milk"),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),

        // Vegetables (51-55)
        food(
            id = "broccoli",
            name = "Broccoli (Steamed)",
            servings = per100gScaled(
                "broccoli",
                nf(35.0, 2.4, 7.2, 0.4, fiber = 3.3, sugar = 1.4, sodium = 41.0, potassium = 293.0, calc = 40.0, iron = 0.7, vitC = 64.9, vitA = 77.0),
                "1 cup chopped (156g)",
                156.0,
                "1/2 cup (78g)",
                78.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "spinach",
            name = "Spinach (Raw)",
            servings = per100gScaled(
                "spinach",
                nf(23.0, 2.9, 3.6, 0.4, fiber = 2.2, sugar = 0.4, sodium = 79.0, potassium = 558.0, calc = 99.0, iron = 2.7, vitC = 28.1, vitA = 469.0),
                "2 cups raw (60g)",
                60.0,
                "1 cup cooked (180g)",
                180.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "tomato",
            name = "Tomato (Raw)",
            servings = per100gScaled(
                "tomato",
                nf(18.0, 0.9, 3.9, 0.2, fiber = 1.2, sugar = 2.6, sodium = 5.0, potassium = 237.0, calc = 10.0, iron = 0.3, vitC = 13.7, vitA = 42.0),
                "1 medium (123g)",
                123.0,
                "1 cup chopped (180g)",
                180.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "cucumber",
            name = "Cucumber (with peel)",
            servings = per100gScaled(
                "cucumber",
                nf(15.0, 0.7, 3.6, 0.1, fiber = 0.5, sugar = 1.7, sodium = 2.0, potassium = 147.0, calc = 16.0, iron = 0.3, vitC = 2.8),
                "1 cup sliced (104g)",
                104.0,
                "1/2 medium (150g)",
                150.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "carrot",
            name = "Carrots (Raw)",
            servings = per100gScaled(
                "carrot",
                nf(41.0, 0.9, 9.6, 0.2, fiber = 2.8, sugar = 4.7, sodium = 69.0, potassium = 320.0, calc = 33.0, iron = 0.3, vitC = 5.9, vitA = 835.0),
                "1 medium (61g)",
                61.0,
                "1 cup chopped (128g)",
                128.0,
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),

        // Drinks, Sweeteners & Snacks (56-60)
        food(
            id = "honey",
            name = "Honey",
            servings = per100gScaled(
                "honey",
                nf(304.0, 0.3, 82.4, 0.0, sugar = 82.1, sodium = 4.0, potassium = 52.0, calc = 6.0, iron = 0.4),
                "1 tbsp (21g)",
                21.0,
                "1 tsp (7g)",
                7.0,
            ),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "dark_chocolate",
            name = "Dark Chocolate (70–85% Cacao)",
            servings = per100gScaled(
                "dark_choc",
                nf(598.0, 7.8, 45.9, 42.6, satFat = 24.5, fiber = 10.9, sugar = 24.0, sodium = 20.0, potassium = 715.0, calc = 73.0, iron = 11.9),
                "1 oz / 3 squares (28g)",
                28.0,
                "2 squares (18g)",
                18.0,
            ),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "black_coffee",
            name = "Black Coffee (Brewed)",
            servings = listOf(
                serving("coffee_cup", "1 cup (240 ml)", 240.0, "ml", kcal = 2.0, protein = 0.3, carbs = 0.0, fat = 0.0, sodium = 5.0, potassium = 116.0, isDefault = true),
                serving("coffee_mug", "1 large mug (355 ml)", 355.0, "ml", kcal = 4.0, protein = 0.4, carbs = 0.0, fat = 0.0, sodium = 7.0, potassium = 172.0),
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "cappuccino",
            name = "Cappuccino (Whole Milk)",
            servings = listOf(
                serving("capp_reg", "1 cup (240 ml)", 240.0, "ml", kcal = 80.0, protein = 4.5, carbs = 6.5, fat = 4.0, satFat = 2.4, sugar = 6.0, sodium = 65.0, potassium = 210.0, calcium = 150.0, isDefault = true),
                serving("capp_lg", "1 large (355 ml)", 355.0, "ml", kcal = 120.0, protein = 6.8, carbs = 9.5, fat = 6.0, satFat = 3.6, sugar = 9.0, sodium = 95.0, potassium = 310.0, calcium = 220.0),
            ),
            allergens = listOf("Milk"),
            preferences = listOf("Vegetarian", "Gluten Free"),
        ),
        food(
            id = "green_tea",
            name = "Green Tea (Unsweetened)",
            servings = listOf(
                serving("green_tea_cup", "1 cup (240 ml)", 240.0, "ml", kcal = 2.0, protein = 0.5, carbs = 0.0, fat = 0.0, sodium = 2.0, potassium = 20.0, isDefault = true),
                serving("green_tea_mug", "1 mug (350 ml)", 350.0, "ml", kcal = 3.0, protein = 0.7, carbs = 0.0, fat = 0.0, sodium = 3.0, potassium = 29.0),
            ),
            preferences = listOf("Vegan", "Vegetarian", "Gluten Free"),
        ),
        food(
            id = "protein_bar",
            name = "Protein Bar (Standard)",
            servings = listOf(
                serving("pbar_1", "1 bar (60g)", 60.0, "g", kcal = 210.0, protein = 20.0, carbs = 21.0, fat = 7.0, satFat = 2.5, fiber = 7.0, sugar = 3.0, sodium = 190.0, potassium = 160.0, calcium = 120.0, iron = 1.8, isDefault = true),
                serving("pbar_half", "1/2 bar (30g)", 30.0, "g", kcal = 105.0, protein = 10.0, carbs = 10.5, fat = 3.5, satFat = 1.3, fiber = 3.5, sugar = 1.5, sodium = 95.0, potassium = 80.0, calcium = 60.0, iron = 0.9),
            ),
            allergens = listOf("Milk", "Soy"),
            preferences = listOf("Vegetarian"),
        ),
    )
}
