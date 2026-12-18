package com.pulsetrack.feature.utility.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object UtilityFormatters {

    private val tapTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)

    /**
     * Formats stopwatch milliseconds as `MM:SS.cc` or `H:MM:SS.cc` for tabular numerals (`tnum`).
     */
    fun formatStopwatchMs(elapsedMs: Long): String {
        val safeMs = elapsedMs.coerceAtLeast(0L)
        val totalCentis = safeMs / 10L
        val centis = totalCentis % 100L
        val totalSeconds = totalCentis / 100L
        val seconds = totalSeconds % 60L
        val minutes = (totalSeconds / 60L) % 60L
        val hours = totalSeconds / 3600L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d.%02d", hours, minutes, seconds, centis)
        } else {
            String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
        }
    }

    /**
     * Formats timer remaining milliseconds (ceiling to whole seconds so `00:01` holds until 0ms)
     * as `MM:SS` or `H:MM:SS`.
     */
    fun formatTimerRemainingMs(remainingMs: Long): String {
        val totalSeconds = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L)
        return formatDurationSeconds(totalSeconds.toInt())
    }

    fun formatDurationSeconds(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDelta(delta: Int): String = if (delta >= 0) "+$delta" else delta.toString()

    fun formatTapTimestamp(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = Instant.ofEpochMilli(epochMs).atZone(zoneId).format(tapTimeFormatter)
}
