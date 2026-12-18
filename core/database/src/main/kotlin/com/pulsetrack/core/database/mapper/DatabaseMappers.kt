package com.pulsetrack.core.database.mapper

import com.pulsetrack.core.database.entity.CounterTapLogEntity
import com.pulsetrack.core.database.entity.HydrationLogEntity
import com.pulsetrack.core.database.entity.LocationPointEntity
import com.pulsetrack.core.database.entity.PrivacyZoneEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.entity.UserProfileEntity
import com.pulsetrack.core.database.entity.UtilityItemEntity
import com.pulsetrack.core.database.entity.UtilityProfileEntity
import com.pulsetrack.core.database.entity.VesselPresetEntity
import com.pulsetrack.core.database.entity.WeightLogEntity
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

private inline fun <reified T : Enum<T>> safeEnumValueOf(raw: String, fallback: T): T =
    runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)

fun UserProfileEntity.toModel(): UserProfile = UserProfile(
    id = id,
    name = name,
    ageYears = ageYears,
    gender = safeEnumValueOf(gender, Gender.UNSPECIFIED),
    heightCm = heightCm,
    weightKg = weightKg,
    dailyStepGoal = dailyStepGoal,
    dailyActiveCalorieGoal = dailyActiveCalorieGoal,
    dailyHydrationBaseOverrideMl = dailyHydrationBaseOverrideMl,
    unitSystem = safeEnumValueOf(unitSystem, UnitSystem.METRIC),
    activityMultiplier = activityMultiplier,
    updatedAtEpochMs = updatedAtEpochMs,
)

fun UserProfile.toEntity(): UserProfileEntity = UserProfileEntity(
    id = id,
    name = name,
    ageYears = ageYears,
    gender = gender.name,
    heightCm = heightCm,
    weightKg = weightKg,
    dailyStepGoal = dailyStepGoal,
    dailyActiveCalorieGoal = dailyActiveCalorieGoal,
    dailyHydrationBaseOverrideMl = dailyHydrationBaseOverrideMl,
    unitSystem = unitSystem.name,
    activityMultiplier = activityMultiplier,
    updatedAtEpochMs = updatedAtEpochMs,
)

fun WeightLogEntity.toModel(): WeightLog = WeightLog(
    id = id,
    weightKg = weightKg,
    recordedAtEpochMs = recordedAtEpochMs,
    note = note,
)

fun WeightLog.toEntity(): WeightLogEntity = WeightLogEntity(
    id = id,
    weightKg = weightKg,
    recordedAtEpochMs = recordedAtEpochMs,
    note = note,
)

fun TrackingSessionEntity.toModel(): TrackingSession = TrackingSession(
    id = id,
    activityType = safeEnumValueOf(activityType, ActivityType.WALKING),
    startedAtEpochMs = startedAtEpochMs,
    endedAtEpochMs = endedAtEpochMs,
    activeDurationMs = activeDurationMs,
    distanceMeters = distanceMeters,
    steps = steps,
    elevationGainMeters = elevationGainMeters,
    elevationLossMeters = elevationLossMeters,
    activeCaloriesKcal = activeCaloriesKcal,
    averagePaceSecPerKm = averagePaceSecPerKm,
    maxSpeedMps = maxSpeedMps,
    elevationSource = safeEnumValueOf(elevationSource, ElevationSource.NONE),
    isCompleted = isCompleted,
    notes = notes,
    title = title,
    sessionKind = safeEnumValueOf(sessionKind, SessionKind.ACTIVITY_SESSION),
    movingDurationMs = if (movingDurationMs > 0L) movingDurationMs else activeDurationMs,
    perceivedEffort = perceivedEffort,
)

fun TrackingSession.toEntity(): TrackingSessionEntity = TrackingSessionEntity(
    id = id,
    activityType = activityType.name,
    startedAtEpochMs = startedAtEpochMs,
    endedAtEpochMs = endedAtEpochMs,
    activeDurationMs = activeDurationMs,
    distanceMeters = distanceMeters,
    steps = steps,
    elevationGainMeters = elevationGainMeters,
    elevationLossMeters = elevationLossMeters,
    activeCaloriesKcal = activeCaloriesKcal,
    averagePaceSecPerKm = averagePaceSecPerKm,
    maxSpeedMps = maxSpeedMps,
    elevationSource = elevationSource.name,
    isCompleted = isCompleted,
    notes = notes,
    title = title,
    sessionKind = sessionKind.name,
    movingDurationMs = movingDurationMs,
    perceivedEffort = perceivedEffort,
)

