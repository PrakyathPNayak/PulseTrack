package com.pulsetrack.core.sensors

import android.os.SystemClock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Injectable time abstraction enforcing monotonic clock usage for durations and
 * wall-clock timestamps strictly for persistence metadata.
 */
interface Clock {
    /** Monotonic milliseconds since boot (immune to NTP/timezone/DST jumps). */
    fun elapsedRealtimeMs(): Long

    /** Wall-clock epoch milliseconds for persisted timestamps. */
    fun currentTimeMs(): Long
}

@Singleton
class SystemClockImpl @Inject constructor() : Clock {
    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()

    override fun currentTimeMs(): Long = System.currentTimeMillis()
}
