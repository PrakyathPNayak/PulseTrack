package com.pulsetrack.feature.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.feature.widgets.model.ActiveUtilityWidgetState
import com.pulsetrack.feature.widgets.model.DailyTelemetryWidgetState
import com.pulsetrack.feature.widgets.model.QuickWaterWidgetState
import com.pulsetrack.feature.widgets.theme.WidgetHexColors
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class WidgetsScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun screenshotPath(name: String): String {
        val outputDir = File(System.getProperty("roborazzi.output.dir") ?: "../../artifacts/screenshots")
        outputDir.mkdirs()
        return File(outputDir, name).path
    }

    @Test
    fun captureWidgetsLight() {
        composeRule.setContent {
            WidgetsShowcaseHarness(oledDark = false)
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("widgets_light.png"))
    }

    @Test
    fun captureWidgetsOledDark() {
        composeRule.setContent {
            WidgetsShowcaseHarness(oledDark = true)
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("widgets_oled_dark.png"))
    }

    @Test
    fun captureWidgetsFontScale150() {
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.5f,
                ),
            ) {
                WidgetsShowcaseHarness(oledDark = true)
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("widgets_font_1_5x.png"))
    }

    private fun sampleQuickWater() = QuickWaterWidgetState(
        consumedEffectiveMl = 1_850,
        consumedRawMl = 1_950,
        targetMl = 2_820,
        remainingMl = 970,
        activityBonusMl = 380,
        altitudeBonusMl = 130,
        progressFraction = 1_850f / 2_820f,
        progressPercent = 66,
        unitSystem = UnitSystem.METRIC,
    )

    private fun sampleDailyTelemetry() = DailyTelemetryWidgetState(
        steps = 8_420,
        stepGoal = 10_000,
        activeCaloriesKcal = 418,
        activeCalorieGoal = 500,
        elevationGainMeters = 164.0,
        workoutCountToday = 2,
        unitSystem = UnitSystem.METRIC,
    )

    private fun sampleActiveUtility() = ActiveUtilityWidgetState(
        hasItem = true,
        itemId = 1L,
        profileName = "HIIT",
        itemName = "Tabata 40/20",
        itemType = UtilityItemType.TIMER,
        subtitle = "Work 3/8 • Interval",
        displayTimeMs = 28_000L,
        totalDurationMs = 40_000L,
        isRunning = true,
        isCompleted = false,
    )

    @Composable
    private fun WidgetsShowcaseHarness(oledDark: Boolean) {
        val bg = if (oledDark) WidgetHexColors.OledBackground else WidgetHexColors.LightBackground
        val cardSurface = if (oledDark) WidgetHexColors.OledSurface else WidgetHexColors.LightSurface
        val tileSurface = if (oledDark) WidgetHexColors.OledSurfaceElevated else WidgetHexColors.LightSurfaceElevated
        val border = if (oledDark) WidgetHexColors.OledBorder else WidgetHexColors.LightBorder
        val primaryText = if (oledDark) WidgetHexColors.OledOnSurface else WidgetHexColors.LightOnSurface
        val mutedText = if (oledDark) WidgetHexColors.OledMutedText else WidgetHexColors.LightMutedText

        val hydrationAccent = if (oledDark) WidgetHexColors.HydrationCyan else WidgetHexColors.HydrationCyanLight
        val hydrationTrack = if (oledDark) WidgetHexColors.HydrationTrackDark else WidgetHexColors.HydrationTrackLight
        val hydrationButton = if (oledDark) WidgetHexColors.HydrationButtonDark else WidgetHexColors.HydrationButtonLight

        val stepsAccent = if (oledDark) WidgetHexColors.StepsLime else WidgetHexColors.StepsLimeLight
        val stepsTrack = if (oledDark) WidgetHexColors.StepsTrackDark else WidgetHexColors.StepsTrackLight
        val caloriesAccent = if (oledDark) WidgetHexColors.CaloriesCoral else WidgetHexColors.CaloriesCoralLight
        val caloriesTrack = if (oledDark) WidgetHexColors.CaloriesTrackDark else WidgetHexColors.CaloriesTrackLight
        val elevationAccent = if (oledDark) WidgetHexColors.ElevationEmerald else WidgetHexColors.ElevationEmeraldLight
        val elevationTrack = if (oledDark) WidgetHexColors.ElevationTrackDark else WidgetHexColors.ElevationTrackLight

        val utilityViolet = if (oledDark) WidgetHexColors.UtilityViolet else WidgetHexColors.UtilityVioletLight
        val utilityRunningBg = if (oledDark) WidgetHexColors.UtilityRunningBgDark else WidgetHexColors.UtilityRunningBgLight
        val onAccent = if (oledDark) WidgetHexColors.OledBackground else Color.White

        val water = sampleQuickWater()
        val telemetry = sampleDailyTelemetry()
        val utility = sampleActiveUtility()

        val colorScheme = if (oledDark) {
            darkColorScheme(
                background = bg,
                surface = cardSurface,
                onSurface = primaryText,
            )
        } else {
            lightColorScheme(
                background = bg,
                surface = cardSurface,
                onSurface = primaryText,
            )
        }

        MaterialTheme(colorScheme = colorScheme) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bg)
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "PULSETRACK WIDGETS",
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 1.0.sp,
                            color = mutedText,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Home Screen Glance Suite",
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = primaryText,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // 1. Quick Water Widget (3x2 Glance Card)
                WidgetPreviewCard(
                    surface = cardSurface,
                    border = border,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "HYDRATION",
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 0.6.sp,
                                color = hydrationAccent,
                            ),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(hydrationTrack)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = water.percentLabel,
                                style = numericTextStyle(
                                    sizeSp = 11f,
                                    weight = FontWeight.Bold,
                                    color = hydrationAccent,
                                ),
                                maxLines = 1,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = water.primaryReadout,
                        style = numericTextStyle(
                            sizeSp = 20f,
                            weight = FontWeight.Bold,
                            color = primaryText,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = water.statusSubtitle,
                        style = numericTextStyle(
                            sizeSp = 11f,
                            weight = FontWeight.Medium,
                            color = mutedText,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    LinearProgressIndicator(
                        progress = { water.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = hydrationAccent,
                        trackColor = hydrationTrack,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("+250 mL", "+500 mL").forEach { label ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(hydrationButton)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = numericTextStyle(
                                        sizeSp = 12f,
                                        weight = FontWeight.Bold,
                                        color = hydrationAccent,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // 2. Daily Telemetry Widget (4x2 Glance Card)
                WidgetPreviewCard(
                    surface = cardSurface,
                    border = border,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "DAILY TELEMETRY",
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 0.6.sp,
                                color = mutedText,
                            ),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(tileSurface)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = telemetry.summaryBadge,
                                style = numericTextStyle(
                                    sizeSp = 10f,
                                    weight = FontWeight.Medium,
                                    color = primaryText,
                                ),
                                maxLines = 1,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PreviewTelemetryTile(
                            label = "STEPS",
                            value = telemetry.stepsFormatted,
                            subtitle = telemetry.stepGoalFormatted,
                            progress = telemetry.stepsProgress,
                            accent = stepsAccent,
                            track = stepsTrack,
                            tileSurface = tileSurface,
                            primaryText = primaryText,
                            mutedText = mutedText,
                            modifier = Modifier.weight(1f),
                        )
                        PreviewTelemetryTile(
                            label = "ACTIVE",
                            value = telemetry.caloriesFormatted,
                            subtitle = telemetry.calorieGoalFormatted,
                            progress = telemetry.caloriesProgress,
                            accent = caloriesAccent,
                            track = caloriesTrack,
                            tileSurface = tileSurface,
                            primaryText = primaryText,
                            mutedText = mutedText,
                            modifier = Modifier.weight(1f),
                        )
                        PreviewTelemetryTile(
                            label = "ELEV",
                            value = telemetry.elevationFormatted,
                            subtitle = telemetry.elevationSubtitle,
                            progress = telemetry.elevationProgress,
                            accent = elevationAccent,
                            track = elevationTrack,
                            tileSurface = tileSurface,
                            primaryText = primaryText,
                            mutedText = mutedText,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // 3. Active Utility Widget (3x2 Glance Card)
                WidgetPreviewCard(
                    surface = cardSurface,
                    border = border,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = utility.profileName.uppercase(),
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 0.6.sp,
                                color = utilityViolet,
                            ),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(utilityRunningBg)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = utility.statusLabel,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = utilityViolet,
                                ),
                                maxLines = 1,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = utility.itemName,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = primaryText,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = utility.formattedTime,
                                style = numericTextStyle(
                                    sizeSp = 26f,
                                    weight = FontWeight.Bold,
                                    color = primaryText,
                                ),
                                maxLines = 1,
                            )
                            Text(
                                text = utility.subtitle,
                                style = numericTextStyle(
                                    sizeSp = 11f,
                                    weight = FontWeight.Medium,
                                    color = mutedText,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(utilityViolet)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = utility.actionLabel,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = onAccent,
                                ),
                                maxLines = 1,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LinearProgressIndicator(
                        progress = { utility.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = utilityViolet,
                        trackColor = utilityRunningBg,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                }
            }
        }
    }

    @Composable
    private fun WidgetPreviewCard(
        surface: Color,
        border: Color,
        content: @Composable () -> Unit,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(surface)
                .border(width = 1.dp, color = border, shape = RoundedCornerShape(20.dp))
                .padding(14.dp),
        ) {
            content()
        }
    }

    @Composable
    private fun PreviewTelemetryTile(
        label: String,
        value: String,
        subtitle: String,
        progress: Float,
        accent: Color,
        track: Color,
        tileSurface: Color,
        primaryText: Color,
        mutedText: Color,
        modifier: Modifier = Modifier,
    ) {
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(14.dp))
                .background(tileSurface)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.5.sp,
                    color = accent,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = numericTextStyle(
                    sizeSp = 15f,
                    weight = FontWeight.Bold,
                    color = primaryText,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = numericTextStyle(
                    sizeSp = 10f,
                    weight = FontWeight.Medium,
                    color = mutedText,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(99.dp)),
                color = accent,
                trackColor = track,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
    }

    private fun numericTextStyle(
        sizeSp: Float,
        weight: FontWeight,
        color: Color,
    ): TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = weight,
        fontSize = sizeSp.sp,
        color = color,
        fontFeatureSettings = "tnum",
    )
}
