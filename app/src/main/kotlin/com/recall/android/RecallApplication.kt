package com.recall.android

import android.app.Application
import android.content.Context
import com.recall.android.data.di.RecallDataContainer
import com.recall.android.domain.importers.ImporterRegistry
import com.recall.android.domain.model.NoteTypeRegistry
import com.recall.android.domain.scheduling.SchedulerRegistry
import com.recall.android.widget.updateRecallWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application entry point for Recall Android.
 *
 * Registers built-in domain schedulers, note types, and importers, holds the singleton
 * [RecallDataContainer], and asynchronously seeds starter decks on first launch.
 */
class RecallApplication : Application() {

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var container: RecallDataContainer
        private set

    override fun onCreate() {
        super.onCreate()

        // Ensure all built-in domain plugins are registered before data access.
        SchedulerRegistry.shared.registerBuiltins()
        NoteTypeRegistry.shared.registerBuiltins()
        ImporterRegistry.shared.registerBuiltins()

        container = RecallDataContainer(
            context = this,
            bundledAnthropicApiKey = BuildConfig.LOCAL_ANTHROPIC_API_KEY.takeIf { it.isNotBlank() },
            bundledDeepgramApiKey = BuildConfig.LOCAL_DEEPGRAM_API_KEY.takeIf { it.isNotBlank() },
            bundledOpenRouterApiKey = BuildConfig.LOCAL_OPENROUTER_API_KEY.takeIf { it.isNotBlank() },
        )

        applicationScope.launch {
            runCatching {
                container.seedInitialDataIfNeeded()
            }
            updateRecallWidgets(this@RecallApplication)
        }
    }

    override fun onTerminate() {
        if (::container.isInitialized) {
            container.close()
        }
        super.onTerminate()
    }

    companion object {
        fun from(context: Context): RecallApplication =
            context.applicationContext as RecallApplication
    }
}
