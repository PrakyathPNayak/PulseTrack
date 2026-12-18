package com.pulsetrack.core.sensors

import com.pulsetrack.core.model.TimerConfig
import com.pulsetrack.core.model.TimerState
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Application-scoped singleton coordinating timer state and cue events between
 * UI ViewModels and [UtilityTimerService].
 */
@Singleton
class UtilityTimerController @Inject constructor(
    clock: Clock,
) {
    private val lock = Any()
    private val engine = UtilityTimerEngine(clock = clock)

    private val _timerState = MutableStateFlow(engine.state)
    val timerState: StateFlow<TimerState> = _timerState.asStateFlow()

    private val _currentConfig = MutableStateFlow(engine.config)
    val currentConfig: StateFlow<TimerConfig> = _currentConfig.asStateFlow()

    private val _cueEvents = MutableSharedFlow<TimerCueEvent>(
        replay = 0,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val cueEvents: SharedFlow<TimerCueEvent> = _cueEvents.asSharedFlow()

    fun configure(itemId: Long = 0L, config: TimerConfig): TimerState = synchronized(lock) {
        val state = engine.configure(itemId = itemId, config = config)
        _currentConfig.value = engine.config
        _timerState.value = state
        state
    }

    fun start(): List<TimerCueEvent> = synchronized(lock) {
        val events = engine.start()
        _timerState.value = engine.state
        events.forEach { _cueEvents.tryEmit(it) }
        events
    }

    fun pause(): TimerState = synchronized(lock) {
        val state = engine.pause()
        _timerState.value = state
        state
    }

    fun resume(): List<TimerCueEvent> = synchronized(lock) {
        val events = engine.resume()
        _timerState.value = engine.state
        events.forEach { _cueEvents.tryEmit(it) }
        events
    }

    fun togglePlayPause(): List<TimerCueEvent> = synchronized(lock) {
        if (engine.state.isRunning) {
            engine.pause()
            _timerState.value = engine.state
            emptyList()
        } else {
            val events = engine.start()
            _timerState.value = engine.state
            events.forEach { _cueEvents.tryEmit(it) }
            events
        }
    }

    fun skipStage(): List<TimerCueEvent> = synchronized(lock) {
        val events = engine.skipStage()
        _timerState.value = engine.state
        events.forEach { _cueEvents.tryEmit(it) }
        events
    }

    fun reset(): TimerState = synchronized(lock) {
        val state = engine.reset()
        _timerState.value = state
        state
    }

    fun stop(): TimerState = synchronized(lock) {
        val state = engine.stop()
        _timerState.value = state
        state
    }

    fun tick(): List<TimerCueEvent> = synchronized(lock) {
        val events = engine.tick()
        _timerState.value = engine.state
        events.forEach { _cueEvents.tryEmit(it) }
        events
    }
}
