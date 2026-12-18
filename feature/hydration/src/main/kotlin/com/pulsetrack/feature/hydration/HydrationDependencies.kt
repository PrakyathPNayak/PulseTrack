package com.pulsetrack.feature.hydration

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.pulsetrack.core.database.preferences.UserPreferences
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.sensors.HealthConnectAvailability
import com.pulsetrack.core.sensors.HealthConnectRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

interface HydrationPreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setHydrationReminder(enabled: Boolean, intervalMinutes: Int)
}

@Singleton
class DataStoreHydrationPreferencesRepository @Inject constructor(
    private val dataStore: UserPreferencesDataStore,
) : HydrationPreferencesRepository {
    override val preferences: Flow<UserPreferences> = dataStore.preferences

    override suspend fun setHydrationReminder(enabled: Boolean, intervalMinutes: Int) {
        dataStore.setHydrationReminder(enabled = enabled, intervalMinutes = intervalMinutes)
    }
}

/**
 * Optional two-way Health Connect write hook that safely no-ops when Health Connect
 * is unavailable or write permissions have not been granted.
 */
interface HydrationHealthSync {
    suspend fun writeHydrationIfAuthorized(volumeMl: Int, loggedAtEpochMs: Long)
}

@Singleton
class HealthConnectHydrationSync @Inject constructor(
    private val healthConnectRepository: HealthConnectRepository,
) : HydrationHealthSync {
    override suspend fun writeHydrationIfAuthorized(volumeMl: Int, loggedAtEpochMs: Long) {
        if (volumeMl <= 0) return
        if (healthConnectRepository.checkAvailability() != HealthConnectAvailability.Available) {
            return
        }
        // Safe best-effort sync; permission denials and transient failures are ignored cleanly.
        healthConnectRepository.writeHydration(
            volumeMl = volumeMl,
            startEpochMs = loggedAtEpochMs,
        )
    }
}

interface HydrationNotificationPoster {
    fun postHydrationReminder(title: String, message: String): Boolean
}

@Singleton
class AndroidHydrationNotificationPoster @Inject constructor(
    @ApplicationContext private val context: Context,
) : HydrationNotificationPoster {

    override fun postHydrationReminder(title: String, message: String): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return false
            }
        }

        val managerCompat = NotificationManagerCompat.from(context)
        if (!managerCompat.areNotificationsEnabled()) {
            return false
        }

        ensureNotificationChannel()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .build()

        return runCatching {
            managerCompat.notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    private fun ensureNotificationChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Smart hydration inactivity and post-workout recovery reminders"
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID: String = "pulsetrack_hydration_reminders"
        private const val CHANNEL_NAME: String = "Hydration Reminders"
        private const val NOTIFICATION_ID: Int = 4201
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class HydrationModule {

    @Binds
    @Singleton
    abstract fun bindHydrationPreferencesRepository(
        impl: DataStoreHydrationPreferencesRepository,
    ): HydrationPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindHydrationHealthSync(
        impl: HealthConnectHydrationSync,
    ): HydrationHealthSync

    @Binds
    @Singleton
    abstract fun bindHydrationReminderScheduling(
        impl: HydrationReminderScheduler,
    ): HydrationReminderScheduling

    @Binds
    @Singleton
    abstract fun bindHydrationNotificationPoster(
        impl: AndroidHydrationNotificationPoster,
    ): HydrationNotificationPoster
}
