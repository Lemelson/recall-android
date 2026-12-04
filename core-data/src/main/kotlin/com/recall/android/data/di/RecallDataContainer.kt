package com.recall.android.data.di

import android.content.Context
import com.recall.android.data.ai.AnthropicAICardService
import com.recall.android.data.ai.CompositeAICardService
import com.recall.android.data.ai.DeepgramTranscriptionService
import com.recall.android.data.ai.OpenRouterAICardService
import com.recall.android.data.ai.RoomAIUsageTracker
import com.recall.android.data.importers.AndroidAnkiApkgImporter
import com.recall.android.data.importers.AndroidPdfTextExtractor
import com.recall.android.data.local.EntityMappers.toDomain
import com.recall.android.data.local.RecallDatabase
import com.recall.android.data.local.StarterDecksCatalog
import com.recall.android.data.repository.CompositeAuthRepository
import com.recall.android.data.repository.CompositeSharingRepository
import com.recall.android.data.repository.CompositeSocialRepository
import com.recall.android.data.repository.LocalAuthRepository
import com.recall.android.data.repository.LocalSharingRepository
import com.recall.android.data.repository.LocalSocialRepository
import com.recall.android.data.repository.RoomCardRepository
import com.recall.android.data.repository.RoomDeckRepository
import com.recall.android.data.repository.RoomSettingsRepository
import com.recall.android.data.repository.RoomStatsRepository
import com.recall.android.data.repository.RoomStudySchedulingService
import com.recall.android.data.repository.SupabaseAuthRepository
import com.recall.android.data.repository.SupabaseConfig
import com.recall.android.data.repository.SupabaseSharingRepository
import com.recall.android.data.repository.SupabaseSocialRepository
import com.recall.android.data.services.AndroidHapticsService
import com.recall.android.data.services.AndroidSecureKeyStore
import com.recall.android.data.services.AndroidSpeechService
import com.recall.android.data.services.WorkManagerReminderService
import com.recall.android.domain.importers.ImporterRegistry
import com.recall.android.domain.model.NoteTypeRegistry
import com.recall.android.domain.repository.AICardService
import com.recall.android.domain.repository.AnkiApkgImporter
import com.recall.android.domain.repository.AuthRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.PdfTextExtractor
import com.recall.android.domain.repository.ReminderService
import com.recall.android.domain.repository.SecureKeyStore
import com.recall.android.domain.repository.SharingRepository
import com.recall.android.domain.repository.SocialRepository
import com.recall.android.domain.repository.SpeechService
import com.recall.android.domain.scheduling.SchedulerRegistry
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Manual dependency injection container for `:core-data`.
 * Wires Room, domain registries, repositories, AI, importers, and Android platform services.
 */
