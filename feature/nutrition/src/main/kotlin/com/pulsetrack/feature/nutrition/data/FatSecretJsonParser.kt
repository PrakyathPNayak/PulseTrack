package com.pulsetrack.feature.nutrition.data

import com.pulsetrack.core.model.FoodItem
import com.pulsetrack.core.model.FoodServing
import com.pulsetrack.core.model.FoodSource
import com.pulsetrack.core.model.NutritionFacts
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class FatSecretOAuthToken(
    val accessToken: String,
    val expiresInSeconds: Long,
    val tokenType: String = "Bearer",
)

data class FatSecretApiErrorPayload(
    val code: Int? = null,
    val message: String,
)

data class FatSecretSearchResponse(
    val foods: List<FoodItem>,
    val totalResults: Int,
    val pageNumber: Int,
    val maxResults: Int,
)

/**
 * Tolerant kotlinx.serialization-based parser for FatSecret Platform API v5/v4/v3/v1 responses.
 * Works identically on Android runtime and pure JVM unit tests without org.json stubs.
 */
object FatSecretJsonParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val ipv4Regex = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
    private val quotedIpRegex = Regex("""['"]([0-9a-fA-F:.]{3,45})['"]""")
    private val v1PerServingRegex = Regex("""^\s*Per\s+(.+?)\s*-\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val v1MetricRegex = Regex("""(\d+(?:\.\d+)?)\s*(g|ml|oz|mcg|mg|kg|l)\b""", RegexOption.IGNORE_CASE)
    private val v1CaloriesRegex = Regex("""Calories:\s*([0-9]+(?:\.[0-9]+)?)\s*kcal""", RegexOption.IGNORE_CASE)
    private val v1FatRegex = Regex("""Fat:\s*([0-9]+(?:\.[0-9]+)?)\s*g""", RegexOption.IGNORE_CASE)
    private val v1CarbsRegex = Regex("""Carbs?:\s*([0-9]+(?:\.[0-9]+)?)\s*g""", RegexOption.IGNORE_CASE)
    private val v1ProteinRegex = Regex("""Protein:\s*([0-9]+(?:\.[0-9]+)?)\s*g""", RegexOption.IGNORE_CASE)

    fun parseOAuthToken(rawJson: String): FatSecretOAuthToken? {
        val root = parseObject(rawJson) ?: return null
        val token = root.stringValue("access_token")?.takeIf { it.isNotBlank() } ?: return null
        val expiresIn = root.doubleValue("expires_in")?.toLong()?.takeIf { it > 0L } ?: 86_400L
        val tokenType = root.stringValue("token_type")?.takeIf { it.isNotBlank() } ?: "Bearer"
        return FatSecretOAuthToken(
            accessToken = token,
            expiresInSeconds = expiresIn,
            tokenType = tokenType,
        )
    }

    fun parseErrorPayload(rawJson: String): FatSecretApiErrorPayload? {
        val root = parseObject(rawJson) ?: return null
        val errorElem = root["error"] ?: return null
        return when (errorElem) {
            is JsonObject -> {
                val code = errorElem.doubleValue("code")?.toInt()
                val message = errorElem.stringValue("message")
                    ?: errorElem.stringValue("error_description")
                    ?: "FatSecret API error"
                FatSecretApiErrorPayload(code = code, message = message)
            }
            is JsonPrimitive -> {
                val code = errorElem.contentOrNull?.toIntOrNull()
                val description = root.stringValue("error_description")
                    ?: root.stringValue("message")
                    ?: errorElem.contentOrNull
                    ?: "FatSecret API error"
                FatSecretApiErrorPayload(code = code, message = description)
            }
            else -> null
        }
    }

    fun extractIpAddress(message: String): String? {
        ipv4Regex.find(message)?.value?.let { return it }
        quotedIpRegex.findAll(message).forEach { match ->
            val candidate = match.groupValues.getOrNull(1).orEmpty()
            if (candidate.contains(':') && candidate.length >= 3) {
                return candidate
            }
        }
        return null
    }

    fun parseFoodDetail(rawJson: String): FoodItem? {
        val root = parseObject(rawJson) ?: return null
        val foodObj = root["food"] as? JsonObject ?: return null
        return parseFoodObject(foodObj)
    }

    fun parseFoodSearch(rawJson: String): FatSecretSearchResponse {
        val root = parseObject(rawJson) ?: return FatSecretSearchResponse(emptyList(), 0, 0, 20)

        // v3/v2 shape: {"foods_search": {"results": {"food": [...] | {...}}, "total_results": ...}}
        val v3Container = root["foods_search"] as? JsonObject
        if (v3Container != null) {
            val resultsObj = v3Container["results"] as? JsonObject
            val foodElements = resultsObj?.get("food").asObjectList()
            val foods = foodElements.mapNotNull(::parseFoodObject)
            return FatSecretSearchResponse(
                foods = foods,
                totalResults = v3Container.doubleValue("total_results")?.toInt() ?: foods.size,
                pageNumber = v3Container.doubleValue("page_number")?.toInt() ?: 0,
                maxResults = v3Container.doubleValue("max_results")?.toInt() ?: 20,
            )
        }

        // v1 shape: {"foods": {"food": [...] | {...}, "total_results": ...}}
        val v1Container = root["foods"] as? JsonObject
        if (v1Container != null) {
            val foodElements = v1Container["food"].asObjectList()
            val foods = foodElements.mapNotNull(::parseFoodObject)
            return FatSecretSearchResponse(
                foods = foods,
                totalResults = v1Container.doubleValue("total_results")?.toInt() ?: foods.size,
                pageNumber = v1Container.doubleValue("page_number")?.toInt() ?: 0,
                maxResults = v1Container.doubleValue("max_results")?.toInt() ?: 20,
            )
        }

        return FatSecretSearchResponse(emptyList(), 0, 0, 20)
    }

    private fun parseFoodObject(obj: JsonObject): FoodItem? {
        val foodId = obj.stringValue("food_id")?.takeIf { it.isNotBlank() } ?: return null
        val name = obj.stringValue("food_name")?.takeIf { it.isNotBlank() } ?: return null
        val brandName = obj.stringValue("brand_name")?.takeIf { it.isNotBlank() }
        val foodType = obj.stringValue("food_type")?.takeIf { it.isNotBlank() } ?: "Generic"
        val foodUrl = obj.stringValue("food_url")?.takeIf { it.isNotBlank() }

        val servingsObj = obj["servings"] as? JsonObject
        val parsedServings = servingsObj?.get("serving")
            .asObjectList()
            .mapIndexedNotNull { index, servingObj -> parseServing(servingObj, foodId, index) }

        val finalServings = if (parsedServings.isNotEmpty()) {
            parsedServings
        } else {
            val description = obj.stringValue("food_description")
            listOfNotNull(description?.let { parseV1DescriptionServing(foodId, it) })
        }

        val attributesObj = obj["food_attributes"] as? JsonObject
        val allergens = parseFlaggedAttributeNames(attributesObj?.get("allergens") as? JsonObject, "allergen")
        val preferences = parseFlaggedAttributeNames(attributesObj?.get("preferences") as? JsonObject, "preference")

        return FoodItem(
            foodId = foodId,
            name = name,
            brandName = brandName,
            foodType = foodType,
            source = FoodSource.FATSECRET,
            servings = finalServings.toImmutableList(),
            isFavorite = false,
            foodUrl = foodUrl,
            allergens = allergens,
            preferences = preferences,
        )
    }

    private fun parseServing(obj: JsonObject, foodId: String, index: Int): FoodServing? {
        val servingId = obj.stringValue("serving_id")?.takeIf { it.isNotBlank() } ?: "${foodId}_$index"
        val measurementDescription = obj.stringValue("measurement_description")
            ?.takeIf { it.isNotBlank() } ?: "serving"
        val numberOfUnits = obj.doubleValue("number_of_units")?.takeIf { it > 0.0 } ?: 1.0
        val metricAmount = obj.doubleValue("metric_serving_amount")
        val metricUnit = obj.stringValue("metric_serving_unit")?.takeIf { it.isNotBlank() }
        val description = obj.stringValue("serving_description")?.takeIf { it.isNotBlank() }
            ?: buildFallbackServingDescription(numberOfUnits, measurementDescription, metricAmount, metricUnit)
        val isDefaultRaw = obj.stringValue("is_default")?.trim()
        val isDefault = isDefaultRaw == "1" || isDefaultRaw.equals("true", ignoreCase = true)

        val nutrition = NutritionFacts(
            caloriesKcal = obj.doubleValue("calories") ?: 0.0,
            proteinGrams = obj.doubleValue("protein") ?: 0.0,
            carbsGrams = obj.doubleValue("carbohydrate") ?: 0.0,
            fatGrams = obj.doubleValue("fat") ?: 0.0,
            saturatedFatGrams = obj.doubleValue("saturated_fat") ?: 0.0,
            polyunsaturatedFatGrams = obj.doubleValue("polyunsaturated_fat") ?: 0.0,
            monounsaturatedFatGrams = obj.doubleValue("monounsaturated_fat") ?: 0.0,
            transFatGrams = obj.doubleValue("trans_fat") ?: 0.0,
            cholesterolMg = obj.doubleValue("cholesterol") ?: 0.0,
            sodiumMg = obj.doubleValue("sodium") ?: 0.0,
            potassiumMg = obj.doubleValue("potassium") ?: 0.0,
            fiberGrams = obj.doubleValue("fiber") ?: 0.0,
            sugarGrams = obj.doubleValue("sugar") ?: 0.0,
            addedSugarsGrams = obj.doubleValue("added_sugars") ?: 0.0,
            vitaminAMcg = obj.doubleValue("vitamin_a") ?: 0.0,
            vitaminCMg = obj.doubleValue("vitamin_c") ?: 0.0,
            vitaminDMcg = obj.doubleValue("vitamin_d") ?: 0.0,
            calciumMg = obj.doubleValue("calcium") ?: 0.0,
            ironMg = obj.doubleValue("iron") ?: 0.0,
        )

        return FoodServing(
            servingId = servingId,
            description = description,
            metricAmount = metricAmount,
            metricUnit = metricUnit,
            numberOfUnits = numberOfUnits,
            measurementDescription = measurementDescription,
            nutrition = nutrition,
            isDefault = isDefault,
        )
    }

    /**
     * Parses FatSecret search/v1 summary text such as:
     * "Per 100g - Calories: 89kcal | Fat: 0.33g | Carbs: 22.84g | Protein: 1.09g"
     */
    fun parseV1DescriptionServing(foodId: String, foodDescription: String): FoodServing? {
        if (foodDescription.isBlank()) return null
        val match = v1PerServingRegex.find(foodDescription)
        val rawServingDesc = match?.groupValues?.getOrNull(1)?.trim().orEmpty().ifBlank { "1 serving" }
        val nutritionPart = match?.groupValues?.getOrNull(2) ?: foodDescription

        val calories = v1CaloriesRegex.find(nutritionPart)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val fat = v1FatRegex.find(nutritionPart)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val carbs = v1CarbsRegex.find(nutritionPart)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val protein = v1ProteinRegex.find(nutritionPart)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0

        val metricMatch = v1MetricRegex.find(rawServingDesc)
        val metricAmount = metricMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val metricUnit = metricMatch?.groupValues?.getOrNull(2)?.lowercase()

        return FoodServing(
            servingId = "${foodId}_v1_default",
            description = rawServingDesc,
            metricAmount = metricAmount,
            metricUnit = metricUnit,
            numberOfUnits = 1.0,
            measurementDescription = rawServingDesc,
            nutrition = NutritionFacts(
                caloriesKcal = calories,
                proteinGrams = protein,
                carbsGrams = carbs,
                fatGrams = fat,
            ),
            isDefault = true,
        )
    }

    private fun parseFlaggedAttributeNames(
        container: JsonObject?,
        itemKey: String,
    ): ImmutableList<String> {
        if (container == null) return persistentListOf()
        return container[itemKey]
            .asObjectList()
            .mapNotNull { entry ->
                val rawValue = entry.stringValue("value")?.trim()
                val isFlagged = rawValue == null ||
                    rawValue == "1" ||
                    rawValue.equals("true", ignoreCase = true)
                if (!isFlagged) return@mapNotNull null
                entry.stringValue("name")?.takeIf { it.isNotBlank() }
            }
            .distinct()
            .toImmutableList()
    }

    private fun buildFallbackServingDescription(
        numberOfUnits: Double,
        measurementDescription: String,
        metricAmount: Double?,
        metricUnit: String?,
    ): String {
        val unitsStr = if (numberOfUnits % 1.0 == 0.0) {
            numberOfUnits.toInt().toString()
        } else {
            numberOfUnits.toString()
        }
        val base = "$unitsStr $measurementDescription"
        return if (metricAmount != null && !metricUnit.isNullOrBlank()) {
            val metricStr = if (metricAmount % 1.0 == 0.0) {
                metricAmount.toInt().toString()
            } else {
                metricAmount.toString()
            }
            "$base ($metricStr$metricUnit)"
        } else {
            base
        }
    }

    private fun parseObject(rawJson: String): JsonObject? {
        if (rawJson.isBlank()) return null
        return runCatching {
            json.parseToJsonElement(rawJson) as? JsonObject
        }.getOrNull()
    }

    private fun JsonElement?.asObjectList(): List<JsonObject> = when (this) {
        is JsonArray -> mapNotNull { it as? JsonObject }
        is JsonObject -> listOf(this)
        else -> emptyList()
    }

    private fun JsonObject.stringValue(key: String): String? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return primitive.contentOrNull
    }

    private fun JsonObject.doubleValue(key: String): Double? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return primitive.contentOrNull?.trim()?.toDoubleOrNull()
    }
}
