package com.pulsetrack.feature.nutrition

import com.pulsetrack.core.model.FoodSource
import com.pulsetrack.feature.nutrition.data.FatSecretJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FatSecretJsonParserTest {

    @Test
    fun parseFoodDetail_handlesSingleServingObjectAndV5Attributes() {
        val raw = """
            {
              "food": {
                "food_id": "33691",
                "food_name": "Banana",
                "food_type": "Generic",
                "food_url": "https://foods.fatsecret.com/calories-nutrition/generic/banana-raw",
                "food_attributes": {
                  "allergens": {
                    "allergen": { "id": "1", "name": "Milk", "value": "0" }
                  },
                  "preferences": {
                    "preference": [
                      { "id": "1", "name": "Vegan", "value": "1" },
                      { "id": "2", "name": "Vegetarian", "value": "1" },
                      { "id": "3", "name": "Lactose", "value": "0" }
                    ]
                  }
                },
                "servings": {
                  "serving": {
                    "serving_id": "32915",
                    "serving_description": "1 medium (118g)",
                    "metric_serving_amount": "118.000",
                    "metric_serving_unit": "g",
                    "number_of_units": "1.000",
                    "measurement_description": "medium",
                    "is_default": "1",
                    "calories": "105",
                    "carbohydrate": "26.95",
                    "protein": "1.29",
                    "fat": "0.39",
                    "saturated_fat": "0.132",
                    "polyunsaturated_fat": "0.086",
                    "monounsaturated_fat": "0.038",
                    "trans_fat": "0",
                    "cholesterol": "0",
                    "sodium": "1",
                    "potassium": "422",
                    "fiber": "3.1",
                    "sugar": "14.43",
                    "added_sugars": "0.0",
                    "vitamin_a": "4",
                    "vitamin_c": "10.3",
                    "vitamin_d": "0",
                    "calcium": "6",
                    "iron": "0.31"
                  }
                }
              }
            }
        """.trimIndent()

        val food = FatSecretJsonParser.parseFoodDetail(raw)
        assertNotNull(food)
        food!!
        assertEquals("33691", food.foodId)
        assertEquals("Banana", food.name)
        assertEquals(FoodSource.FATSECRET, food.source)
        assertEquals(1, food.servings.size)
        assertTrue(food.allergens.isEmpty())
        assertEquals(listOf("Vegan", "Vegetarian"), food.preferences)

        val serving = food.servings.first()
        assertTrue(serving.isDefault)
        assertEquals(118.0, serving.metricAmount!!, 0.001)
        assertEquals("g", serving.metricUnit)
        assertEquals(105.0, serving.nutrition.caloriesKcal, 0.001)
        assertEquals(1.29, serving.nutrition.proteinGrams, 0.001)
        assertEquals(26.95, serving.nutrition.carbsGrams, 0.001)
        assertEquals(0.39, serving.nutrition.fatGrams, 0.001)
        assertEquals(0.132, serving.nutrition.saturatedFatGrams, 0.001)
        assertEquals(0.086, serving.nutrition.polyunsaturatedFatGrams, 0.001)
        assertEquals(0.038, serving.nutrition.monounsaturatedFatGrams, 0.001)
        assertEquals(422.0, serving.nutrition.potassiumMg, 0.001)
        assertEquals(3.1, serving.nutrition.fiberGrams, 0.001)
        assertEquals(14.43, serving.nutrition.sugarGrams, 0.001)
        assertEquals(10.3, serving.nutrition.vitaminCMg, 0.001)
        assertEquals(4.0, serving.nutrition.vitaminAMcg, 0.001)
        assertEquals(6.0, serving.nutrition.calciumMg, 0.001)
        assertEquals(0.31, serving.nutrition.ironMg, 0.001)
    }

    @Test
    fun parseFoodSearch_v3HandlesArrayAndSingleFoodObject() {
        val rawSingle = """
            {
              "foods_search": {
                "total_results": "1",
                "page_number": "0",
                "max_results": "20",
                "results": {
                  "food": {
                    "food_id": "1641",
                    "food_name": "Chicken Breast",
                    "food_type": "Generic",
                    "servings": {
                      "serving": [
                        {
                          "serving_id": "s1",
                          "serving_description": "100 g",
                          "calories": 165,
                          "protein": 31,
                          "carbohydrate": 0,
                          "fat": 3.6,
                          "is_default": "1"
                        },
                        {
                          "serving_id": "s2",
                          "serving_description": "1 breast (150g)",
                          "calories": 248,
                          "protein": 46.5,
                          "carbohydrate": 0,
                          "fat": 5.4
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val response = FatSecretJsonParser.parseFoodSearch(rawSingle)
        assertEquals(1, response.foods.size)
        assertEquals(1, response.totalResults)
        assertEquals(2, response.foods.first().servings.size)
        assertEquals(165.0, response.foods.first().servings.first().nutrition.caloriesKcal, 0.001)
    }

    @Test
    fun parseFoodSearch_v1ParsesFoodDescriptionMacros() {
        val rawV1 = """
            {
              "foods": {
                "total_results": "2",
                "food": [
                  {
                    "food_id": "33691",
                    "food_name": "Banana",
                    "food_type": "Generic",
                    "food_description": "Per 100g - Calories: 89kcal | Fat: 0.33g | Carbs: 22.84g | Protein: 1.09g"
                  },
                  {
                    "food_id": "9991",
                    "food_name": "Whey Isolate",
                    "brand_name": "PulseLab",
                    "food_type": "Brand",
                    "food_description": "Per 1 scoop (31g) - Calories: 120kcal | Fat: 0.5g | Carbs: 2g | Protein: 26g"
                  }
                ]
              }
            }
        """.trimIndent()

        val response = FatSecretJsonParser.parseFoodSearch(rawV1)
        assertEquals(2, response.foods.size)

        val banana = response.foods[0]
        assertEquals(1, banana.servings.size)
        assertEquals("100g", banana.servings[0].description)
        assertEquals(100.0, banana.servings[0].metricAmount!!, 0.001)
        assertEquals("g", banana.servings[0].metricUnit)
        assertEquals(89.0, banana.servings[0].nutrition.caloriesKcal, 0.001)
        assertEquals(0.33, banana.servings[0].nutrition.fatGrams, 0.001)
        assertEquals(22.84, banana.servings[0].nutrition.carbsGrams, 0.001)
        assertEquals(1.09, banana.servings[0].nutrition.proteinGrams, 0.001)

        val whey = response.foods[1]
        assertEquals("PulseLab", whey.brandName)
        assertEquals(120.0, whey.servings[0].nutrition.caloriesKcal, 0.001)
        assertEquals(26.0, whey.servings[0].nutrition.proteinGrams, 0.001)
    }

    @Test
    fun parseErrorPayload_extractsCode21AndIpAddress() {
        val raw = """{"error": {"code": 21, "message": "Invalid IP address detected: '152.57.65.186'"}}"""
        val error = FatSecretJsonParser.parseErrorPayload(raw)
        assertNotNull(error)
        assertEquals(21, error!!.code)
        assertEquals("152.57.65.186", FatSecretJsonParser.extractIpAddress(error.message))
    }

    @Test
    fun extractIpAddress_returnsNullWhenAbsent() {
        assertNull(FatSecretJsonParser.extractIpAddress("Invalid request signature"))
    }
}