class RecallDataContainer(
    context: Context,
    supabaseUrl: String? = null,
    supabaseAnonKey: String? = null,
    bundledOpenRouterApiKey: String? = null,
    database: RecallDatabase? = null,
    bundledAnthropicApiKey: String? = null,
    bundledDeepgramApiKey: String? = null,
) {
    private val appContext: Context = context.applicationContext
    private val seedMutex = Mutex()

    val database: RecallDatabase = database ?: RecallDatabase.create(appContext)
    val schedulerRegistry: SchedulerRegistry = SchedulerRegistry.shared
    val noteTypeRegistry: NoteTypeRegistry = NoteTypeRegistry.shared
    val importerRegistry: ImporterRegistry = ImporterRegistry.shared

    val supabaseConfig: SupabaseConfig = SupabaseConfig.fromRaw(
        rawUrl = supabaseUrl,
        rawAnonKey = supabaseAnonKey,
    )

    val secureKeyStore: SecureKeyStore = AndroidSecureKeyStore(appContext)
    private val androidSpeechService: AndroidSpeechService = AndroidSpeechService(appContext)
    val speechService: SpeechService = androidSpeechService
    val hapticsService: HapticsService = AndroidHapticsService(appContext)
    val reminderService: ReminderService = WorkManagerReminderService(appContext)

    val deckRepository: RoomDeckRepository = RoomDeckRepository(
        db = this.database,
        schedulers = schedulerRegistry,
        noteTypes = noteTypeRegistry,
    )

    val cardRepository: RoomCardRepository = RoomCardRepository(
        db = this.database,
        schedulers = schedulerRegistry,
        noteTypes = noteTypeRegistry,
    )

    val studySchedulingService: RoomStudySchedulingService = RoomStudySchedulingService(
        db = this.database,
        schedulers = schedulerRegistry,
    )

    val statsRepository: RoomStatsRepository = RoomStatsRepository(
        db = this.database,
        schedulers = schedulerRegistry,
    )

    val settingsRepository: RoomSettingsRepository = RoomSettingsRepository(
        db = this.database,
        onAfterErase = {
            reminderService.cancelDailyReminder()
        },
    )

    private val localAuthRepository = LocalAuthRepository(this.database)
    private val remoteAuthRepository: SupabaseAuthRepository? = if (supabaseConfig.isConfigured) {
        SupabaseAuthRepository(config = supabaseConfig, keyStore = secureKeyStore)
    } else {
        null
    }

    val authRepository: AuthRepository = CompositeAuthRepository(
        config = supabaseConfig,
        local = localAuthRepository,
        remote = remoteAuthRepository,
    )

    private val localSocialRepository = LocalSocialRepository(this.database)
    private val remoteSocialRepository: SupabaseSocialRepository? =
        if (supabaseConfig.isConfigured && remoteAuthRepository != null) {
            SupabaseSocialRepository(
                config = supabaseConfig,
                tokenProvider = remoteAuthRepository,
                deckExporter = { deckId, summary ->
                    val deck = this.database.deckDao().getDeck(deckId)?.toDomain()
                        ?: throw IllegalArgumentException("Deck not found: $deckId")
                    val cards = this.database.cardDao().getCardsWithStatesByDeck(deckId).map { it.toDomain() }
                    val author = authRepository.currentUser()?.displayName
                    val payload = LocalSocialRepository.buildSharedPayload(
                        deck = deck,
                        cardsWithStates = cards,
                        summary = summary,
                        authorName = author,
                    )
                    SupabaseSocialRepository.DeckExportInfo(deck = deck, payload = payload)
                },
                onDeckPublishedLocally = { deckId, publishedAtMillis ->
                    val entity = this.database.deckDao().getDeck(deckId) ?: return@SupabaseSocialRepository
                    this.database.deckDao().upsert(
                        entity.copy(
                            isPublished = true,
                            publishedAtMillis = publishedAtMillis,
                            updatedAtMillis = publishedAtMillis,
                        ),
                    )
                },
                onDeckUnpublishedLocally = { deckId ->
                    val entity = this.database.deckDao().getDeck(deckId) ?: return@SupabaseSocialRepository
                    this.database.deckDao().upsert(
                        entity.copy(
                            isPublished = false,
                            publishedAtMillis = null,
                            updatedAtMillis = System.currentTimeMillis(),
                        ),
                    )
                },
            )
        } else {
            null
        }

    val socialRepository: SocialRepository = CompositeSocialRepository(
        config = supabaseConfig,
        local = localSocialRepository,
        remote = remoteSocialRepository,
    )

    private val localSharingRepository = LocalSharingRepository(
        db = this.database,
        deckRepository = deckRepository,
    )
    private val remoteSharingRepository: SupabaseSharingRepository? = if (supabaseConfig.isConfigured) {
        SupabaseSharingRepository(
            config = supabaseConfig,
            localExporter = { deckId -> localSharingRepository.exportDeck(deckId) },
            localImporter = { payload, sourceLibraryId ->
                localSharingRepository.importDeck(payload, sourceLibraryId)
            },
            tokenProvider = remoteAuthRepository,
            onShareCodePersisted = { deckId, code ->
                val entity = this.database.deckDao().getDeck(deckId) ?: return@SupabaseSharingRepository
                val now = System.currentTimeMillis()
                this.database.deckDao().upsert(
                    entity.copy(
                        shareCode = code.rawValue,
                        sharedAtMillis = now,
                        updatedAtMillis = now,
                    ),
                )
            },
        )
    } else {
        null
    }

    val sharingRepository: SharingRepository = CompositeSharingRepository(
        config = supabaseConfig,
        local = localSharingRepository,
        remote = remoteSharingRepository,
    )

    private val aiUsageTracker = RoomAIUsageTracker(this.database.aiUsageDao())

    val anthropicAICardService: AnthropicAICardService = AnthropicAICardService(
        keyStore = secureKeyStore,
        usageTracker = aiUsageTracker,
        modelProvider = { settingsRepository.getSettings().anthropicModel },
        bundledApiKey = bundledAnthropicApiKey,
    )

    val openRouterAICardService: OpenRouterAICardService = OpenRouterAICardService(
        keyStore = secureKeyStore,
        usageTracker = aiUsageTracker,
        modelProvider = { settingsRepository.getSettings().openRouterModel },
        bundledApiKey = bundledOpenRouterApiKey,
    )

    val deepgramTranscriptionService: DeepgramTranscriptionService = DeepgramTranscriptionService(
        keyStore = secureKeyStore,
        usageTracker = aiUsageTracker,
        modelProvider = { settingsRepository.getSettings().deepgramModel },
        languageHintsProvider = { settingsRepository.getSettings().deepgramLanguageHints },
        bundledApiKey = bundledDeepgramApiKey,
    )

    val aiCardService: AICardService = CompositeAICardService(
        settingsProvider = { settingsRepository.getSettings() },
        anthropicService = anthropicAICardService,
        openRouterService = openRouterAICardService,
        deepgramService = deepgramTranscriptionService,
        usageTracker = aiUsageTracker,
    )

    val ankiApkgImporter: AnkiApkgImporter = AndroidAnkiApkgImporter(appContext)
    val pdfTextExtractor: PdfTextExtractor = AndroidPdfTextExtractor(appContext)

    /**
     * Ensures persistent settings exist, syncs haptics preference, and seeds
     * starter decks on a fresh empty database (idempotent and safe to call on launch).
     */
    suspend fun seedInitialDataIfNeeded() {
        seedMutex.withLock {
            val settings = settingsRepository.ensureInitialized()
            hapticsService.isEnabled = settings.hapticsEnabled
            if (database.deckDao().countDecks() == 0) {
                for ((sourceId, payload) in StarterDecksCatalog.initialSeedPayloads()) {
                    deckRepository.installPayload(payload = payload, sourceLibraryId = sourceId)
                }
            }
        }
    }

    fun close() {
        androidSpeechService.shutdown()
        database.close()
    }
}