fun LocationPointEntity.toModel(): LocationPoint = LocationPoint(
    id = id,
    sessionId = sessionId,
    latitude = latitude,
    longitude = longitude,
    altitudeMeters = altitudeMeters,
    barometricAltitudeMeters = barometricAltitudeMeters,
    accuracyMeters = accuracyMeters,
    speedMps = speedMps,
    recordedAtEpochMs = recordedAtEpochMs,
    isMaskedByPrivacyZone = isMaskedByPrivacyZone,
)

fun LocationPoint.toEntity(): LocationPointEntity = LocationPointEntity(
    id = id,
    sessionId = sessionId,
    latitude = latitude,
    longitude = longitude,
    altitudeMeters = altitudeMeters,
    barometricAltitudeMeters = barometricAltitudeMeters,
    accuracyMeters = accuracyMeters,
    speedMps = speedMps,
    recordedAtEpochMs = recordedAtEpochMs,
    isMaskedByPrivacyZone = isMaskedByPrivacyZone,
)

fun HydrationLogEntity.toModel(): HydrationLog = HydrationLog(
    id = id,
    amountMl = amountMl,
    effectiveMl = effectiveMl,
    drinkType = safeEnumValueOf(drinkType, DrinkType.WATER),
    vesselName = vesselName,
    loggedAtEpochMs = loggedAtEpochMs,
)

fun HydrationLog.toEntity(): HydrationLogEntity = HydrationLogEntity(
    id = id,
    amountMl = amountMl,
    effectiveMl = effectiveMl,
    drinkType = drinkType.name,
    vesselName = vesselName,
    loggedAtEpochMs = loggedAtEpochMs,
)

fun VesselPresetEntity.toModel(): VesselPreset = VesselPreset(
    id = id,
    name = name,
    volumeMl = volumeMl,
    defaultDrinkType = safeEnumValueOf(defaultDrinkType, DrinkType.WATER),
    iconKey = iconKey,
    sortOrder = sortOrder,
)

fun VesselPreset.toEntity(): VesselPresetEntity = VesselPresetEntity(
    id = id,
    name = name,
    volumeMl = volumeMl,
    defaultDrinkType = defaultDrinkType.name,
    iconKey = iconKey,
    sortOrder = sortOrder,
)

fun UtilityProfileEntity.toModel(): UtilityProfile = UtilityProfile(
    id = id,
    name = name,
    iconKey = iconKey,
    sortOrder = sortOrder,
    isDefault = isDefault,
)

fun UtilityProfile.toEntity(): UtilityProfileEntity = UtilityProfileEntity(
    id = id,
    name = name,
    iconKey = iconKey,
    sortOrder = sortOrder,
    isDefault = isDefault,
)

fun UtilityItemEntity.toModel(): UtilityItem = UtilityItem(
    id = id,
    profileId = profileId,
    name = name,
    type = safeEnumValueOf(type, UtilityItemType.STOPWATCH),
    sortOrder = sortOrder,
    configJson = configJson,
    isPinned = isPinned,
    createdAtEpochMs = createdAtEpochMs,
)

fun UtilityItem.toEntity(): UtilityItemEntity = UtilityItemEntity(
    id = id,
    profileId = profileId,
    name = name,
    type = type.name,
    sortOrder = sortOrder,
    configJson = configJson,
    isPinned = isPinned,
    createdAtEpochMs = createdAtEpochMs,
)

fun CounterTapLogEntity.toModel(): CounterTapLog = CounterTapLog(
    id = id,
    utilityItemId = utilityItemId,
    delta = delta,
    resultingValue = resultingValue,
    tappedAtEpochMs = tappedAtEpochMs,
)

fun CounterTapLog.toEntity(): CounterTapLogEntity = CounterTapLogEntity(
    id = id,
    utilityItemId = utilityItemId,
    delta = delta,
    resultingValue = resultingValue,
    tappedAtEpochMs = tappedAtEpochMs,
)

fun PrivacyZoneEntity.toModel(): PrivacyZone = PrivacyZone(
    id = id,
    label = label,
    centerLatitude = centerLatitude,
    centerLongitude = centerLongitude,
    radiusMeters = radiusMeters,
    isEnabled = isEnabled,
    createdAtEpochMs = createdAtEpochMs,
)

fun PrivacyZone.toEntity(): PrivacyZoneEntity = PrivacyZoneEntity(
    id = id,
    label = label,
    centerLatitude = centerLatitude,
    centerLongitude = centerLongitude,
    radiusMeters = radiusMeters,
    isEnabled = isEnabled,
    createdAtEpochMs = createdAtEpochMs,
)
