package com.pulsetrack.feature.dashboard.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.component.PulseTrackBrandMark
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.feature.dashboard.model.PERMISSIONS_PAGE_INDEX
import com.pulsetrack.feature.dashboard.model.PermissionStatus
import com.pulsetrack.feature.dashboard.model.RuntimePermissionSnapshot
import com.pulsetrack.feature.dashboard.model.TUTORIAL_PAGE_COUNT
import com.pulsetrack.feature.dashboard.model.TutorialPermissionsUiState
import com.pulsetrack.feature.dashboard.ui.components.StatusPill
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TutorialPermissionsScreen(
    state: TutorialPermissionsUiState,
    onSelectPage: (Int) -> Unit,
    onRequestLocation: () -> Unit,
    onRequestActivityRecognition: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestHealthConnect: () -> Unit,
    onRequestAllRuntime: () -> Unit,
    onDismissStatusMessage: () -> Unit,
    onSkipOrFinish: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
) {
    val pagerState = rememberPagerState(
        initialPage = state.currentPage.coerceIn(0, TUTORIAL_PAGE_COUNT - 1),
        pageCount = { TUTORIAL_PAGE_COUNT },
    )
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != state.currentPage) {
            onSelectPage(pagerState.currentPage)
        }
    }

    val jumpToPage: (Int) -> Unit = { target ->
        val clamped = target.coerceIn(0, TUTORIAL_PAGE_COUNT - 1)
        onSelectPage(clamped)
        coroutineScope.launch {
            pagerState.animateScrollToPage(clamped)
        }
    }

    val isPermissionsPage = pagerState.currentPage == PERMISSIONS_PAGE_INDEX

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isPermissionsPage) "Permissions Hub" else "PulseTrack Guide",
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    if (onNavigateBack != null) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Navigate back",
                            )
                        }
                    }
                },
                actions = {
                    TextButton(
                        onClick = onSkipOrFinish,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(
                            text = if (isPermissionsPage) "Done" else "Skip",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        bottomBar = {
            TutorialBottomBar(
                currentPage = pagerState.currentPage,
                onPrevious = { jumpToPage(pagerState.currentPage - 1) },
                onNext = {
                    if (pagerState.currentPage < TUTORIAL_PAGE_COUNT - 1) {
                        jumpToPage(pagerState.currentPage + 1)
                    } else {
                        onSkipOrFinish()
                    }
                },
                onSkipOrFinish = onSkipOrFinish,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Compact step bar + direct jump pill to Permissions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PulseSpacing.md, vertical = PulseSpacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(TUTORIAL_PAGE_COUNT) { index ->
                        val active = pagerState.currentPage == index
                        val dotColor by animateColorAsState(
                            targetValue = when {
                                active && index == PERMISSIONS_PAGE_INDEX -> PulseTheme.colors.elevation
                                active -> PulseTheme.colors.calories
                                else -> PulseTheme.colors.cardBorder
                            },
                            label = "step_dot",
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(if (active) 24.dp else 8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .clickable { jumpToPage(index) },
                        )
                    }
                    Spacer(modifier = Modifier.width(PulseSpacing.xxs))
                    Text(
                        text = "${pagerState.currentPage + 1} / $TUTORIAL_PAGE_COUNT",
                        style = PulseTheme.metricTypography.metricLabel,
                        color = PulseTheme.colors.mutedText,
                    )
                }

                if (!isPermissionsPage) {
                    Surface(
                        onClick = { jumpToPage(PERMISSIONS_PAGE_INDEX) },
                        shape = RoundedCornerShape(999.dp),
                        color = PulseTheme.colors.elevation.copy(alpha = 0.14f),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = PulseSpacing.sm, vertical = PulseSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = PulseTheme.colors.elevation,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Permissions",
                                style = MaterialTheme.typography.labelMedium,
                                color = PulseTheme.colors.elevation,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { page ->
                when (page) {
                    0 -> WelcomePrivacyPage()
                    1 -> DashboardBiometricsPage()
                    2 -> MapsTrackingPage()
                    3 -> HydrationStudioWidgetsPage()
                    else -> PermissionsHubPage(
                        permissions = state.permissions,
                        statusMessage = state.statusMessage,
                        onDismissStatusMessage = onDismissStatusMessage,
                        onRequestLocation = onRequestLocation,
                        onRequestActivityRecognition = onRequestActivityRecognition,
                        onRequestNotifications = onRequestNotifications,
                        onRequestHealthConnect = onRequestHealthConnect,
                        onRequestAllRuntime = onRequestAllRuntime,
                        onSkipForNow = onSkipOrFinish,
                    )
                }
            }
        }
    }
}

@Composable
private fun TutorialBottomBar(
    currentPage: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSkipOrFinish: () -> Unit,
) {
    val isFirst = currentPage == 0
    val isLast = currentPage == TUTORIAL_PAGE_COUNT - 1
    val isLargeFont = LocalDensity.current.fontScale >= 1.3f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background),
    ) {
        HorizontalDivider(color = PulseTheme.colors.cardBorder)
        if (isLargeFont && isLast) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PulseSpacing.md, vertical = PulseSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                Button(
                    onClick = onNext,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Enter PulseTrack", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onPrevious,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(PulseSpacing.xxs))
                    Text("Back", maxLines = 1)
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PulseSpacing.md, vertical = PulseSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
            ) {
                if (isFirst) {
                    OutlinedButton(
                        onClick = onSkipOrFinish,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("Skip Guide", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    OutlinedButton(
                        onClick = onPrevious,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(PulseSpacing.xxs))
                        Text("Back", maxLines = 1)
                    }
                }

                Button(
                    onClick = onNext,
                    modifier = Modifier
                        .weight(1.25f)
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(
                        text = when {
                            isLast -> "Enter PulseTrack"
                            currentPage == PERMISSIONS_PAGE_INDEX - 1 -> "Permissions"
                            else -> "Next"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!isLast) {
                        Spacer(modifier = Modifier.width(PulseSpacing.xxs))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TutorialPageContainer(
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PulseSpacing.md, vertical = PulseSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
    ) {
        content()
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WelcomePrivacyPage() {
    TutorialPageContainer {
        PulseCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.md),
            ) {
                PulseTrackBrandMark(size = 68.dp)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
                ) {
                    StatusPill(text = "100% OFFLINE-FIRST", color = PulseTheme.colors.elevation)
                    Text(
                        text = "Welcome to PulseTrack",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
            Text(
                text = "Your private telemetry, fitness & utility studio. Zero accounts, zero cloud uploads, zero trackers — every workout, drink, weight log, and timer stays in local SQLite & DataStore on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTheme.colors.mutedText,
            )
        }

        PulseCard {
            Text(
                text = "Semantic Telemetry Color Guide",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(PulseSpacing.xs))
            Text(
                text = "Each metric keeps a consistent color everywhere in the app and widgets so you can read progress at a glance.",
                style = MaterialTheme.typography.bodySmall,
                color = PulseTheme.colors.mutedText,
            )
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                ColorLegendPill("Calories & Burn", PulseTheme.colors.calories)
                ColorLegendPill("Steps & Pace", PulseTheme.colors.steps)
                ColorLegendPill("Elevation & Climb", PulseTheme.colors.elevation)
                ColorLegendPill("Hydration & Fluid", PulseTheme.colors.hydration)
                ColorLegendPill("Utility Studio", PulseTheme.colors.utilityViolet)
            }
        }

        FeatureHighlightCard(
            icon = Icons.Outlined.Shield,
            accentColor = PulseTheme.colors.elevation,
            title = "Privacy by Architecture",
            description = "Optional Health Connect sync is off until you grant access, and circular Privacy Zones trim home/office coordinates automatically when exporting GPX tracks.",
        )
    }
}

@Composable
private fun DashboardBiometricsPage() {
    TutorialPageContainer {
        TutorialHeroHeader(
            icon = Icons.Outlined.SpaceDashboard,
            accentColor = PulseTheme.colors.calories,
            badge = "DASHBOARD & BIOMETRICS",
            title = "Live Goals That Adapt To You",
            subtitle = "PulseTrack turns your height, weight, age, and recorded sessions into accurate daily targets.",
        )

        FeatureHighlightCard(
            icon = Icons.Outlined.SpaceDashboard,
            accentColor = PulseTheme.colors.calories,
            title = "Customizable Dashboard & Insights",
            description = "Reorder or hide cards anytime, track personal records and streaks, and read 7-day cross-metric correlations linking hydration, pace, and climb.",
        )

        FeatureHighlightCard(
            icon = Icons.AutoMirrored.Outlined.DirectionsRun,
            accentColor = PulseTheme.colors.steps,
            title = "Scientific Biometric Engine",
            description = "Calculates BMR/TDEE with Mifflin-St Jeor, active burn with ACSM formulas, and refines stride length from real GPS sessions via exponential moving average.",
        )

        FeatureHighlightCard(
            icon = Icons.Outlined.FavoriteBorder,
            accentColor = PulseTheme.colors.hydration,
            title = "Automatic Weight Recalibration",
            description = "Logging a weight entry updates your profile immediately so calorie and hydration targets stay accurate without manual tweaks.",
        )
    }
}

@Composable
private fun MapsTrackingPage() {
    TutorialPageContainer {
        TutorialHeroHeader(
            icon = Icons.Outlined.Explore,
            accentColor = PulseTheme.colors.steps,
            badge = "MAPS, TRACKING & HISTORY",
            title = "Strava-Style Recording & Heatmaps",
            subtitle = "Record individual activities or capture overall location history across real road and topo maps.",
        )

        FeatureHighlightCard(
            icon = Icons.Outlined.Explore,
            accentColor = PulseTheme.colors.hydration,
            title = "4 Interactive Map Layers",
            description = "Switch between OpenStreetMap Roads, OLED Dark Roads, OpenTopoMap Trails, and an Offline Vector Grid — complete with multi-path Explore Map & density heatmaps.",
        )

        FeatureHighlightCard(
            icon = Icons.AutoMirrored.Outlined.DirectionsRun,
            accentColor = PulseTheme.colors.calories,
            title = "Auto-Pause & Review Before Saving",
            description = "Smart auto-pause tracks Moving Time separately from Elapsed Time. Finish opens a save sheet to set title, activity type, perceived effort (RPE 1–10), and notes.",
        )

        FeatureHighlightCard(
            icon = Icons.Outlined.Shield,
            accentColor = PulseTheme.colors.elevation,
            title = "Barometric Climb & Safe Export",
            description = "2.5m barometric hysteresis filters noisy elevation jitter. Export GPX 1.1 routes (with privacy-zone trimming) or CSV logs anytime.",
        )
    }
}

@Composable
private fun HydrationStudioWidgetsPage() {
    TutorialPageContainer {
        TutorialHeroHeader(
            icon = Icons.Outlined.WaterDrop,
            accentColor = PulseTheme.colors.hydration,
            badge = "HYDRATION, STUDIO & WIDGETS",
            title = "Daily Recovery, Timers & Widgets",
            subtitle = "Everything you need before, during, and after a workout — right down to your home screen.",
        )

        FeatureHighlightCard(
            icon = Icons.Outlined.WaterDrop,
            accentColor = PulseTheme.colors.hydration,
            title = "Dynamic Hydration Ring",
            description = "Daily target adjusts automatically for exertion calories and elevation climb. Beverage multipliers score water, electrolytes, coffee, and tea with smart reminders.",
        )

        FeatureHighlightCard(
            icon = Icons.Outlined.Timer,
            accentColor = PulseTheme.colors.utilityViolet,
            title = "Utility Studio Timers & Counters",
            description = "Monotonic stopwatches with lap splits, HIIT interval & chained timer queues with TTS voice cues and haptics, plus auto-resetting daily habit counters.",
        )

        FeatureHighlightCard(
            icon = Icons.Outlined.SpaceDashboard,
            accentColor = PulseTheme.colors.utilityAmber,
            title = "Glance Home Screen Widgets",
            description = "Pin Water Quick-Log, Daily Telemetry Rings, and Utility Timer shortcuts straight to your launcher with automatic periodic refreshes.",
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionsHubPage(
    permissions: RuntimePermissionSnapshot,
    statusMessage: String?,
    onDismissStatusMessage: () -> Unit,
    onRequestLocation: () -> Unit,
    onRequestActivityRecognition: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestHealthConnect: () -> Unit,
    onRequestAllRuntime: () -> Unit,
    onSkipForNow: () -> Unit,
) {
    TutorialPageContainer {
        PulseCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(PulseTheme.colors.elevation.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = PulseTheme.colors.elevation,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Choose Your Permissions",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${permissions.runtimeGrantedCount} / 3 runtime granted · Every permission is optional",
                        style = PulseTheme.metricTypography.metricLabel,
                        color = PulseTheme.colors.mutedText,
                    )
                }
            }
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
            Text(
                text = "Grant only what you want to use right now. Skip any item comfortably — PulseTrack still works offline for hydration, timers, biometrics, and manual logs.",
                style = MaterialTheme.typography.bodySmall,
                color = PulseTheme.colors.mutedText,
            )
        }

        if (!statusMessage.isNullOrBlank()) {
            PulseCard(
                containerColor = PulseTheme.colors.elevation.copy(alpha = 0.14f),
                borderColor = PulseTheme.colors.elevation.copy(alpha = 0.45f),
                contentPadding = PaddingValues(horizontal = PulseSpacing.md, vertical = PulseSpacing.xs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismissStatusMessage) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Dismiss message",
                        )
                    }
                }
            }
        }

        PermissionItemCard(
            icon = Icons.Outlined.LocationOn,
            accentColor = PulseTheme.colors.calories,
            title = "Location",
            description = "Records GPS routes, live pace, distance, elevation, and your Explore Map location history.",
            status = permissions.locationStatus,
            onAllow = onRequestLocation,
        )

        PermissionItemCard(
            icon = Icons.AutoMirrored.Outlined.DirectionsRun,
            accentColor = PulseTheme.colors.steps,
            title = "Activity Recognition",
            description = "Counts hardware steps efficiently in the background and detects walking, running, hiking, or cycling.",
            status = permissions.activityRecognitionStatus,
            onAllow = onRequestActivityRecognition,
        )

        PermissionItemCard(
            icon = Icons.Outlined.NotificationsNone,
            accentColor = PulseTheme.colors.utilityViolet,
            title = "Notifications",
            description = "Shows live workout progress, hydration reminders, and HIIT timer interval alerts.",
            status = permissions.notificationsStatus,
            onAllow = onRequestNotifications,
        )

        PermissionItemCard(
            icon = Icons.Outlined.FavoriteBorder,
            accentColor = PulseTheme.colors.hydration,
            title = "Health Connect",
            description = "Optional two-way sync for steps, calories, hydration, and weight logs. Disabled cleanly if not installed.",
            status = permissions.healthConnectStatus,
            optionalTag = "OPTIONAL",
            detailText = when (permissions.healthConnectStatus) {
                PermissionStatus.GRANTED ->
                    "${permissions.healthConnectGrantedCount} / ${permissions.healthConnectRequiredCount} permissions active"
                PermissionStatus.NOT_GRANTED ->
                    "${permissions.healthConnectGrantedCount} / ${permissions.healthConnectRequiredCount} permissions granted"
                PermissionStatus.UNAVAILABLE ->
                    "Not installed or unsupported on this device"
            },
            onAllow = onRequestHealthConnect,
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            Button(
                onClick = onRequestAllRuntime,
                enabled = !permissions.allRuntimeGranted,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(PulseSpacing.xs))
                Text(
                    text = if (permissions.allRuntimeGranted) {
                        "All Runtime Permissions Granted"
                    } else {
                        "Allow All Runtime"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            OutlinedButton(
                onClick = onSkipForNow,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
            ) {
                Text(
                    text = "Skip for now — Continue without granting",
                    maxLines = 2,
                )
            }
        }

        Text(
            text = "All data stays on your device. You can change permissions anytime in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.mutedText,
            modifier = Modifier.padding(horizontal = PulseSpacing.xxs),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionItemCard(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    description: String,
    status: PermissionStatus,
    onAllow: () -> Unit,
    optionalTag: String? = null,
    detailText: String? = null,
) {
    val (statusColor, statusLabel) = when (status) {
        PermissionStatus.GRANTED -> PulseTheme.colors.elevation to "GRANTED"
        PermissionStatus.NOT_GRANTED -> PulseTheme.colors.utilityAmber to "NOT GRANTED"
        PermissionStatus.UNAVAILABLE -> PulseTheme.colors.mutedText to "UNAVAILABLE"
    }

    PulseCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    StatusPill(text = statusLabel, color = statusColor)
                    if (!optionalTag.isNullOrBlank()) {
                        StatusPill(text = optionalTag, color = PulseTheme.colors.mutedText)
                    }
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseTheme.colors.mutedText,
                )
                if (!detailText.isNullOrBlank()) {
                    Text(
                        text = detailText,
                        style = PulseTheme.metricTypography.metricLabel,
                        color = statusColor,
                    )
                }
            }
        }

        if (status == PermissionStatus.NOT_GRANTED) {
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
            OutlinedButton(
                onClick = onAllow,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
            ) {
                Text(
                    text = "Allow $title",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TutorialHeroHeader(
    icon: ImageVector,
    accentColor: Color,
    badge: String,
    title: String,
    subtitle: String,
) {
    PulseCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(26.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
            ) {
                StatusPill(text = badge, color = accentColor)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Spacer(modifier = Modifier.height(PulseSpacing.xs))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = PulseTheme.colors.mutedText,
        )
    }
}

@Composable
private fun FeatureHighlightCard(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    description: String,
) {
    PulseCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.14f))
                    .border(1.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseTheme.colors.mutedText,
                )
            }
        }
    }
}

@Composable
private fun ColorLegendPill(
    label: String,
    color: Color,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.3f), RoundedCornerShape(999.dp))
            .padding(horizontal = PulseSpacing.sm, vertical = PulseSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}
