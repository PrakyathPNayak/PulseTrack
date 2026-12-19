package com.pulsetrack.core.database

import com.pulsetrack.core.database.entity.CachedFoodEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.mapper.toEntity
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.CounterTapLog
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.FoodItem
import com.pulsetrack.core.model.FoodServing
import com.pulsetrack.core.model.FoodSource
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.MealType
import com.pulsetrack.core.model.NutritionFacts
import com.pulsetrack.core.model.NutritionLog
import com.pulsetrack.core.model.PrivacyZone
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.model.UtilityItem
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.core.model.UtilityProfile
import com.pulsetrack.core.model.VesselPreset
import com.pulsetrack.core.model.WeightLog
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Test

class DatabaseMappersTest {

    @Test
    fun `all domain models round trip through room entities without data loss`() {
        val profile = UserProfile(
            id = 1L,
            name = "Maya",
            ageYears = 31,
            gender = Gender.FEMALE,
            heightCm = 168.5,
            weightKg = 62.3,
            dailyStepGoal = 12_000,
            dailyActiveCalorieGoal = 650,
            dailyHydrationBaseOverrideMl = 2600,
            unitSystem = UnitSystem.IMPERIAL,
            activityMultiplier = 1.55,
            updatedAtEpochMs = 1_700_000_000_000L,
        )
        assertEquals(profile, profile.toEntity().toModel())

        val weight = WeightLog(id = 4L, weightKg = 62.1, recordedAtEpochMs = 1000L, note = "Morning")
        assertEquals(weight, weight.toEntity().toModel())

        val session = TrackingSession(
            id = 9L,
            activityType = ActivityType.HIKING,
            startedAtEpochMs = 2000L,
            endedAtEpochMs = 5600_000L,
            activeDurationMs = 3_500_000L,
            distanceMeters = 8_420.5,
            steps = 11_230,
            elevationGainMeters = 412.0,
            elevationLossMeters = 398.5,
            activeCaloriesKcal = 584.2,
            averagePaceSecPerKm = 415.6,
            maxSpeedMps = 3.1,
            elevationSource = ElevationSource.BAROMETER,
            isCompleted = true,
            notes = "Ridge loop",
            title = "Morning Ridge Hike",
            sessionKind = SessionKind.LOCATION_HISTORY,
            movingDurationMs = 3_120_000L,
            perceivedEffort = 8,
        )
        assertEquals(session, session.toEntity().toModel())

        val point = LocationPoint(
            id = 12L,
            sessionId = 9L,
            latitude = 37.7749,
            longitude = -122.4194,
            altitudeMeters = 45.2,
            barometricAltitudeMeters = 46.0,
            accuracyMeters = 4.5f,
            speedMps = 2.8f,
            recordedAtEpochMs = 2500L,
            isMaskedByPrivacyZone = true,
        )
        assertEquals(point, point.toEntity().toModel())

        val hydration = HydrationLog(
            id = 5L,
            amountMl = 500,
            effectiveMl = 550,
            drinkType = DrinkType.ELECTROLYTES,
            vesselName = "Gym Bottle",
            loggedAtEpochMs = 3000L,
        )
        assertEquals(hydration, hydration.toEntity().toModel())

        val vessel = VesselPreset(
            id = 2L,
            name = "Thermos",
            volumeMl = 600,
            defaultDrinkType = DrinkType.TEA_COFFEE,
            iconKey = "coffee",
            sortOrder = 2,
        )
        assertEquals(vessel, vessel.toEntity().toModel())

        val utilityProfile = UtilityProfile(id = 3L, name = "Track", iconKey = "bolt", sortOrder = 1, isDefault = false)
        assertEquals(utilityProfile, utilityProfile.toEntity().toModel())

        val utilityItem = UtilityItem(
            id = 7L,
            profileId = 3L,
            name = "400m Repeats",
            type = UtilityItemType.TIMER,
            sortOrder = 0,
            configJson = """{"mode":"HIIT"}""",
            isPinned = true,
            createdAtEpochMs = 4000L,
        )
        assertEquals(utilityItem, utilityItem.toEntity().toModel())

        val tapLog = CounterTapLog(id = 8L, utilityItemId = 7L, delta = 10, resultingValue = 50, tappedAtEpochMs = 4500L)
        assertEquals(tapLog, tapLog.toEntity().toModel())

        val zone = PrivacyZone(
            id = 11L,
            label = "Home",
            centerLatitude = 37.78,
            centerLongitude = -122.41,
            radiusMeters = 300.0,
            isEnabled = true,
            createdAtEpochMs = 5000L,
        )
        assertEquals(zone, zone.toEntity().toModel())
    }

