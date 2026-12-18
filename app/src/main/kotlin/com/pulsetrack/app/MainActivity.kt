package com.pulsetrack.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulsetrack.core.designsystem.theme.PulseTrackTheme
import com.pulsetrack.core.model.ThemeMode
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val openHealthConnectSettings = isHealthConnectRationaleIntent(intent)

        setContent {
            val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
            val systemInDarkTheme = isSystemInDarkTheme()

            val themeMode = when (val state = uiState) {
                MainUiState.Loading -> ThemeMode.SYSTEM
                is MainUiState.Ready -> state.themeMode
            }
            val dynamicColor = when (val state = uiState) {
                MainUiState.Loading -> false
                is MainUiState.Ready -> state.dynamicColor
            }
            val themeConfig = resolveThemeConfig(
                themeMode = themeMode,
                systemInDarkTheme = systemInDarkTheme,
            )

            DisposableEffect(themeConfig.darkTheme) {
                val statusBarStyle = if (themeConfig.darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                val navigationBarStyle = if (themeConfig.darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = statusBarStyle,
                    navigationBarStyle = navigationBarStyle,
                )
                onDispose {}
            }

            PulseTrackTheme(
                darkTheme = themeConfig.darkTheme,
                oledDark = themeConfig.oledDark,
                dynamicColor = dynamicColor,
            ) {
                when (val state = uiState) {
                    MainUiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        )
                    }

                    is MainUiState.Ready -> {
                        PulseTrackApp(
                            onboardingCompleted = state.onboardingCompleted,
                            openHealthConnectSettings = openHealthConnectSettings,
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val ACTION_SHOW_PERMISSIONS_RATIONALE =
            "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE"
        private const val ACTION_VIEW_PERMISSION_USAGE =
            "android.intent.action.VIEW_PERMISSION_USAGE"

        internal fun isHealthConnectRationaleIntent(intent: Intent?): Boolean {
            val action = intent?.action ?: return false
            return action == ACTION_SHOW_PERMISSIONS_RATIONALE ||
                action == ACTION_VIEW_PERMISSION_USAGE
        }
    }
}
