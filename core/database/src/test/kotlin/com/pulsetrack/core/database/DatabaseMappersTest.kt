package com.pulsetrack.core.database

import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.mapper.toEntity
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.CounterTapLog
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.LocationPoint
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
}
