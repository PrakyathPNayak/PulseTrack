package com.pulsetrack.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.theme.PulsePalette

/**
 * Crisp in-app vector emblem mirroring the PulseTrack adaptive launcher icon:
 * layered true-OLED telemetry backdrop, 3-segment semantic bezel ring, ascending
 * mountain peak, heartbeat pulse waveform, and GPS summit beacon.
 */
@Composable
fun PulseTrackBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    contentDescription: String? = "PulseTrack emblem",
) {
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }

    Canvas(modifier = semanticsModifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = minOf(w, h) / 72f
        val cx = w / 2f
        val cy = h / 2f
        val corner = CornerRadius(15f * s, 15f * s)

        // Layered OLED radial telemetry backdrop
        drawRoundRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF151B22),
                    0.60f to Color(0xFF0B0E13),
                    1.0f to Color(0xFF05070A),
                ),
                center = Offset(cx, cy - 5f * s),
                radius = 46f * s,
            ),
            topLeft = Offset(1.5f * s, 1.5f * s),
            size = Size(w - 3f * s, h - 3f * s),
            cornerRadius = corner,
        )

        // Subtle outer border
        drawRoundRect(
            color = Color(0xFF222B34),
            topLeft = Offset(1.5f * s, 1.5f * s),
            size = Size(w - 3f * s, h - 3f * s),
            cornerRadius = corner,
            style = Stroke(width = 1.2f * s),
        )

        // Concentric telemetry ring track
        val ringRadius = 24.5f * s
        drawCircle(
            color = Color(0xFF1C242B).copy(alpha = 0.65f),
            radius = ringRadius,
            center = Offset(cx, cy),
            style = Stroke(width = 1.0f * s),
        )

        val arcTopLeft = Offset(cx - ringRadius, cy - ringRadius)
        val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
        val arcStroke = Stroke(width = 2.6f * s, cap = StrokeCap.Round)

        // 3-segment semantic telemetry ring
        drawArc(
            color = PulsePalette.HydrationCyan,
            startAngle = 219f,
            sweepAngle = 102f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = arcStroke,
        )
        drawArc(
            color = PulsePalette.StepsLime,
            startAngle = 339f,
            sweepAngle = 102f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = arcStroke,
        )
        drawArc(
            color = PulsePalette.CaloriesCoral,
            startAngle = 99f,
            sweepAngle = 102f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = arcStroke,
        )

        // Ascending mountain / elevation fill
        val mountainFill = Path().apply {
            moveTo(18.6f * s, 40.0f * s)
            lineTo(27.1f * s, 28.4f * s)
            lineTo(31.5f * s, 33.5f * s)
            lineTo(40.3f * s, 20.1f * s)
            lineTo(53.4f * s, 40.0f * s)
            close()
        }
        drawPath(
            path = mountainFill,
            brush = Brush.verticalGradient(
                colors = listOf(
                    PulsePalette.ElevationEmerald.copy(alpha = 0.34f),
                    PulsePalette.ElevationEmerald.copy(alpha = 0.0f),
                ),
                startY = 20.0f * s,
                endY = 41.0f * s,
            ),
        )

        // Mountain ridge contour
        val mountainStroke = Path().apply {
            moveTo(18.6f * s, 40.0f * s)
            lineTo(27.1f * s, 28.4f * s)
            lineTo(31.5f * s, 33.5f * s)
            lineTo(40.3f * s, 20.1f * s)
            lineTo(53.4f * s, 40.0f * s)
        }
        drawPath(
            path = mountainStroke,
            color = PulsePalette.ElevationEmerald,
            style = Stroke(
                width = 2.6f * s,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )

        // Crisp dark separation behind pulse crossings
        val pulseHalo = Path().apply {
            moveTo(23.1f * s, 40.0f * s)
            lineTo(26.0f * s, 44.0f * s)
            lineTo(31.1f * s, 27.5f * s)
            lineTo(36.4f * s, 49.8f * s)
            lineTo(41.5f * s, 34.7f * s)
            lineTo(45.4f * s, 40.0f * s)
        }
        drawPath(
            path = pulseHalo,
            color = Color(0xFF0D1117),
            style = Stroke(
                width = 5.4f * s,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )

        // Heartbeat pulse waveform (Coral Orange -> Electric Lime)
        val pulsePath = Path().apply {
            moveTo(16.4f * s, 40.0f * s)
            lineTo(23.5f * s, 40.0f * s)
            lineTo(26.0f * s, 44.0f * s)
            lineTo(31.1f * s, 27.5f * s)
            lineTo(36.4f * s, 49.8f * s)
            lineTo(41.5f * s, 34.7f * s)
            lineTo(44.9f * s, 40.0f * s)
            lineTo(55.6f * s, 40.0f * s)
        }
        drawPath(
            path = pulsePath,
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.0f to PulsePalette.CaloriesCoral,
                    0.42f to Color(0xFFFF7E47),
                    1.0f to PulsePalette.StepsLime,
                ),
                startX = 16.4f * s,
                endX = 55.6f * s,
            ),
            style = Stroke(
                width = 3.4f * s,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )

        // Summit GPS beacon dot
        val summit = Offset(40.3f * s, 20.1f * s)
        drawCircle(
            color = PulsePalette.StepsLime.copy(alpha = 0.24f),
            radius = 3.9f * s,
            center = summit,
        )
        drawCircle(
            color = PulsePalette.StepsLime,
            radius = 2.0f * s,
            center = summit,
        )
    }
}
