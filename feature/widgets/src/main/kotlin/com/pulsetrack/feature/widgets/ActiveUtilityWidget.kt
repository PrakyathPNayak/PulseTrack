package com.pulsetrack.feature.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.Action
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
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.feature.widgets.action.ToggleUtilityActionCallback
import com.pulsetrack.feature.widgets.di.resolveWidgetEntryPointOrNull
import com.pulsetrack.feature.widgets.model.ActiveUtilityWidgetState
import com.pulsetrack.feature.widgets.theme.WidgetGlanceColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Jetpack Glance home-screen widget displaying the primary pinned or active utility
 * timer/stopwatch from the active utility profile, with a direct monotonic Play/Pause toggle.
 */
class ActiveUtilityWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = withContext(Dispatchers.IO) {
            runCatching {
                context.resolveWidgetEntryPointOrNull()
                    ?.widgetSnapshotLoader()
                    ?.loadActiveUtilitySnapshot()
            }.getOrNull() ?: ActiveUtilityWidgetState()
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)

        provideContent {
            GlanceTheme {
                ActiveUtilityWidgetContent(
                    state = state,
                    launchAction = launchIntent?.let { actionStartActivity(it) },
                )
            }
        }
    }
}

class ActiveUtilityWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ActiveUtilityWidget()
}

@Composable
internal fun ActiveUtilityWidgetContent(
    state: ActiveUtilityWidgetState,
    launchAction: Action? = null,
) {
    val accentColor = if (state.isRunning) {
        WidgetGlanceColors.UtilityVioletAccent
    } else {
        WidgetGlanceColors.UtilityAmberAccent
    }
    val badgeBackground = if (state.isRunning) {
        WidgetGlanceColors.UtilityRunningBadgeBg
    } else {
        WidgetGlanceColors.UtilityPausedBadgeBg
    }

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
                text = state.profileName.uppercase(),
                style = TextStyle(
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Box(
                modifier = GlanceModifier
                    .background(badgeBackground)
                    .cornerRadius(99.dp)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = state.statusLabel,
                    style = TextStyle(
                        color = accentColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = state.itemName,
                    style = TextStyle(
                        color = WidgetGlanceColors.PrimaryText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = state.formattedTime,
                    style = TextStyle(
                        color = WidgetGlanceColors.PrimaryText,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = state.subtitle,
                    style = TextStyle(
                        color = WidgetGlanceColors.MutedText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }

            Spacer(modifier = GlanceModifier.width(10.dp))

            val buttonModifier = GlanceModifier
                .height(42.dp)
                .background(accentColor)
                .cornerRadius(14.dp)
                .padding(horizontal = 14.dp)
                .let { base ->
                    if (state.hasItem) {
                        base.clickable(
                            actionRunCallback<ToggleUtilityActionCallback>(
                                actionParametersOf(ToggleUtilityActionCallback.KEY_ITEM_ID to state.itemId),
                            ),
                        )
                    } else if (launchAction != null) {
                        base.clickable(launchAction)
                    } else {
                        base
                    }
                }

            Box(
                modifier = buttonModifier,
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = state.actionLabel,
                    style = TextStyle(
                        color = WidgetGlanceColors.OnAccentButton,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
        }

        if (state.hasItem && state.itemType == UtilityItemType.TIMER && state.totalDurationMs > 0L) {
            Spacer(modifier = GlanceModifier.height(8.dp))
            LinearProgressIndicator(
                progress = state.progressFraction,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .cornerRadius(99.dp),
                color = accentColor,
                backgroundColor = badgeBackground,
            )
        }
    }
}
