package com.pulsetrack.feature.utility.data

import android.content.Context
import androidx.core.content.ContextCompat
import com.pulsetrack.core.model.TimerConfig
import com.pulsetrack.core.model.TimerState
import com.pulsetrack.core.sensors.UtilityTimerController
import com.pulsetrack.core.sensors.UtilityTimerService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow

/**
 * Abstraction bridging `:feature:utility` UI/ViewModel with `:core:sensors`'s
 * [UtilityTimerController] and [UtilityTimerService].
 */
interface TimerServiceGateway {
    val timerState: StateFlow<TimerState>
    val currentConfig: StateFlow<TimerConfig>

    fun startTimer(itemId: Long, config: TimerConfig)
    fun pauseTimer()
    fun resumeTimer()
    fun skipStage()
    fun resetTimer(itemId: Long, config: TimerConfig)
    fun stopTimer()
}

@Singleton
class AndroidTimerServiceGateway @Inject constructor(
    @ApplicationContext private val context: Context,
    private val timerController: UtilityTimerController,
) : TimerServiceGateway {

    override val timerState: StateFlow<TimerState> = timerController.timerState
    override val currentConfig: StateFlow<TimerConfig> = timerController.currentConfig

    override fun startTimer(itemId: Long, config: TimerConfig) {
        val intent = UtilityTimerService.createStartIntent(
            context = context,
            config = config,
            itemId = itemId,
        )
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure {
            // Graceful fallback when foreground service promotion is disallowed in restricted context.
            timerController.configure(itemId = itemId, config = config)
            timerController.start()
        }
    }

    override fun pauseTimer() {
        timerController.pause()
        runCatching {
            context.startService(UtilityTimerService.createPauseIntent(context))
        }
    }

    override fun resumeTimer() {
        runCatching {
            ContextCompat.startForegroundService(
                context,
                UtilityTimerService.createResumeIntent(context),
            )
        }.onFailure {
            timerController.resume()
        }
    }

    override fun skipStage() {
        val launched = runCatching {
            context.startService(UtilityTimerService.createSkipStageIntent(context)) != null
        }.getOrDefault(false)
        if (!launched) {
            timerController.skipStage()
        }
    }

    override fun resetTimer(itemId: Long, config: TimerConfig) {
        runCatching {
            context.startService(UtilityTimerService.createStopIntent(context))
        }
        timerController.configure(itemId = itemId, config = config)
    }

    override fun stopTimer() {
        timerController.stop()
        runCatching {
            context.startService(UtilityTimerService.createStopIntent(context))
        }
    }
}
