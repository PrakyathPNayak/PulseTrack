package com.pulsetrack.feature.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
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
import com.pulsetrack.feature.widgets.action.LogWaterActionCallback
import com.pulsetrack.feature.widgets.di.resolveWidgetEntryPointOrNull
import com.pulsetrack.feature.widgets.model.QuickWaterWidgetState
import com.pulsetrack.feature.widgets.theme.WidgetGlanceColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Jetpack Glance home-screen widget displaying dynamic net hydration progress
 * with one-tap `+250 mL` and `+500 mL` quick-log actions.
 */
class QuickWaterWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = withContext(Dispatchers.IO) {
            runCatching {
                context.resolveWidgetEntryPointOrNull()
                    ?.widgetSnapshotLoader()
                    ?.loadQuickWaterSnapshot()
            }.getOrNull() ?: QuickWaterWidgetState()
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)

        provideContent {
            GlanceTheme {
                QuickWaterWidgetContent(
                    state = state,
                    launchAction = launchIntent?.let { actionStartActivity(it) },
                )
            }
        }
    }
}

class QuickWaterWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickWaterWidget()
}

@Composable
internal fun QuickWaterWidgetContent(
    state: QuickWaterWidgetState,
    launchAction: androidx.glance.action.Action? = null,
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
                text = "HYDRATION",
                style = TextStyle(
                    color = WidgetGlanceColors.HydrationAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Box(
                modifier = GlanceModifier
                    .background(WidgetGlanceColors.HydrationTrack)
                    .cornerRadius(99.dp)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = state.percentLabel,
                    style = TextStyle(
                        color = WidgetGlanceColors.HydrationAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        Text(
            text = state.primaryReadout,
            style = TextStyle(
                color = WidgetGlanceColors.PrimaryText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )

        Spacer(modifier = GlanceModifier.height(2.dp))

        Text(
            text = state.statusSubtitle,
            style = TextStyle(
                color = WidgetGlanceColors.MutedText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )

        Spacer(modifier = GlanceModifier.height(8.dp))

        LinearProgressIndicator(
            progress = state.progressFraction,
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(8.dp)
                .cornerRadius(99.dp),
            color = WidgetGlanceColors.HydrationAccent,
            backgroundColor = WidgetGlanceColors.HydrationTrack,
        )

        Spacer(modifier = GlanceModifier.height(10.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            QuickWaterActionChip(
                label = "+250 mL",
                amountMl = LogWaterActionCallback.AMOUNT_250_ML,
                modifier = GlanceModifier.defaultWeight(),
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            QuickWaterActionChip(
                label = "+500 mL",
                amountMl = LogWaterActionCallback.AMOUNT_500_ML,
                modifier = GlanceModifier.defaultWeight(),
            )
        }
    }
}

@Composable
private fun QuickWaterActionChip(
    label: String,
    amountMl: Int,
    modifier: GlanceModifier = GlanceModifier,
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .background(WidgetGlanceColors.HydrationButton)
            .cornerRadius(12.dp)
            .clickable(
                actionRunCallback<LogWaterActionCallback>(
                    actionParametersOf(LogWaterActionCallback.KEY_AMOUNT_ML to amountMl),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = WidgetGlanceColors.HydrationAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
    }
}
