package com.pulsetrack.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.component.PulseTrackBrandMark
import com.pulsetrack.core.designsystem.theme.PulsePalette
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.designsystem.theme.PulseTrackTheme
import java.io.File
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [34],
    qualifiers = "w411dp-h891dp-xxhdpi",
    application = Application::class,
)
class AppIconShowcaseScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun screenshotPath(name: String): String {
        val outputDir = File(System.getProperty("roborazzi.output.dir") ?: "../artifacts/screenshots")
        outputDir.mkdirs()
        return File(outputDir, name).path
    }

    @Test
    fun launcherResourcesAndMetadataResolveCleanly() {
        val context = RuntimeEnvironment.getApplication()
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_background))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_monochrome))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_pulsetrack_brand))
        assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher))
        assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round))
        assertTrue(context.getString(R.string.app_name) == "PulseTrack")
        assertTrue(context.getString(R.string.app_tagline).isNotBlank())
        assertTrue(context.getString(R.string.app_description).isNotBlank())
    }

    @Test
    fun captureAppIconShowcaseOledDark() {
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                AppIconShowcaseContent()
            }
        }
        composeRule.onRoot().captureRoboImage(
            filePath = screenshotPath("app_icon_showcase_oled_dark.png"),
        )
    }
}

@Composable
private fun AppIconShowcaseContent() {
    val context = LocalContext.current
    val backgroundBitmap = remember { renderVectorToBitmap(context, R.drawable.ic_launcher_background, 432) }
    val foregroundBitmap = remember { renderVectorToBitmap(context, R.drawable.ic_launcher_foreground, 432) }
    val monochromeDarkBitmap = remember {
        renderVectorToBitmap(
            context = context,
            drawableRes = R.drawable.ic_launcher_monochrome,
            sizePx = 432,
            tintColor = Color(0xFFB4F8C8),
        )
    }
    val monochromeLightBitmap = remember {
        renderVectorToBitmap(
            context = context,
            drawableRes = R.drawable.ic_launcher_monochrome,
            sizePx = 432,
            tintColor = Color(0xFF0F2E22),
        )
    }
    val brandXmlBitmap = remember { renderVectorToBitmap(context, R.drawable.ic_pulsetrack_brand, 288) }

    val teardropShape = remember {
        GenericShape { size, _ ->
            val w = size.width
            val h = size.height
            val r = w * 0.5f
            moveTo(r, 0f)
            cubicTo(w * 0.78f, 0f, w, h * 0.22f, w, r)
            lineTo(w, h * 0.86f)
            cubicTo(w, h * 0.94f, w * 0.94f, h, w * 0.86f, h)
            lineTo(r, h)
            cubicTo(w * 0.22f, h, 0f, h * 0.78f, 0f, r)
            cubicTo(0f, h * 0.22f, w * 0.22f, 0f, r, 0f)
            close()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PulsePalette.OledBackground)
            .padding(PulseSpacing.md),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "PulseTrack Adaptive Icon",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "108dp viewport · 66dp safe zone · v1.0.0",
                style = PulseTheme.metricTypography.metricLabel,
                color = PulseTheme.colors.mutedText,
            )
        }

        // Row 1: Hero OLED Launcher Masks (Circle, Squircle/Rounded Square, Teardrop)
        PulseCard {
            Text(
                text = "OLED DARK LAUNCHER MASKS",
                style = MaterialTheme.typography.labelSmall,
                color = PulseTheme.colors.mutedText,
            )
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconPreviewTile(label = "Circle") {
                    AdaptiveIconMaskedPreview(
                        background = backgroundBitmap,
                        foreground = foregroundBitmap,
                        maskShape = CircleShape,
                        displaySize = 84.dp,
                    )
                }
                IconPreviewTile(label = "Squircle") {
                    AdaptiveIconMaskedPreview(
                        background = backgroundBitmap,
                        foreground = foregroundBitmap,
                        maskShape = RoundedCornerShape(24.dp),
                        displaySize = 84.dp,
                    )
                }
                IconPreviewTile(label = "Teardrop") {
                    AdaptiveIconMaskedPreview(
                        background = backgroundBitmap,
                        foreground = foregroundBitmap,
                        maskShape = teardropShape,
                        displaySize = 84.dp,
                    )
                }
            }
        }

        // Row 2: Light Launcher Surface
        PulseCard(
            containerColor = Color(0xFFF3F6FA),
            borderColor = Color(0xFFDCE2EA),
        ) {
            Text(
                text = "LIGHT LAUNCHER SURFACE",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF475569),
            )
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconPreviewTile(label = "Circle", labelColor = Color(0xFF0F172A)) {
                    AdaptiveIconMaskedPreview(
                        background = backgroundBitmap,
                        foreground = foregroundBitmap,
                        maskShape = CircleShape,
                        displaySize = 76.dp,
                    )
                }
                IconPreviewTile(label = "Rounded", labelColor = Color(0xFF0F172A)) {
                    AdaptiveIconMaskedPreview(
                        background = backgroundBitmap,
                        foreground = foregroundBitmap,
                        maskShape = RoundedCornerShape(20.dp),
                        displaySize = 76.dp,
                    )
                }
                IconPreviewTile(label = "48dp Home", labelColor = Color(0xFF0F172A)) {
                    Box(
                        modifier = Modifier.size(76.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AdaptiveIconMaskedPreview(
                            background = backgroundBitmap,
                            foreground = foregroundBitmap,
                            maskShape = CircleShape,
                            displaySize = 48.dp,
                        )
                    }
                }
            }
        }

        // Row 3: Android 13+ Material You Monochrome Themed Icons
        PulseCard {
            Text(
                text = "MONOCHROME THEMED (ANDROID 13+)",
                style = MaterialTheme.typography.labelSmall,
                color = PulseTheme.colors.mutedText,
            )
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconPreviewTile(label = "Dark Theme") {
                    MonochromeIconPreview(
                        monochrome = monochromeDarkBitmap,
                        containerColor = Color(0xFF172B23),
                        maskShape = CircleShape,
                        displaySize = 76.dp,
                    )
                }
                IconPreviewTile(label = "Light Theme") {
                    MonochromeIconPreview(
                        monochrome = monochromeLightBitmap,
                        containerColor = Color(0xFFC8F3DC),
                        maskShape = CircleShape,
                        displaySize = 76.dp,
                    )
                }
                IconPreviewTile(label = "Squircle") {
                    MonochromeIconPreview(
                        monochrome = monochromeDarkBitmap,
                        containerColor = Color(0xFF1E293B),
                        maskShape = RoundedCornerShape(22.dp),
                        displaySize = 76.dp,
                    )
                }
            }
        }

        // Row 4: Safe-Zone Overlay + In-App Brand Marks
        PulseCard {
            Text(
                text = "SAFE ZONE (66DP) & IN-APP BRAND MARKS",
                style = MaterialTheme.typography.labelSmall,
                color = PulseTheme.colors.mutedText,
            )
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconPreviewTile(label = "108dp + Safe") {
                    SafeZoneInspectionPreview(
                        background = backgroundBitmap,
                        foreground = foregroundBitmap,
                        displaySize = 84.dp,
                    )
                }
                IconPreviewTile(label = "XML Brand") {
                    Image(
                        bitmap = brandXmlBitmap,
                        contentDescription = "XML brand emblem",
                        modifier = Modifier.size(64.dp),
                    )
                }
                IconPreviewTile(label = "Compose Mark") {
                    PulseTrackBrandMark(size = 64.dp)
                }
            }
        }
    }
}

