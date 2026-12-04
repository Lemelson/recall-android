package com.recall.android.data.ai

import com.recall.android.domain.ai.AICardGenerationRequest
import com.recall.android.domain.ai.AIDictationResult
import com.recall.android.domain.ai.AIGenerationResult
import com.recall.android.domain.ai.AIQuotaStatus
import com.recall.android.domain.model.AIProvider
import com.recall.android.domain.model.AIUsageSummary
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.TranscriptionProvider
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.AICardService

/**
 * Provider-aware [AICardService] router:
 * - Delegates `generateCards` and `editCard` to [AnthropicAICardService] or [OpenRouterAICardService]
 *   based on `UserSettings.aiProvider`, automatically falling back to the other configured provider
 *   when the preferred provider has no API key.
 * - Delegates `transcribeAudio` to [DeepgramTranscriptionService] or [OpenRouterAICardService]
 *   based on `UserSettings.transcriptionProvider`, automatically falling back to the other configured
 *   transcription provider when the preferred one has no API key.
 */
class CompositeAICardService(
    private val settingsProvider: suspend () -> UserSettings,
    private val anthropicService: AnthropicAICardService,
    private val openRouterService: OpenRouterAICardService,
    private val deepgramService: DeepgramTranscriptionService,
    private val usageTracker: AIUsageTracker,
    private val weeklyGenerationLimit: Int = OpenRouterAICardService.DEFAULT_WEEKLY_GENERATION_LIMIT,
    private val weeklyTranscriptionLimitSeconds: Double = OpenRouterAICardService.DEFAULT_WEEKLY_TRANSCRIPTION_LIMIT_SECONDS,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : AICardService {

    override suspend fun generateCards(request: AICardGenerationRequest): AIGenerationResult {
        val target = resolveGenerationService()
        return target.generateCards(request)
    }

    override suspend fun editCard(
        existingFields: CardFieldValues,
        blueprint: NoteTypeBlueprint,
        instruction: String,
    ): CardFieldValues {
        val target = resolveGenerationService()
        return target.editCard(
            existingFields = existingFields,
            blueprint = blueprint,
            instruction = instruction,
        )
    }

    override suspend fun transcribeAudio(audioBytes: ByteArray, mimeType: String): AIDictationResult {
        val settings = settingsProvider()
        return when (settings.transcriptionProvider) {
            TranscriptionProvider.DEEPGRAM -> {
                if (deepgramService.isConfigured()) {
                    deepgramService.transcribeAudio(audioBytes = audioBytes, mimeType = mimeType)
                } else if (openRouterService.isConfigured()) {
                    openRouterService.transcribeAudio(audioBytes = audioBytes, mimeType = mimeType)
                } else {
                    deepgramService.transcribeAudio(audioBytes = audioBytes, mimeType = mimeType)
                }
            }
            TranscriptionProvider.OPENROUTER_WHISPER -> {
                if (openRouterService.isConfigured()) {
                    openRouterService.transcribeAudio(audioBytes = audioBytes, mimeType = mimeType)
                } else if (deepgramService.isConfigured()) {
                    deepgramService.transcribeAudio(audioBytes = audioBytes, mimeType = mimeType)
                } else {
                    openRouterService.transcribeAudio(audioBytes = audioBytes, mimeType = mimeType)
                }
            }
        }
    }

    override suspend fun getQuotaStatus(): AIQuotaStatus {
        val isConfigured = anthropicService.isConfigured() ||
            openRouterService.isConfigured() ||
            deepgramService.isConfigured()
        val hasPersonalKey = anthropicService.hasPersonalKey() ||
            openRouterService.hasPersonalKey() ||
            deepgramService.hasPersonalKey()
        val usage = usageTracker.currentUsage(nowProvider())
        return AIQuotaStatus(
            isConfigured = isConfigured,
            hasPersonalKey = hasPersonalKey,
            weeklyGenerationRequests = usage.generationRequests,
            weeklyTranscriptionSeconds = usage.transcriptionSeconds,
            weeklyTokensUsed = usage.tokensUsed,
            weeklyGenerationLimit = weeklyGenerationLimit,
            weeklyTranscriptionLimitSeconds = weeklyTranscriptionLimitSeconds,
        )
    }

    override suspend fun getWeeklyUsage(): AIUsageSummary =
        usageTracker.currentUsage(nowProvider())

    private suspend fun resolveGenerationService(): AICardService {
        val settings = settingsProvider()
        return when (settings.aiProvider) {
            AIProvider.ANTHROPIC -> {
                when {
                    anthropicService.isConfigured() -> anthropicService
                    openRouterService.isConfigured() -> openRouterService
                    else -> anthropicService
                }
            }
            AIProvider.OPENROUTER -> {
                when {
                    openRouterService.isConfigured() -> openRouterService
                    anthropicService.isConfigured() -> anthropicService
                    else -> openRouterService
                }
            }
        }
    }
}
