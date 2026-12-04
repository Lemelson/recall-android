package com.recall.android

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.recall.android.designsystem.tokens.RecallTheme
import com.recall.android.designsystem.tokens.ThemeMode as DesignThemeMode
import com.recall.android.domain.model.ThemeMode as DomainThemeMode
import com.recall.android.domain.model.UserSettings
import com.recall.android.ui.AppLaunchRequest
import com.recall.android.ui.RecallAppRoot

/**
 * Single-activity Jetpack Compose host for Recall Android.
 *
 * Supports:
 * - Edge-to-edge transparent system bars synced with adaptive Light/Dark theme
 * - Opening `.recalldeck` files via `ACTION_VIEW`
 * - Direct Study launch from the Jetpack Glance home screen widget
 * - Optional debug launch extras (`--es start_tab decks|library|stats|settings|study --ez skip_onboarding true`)
 */
class MainActivity : ComponentActivity() {

    private var incomingDeckUri by mutableStateOf<Uri?>(null)
    private var launchRequest by mutableStateOf<AppLaunchRequest?>(null)
    private var skipOnboardingOverride by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        consumeIntent(intent)

        val container = RecallApplication.from(this).container

        setContent {
            val settings by container.settingsRepository
                .observeSettings()
                .collectAsState(initial = UserSettings())

            val designThemeMode = settings.themeMode.toDesignThemeMode()
            val isDark = when (designThemeMode) {
                DesignThemeMode.SYSTEM -> isSystemInDarkTheme()
                DesignThemeMode.LIGHT -> false
                DesignThemeMode.DARK -> true
            }

            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
                onDispose {}
            }

            RecallTheme(
                themeMode = designThemeMode,
                useDynamicColor = settings.useDynamicColor,
            ) {
                RecallAppRoot(
                    container = container,
                    incomingDeckUri = incomingDeckUri,
                    onConsumeIncomingDeckUri = { incomingDeckUri = null },
                    launchRequest = launchRequest,
                    onConsumeLaunchRequest = { launchRequest = null },
                    skipOnboardingOverride = skipOnboardingOverride,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        if (intent == null) return

        if (intent.getBooleanExtra(EXTRA_SKIP_ONBOARDING, false)) {
            skipOnboardingOverride = true
        }

        val startTab = intent.getStringExtra(EXTRA_START_TAB)
            ?: if (intent.action == ACTION_STUDY_FROM_WIDGET) TAB_STUDY else null
        val startDeckQuery = intent.getStringExtra(EXTRA_START_DECK_QUERY)
        if (!startTab.isNullOrBlank() || !startDeckQuery.isNullOrBlank()) {
            launchRequest = AppLaunchRequest(
                startTab = startTab,
                deckQuery = startDeckQuery,
            )
        }

        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            incomingDeckUri = intent.data
        }
    }

    companion object {
        const val ACTION_STUDY_FROM_WIDGET = "com.recall.android.action.STUDY_FROM_WIDGET"
        const val EXTRA_START_TAB = "start_tab"
        const val EXTRA_START_DECK_QUERY = "start_deck_query"
        const val EXTRA_SKIP_ONBOARDING = "skip_onboarding"

        const val TAB_DECKS = "decks"
        const val TAB_LIBRARY = "library"
        const val TAB_STATS = "stats"
        const val TAB_SETTINGS = "settings"
        const val TAB_STUDY = "study"
    }
}

private fun DomainThemeMode.toDesignThemeMode(): DesignThemeMode = when (this) {
    DomainThemeMode.SYSTEM -> DesignThemeMode.SYSTEM
    DomainThemeMode.LIGHT -> DesignThemeMode.LIGHT
    DomainThemeMode.DARK -> DesignThemeMode.DARK
}
