package com.pulsetrack.core.sensors

class FakeClock(
    initialElapsedRealtimeMs: Long = 10_000L,
    initialCurrentTimeMs: Long = 1_735_000_000_000L,
) : Clock {
    private var elapsedMs: Long = initialElapsedRealtimeMs
    private var wallClockMs: Long = initialCurrentTimeMs

    override fun elapsedRealtimeMs(): Long = elapsedMs

    override fun currentTimeMs(): Long = wallClockMs

    fun advanceBy(deltaMs: Long) {
        elapsedMs += deltaMs
        wallClockMs += deltaMs
    }

    /** Simulates an NTP / timezone / DST wall-clock jump while monotonic clock stays steady. */
    fun jumpWallClockBy(deltaMs: Long) {
        wallClockMs += deltaMs
    }
}
