package com.pulsetrack.app

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.ThemeMode
import com.pulsetrack.feature.dashboard.DashboardRoute
import com.pulsetrack.feature.dashboard.OnboardingRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialStateIsLoadingThenTransitionsToDefaultReadyState() = runTest(testDispatcher) {
        val prefsStore = UserPreferencesDataStore(FakePreferencesDataStore())
        val viewModel = MainViewModel(prefsStore)

        assertEquals(MainUiState.Loading, viewModel.uiState.value)

        val collectJob = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(
            MainUiState.Ready(
                themeMode = ThemeMode.OLED_DARK,
                dynamicColor = false,
                onboardingCompleted = false,
            ),
            viewModel.uiState.value,
        )
        collectJob.cancel()
    }

    @Test
    fun themeModeDynamicColorAndOnboardingUpdatesFlowIntoReadyState() = runTest(testDispatcher) {
        val prefsStore = UserPreferencesDataStore(FakePreferencesDataStore())
        val viewModel = MainViewModel(prefsStore)
        val collectJob = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        prefsStore.setThemeMode(ThemeMode.LIGHT)
        prefsStore.setDynamicColor(true)
        advanceUntilIdle()

        val afterTheme = viewModel.uiState.value as MainUiState.Ready
        assertEquals(ThemeMode.LIGHT, afterTheme.themeMode)
        assertTrue(afterTheme.dynamicColor)
        assertFalse(afterTheme.onboardingCompleted)
        assertEquals(OnboardingRoute, resolveStartDestination(afterTheme.onboardingCompleted))

        prefsStore.setThemeMode(ThemeMode.SYSTEM)
        prefsStore.setOnboardingCompleted(true)
        advanceUntilIdle()

        val afterOnboarding = viewModel.uiState.value as MainUiState.Ready
        assertEquals(ThemeMode.SYSTEM, afterOnboarding.themeMode)
        assertTrue(afterOnboarding.onboardingCompleted)
        assertEquals(DashboardRoute, resolveStartDestination(afterOnboarding.onboardingCompleted))

        collectJob.cancel()
    }

    @Test
    fun resolveThemeConfigRespectsAllThemeModesAndDefaultsDarkToOled() {
        assertEquals(
            ThemeConfig(darkTheme = true, oledDark = true),
            resolveThemeConfig(ThemeMode.OLED_DARK, systemInDarkTheme = false),
        )
        assertEquals(
            ThemeConfig(darkTheme = true, oledDark = true),
            resolveThemeConfig(ThemeMode.OLED_DARK, systemInDarkTheme = true),
        )
        assertEquals(
            ThemeConfig(darkTheme = false, oledDark = false),
            resolveThemeConfig(ThemeMode.LIGHT, systemInDarkTheme = true),
        )
        assertEquals(
            ThemeConfig(darkTheme = false, oledDark = false),
            resolveThemeConfig(ThemeMode.LIGHT, systemInDarkTheme = false),
        )
        assertEquals(
            ThemeConfig(darkTheme = true, oledDark = true),
            resolveThemeConfig(ThemeMode.SYSTEM, systemInDarkTheme = true),
        )
        assertEquals(
            ThemeConfig(darkTheme = false, oledDark = false),
            resolveThemeConfig(ThemeMode.SYSTEM, systemInDarkTheme = false),
        )
    }

    @Test
    fun resolveStartDestinationRoutesIncompleteUsersToOnboardingAndCompletedToDashboard() {
        assertEquals(OnboardingRoute, resolveStartDestination(onboardingCompleted = false))
        assertEquals(DashboardRoute, resolveStartDestination(onboardingCompleted = true))
    }

    @Test
    fun onboardingCompletedPreferencesRoundTrip() = runTest(testDispatcher) {
        val prefsStore = UserPreferencesDataStore(FakePreferencesDataStore())
        assertFalse(prefsStore.preferences.first().onboardingCompleted)

        prefsStore.setOnboardingCompleted(true)
        assertTrue(prefsStore.preferences.first().onboardingCompleted)
    }
}

private class FakePreferencesDataStore(
    initial: Preferences = emptyPreferences(),
) : DataStore<Preferences> {

    private val state = MutableStateFlow(initial)

    override val data: Flow<Preferences> = state

    override suspend fun updateData(
        transform: suspend (t: Preferences) -> Preferences,
    ): Preferences {
        val updated = transform(state.value)
        state.value = updated
        return updated
    }
}
