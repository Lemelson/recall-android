package com.recall.android.domain.ai

import com.recall.android.domain.model.AIProvider
import com.recall.android.domain.model.FieldDefinition
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.SecureKeyStore
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Shared AI key identifiers and default model constants accessible across domain, data, and UI modules.
 */
object AIConstants {
    const val KEY_OPENROUTER_API_KEY: String = SecureKeyStore.KEY_OPENROUTER_API_KEY
    const val KEY_ANTHROPIC_API_KEY: String = SecureKeyStore.KEY_ANTHROPIC_API_KEY
    const val KEY_DEEPGRAM_API_KEY: String = SecureKeyStore.KEY_DEEPGRAM_API_KEY

    const val DEFAULT_ANTHROPIC_MODEL: String = UserSettings.DEFAULT_ANTHROPIC_MODEL
    const val DEFAULT_OPENROUTER_MODEL: String = UserSettings.DEFAULT_OPENROUTER_MODEL
    const val DEFAULT_DEEPGRAM_MODEL: String = UserSettings.DEFAULT_DEEPGRAM_MODEL
    const val DEFAULT_DEEPGRAM_LANGUAGE_HINTS: String = UserSettings.DEFAULT_DEEPGRAM_LANGUAGE_HINTS
    const val DEFAULT_TRANSCRIPTION_MODEL: String = UserSettings.DEFAULT_TRANSCRIPTION_MODEL
}

/**
 * Selectable LLM model metadata for Settings / model picker UI.
 */
@Serializable
data class AIModelOption(
    val id: String,
    val displayName: String,
    val provider: AIProvider,
    val description: String = "",
    val isDefault: Boolean = false,
)

/**
 * Verified catalog of Anthropic Claude and OpenRouter models supported by Recall.
 */
object AIModelCatalog {
    const val DEFAULT_ANTHROPIC_MODEL_ID: String = UserSettings.DEFAULT_ANTHROPIC_MODEL
    const val DEFAULT_OPENROUTER_MODEL_ID: String = UserSettings.DEFAULT_OPENROUTER_MODEL
    const val DEFAULT_DEEPGRAM_MODEL_ID: String = UserSettings.DEFAULT_DEEPGRAM_MODEL

    val anthropicModels: List<AIModelOption> = listOf(
        AIModelOption(
            id = "claude-opus-5-5",
            displayName = "Claude Opus 5.5",
            provider = AIProvider.ANTHROPIC,
            description = "Highest quality bilingual cards, natural examples & nuance (Default)",
            isDefault = true,
        ),
        AIModelOption(
            id = "claude-sonnet-5-5",
            displayName = "Claude Sonnet 5.5",
            provider = AIProvider.ANTHROPIC,
            description = "Fast, balanced quality for everyday card generation & editing",
        ),
        AIModelOption(
            id = "claude-haiku-5-5",
            displayName = "Claude Haiku 5.5",
            provider = AIProvider.ANTHROPIC,
            description = "Ultra-fast, lightweight card drafts and quick edits",
        ),
        AIModelOption(
            id = "claude-fable-5-2",
            displayName = "Claude Fable 5.2",
            provider = AIProvider.ANTHROPIC,
            description = "Expressive example sentences, storytelling & cultural context",
        ),
        AIModelOption(
            id = "claude-opus-4-6",
            displayName = "Claude Opus 4.6",
            provider = AIProvider.ANTHROPIC,
            description = "Previous-generation flagship reasoning model",
        ),
        AIModelOption(
            id = "claude-sonnet-4-6",
            displayName = "Claude Sonnet 4.6",
            provider = AIProvider.ANTHROPIC,
            description = "Previous-generation balanced model",
        ),
    )

    val openRouterModels: List<AIModelOption> = listOf(
        AIModelOption(
            id = "deepseek/deepseek-v4-flash-0731",
            displayName = "DeepSeek V4 Flash",
            provider = AIProvider.OPENROUTER,
            description = "Fast reasoning model via OpenRouter (Default)",
            isDefault = true,
        ),
        AIModelOption(
            id = "anthropic/claude-opus-5-5",
            displayName = "Claude Opus 5.5 (OpenRouter)",
            provider = AIProvider.OPENROUTER,
            description = "Anthropic Claude Opus 5.5 routed via OpenRouter",
        ),
        AIModelOption(
            id = "openai/gpt-4.1-mini",
            displayName = "GPT-4.1 Mini",
            provider = AIProvider.OPENROUTER,
            description = "Compact OpenAI model via OpenRouter",
        ),
    )

