package com.pulsetrack.core.sensors

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.pulsetrack.core.model.TimerConfig
import com.pulsetrack.core.model.TimerState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import javax.inject.Inject

/**
 * Android 14+ Foreground Service (`specialUse`) driving countdown, HIIT/Tabata/EMOM,
 * and chained multi-stage timers with live notification actions, TTS voice cues,
 * and distinct haptic patterns.
 */
@AndroidEntryPoint
class UtilityTimerService : LifecycleService() {

    @Inject
    lateinit var timerController: UtilityTimerController

    private var notificationManager: NotificationManager? = null
    private var cueFeedback: TimerCueFeedback? = null
    private var tickerJob: Job? = null
    private var cueCollectorJob: Job? = null
    private var isForegroundActive = false

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        cueFeedback = TimerCueFeedback(this)
        ensureNotificationChannel()
        startCueCollector()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                val configJson = intent.getStringExtra(EXTRA_TIMER_CONFIG_JSON)
                val itemId = intent.getLongExtra(EXTRA_ITEM_ID, 0L)
                if (!configJson.isNullOrBlank()) {
                    runCatching { json.decodeFromString<TimerConfig>(configJson) }
                        .getOrNull()
                        ?.let { config -> timerController.configure(itemId = itemId, config = config) }
                }
                timerController.start()
                promoteToForegroundSafely(timerController.timerState.value)
                startTickerLoop()
            }

            ACTION_PAUSE -> {
                timerController.pause()
                updateNotification(timerController.timerState.value)
            }

            ACTION_RESUME -> {
                timerController.resume()
                promoteToForegroundSafely(timerController.timerState.value)
                startTickerLoop()
            }

            ACTION_TOGGLE -> {
                timerController.togglePlayPause()
                val state = timerController.timerState.value
                if (state.isRunning) {
                    promoteToForegroundSafely(state)
                    startTickerLoop()
                } else {
                    updateNotification(state)
                }
            }

            ACTION_SKIP_STAGE -> {
                timerController.skipStage()
                val state = timerController.timerState.value
                if (state.isCompleted) {
                    scheduleStopAfterCompletion()
                } else {
                    updateNotification(state)
                }
            }

            ACTION_STOP -> {
                handleStop()
            }
        }
        return START_STICKY
    }

    private fun startCueCollector() {
        cueCollectorJob?.cancel()
        cueCollectorJob = lifecycleScope.launch {
            timerController.cueEvents.collect { event ->
                cueFeedback?.dispatch(event, timerController.currentConfig.value)
            }
        }
    }

    private fun startTickerLoop() {
        tickerJob?.cancel()
        tickerJob = lifecycleScope.launch {
            while (isActive) {
                delay(TICK_INTERVAL_MS)
                timerController.tick()
                val state = timerController.timerState.value
                updateNotification(state)
                if (state.isCompleted) {
                    scheduleStopAfterCompletion()
                    break
                }
                if (!state.isRunning) {
                    break
                }
            }
        }
    }

    private fun scheduleStopAfterCompletion() {
        lifecycleScope.launch {
            delay(COMPLETION_GRACE_MS)
            val current = timerController.timerState.value
            if (!current.isRunning && current.isCompleted) {
                stopForegroundAndSelf()
            }
        }
    }

    private fun handleStop() {
        tickerJob?.cancel()
        tickerJob = null
        timerController.stop()
        stopForegroundAndSelf()
    }

    private fun stopForegroundAndSelf() {
        if (isForegroundActive) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForegroundActive = false
        }
        stopSelf()
    }

    private fun promoteToForegroundSafely(state: TimerState) {
        val notification = buildNotification(state)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                serviceType,
            )
            isForegroundActive = true
        } catch (se: SecurityException) {
            Log.w(TAG, "Foreground promotion for UtilityTimerService denied", se)
            isForegroundActive = false
        } catch (e: Exception) {
            Log.w(TAG, "Unable to promote UtilityTimerService to foreground", e)
            isForegroundActive = false
        }
    }

    private fun ensureNotificationChannel() {
        val manager = notificationManager ?: return
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "Workout & Interval Timers",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Displays active countdown, HIIT, and chained workout timer stages"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun updateNotification(state: TimerState) {
        if (!isForegroundActive) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            notificationManager?.notify(NOTIFICATION_ID, buildNotification(state))
        }
    }

    private fun buildNotification(state: TimerState): Notification {
        val stageProgress = if (state.totalStages > 1) {
            " (${state.currentStageIndex + 1}/${state.totalStages})"
        } else {
            ""
        }
        val title = if (state.isCompleted) {
            "Timer Complete"
        } else {
            "${state.currentStageLabel}$stageProgress"
        }

        val timeText = formatRemainingTime(state.remainingMs)
        val statusSuffix = when {
            state.isCompleted -> "Done"
            state.isRunning -> "Running"
            else -> "Paused"
        }
        val contentText = "$timeText  •  $statusSuffix"

        val toggleIntent = if (state.isRunning) createPauseIntent(this) else createResumeIntent(this)
        val toggleLabel = if (state.isRunning) "Pause" else "Resume"

        val maxProgress = (state.totalStageMs / 100L).toInt().coerceAtLeast(1)
        val elapsedProgress = ((state.totalStageMs - state.remainingMs) / 100L)
            .toInt()
            .coerceIn(0, maxProgress)

        val builder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(contentText)
            .setProgress(maxProgress, elapsedProgress, false)
            .setOngoing(!state.isCompleted)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                0,
                toggleLabel,
                servicePendingIntent(REQ_TOGGLE, toggleIntent),
            )
            .addAction(
                0,
                "Skip",
                servicePendingIntent(REQ_SKIP, createSkipStageIntent(this)),
            )
            .addAction(
                0,
                "Stop",
                servicePendingIntent(REQ_STOP, createStopIntent(this)),
            )

        packageManager.getLaunchIntentForPackage(packageName)?.let { launchIntent ->
            val contentPi = PendingIntent.getActivity(
                this,
                REQ_CONTENT,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.setContentIntent(contentPi)
        }

        return builder.build()
    }

    private fun servicePendingIntent(requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    override fun onDestroy() {
        tickerJob?.cancel()
        cueCollectorJob?.cancel()
        cueFeedback?.release()
        cueFeedback = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "UtilityTimerService"

        const val NOTIFICATION_CHANNEL_ID = "pulsetrack_utility_timer"
        const val NOTIFICATION_ID = 1002

        const val ACTION_START = "com.pulsetrack.core.sensors.action.TIMER_START"
        const val ACTION_PAUSE = "com.pulsetrack.core.sensors.action.TIMER_PAUSE"
        const val ACTION_RESUME = "com.pulsetrack.core.sensors.action.TIMER_RESUME"
        const val ACTION_TOGGLE = "com.pulsetrack.core.sensors.action.TIMER_TOGGLE"
        const val ACTION_SKIP_STAGE = "com.pulsetrack.core.sensors.action.TIMER_SKIP_STAGE"
        const val ACTION_STOP = "com.pulsetrack.core.sensors.action.TIMER_STOP"

        const val EXTRA_TIMER_CONFIG_JSON = "extra_timer_config_json"
        const val EXTRA_ITEM_ID = "extra_item_id"

        private const val TICK_INTERVAL_MS = 200L
        private const val COMPLETION_GRACE_MS = 2_500L

        private const val REQ_CONTENT = 200
        private const val REQ_TOGGLE = 201
        private const val REQ_SKIP = 202
        private const val REQ_STOP = 203

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun createStartIntent(
            context: Context,
            config: TimerConfig? = null,
            itemId: Long = 0L,
        ): Intent = Intent(context, UtilityTimerService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_ITEM_ID, itemId)
            if (config != null) {
                putExtra(EXTRA_TIMER_CONFIG_JSON, json.encodeToString(config))
            }
        }

        fun createPauseIntent(context: Context): Intent =
            Intent(context, UtilityTimerService::class.java).apply { action = ACTION_PAUSE }

        fun createResumeIntent(context: Context): Intent =
            Intent(context, UtilityTimerService::class.java).apply { action = ACTION_RESUME }

        fun createSkipStageIntent(context: Context): Intent =
            Intent(context, UtilityTimerService::class.java).apply { action = ACTION_SKIP_STAGE }

        fun createStopIntent(context: Context): Intent =
            Intent(context, UtilityTimerService::class.java).apply { action = ACTION_STOP }

        internal fun formatRemainingTime(remainingMs: Long): String {
            val totalSeconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
    }
}
