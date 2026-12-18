package com.pulsetrack.core.database

import com.pulsetrack.core.database.dao.HydrationDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.dao.UtilityDao
import com.pulsetrack.core.database.entity.UtilityItemEntity
import com.pulsetrack.core.database.entity.UtilityProfileEntity
import com.pulsetrack.core.database.entity.VesselPresetEntity
import com.pulsetrack.core.database.mapper.toEntity
import com.pulsetrack.core.model.CounterConfig
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.TimerConfig
import com.pulsetrack.core.model.TimerMode
import com.pulsetrack.core.model.TimerStage
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.model.UtilityItemType
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Singleton
class DatabaseSeeder @Inject constructor(
    private val userProfileDao: UserProfileDao,
    private val hydrationDao: HydrationDao,
    private val utilityDao: UtilityDao,
) {
    private val json = Json { encodeDefaults = true }

    suspend fun seedIfEmpty(nowEpochMs: Long = System.currentTimeMillis()) {
        if (userProfileDao.getProfile() == null) {
            userProfileDao.upsertProfile(
                UserProfile(updatedAtEpochMs = nowEpochMs).toEntity(),
            )
        }

        if (hydrationDao.getVesselPresets().isEmpty()) {
            hydrationDao.insertVesselPresets(
                listOf(
                    VesselPresetEntity(
                        name = "Glass",
                        volumeMl = 250,
                        defaultDrinkType = DrinkType.WATER.name,
                        iconKey = "local_drink",
                        sortOrder = 0,
                    ),
                    VesselPresetEntity(
                        name = "Bottle",
                        volumeMl = 500,
                        defaultDrinkType = DrinkType.WATER.name,
                        iconKey = "water_bottle",
                        sortOrder = 1,
                    ),
                    VesselPresetEntity(
                        name = "Gym Bottle",
                        volumeMl = 750,
                        defaultDrinkType = DrinkType.ELECTROLYTES.name,
                        iconKey = "sports_bar",
                        sortOrder = 2,
                    ),
                    VesselPresetEntity(
                        name = "Coffee",
                        volumeMl = 200,
                        defaultDrinkType = DrinkType.TEA_COFFEE.name,
                        iconKey = "coffee",
                        sortOrder = 3,
                    ),
                ),
            )
        }

        if (utilityDao.getProfiles().isEmpty()) {
            val gymId = utilityDao.insertProfile(
                UtilityProfileEntity(
                    name = "Gym",
                    iconKey = "fitness_center",
                    sortOrder = 0,
                    isDefault = true,
                ),
            )
            utilityDao.insertItem(
                UtilityItemEntity(
                    profileId = gymId,
                    name = "Rest Timer (90s)",
                    type = UtilityItemType.TIMER.name,
                    sortOrder = 0,
                    configJson = json.encodeToString(
                        TimerConfig(mode = TimerMode.COUNTDOWN, durationSeconds = 90),
                    ),
                    isPinned = true,
                    createdAtEpochMs = nowEpochMs,
                ),
            )
            utilityDao.insertItem(
                UtilityItemEntity(
                    profileId = gymId,
                    name = "Sets Completed",
                    type = UtilityItemType.COUNTER.name,
                    sortOrder = 1,
                    configJson = json.encodeToString(
                        CounterConfig(stepSize = 1, targetCount = 12, unitLabel = "sets"),
                    ),
                    isPinned = true,
                    createdAtEpochMs = nowEpochMs,
                ),
            )
            utilityDao.insertItem(
                UtilityItemEntity(
                    profileId = gymId,
                    name = "Workout Stopwatch",
                    type = UtilityItemType.STOPWATCH.name,
                    sortOrder = 2,
                    configJson = "{}",
                    isPinned = false,
                    createdAtEpochMs = nowEpochMs,
                ),
            )

            val hiitId = utilityDao.insertProfile(
                UtilityProfileEntity(
                    name = "HIIT",
                    iconKey = "bolt",
                    sortOrder = 1,
                    isDefault = false,
                ),
            )
            utilityDao.insertItem(
                UtilityItemEntity(
                    profileId = hiitId,
                    name = "Tabata 40/20",
                    type = UtilityItemType.TIMER.name,
                    sortOrder = 0,
                    configJson = json.encodeToString(
                        TimerConfig(
                            mode = TimerMode.HIIT,
                            workSeconds = 40,
                            restSeconds = 20,
                            rounds = 8,
                        ),
                    ),
                    isPinned = true,
                    createdAtEpochMs = nowEpochMs,
                ),
            )
            utilityDao.insertItem(
                UtilityItemEntity(
                    profileId = hiitId,
                    name = "Warmup + Sprint Chain",
                    type = UtilityItemType.TIMER.name,
                    sortOrder = 1,
                    configJson = json.encodeToString(
                        TimerConfig(
                            mode = TimerMode.CHAINED,
                            stages = listOf(
                                TimerStage(label = "Warmup", durationSeconds = 180, isRest = false),
                                TimerStage(label = "Sprint Block", durationSeconds = 60, isRest = false),
                                TimerStage(label = "Recovery", durationSeconds = 60, isRest = true),
                                TimerStage(label = "Cooldown", durationSeconds = 120, isRest = true),
                            ),
                        ),
                    ),
                    isPinned = false,
                    createdAtEpochMs = nowEpochMs,
                ),
            )

            val habitsId = utilityDao.insertProfile(
                UtilityProfileEntity(
                    name = "Daily Habits",
                    iconKey = "check_circle",
                    sortOrder = 2,
                    isDefault = false,
                ),
            )
            utilityDao.insertItem(
                UtilityItemEntity(
                    profileId = habitsId,
                    name = "Push-ups",
                    type = UtilityItemType.COUNTER.name,
                    sortOrder = 0,
                    configJson = json.encodeToString(
                        CounterConfig(stepSize = 10, targetCount = 100, resetDaily = true, unitLabel = "reps"),
                    ),
                    isPinned = false,
                    createdAtEpochMs = nowEpochMs,
                ),
            )
            utilityDao.insertItem(
                UtilityItemEntity(
                    profileId = habitsId,
                    name = "Mobility Stretch",
                    type = UtilityItemType.TIMER.name,
                    sortOrder = 1,
                    configJson = json.encodeToString(
                        TimerConfig(mode = TimerMode.COUNTDOWN, durationSeconds = 300),
                    ),
                    isPinned = false,
                    createdAtEpochMs = nowEpochMs,
                ),
            )
        }
    }
}
