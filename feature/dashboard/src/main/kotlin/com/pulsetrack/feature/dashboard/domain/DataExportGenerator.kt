package com.pulsetrack.feature.dashboard.domain

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.biometrics.TelemetryMath
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.PrivacyZone
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.WeightLog
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

@Immutable
data class GpxExportResult(
    val xml: String,
    val originalPointCount: Int,
    val exportedPointCount: Int,
    val trimmedPointCount: Int,
)

/**
 * Pure GPX 1.1 XML and RFC-4180 CSV exporter for PulseTrack telemetry.
 * Automatically trims route start/end points falling inside enabled [PrivacyZone]s.
 */
object DataExportGenerator {

    private val isoFormatter: DateTimeFormatter = DateTimeFormatter.ISO_INSTANT

    fun generateGpx(
        session: TrackingSession,
        points: List<LocationPoint>,
        privacyZones: List<PrivacyZone>,
    ): GpxExportResult {
        val sortedPoints = points.sortedBy { it.recordedAtEpochMs }
        val trimmedPoints = TelemetryMath.trimRouteForPrivacyZones(sortedPoints, privacyZones)
        val trackName = buildString {
            append(session.activityType.displayName)
            if (session.notes.isNotBlank()) {
                append(" - ")
                append(session.notes.trim())
            }
        }
        val escapedName = escapeXml(trackName)
        val sessionTimeIso = formatIso(session.startedAtEpochMs)

        val xml = buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine(
                """<gpx version="1.1" creator="PulseTrack" xmlns="http://www.topografix.com/GPX/1/1">""",
            )
            appendLine("  <metadata>")
            appendLine("    <name>$escapedName</name>")
            appendLine("    <time>$sessionTimeIso</time>")
            appendLine("  </metadata>")
            appendLine("  <trk>")
            appendLine("    <name>$escapedName</name>")
            appendLine("    <type>${escapeXml(session.activityType.name)}</type>")
            appendLine("    <trkseg>")
            for (point in trimmedPoints) {
                val latStr = String.format(Locale.US, "%.6f", point.latitude)
                val lonStr = String.format(Locale.US, "%.6f", point.longitude)
                appendLine("""      <trkpt lat="$latStr" lon="$lonStr">""")
                val elevation = point.barometricAltitudeMeters ?: point.altitudeMeters
                if (elevation != null && elevation.isFinite()) {
                    appendLine("        <ele>${String.format(Locale.US, "%.1f", elevation)}</ele>")
                }
                appendLine("        <time>${formatIso(point.recordedAtEpochMs)}</time>")
                appendLine("      </trkpt>")
            }
            appendLine("    </trkseg>")
            appendLine("  </trk>")
            append("</gpx>")
        }

        return GpxExportResult(
            xml = xml,
            originalPointCount = sortedPoints.size,
            exportedPointCount = trimmedPoints.size,
            trimmedPointCount = (sortedPoints.size - trimmedPoints.size).coerceAtLeast(0),
        )
    }

    fun generateTelemetryCsv(
        sessions: List<TrackingSession>,
        hydrationLogs: List<HydrationLog>,
        weightLogs: List<WeightLog>,
    ): String {
        val header = listOf(
            "record_type",
            "timestamp_iso",
            "category",
            "distance_m",
            "duration_sec",
            "steps",
            "elevation_gain_m",
            "active_calories_kcal",
            "hydration_raw_ml",
            "hydration_effective_ml",
            "weight_kg",
            "notes",
        ).joinToString(",")

        data class TimestampedRow(val epochMs: Long, val row: String)

        val rows = buildList {
            for (s in sessions) {
                add(
                    TimestampedRow(
                        epochMs = s.startedAtEpochMs,
                        row = listOf(
                            "WORKOUT",
                            formatIso(s.startedAtEpochMs),
                            csvCell(s.activityType.name),
                            String.format(Locale.US, "%.1f", s.distanceMeters),
                            String.format(Locale.US, "%.1f", s.activeDurationMs / 1_000.0),
                            s.steps.toString(),
                            String.format(Locale.US, "%.1f", s.elevationGainMeters),
                            String.format(Locale.US, "%.1f", s.activeCaloriesKcal),
                            "",
                            "",
                            "",
                            csvCell(s.notes),
                        ).joinToString(","),
                    ),
                )
            }

            for (h in hydrationLogs) {
                add(
                    TimestampedRow(
                        epochMs = h.loggedAtEpochMs,
                        row = listOf(
                            "HYDRATION",
                            formatIso(h.loggedAtEpochMs),
                            csvCell(h.drinkType.name),
                            "",
                            "",
                            "",
                            "",
                            "",
                            h.amountMl.toString(),
                            h.effectiveMl.toString(),
                            "",
                            csvCell(h.vesselName.orEmpty()),
                        ).joinToString(","),
                    ),
                )
            }

            for (w in weightLogs) {
                add(
                    TimestampedRow(
                        epochMs = w.recordedAtEpochMs,
                        row = listOf(
                            "WEIGHT",
                            formatIso(w.recordedAtEpochMs),
                            "BODY_WEIGHT",
                            "",
                            "",
                            "",
                            "",
                            "",
                            "",
                            "",
                            String.format(Locale.US, "%.2f", w.weightKg),
                            csvCell(w.note),
                        ).joinToString(","),
                    ),
                )
            }
        }.sortedByDescending { it.epochMs }

        return buildString {
            appendLine(header)
            for (item in rows) {
                appendLine(item.row)
            }
        }.trimEnd('\n', '\r')
    }

    private fun formatIso(epochMs: Long): String =
        isoFormatter.format(Instant.ofEpochMilli(epochMs.coerceAtLeast(0L)))

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private fun csvCell(raw: String): String {
        val needsQuoting = raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuoting) return raw
        return "\"" + raw.replace("\"", "\"\"") + "\""
    }
}