    @Test
    fun `legacy tracking session entity infers movingDurationMs from activeDurationMs when zero`() {
        val legacyEntity = TrackingSessionEntity(
            id = 42L,
            activityType = ActivityType.RUNNING.name,
            startedAtEpochMs = 10_000L,
            endedAtEpochMs = 1_810_000L,
            activeDurationMs = 1_800_000L,
            distanceMeters = 5_000.0,
            steps = 5_500,
            elevationGainMeters = 50.0,
            elevationLossMeters = 48.0,
            activeCaloriesKcal = 350.0,
            averagePaceSecPerKm = 360.0,
            maxSpeedMps = 3.5,
            elevationSource = ElevationSource.GPS.name,
            isCompleted = true,
            notes = "Legacy run",
            title = "",
            sessionKind = "UNKNOWN_KIND",
            movingDurationMs = 0L,
            perceivedEffort = null,
        )

        val model = legacyEntity.toModel()
        assertEquals(1_800_000L, model.movingDurationMs)
        assertEquals(SessionKind.ACTIVITY_SESSION, model.sessionKind)
        assertEquals("", model.title)
        assertEquals(null, model.perceivedEffort)
    }

    @Test
    fun `nutrition log and cached food round trip through entities and handle invalid json`() {
        val facts = NutritionFacts(
            caloriesKcal = 250.0,
            proteinGrams = 22.0,
            carbsGrams = 24.0,
            fatGrams = 7.0,
            saturatedFatGrams = 2.0,
            polyunsaturatedFatGrams = 1.5,
            monounsaturatedFatGrams = 2.5,
            transFatGrams = 0.0,
            cholesterolMg = 45.0,
            sodiumMg = 320.0,
            potassiumMg = 410.0,
            fiberGrams = 4.0,
            sugarGrams = 6.0,
            addedSugarsGrams = 2.0,
            vitaminAMcg = 80.0,
            vitaminCMg = 15.0,
            vitaminDMcg = 1.5,
            calciumMg = 120.0,
            ironMg = 2.4,
        )
        val nutritionLog = NutritionLog(
            id = 17L,
            foodId = "fs-42",
            foodName = "Greek Yogurt Bowl",
            brandName = "Chobani",
            mealType = MealType.BREAKFAST,
            servingDescription = "1 bowl (220g)",
            servingsCount = 1.5,
            nutrition = facts,
            source = FoodSource.FATSECRET,
            loggedAtEpochMs = 1_700_000_000_000L,
        )
        assertEquals(nutritionLog, nutritionLog.toEntity().toModel())

        val foodItem = FoodItem(
            foodId = "fs-42",
            name = "Greek Yogurt Bowl",
            brandName = "Chobani",
            foodType = "Brand",
            source = FoodSource.FATSECRET,
            servings = persistentListOf(
                FoodServing(
                    servingId = "s-1",
                    description = "1 cup",
                    metricAmount = 227.0,
                    metricUnit = "g",
                    numberOfUnits = 1.0,
                    measurementDescription = "cup",
                    nutrition = facts,
                    isDefault = true,
                ),
            ),
            isFavorite = true,
            foodUrl = "https://foods.fatsecret.com/42",
            allergens = persistentListOf("Milk"),
            preferences = persistentListOf("Vegetarian"),
        )
        assertEquals(foodItem, foodItem.toEntity(lastUsedEpochMs = 999L).toModel())

        val malformed = CachedFoodEntity(
            foodId = "bad-json",
            name = "Corrupt Entry",
            brandName = null,
            foodType = "Generic",
            source = "UNKNOWN_SOURCE",
            servingsJson = "{not valid json",
            allergensJson = "bad",
            preferencesJson = "bad",
            foodUrl = null,
            isFavorite = false,
            lastUsedEpochMs = 0L,
        ).toModel()
        assertEquals(FoodSource.FATSECRET, malformed.source)
        assertEquals(0, malformed.servings.size)
        assertEquals(0, malformed.allergens.size)
        assertEquals(0, malformed.preferences.size)
    }
}
