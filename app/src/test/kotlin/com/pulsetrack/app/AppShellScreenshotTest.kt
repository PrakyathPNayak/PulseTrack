package com.pulsetrack.app

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsetrack.app.navigation.TopLevelDestination
import com.pulsetrack.app.navigation.isTopLevelDestinationSelected
import com.pulsetrack.app.navigation.navigateToTopLevelDestination
import com.pulsetrack.app.navigation.shouldShowBottomBar
import com.pulsetrack.core.designsystem.component.MetricReadout
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.component.SectionHeader
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.designsystem.theme.PulseTrackTheme
import com.pulsetrack.feature.dashboard.DashboardRoute
import com.pulsetrack.feature.dashboard.OnboardingRoute
import com.pulsetrack.feature.dashboard.ProfileSettingsRoute
import com.pulsetrack.feature.hydration.HydrationRoute
import com.pulsetrack.feature.nutrition.FoodSearchRoute
import com.pulsetrack.feature.nutrition.NutritionRoute
import com.pulsetrack.feature.tracking.SessionDetailRoute
import com.pulsetrack.feature.tracking.TrackingRoute
import com.pulsetrack.feature.utility.UtilityStudioRoute
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [34],
    qualifiers = "w411dp-h891dp-xxhdpi",
    application = Application::class,
)
class AppShellScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun screenshotPath(name: String): String {
        val outputDir = File(System.getProperty("roborazzi.output.dir") ?: "../artifacts/screenshots")
        outputDir.mkdirs()
        return File(outputDir, name).path
    }

    @Test
    fun captureAppShellLight() {
        composeRule.setContent {
            PulseTrackTheme(darkTheme = false, oledDark = false) {
                AppShellPreviewContent(selectedDestination = TopLevelDestination.DASHBOARD)
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("app_shell_light.png"))
    }

    @Test
    fun captureAppShellOledDark() {
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                AppShellPreviewContent(selectedDestination = TopLevelDestination.DASHBOARD)
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("app_shell_oled_dark.png"))
    }

    @Test
    fun captureAppShellFontScale150() {
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.5f,
                ),
            ) {
                PulseTrackTheme(darkTheme = true, oledDark = true) {
                    AppShellPreviewContent(selectedDestination = TopLevelDestination.FOOD)
                }
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("app_shell_font_1_5x.png"))
    }

    @Test
    fun navHostBottomBarVisibilityMatchesAllRoutes() {
        lateinit var navController: NavHostController
        var bottomBarVisible = false
        var dashboardSelected = false

        composeRule.setContent {
            navController = rememberNavController()
            val entry by navController.currentBackStackEntryAsState()
            val dest = entry?.destination
            bottomBarVisible = shouldShowBottomBar(dest)
            dashboardSelected = isTopLevelDestinationSelected(dest, TopLevelDestination.DASHBOARD)

            PulseTrackTheme(darkTheme = true, oledDark = true) {
                NavHost(
                    navController = navController,
                    startDestination = OnboardingRoute,
                ) {
                    composable<OnboardingRoute> { Text("Onboarding") }
                    composable<DashboardRoute> { Text("Dashboard") }
                    composable<TrackingRoute> { Text("Tracking") }
                    composable<HydrationRoute> { Text("Hydration") }
                    composable<NutritionRoute> { Text("Food") }
                    composable<FoodSearchRoute> { Text("Food Search") }
                    composable<UtilityStudioRoute> { Text("Studio") }
                    composable<ProfileSettingsRoute> { Text("Profile") }
                    composable<SessionDetailRoute> { Text("Session Detail") }
                }
            }
        }

        composeRule.waitForIdle()
        assertFalse(bottomBarVisible)

        composeRule.runOnIdle {
            navController.navigate(DashboardRoute) {
                popUpTo<OnboardingRoute> { inclusive = true }
                launchSingleTop = true
            }
        }
        composeRule.waitForIdle()
        assertTrue(bottomBarVisible)
        assertTrue(dashboardSelected)

        composeRule.runOnIdle { navController.navigateToTopLevelDestination(TopLevelDestination.TRACK) }
        composeRule.waitForIdle()
        assertTrue(bottomBarVisible)
        assertFalse(dashboardSelected)

        composeRule.runOnIdle { navController.navigate(SessionDetailRoute(sessionId = 42L)) }
        composeRule.waitForIdle()
        assertFalse(bottomBarVisible)

        composeRule.runOnIdle { navController.navigateUp() }
        composeRule.waitForIdle()
        assertTrue(bottomBarVisible)

        composeRule.runOnIdle { navController.navigateToTopLevelDestination(TopLevelDestination.HYDRATION) }
        composeRule.waitForIdle()
        assertTrue(bottomBarVisible)

        composeRule.runOnIdle { navController.navigateToTopLevelDestination(TopLevelDestination.FOOD) }
        composeRule.waitForIdle()
        assertTrue(bottomBarVisible)

        composeRule.runOnIdle { navController.navigate(FoodSearchRoute(mealType = "BREAKFAST")) }
        composeRule.waitForIdle()
        assertFalse(bottomBarVisible)

        composeRule.runOnIdle { navController.navigateUp() }
        composeRule.waitForIdle()
        assertTrue(bottomBarVisible)

        composeRule.runOnIdle { navController.navigateToTopLevelDestination(TopLevelDestination.STUDIO) }
        composeRule.waitForIdle()
        assertTrue(bottomBarVisible)

        composeRule.runOnIdle { navController.navigate(ProfileSettingsRoute) }
        composeRule.waitForIdle()
        assertFalse(bottomBarVisible)
    }
}

@Composable
private fun AppShellPreviewContent(
    selectedDestination: TopLevelDestination,
) {
    val pulseColors = PulseTheme.colors
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            PulseTrackBottomBar(
                selectedDestination = selectedDestination,
                onSelectDestination = {},
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .padding(PulseSpacing.md),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.md),
        ) {
            SectionHeader(
                title = "PulseTrack",
                subtitle = "Active tab: ${selectedDestination.label}",
            )
            PulseCard {
                MetricReadout(
                    label = "Daily Burn",
                    value = "2,420",
                    unit = "kcal",
                    accentColor = pulseColors.calories,
                )
            }
            PulseCard {
                MetricReadout(
                    label = "Hydration",
                    value = "1,850",
                    unit = "ml",
                    accentColor = pulseColors.hydration,
                )
            }
        }
    }
}