    val allModels: List<AIModelOption> = anthropicModels + openRouterModels

    fun modelsFor(provider: AIProvider): List<AIModelOption> = when (provider) {
        AIProvider.ANTHROPIC -> anthropicModels
        AIProvider.OPENROUTER -> openRouterModels
    }

    fun defaultModelId(provider: AIProvider): String = when (provider) {
        AIProvider.ANTHROPIC -> DEFAULT_ANTHROPIC_MODEL_ID
        AIProvider.OPENROUTER -> DEFAULT_OPENROUTER_MODEL_ID
    }

    fun findById(id: String): AIModelOption? = allModels.firstOrNull { it.id == id }
}

@Serializable
sealed interface AICardGenerationMode {
    @Serializable
    data class Prompt(val instruction: String) : AICardGenerationMode

    @Serializable
    data class SourceText(val text: String) : AICardGenerationMode
}

@Serializable
data class AICardGenerationRequest(
    val mode: AICardGenerationMode,
    val desiredCount: Int = 20,
    val fields: List<FieldDefinition> = DEFAULT_BASIC_FIELDS,
    val existingPrompts: List<String> = emptyList(),
) {
    val clampedDesiredCount: Int
        get() = desiredCount.coerceIn(1, 100)

    companion object {
        val DEFAULT_BASIC_FIELDS: List<FieldDefinition> = NoteTypeBlueprint.BASIC.fields
    }
}

@Serializable
data class AIGeneratedCard(
    val id: String = UUID.randomUUID().toString(),
    val fields: Map<String, String>,
) {
    val front: String
        get() = fields["front"].orEmpty()

    val back: String
        get() = fields["back"].orEmpty()

    val exampleFront: String
        get() = fields["exampleFront"].orEmpty()

    val exampleBack: String
        get() = fields["exampleBack"].orEmpty()

    val explanation: String
        get() = fields["explanation"].orEmpty()

    companion object {
        fun basic(
            front: String,
            back: String,
            id: String = UUID.randomUUID().toString(),
            exampleFront: String? = null,
            exampleBack: String? = null,
            explanation: String? = null,
        ): AIGeneratedCard {
            val map = LinkedHashMap<String, String>()
            map["front"] = front
            map["back"] = back
            if (!exampleFront.isNullOrBlank()) map["exampleFront"] = exampleFront.trim()
            if (!exampleBack.isNullOrBlank()) map["exampleBack"] = exampleBack.trim()
            if (!explanation.isNullOrBlank()) map["explanation"] = explanation.trim()
            return AIGeneratedCard(id = id, fields = map)
        }
    }
}

@Serializable
data class AIUsageStat(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = promptTokens + completionTokens,
)

@Serializable
data class AIGenerationResult(
    val cards: List<AIGeneratedCard>,
    val usage: AIUsageStat = AIUsageStat(),
)

@Serializable
data class AIDictationResult(
    val transcript: String,
    val durationSeconds: Double = 0.0,
)

@Serializable
data class AIQuotaStatus(
    val isConfigured: Boolean,
    val hasPersonalKey: Boolean = false,
    val weeklyGenerationRequests: Int = 0,
    val weeklyTranscriptionSeconds: Double = 0.0,
    val weeklyTokensUsed: Int = 0,
    val weeklyGenerationLimit: Int? = null,
    val weeklyTranscriptionLimitSeconds: Double? = null,
) {
    val isGenerationQuotaExceeded: Boolean
        get() = weeklyGenerationLimit != null && weeklyGenerationRequests >= weeklyGenerationLimit

    val isTranscriptionQuotaExceeded: Boolean
        get() = weeklyTranscriptionLimitSeconds != null &&
            weeklyTranscriptionSeconds >= weeklyTranscriptionLimitSeconds
}

sealed class AIException(message: String) : Exception(message) {
    class NotConfigured : AIException("AI key is not configured.")
    class Empty : AIException("AI returned no flashcards.")
    class Decoding(detail: String) : AIException("Could not parse AI response: $detail")
    class InvalidCard(val cardNumber: Int, val reason: String) :
        AIException("Card #$cardNumber is invalid: $reason")
    class Network(detail: String) : AIException("Network error: $detail")
    class Http(val statusCode: Int, detail: String?) :
        AIException("AI server error ($statusCode)${detail?.let { ": $it" }.orEmpty()}")
}
