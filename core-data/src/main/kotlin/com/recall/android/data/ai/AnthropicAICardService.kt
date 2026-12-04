package com.recall.android.data.ai

import com.recall.android.domain.ai.AICardGenerationRequest
import com.recall.android.domain.ai.AIDictationResult
import com.recall.android.domain.ai.AIException
import com.recall.android.domain.ai.AIGenerationResult
import com.recall.android.domain.ai.AIPrompts
import com.recall.android.domain.ai.AIQuotaStatus
import com.recall.android.domain.ai.AIUsageStat
import com.recall.android.domain.model.AIUsageSummary
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.AICardService
import com.recall.android.domain.repository.SecureKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Native Anthropic Claude Messages API client implementing [AICardService]:
 * - Default model `claude-opus-5-5` (configurable via [modelProvider])
 * - Calls `POST /v1/messages` with `x-api-key` and `anthropic-version: 2023-06-01`
 * - `max_tokens = 8192`, clean fence stripping + strict card validation (including Serbian Travel)
 * - Supports AI card generation AND AI card editing (`editCard`)
 * - One bounded transient-failure retry on 429, 500, 502, 503, 529 (overloaded), 408, or network I/O
 * - Weekly generation quota enforcement via [AIUsageTracker]
 */
class AnthropicAICardService(
    private val keyStore: SecureKeyStore,
    private val usageTracker: AIUsageTracker,
    private val modelProvider: suspend () -> String = { UserSettings.DEFAULT_ANTHROPIC_MODEL },
    private val bundledApiKey: String? = null,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val maxTokens: Int = DEFAULT_MAX_TOKENS,
    private val weeklyGenerationLimit: Int = OpenRouterAICardService.DEFAULT_WEEKLY_GENERATION_LIMIT,
    private val weeklyTranscriptionLimitSeconds: Double = OpenRouterAICardService.DEFAULT_WEEKLY_TRANSCRIPTION_LIMIT_SECONDS,
    private val retryDelayMillis: Long = DEFAULT_RETRY_DELAY_MILLIS,
    private val client: OkHttpClient = defaultClient(),
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : AICardService {

    override suspend fun generateCards(request: AICardGenerationRequest): AIGenerationResult {
        val apiKey = resolveApiKey() ?: throw AIException.NotConfigured()
        enforceGenerationQuota()

        val model = modelProvider().trim().ifEmpty { UserSettings.DEFAULT_ANTHROPIC_MODEL }
        val systemPrompt = AIPrompts.systemPrompt(request.fields)
        val userPrompt = AIPrompts.userPrompt(request)
        val bodyJson = buildMessagesRequestBody(
            model = model,
            maxTokens = maxTokens,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
        )

        val responseText = postWithRetry(jsonBody = bodyJson, apiKey = apiKey)
        val decoded = decodeMessagesResponse(responseText)
        val textContent = extractTextContent(decoded)
        if (textContent.isEmpty()) {
            throw AIException.Empty()
        }

        val cards = AIPrompts.parseCards(
            content = textContent,
            fields = request.fields,
            allowsOuterFences = true,
        )

        val inputTokens = decoded.usage?.inputTokens ?: 0
        val outputTokens = decoded.usage?.outputTokens ?: 0
        val totalTokens = inputTokens + outputTokens
        usageTracker.recordGeneration(tokens = totalTokens, nowMillis = nowProvider())

        return AIGenerationResult(
            cards = cards,
            usage = AIUsageStat(
                promptTokens = inputTokens,
                completionTokens = outputTokens,
                totalTokens = totalTokens,
            ),
        )
    }

    override suspend fun editCard(
        existingFields: CardFieldValues,
        blueprint: NoteTypeBlueprint,
        instruction: String,
    ): CardFieldValues {
        val apiKey = resolveApiKey() ?: throw AIException.NotConfigured()
        enforceGenerationQuota()

        val model = modelProvider().trim().ifEmpty { UserSettings.DEFAULT_ANTHROPIC_MODEL }
        val systemPrompt = AIPrompts.cardEditSystemPrompt(blueprint)
        val userPrompt = AIPrompts.buildCardEditPrompt(
            existingFields = existingFields,
            blueprint = blueprint,
            instruction = instruction,
        )
        val bodyJson = buildMessagesRequestBody(
            model = model,
            maxTokens = maxTokens,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
        )

        val responseText = postWithRetry(jsonBody = bodyJson, apiKey = apiKey)
        val decoded = decodeMessagesResponse(responseText)
        val textContent = extractTextContent(decoded)
        if (textContent.isEmpty()) {
            throw AIException.Empty()
        }

        val edited = AIPrompts.parseEditedCard(
            content = textContent,
            blueprint = blueprint,
            existingFields = existingFields,
            allowsOuterFences = true,
        )

        val inputTokens = decoded.usage?.inputTokens ?: 0
        val outputTokens = decoded.usage?.outputTokens ?: 0
        usageTracker.recordGeneration(tokens = inputTokens + outputTokens, nowMillis = nowProvider())

        return edited
    }

    override suspend fun transcribeAudio(audioBytes: ByteArray, mimeType: String): AIDictationResult {
        throw AIException.NotConfigured()
    }

    override suspend fun getQuotaStatus(): AIQuotaStatus {
        val personalKey = normalizedKey(keyStore.getSecret(SecureKeyStore.KEY_ANTHROPIC_API_KEY))
        val effectiveKey = personalKey ?: normalizedKey(bundledApiKey)
        val usage = usageTracker.currentUsage(nowProvider())
        return AIQuotaStatus(
            isConfigured = effectiveKey != null,
            hasPersonalKey = personalKey != null,
            weeklyGenerationRequests = usage.generationRequests,
            weeklyTranscriptionSeconds = usage.transcriptionSeconds,
            weeklyTokensUsed = usage.tokensUsed,
            weeklyGenerationLimit = weeklyGenerationLimit,
            weeklyTranscriptionLimitSeconds = weeklyTranscriptionLimitSeconds,
        )
    }

    override suspend fun getWeeklyUsage(): AIUsageSummary =
        usageTracker.currentUsage(nowProvider())

    suspend fun isConfigured(): Boolean = resolveApiKey() != null

    suspend fun hasPersonalKey(): Boolean =
        normalizedKey(keyStore.getSecret(SecureKeyStore.KEY_ANTHROPIC_API_KEY)) != null

    private suspend fun resolveApiKey(): String? {
        val personal = normalizedKey(keyStore.getSecret(SecureKeyStore.KEY_ANTHROPIC_API_KEY))
        return personal ?: normalizedKey(bundledApiKey)
    }

    private suspend fun enforceGenerationQuota() {
        val usage = usageTracker.currentUsage(nowProvider())
        if (usage.generationRequests >= weeklyGenerationLimit) {
            throw AIException.Http(
                429,
                "Weekly AI card generation limit reached ($weeklyGenerationLimit requests/week).",
            )
        }
    }

    private fun decodeMessagesResponse(responseText: String): MessagesResponse =
        try {
            json.decodeFromString(MessagesResponse.serializer(), responseText)
        } catch (e: Exception) {
            throw AIException.Decoding(e.message ?: e::class.simpleName.orEmpty())
        }

    private fun extractTextContent(response: MessagesResponse): String =
        response.content
            .filter { it.type == "text" || (it.type.isEmpty() && it.text != null) }
            .mapNotNull { it.text }
            .joinToString("\n")
            .trim()

    private suspend fun postWithRetry(jsonBody: String, apiKey: String): String {
        val url = "${baseUrl.trimEnd('/')}/messages"
        val request = Request.Builder()
            .url(url)
            .header("x-api-key", apiKey)
            .header("anthropic-version", ANTHROPIC_VERSION)
            .header("content-type", "application/json")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .build()

        return try {
            execute(request)
        } catch (error: Throwable) {
            if (!isTransient(error)) throw error
            if (retryDelayMillis > 0L) delay(retryDelayMillis)
            execute(request)
        }
    }

    private suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code !in 200..299) {
                    val detail = runCatching {
                        json.decodeFromString(ErrorEnvelope.serializer(), body).error?.message
                    }.getOrNull() ?: body.take(200).ifEmpty { null }
                    throw AIException.Http(response.code, detail)
                }
                body
            }
        } catch (e: AIException) {
            throw e
        } catch (e: IOException) {
            throw AIException.Network(e.message ?: e::class.simpleName.orEmpty())
        }
    }

    private fun isTransient(error: Throwable): Boolean = when (error) {
        is AIException.Http -> error.statusCode in TRANSIENT_HTTP_CODES
        is AIException.Network -> true
        else -> false
    }

    @Serializable
    private data class MessagesResponse(
        val content: List<ContentBlock> = emptyList(),
        val usage: Usage? = null,
    ) {
        @Serializable
        data class ContentBlock(
            val type: String = "",
            val text: String? = null,
        )

        @Serializable
        data class Usage(
            @SerialName("input_tokens") val inputTokens: Int = 0,
            @SerialName("output_tokens") val outputTokens: Int = 0,
        )
    }

    @Serializable
    private data class ErrorEnvelope(val error: ErrorDetail? = null) {
        @Serializable
        data class ErrorDetail(
            val type: String? = null,
            val message: String? = null,
        )
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.anthropic.com/v1"
        const val ANTHROPIC_VERSION = "2023-06-01"
        const val DEFAULT_MAX_TOKENS = 8192
        const val DEFAULT_RETRY_DELAY_MILLIS = 1_500L

        private val TRANSIENT_HTTP_CODES = setOf(408, 429, 500, 502, 503, 529)
        private val json = Json { ignoreUnknownKeys = true }
        private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .build()

        private fun normalizedKey(raw: String?): String? =
            raw?.trim()?.takeIf { it.isNotEmpty() }

        internal fun buildMessagesRequestBody(
            model: String,
            maxTokens: Int,
            systemPrompt: String,
            userPrompt: String,
        ): String {
            val payload = buildJsonObject {
                put("model", JsonPrimitive(model))
                put("max_tokens", JsonPrimitive(maxTokens))
                put("system", JsonPrimitive(systemPrompt))
                put(
                    "messages",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("user"))
                                put("content", JsonPrimitive(userPrompt))
                            },
                        )
                    },
                )
            }
            return payload.toString()
        }
    }
}