@Composable
private fun AdaptiveIconMaskedPreview(
    background: ImageBitmap,
    foreground: ImageBitmap,
    maskShape: Shape,
    displaySize: Dp,
) {
    // Android adaptive icons display the center 72dp of the 108dp asset (1.5x zoom)
    val fullLayerSize = displaySize * 1.5f
    Box(
        modifier = Modifier
            .size(displaySize)
            .clip(maskShape)
            .border(0.75.dp, Color.White.copy(alpha = 0.08f), maskShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = background,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.requiredSize(fullLayerSize),
        )
        Image(
            bitmap = foreground,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.requiredSize(fullLayerSize),
        )
    }
}

@Composable
private fun MonochromeIconPreview(
    monochrome: ImageBitmap,
    containerColor: Color,
    maskShape: Shape,
    displaySize: Dp,
) {
    val fullLayerSize = displaySize * 1.5f
    Box(
        modifier = Modifier
            .size(displaySize)
            .clip(maskShape)
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = monochrome,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.requiredSize(fullLayerSize),
        )
    }
}

@Composable
private fun SafeZoneInspectionPreview(
    background: ImageBitmap,
    foreground: ImageBitmap,
    displaySize: Dp,
) {
    Box(
        modifier = Modifier
            .size(displaySize)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, PulseTheme.colors.cardBorder, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = background,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        Image(
            bitmap = foreground,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
            // 72dp mask boundary (radius = 36 / 108 = 0.3333 of width)
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = size.minDimension * (36f / 108f),
                center = center,
                style = Stroke(width = 1.dp.toPx(), pathEffect = dash),
            )
            // 66dp safe zone circle (radius = 33 / 108 = 0.3056 of width)
            drawCircle(
                color = PulsePalette.StepsLime.copy(alpha = 0.80f),
                radius = size.minDimension * (33f / 108f),
                center = center,
                style = Stroke(width = 1.dp.toPx(), pathEffect = dash),
            )
        }
    }
}

@Composable
private fun IconPreviewTile(
    label: String,
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
    ) {
        content()
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = labelColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

private fun renderVectorToBitmap(
    context: Context,
    @DrawableRes drawableRes: Int,
    sizePx: Int,
    tintColor: Color? = null,
): ImageBitmap {
    val drawable = requireNotNull(ContextCompat.getDrawable(context, drawableRes)?.mutate()) {
        "Drawable resource $drawableRes could not be loaded"
    }
    if (tintColor != null) {
        drawable.colorFilter = PorterDuffColorFilter(tintColor.toArgb(), PorterDuff.Mode.SRC_IN)
    }
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, sizePx, sizePx)
    drawable.draw(canvas)
    return bitmap.asImageBitmap()
}
