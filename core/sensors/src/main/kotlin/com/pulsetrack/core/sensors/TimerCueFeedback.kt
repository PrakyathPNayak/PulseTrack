package com.pulsetrack.core.sensors

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.util.Log
import com.pulsetrack.core.model.TimerConfig
import java.util.Locale

/**
 * Delivers spoken TTS cues and distinct haptic vibration patterns for timer events,
 * degrading gracefully if TTS or vibrator hardware is unavailable.
 */
class TimerCueFeedback(
    context: Context,
) {
    private val appContext = context.applicationContext
    private var textToSpeech: TextToSpeech? = null
    private var isTtsReady = false
    private var pendingSpeech: String? = null

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    init {
        initTtsSafely()
    }

    private fun initTtsSafely() {
        runCatching {
            textToSpeech = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val langResult = runCatching {
                        textToSpeech?.setLanguage(Locale.getDefault())
                    }.getOrNull()
                    isTtsReady = langResult != TextToSpeech.LANG_MISSING_DATA &&
                        langResult != TextToSpeech.LANG_NOT_SUPPORTED
                    if (isTtsReady) {
                        pendingSpeech?.let { queued ->
                            pendingSpeech = null
                            speakInternal(queued)
                        }
                    }
                } else {
                    isTtsReady = false
                }
            }
        }.onFailure { error ->
            Log.w(TAG, "TTS engine unavailable; continuing with haptics only", error)
            isTtsReady = false
            textToSpeech = null
        }
    }

    fun dispatch(event: TimerCueEvent, config: TimerConfig) {
        when (event) {
            is TimerCueEvent.StageChanged -> {
                if (config.soundEnabled) speak(event.speechText)
                if (config.vibrationEnabled) vibratePattern(STAGE_CHANGE_PATTERN, STAGE_CHANGE_AMPLITUDES)
            }

            is TimerCueEvent.CountdownWarning -> {
                if (config.soundEnabled) speak(event.speechText)
                if (config.vibrationEnabled) vibrateOneShot(WARNING_PULSE_MS, 180)
            }

            is TimerCueEvent.CountdownTick -> {
                if (config.vibrationEnabled) vibrateOneShot(TICK_PULSE_MS, 120)
            }

            is TimerCueEvent.Completed -> {
                if (config.soundEnabled) speak(event.speechText)
                if (config.vibrationEnabled) vibratePattern(COMPLETION_PATTERN, COMPLETION_AMPLITUDES)
            }
        }
    }

    private fun speak(text: String) {
        if (text.isBlank()) return
        if (isTtsReady) {
            speakInternal(text)
        } else {
            pendingSpeech = text
        }
    }

    private fun speakInternal(text: String) {
        runCatching {
            textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "pulsetrack_timer_${System.nanoTime()}")
        }.onFailure { error ->
            Log.w(TAG, "TTS speak failed", error)
        }
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            val effect = VibrationEffect.createOneShot(
                durationMs,
                if (v.hasAmplitudeControl()) amplitude else VibrationEffect.DEFAULT_AMPLITUDE,
            )
            v.vibrate(effect)
        }.onFailure { error ->
            Log.w(TAG, "Vibration failed", error)
        }
    }

    private fun vibratePattern(timings: LongArray, amplitudes: IntArray) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            val effect = if (v.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            v.vibrate(effect)
        }.onFailure { error ->
            Log.w(TAG, "Waveform vibration failed", error)
        }
    }

    fun release() {
        pendingSpeech = null
        isTtsReady = false
        runCatching {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        }
        textToSpeech = null
    }

    companion object {
        private const val TAG = "TimerCueFeedback"

        private const val TICK_PULSE_MS = 45L
        private const val WARNING_PULSE_MS = 95L

        private val STAGE_CHANGE_PATTERN = longArrayOf(0L, 140L, 80L, 140L)
        private val STAGE_CHANGE_AMPLITUDES = intArrayOf(0, 220, 0, 220)

        private val COMPLETION_PATTERN = longArrayOf(0L, 220L, 100L, 220L, 100L, 420L)
        private val COMPLETION_AMPLITUDES = intArrayOf(0, 255, 0, 255, 0, 255)
    }
}
