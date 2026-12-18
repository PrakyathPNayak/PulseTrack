package com.pulsetrack.app

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.ThemeMode
import com.pulsetrack.feature.dashboard.DashboardRoute
import com.pulsetrack.feature.dashboard.OnboardingRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@Immutable
sealed interface MainUiState {
    data object Loading : MainUiState

    @Immutable
    data class Ready(
        val themeMode: ThemeMode,
        val dynamicColor: Boolean,
        val onboardingCompleted: Boolean,
    ) : MainUiState
}

@Immutable
data class ThemeConfig(
    val darkTheme: Boolean,
    val oledDark: Boolean,
)

fun resolveThemeConfig(
    themeMode: ThemeMode,
    systemInDarkTheme: Boolean,
): ThemeConfig = when (themeMode) {
    ThemeMode.SYSTEM -> ThemeConfig(
        darkTheme = systemInDarkTheme,
        oledDark = systemInDarkTheme,
    )
    ThemeMode.LIGHT -> ThemeConfig(
        darkTheme = false,
        oledDark = false,
    )
    ThemeMode.OLED_DARK -> ThemeConfig(
        darkTheme = true,
        oledDark = true,
    )
}

fun resolveStartDestination(onboardingCompleted: Boolean): Any =
    if (onboardingCompleted) DashboardRoute else OnboardingRoute

@HiltViewModel
class MainViewModel @Inject constructor(
    userPreferencesDataStore: UserPreferencesDataStore,
) : ViewModel() {

    val uiState: StateFlow<MainUiState> = userPreferencesDataStore.preferences
        .map { prefs ->
            MainUiState.Ready(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColor,
                onboardingCompleted = prefs.onboardingCompleted,
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = MainUiState.Loading,
        )
}
