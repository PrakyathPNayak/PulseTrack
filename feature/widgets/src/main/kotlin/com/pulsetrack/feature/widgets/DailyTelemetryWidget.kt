package com.pulsetrack.feature.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.pulsetrack.feature.widgets.di.resolveWidgetEntryPointOrNull
import com.pulsetrack.feature.widgets.model.DailyTelemetryWidgetState
import com.pulsetrack.feature.widgets.theme.WidgetGlanceColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Compact OLED-friendly Jetpack Glance widget showing today's Steps (Electric Lime),
 * Active Calories (Coral Orange), and Elevation Gain (Emerald Teal).
 */
class DailyTelemetryWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = withContext(Dispatchers.IO) {
            runCatching {
                context.resolveWidgetEntryPointOrNull()
                    ?.widgetSnapshotLoader()
                    ?.loadDailyTelemetrySnapshot()
            }.getOrNull() ?: DailyTelemetryWidgetState()
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)

        provideContent {
            GlanceTheme {
                DailyTelemetryWidgetContent(
                    state = state,
                    launchAction = launchIntent?.let { actionStartActivity(it) },
                )
            }
        }
    }
}

class DailyTelemetryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DailyTelemetryWidget()
}

@Composable
internal fun DailyTelemetryWidgetContent(
    state: DailyTelemetryWidgetState,
    launchAction: Action? = null,
) {
    val rootModifier = GlanceModifier
        .fillMaxSize()
        .background(WidgetGlanceColors.CardBackground)
        .cornerRadius(20.dp)
        .padding(14.dp)
        .let { base -> if (launchAction != null) base.clickable(launchAction) else base }

    Column(
        modifier = rootModifier,
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Text(
                text = "DAILY TELEMETRY",
                style = TextStyle(
                    color = WidgetGlanceColors.MutedText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Box(
                modifier = GlanceModifier
                    .background(WidgetGlanceColors.TileBackground)
                    .cornerRadius(99.dp)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = state.summaryBadge,
                    style = TextStyle(
                        color = WidgetGlanceColors.PrimaryText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(10.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            TelemetryMetricTile(
                label = "STEPS",
                value = state.stepsFormatted,
                subtitle = state.stepGoalFormatted,
                progress = state.stepsProgress,
                accentColor = WidgetGlanceColors.StepsAccent,
                trackColor = WidgetGlanceColors.StepsTrack,
                modifier = GlanceModifier.defaultWeight(),
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            TelemetryMetricTile(
                label = "ACTIVE",
                value = state.caloriesFormatted,
                subtitle = state.calorieGoalFormatted,
                progress = state.caloriesProgress,
                accentColor = WidgetGlanceColors.CaloriesAccent,
                trackColor = WidgetGlanceColors.CaloriesTrack,
                modifier = GlanceModifier.defaultWeight(),
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            TelemetryMetricTile(
                label = "ELEV",
                value = state.elevationFormatted,
                subtitle = state.elevationSubtitle,
                progress = state.elevationProgress,
                accentColor = WidgetGlanceColors.ElevationAccent,
                trackColor = WidgetGlanceColors.ElevationTrack,
                modifier = GlanceModifier.defaultWeight(),
            )
        }
    }
}

@Composable
private fun TelemetryMetricTile(
    label: String,
    value: String,
    subtitle: String,
    progress: Float,
    accentColor: ColorProvider,
    trackColor: ColorProvider,
    modifier: GlanceModifier = GlanceModifier,
) {
    Column(
        modifier = modifier
            .background(WidgetGlanceColors.TileBackground)
            .cornerRadius(14.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = value,
            style = TextStyle(
                color = WidgetGlanceColors.PrimaryText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
        Text(
            text = subtitle,
            style = TextStyle(
                color = WidgetGlanceColors.MutedText,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
        Spacer(modifier = GlanceModifier.height(6.dp))
        LinearProgressIndicator(
            progress = progress,
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(4.dp)
                .cornerRadius(99.dp),
            color = accentColor,
            backgroundColor = trackColor,
        )
    }
}
