package com.pulsetrack.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.pulsetrack.core.database.DatabaseSeeder
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.feature.hydration.HydrationReminderScheduling
import com.pulsetrack.feature.utility.worker.DailyCounterResetScheduler
import com.pulsetrack.feature.widgets.worker.WidgetUpdateScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltAndroidApp
class PulseTrackApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var databaseSeeder: DatabaseSeeder

    @Inject
    lateinit var userPreferencesDataStore: UserPreferencesDataStore

    @Inject
    lateinit var dailyCounterResetScheduler: DailyCounterResetScheduler

    @Inject
    lateinit var hydrationReminderScheduler: HydrationReminderScheduling

    @Inject
    lateinit var widgetUpdateScheduler: WidgetUpdateScheduler

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            runCatching {
                databaseSeeder.seedIfEmpty()
            }
            runCatching {
                dailyCounterResetScheduler.scheduleDailyReset()
            }
            runCatching {
                val prefs = userPreferencesDataStore.preferences.first()
                hydrationReminderScheduler.syncReminderSchedule(
                    enabled = prefs.hydrationReminderEnabled,
                    intervalMinutes = prefs.hydrationReminderIntervalMinutes,
                )
            }
            runCatching {
                widgetUpdateScheduler.schedulePeriodicRefresh()
            }
        }
    }
}
