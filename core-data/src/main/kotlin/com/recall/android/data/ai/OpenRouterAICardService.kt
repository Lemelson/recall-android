package com.recall.android.data.ai

import com.recall.android.data.local.AIUsageDao
import com.recall.android.data.local.AIUsageEntity
import com.recall.android.data.local.EntityMappers.toDomain
import com.recall.android.domain.ai.AICardGenerationRequest
import com.recall.android.domain.ai.AIDictationResult
import com.recall.android.domain.ai.AIException
import com.recall.android.domain.ai.AIGenerationResult
import com.recall.android.domain.ai.AIPrompts
import com.recall.android.domain.ai.AIQuotaStatus
import com.recall.android.domain.ai.AIUsageStat
import com.recall.android.domain.model.AIUsageSummary
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.FieldDefinition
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Persistence abstraction for weekly AI usage tracking and automatic week rollover.
 */
interface AIUsageTracker {
    suspend fun currentUsage(nowMillis: Long = System.currentTimeMillis()): AIUsageSummary
    suspend fun recordGeneration(tokens: Int, nowMillis: Long = System.currentTimeMillis())
    suspend fun recordTranscription(seconds: Double, nowMillis: Long = System.currentTimeMillis())
}

class RoomAIUsageTracker(
    private val aiUsageDao: AIUsageDao,
    private val zoneIdProvider: () -> ZoneId = ZoneId::systemDefault,
) : AIUsageTracker {
    override suspend fun currentUsage(nowMillis: Long): AIUsageSummary {
        val weekStart = weekStartMillis(nowMillis, zoneIdProvider())
        val existing = aiUsageDao.getUsage()
        val current = when {
            existing == null -> AIUsageEntity(weekStartMillis = weekStart).also { aiUsageDao.upsert(it) }
            existing.weekStartMillis < weekStart -> AIUsageEntity(weekStartMillis = weekStart).also { aiUsageDao.upsert(it) }
            else -> existing
        }
        return current.toDomain()
    }

    override suspend fun recordGeneration(tokens: Int, nowMillis: Long) {
        val current = currentUsage(nowMillis)
        aiUsageDao.upsert(
            AIUsageEntity(
                id = AIUsageEntity.SINGLETON_ID,
                weekStartMillis = current.weekStartMillis,
                transcriptionSeconds = current.transcriptionSeconds,
                generationRequests = current.generationRequests + 1,
                tokensUsed = current.tokensUsed + tokens.coerceAtLeast(0),
            ),
        )
    }

    override suspend fun recordTranscription(seconds: Double, nowMillis: Long) {
        val current = currentUsage(nowMillis)
        aiUsageDao.upsert(
            AIUsageEntity(
                id = AIUsageEntity.SINGLETON_ID,
                weekStartMillis = current.weekStartMillis,
                transcriptionSeconds = current.transcriptionSeconds + seconds.coerceAtLeast(0.0),
                generationRequests = current.generationRequests,
                tokensUsed = current.tokensUsed,
            ),
        )
    }

    companion object {
        fun weekStartMillis(nowMillis: Long, zoneId: ZoneId): Long {
            val date = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
            val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return monday.atStartOfDay(zoneId).toInstant().toEpochMilli()
        }
    }
}

class InMemoryAIUsageTracker(
    private val zoneIdProvider: () -> ZoneId = ZoneId::systemDefault,
) : AIUsageTracker {
    private var state: AIUsageSummary? = null

    override suspend fun currentUsage(nowMillis: Long): AIUsageSummary {
        val weekStart = RoomAIUsageTracker.weekStartMillis(nowMillis, zoneIdProvider())
        val existing = state
        val current = if (existing == null || existing.weekStartMillis < weekStart) {
            AIUsageSummary(weekStartMillis = weekStart)
        } else {
            existing
        }
        state = current
        return current
    }

    override suspend fun recordGeneration(tokens: Int, nowMillis: Long) {
        val current = currentUsage(nowMillis)
        state = current.copy(
            generationRequests = current.generationRequests + 1,
            tokensUsed = current.tokensUsed + tokens.coerceAtLeast(0),
        )
    }

    override suspend fun recordTranscription(seconds: Double, nowMillis: Long) {
        val current = currentUsage(nowMillis)
        state = current.copy(
            transcriptionSeconds = current.transcriptionSeconds + seconds.coerceAtLeast(0.0),
        )
    }
}

/**
 * OpenRouter AI client implementing [AICardService] with 1:1 parity to iOS `OpenRouterClient.swift`:
 * - Default model `deepseek/deepseek-v4-flash-0731` with `reasoning.effort = "high"`
 * - Strict dynamic JSON Schema matching destination `NoteType` fields
 * - Zero Data Retention (ZDR) + `data_collection = "deny"` provider routing
 * - Whisper transcription via `/api/v1/audio/transcriptions`
 * - One bounded retry on transient failures (5xx, 408, 429, network I/O)
 * - Weekly generation & transcription quota enforcement
 */
class OpenRouterAICardService(
    private val keyStore: SecureKeyStore,
    private val usageTracker: AIUsageTracker,
    private val modelProvider: suspend () -> String = { UserSettings.DEFAULT_OPENROUTER_MODEL },
    private val transcriptionModel: String = UserSettings.DEFAULT_TRANSCRIPTION_MODEL,
    private val reasoningEffort: String = DEFAULT_REASONING_EFFORT,
    private val bundledApiKey: String? = null,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val weeklyGenerationLimit: Int = DEFAULT_WEEKLY_GENERATION_LIMIT,
    private val weeklyTranscriptionLimitSeconds: Double = DEFAULT_WEEKLY_TRANSCRIPTION_LIMIT_SECONDS,
    private val retryDelayMillis: Long = DEFAULT_RETRY_DELAY_MILLIS,
    private val client: OkHttpClient = defaultClient(),
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : AICardService {

    override suspend fun generateCards(request: AICardGenerationRequest): AIGenerationResult {
        val apiKey = resolveApiKey() ?: throw AIException.NotConfigured()
        val now = nowProvider()
        val usage = usageTracker.currentUsage(now)
        if (usage.generationRequests >= weeklyGenerationLimit) {
            throw AIException.Http(
                429,
                "Weekly AI card generation limit reached ($weeklyGenerationLimit requests/week).",
            )
        }

        val chatModel = modelProvider().trim().ifEmpty { UserSettings.DEFAULT_OPENROUTER_MODEL }
        val systemPrompt = AIPrompts.systemPrompt(request.fields)
        val userPrompt = AIPrompts.userPrompt(request)
        val bodyJson = buildChatRequestBody(
            model = chatModel,
            reasoningEffort = reasoningEffort,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            fields = request.fields,
        )

        val responseText = postWithRetry(path = "chat/completions", jsonBody = bodyJson, apiKey = apiKey)
        val decoded = try {
            json.decodeFromString(ChatCompletionResponse.serializer(), responseText)
        } catch (e: Exception) {
            throw AIException.Decoding(e.message ?: e::class.simpleName.orEmpty())
        }

        val content = decoded.choices.firstOrNull()?.message?.content?.trim()
        if (content.isNullOrEmpty()) {
            throw AIException.Empty()
        }

        val cards = AIPrompts.parseCards(
            content = content,
            fields = request.fields,
            allowsOuterFences = false,
        )

        val promptTokens = decoded.usage?.promptTokens ?: 0
        val completionTokens = decoded.usage?.completionTokens ?: 0
        val totalTokens = decoded.usage?.totalTokens ?: (promptTokens + completionTokens)
        usageTracker.recordGeneration(tokens = totalTokens, nowMillis = nowProvider())

        return AIGenerationResult(
            cards = cards,
            usage = AIUsageStat(
                promptTokens = promptTokens,
                completionTokens = completionTokens,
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
        val now = nowProvider()
        val usage = usageTracker.currentUsage(now)
        if (usage.generationRequests >= weeklyGenerationLimit) {
            throw AIException.Http(
                429,
                "Weekly AI card generation limit reached ($weeklyGenerationLimit requests/week).",
            )
        }

        val chatModel = modelProvider().trim().ifEmpty { UserSettings.DEFAULT_OPENROUTER_MODEL }
        val systemPrompt = AIPrompts.cardEditSystemPrompt(blueprint)
        val userPrompt = AIPrompts.buildCardEditPrompt(existingFields, blueprint, instruction)
        val bodyJson = buildEditRequestBody(
            model = chatModel,
            reasoningEffort = reasoningEffort,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            fields = blueprint.fields,
        )

        val responseText = postWithRetry(path = "chat/completions", jsonBody = bodyJson, apiKey = apiKey)
        val decoded = try {
            json.decodeFromString(ChatCompletionResponse.serializer(), responseText)
        } catch (e: Exception) {
            throw AIException.Decoding(e.message ?: e::class.simpleName.orEmpty())
        }

        val content = decoded.choices.firstOrNull()?.message?.content?.trim()
        if (content.isNullOrEmpty()) {
            throw AIException.Empty()
        }

        val edited = AIPrompts.parseEditedCard(
            content = content,
            blueprint = blueprint,
            existingFields = existingFields,
            allowsOuterFences = true,
        )

        val promptTokens = decoded.usage?.promptTokens ?: 0
        val completionTokens = decoded.usage?.completionTokens ?: 0
        val totalTokens = decoded.usage?.totalTokens ?: (promptTokens + completionTokens)
        usageTracker.recordGeneration(tokens = totalTokens, nowMillis = nowProvider())

        return edited
    }

    suspend fun isConfigured(): Boolean = resolveApiKey() != null

    suspend fun hasPersonalKey(): Boolean =
        normalizedKey(keyStore.getSecret(SecureKeyStore.KEY_OPENROUTER_API_KEY)) != null

    override suspend fun transcribeAudio(audioBytes: ByteArray, mimeType: String): AIDictationResult {
        val apiKey = resolveApiKey() ?: throw AIException.NotConfigured()
        val now = nowProvider()
        val usage = usageTracker.currentUsage(now)
        if (usage.transcriptionSeconds >= weeklyTranscriptionLimitSeconds) {
            throw AIException.Http(
                429,
                "Weekly voice dictation limit reached (${(weeklyTranscriptionLimitSeconds / 60).toInt()} min/week).",
            )
        }

        val format = formatFromMimeType(mimeType)
        val bodyJson = buildTranscriptionRequestBody(
            model = transcriptionModel,
            audioBytes = audioBytes,
            format = format,
        )

        val responseText = postWithRetry(path = "audio/transcriptions", jsonBody = bodyJson, apiKey = apiKey)
        val decoded = try {
            json.decodeFromString(TranscriptionResponse.serializer(), responseText)
        } catch (e: Exception) {
            throw AIException.Decoding(e.message ?: e::class.simpleName.orEmpty())
        }

        val transcript = decoded.text.trim()
        if (transcript.isEmpty()) {
            throw AIException.Empty()
        }
        val seconds = decoded.usage?.seconds ?: 0.0
        usageTracker.recordTranscription(seconds = seconds, nowMillis = nowProvider())
        return AIDictationResult(transcript = transcript, durationSeconds = seconds)
    }

    override suspend fun getQuotaStatus(): AIQuotaStatus {
        val personalKey = normalizedKey(keyStore.getSecret(SecureKeyStore.KEY_OPENROUTER_API_KEY))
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

    private suspend fun resolveApiKey(): String? {
        val personal = normalizedKey(keyStore.getSecret(SecureKeyStore.KEY_OPENROUTER_API_KEY))
        return personal ?: normalizedKey(bundledApiKey)
    }

    private suspend fun postWithRetry(path: String, jsonBody: String, apiKey: String): String {
        val url = "${baseUrl.trimEnd('/')}/$path"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .header("X-Title", "Recall")
            .header("HTTP-Referer", "https://recall.app")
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
        is AIException.Http -> error.statusCode >= 500 || error.statusCode == 408 || error.statusCode == 429
        is AIException.Network -> true
        else -> false
    }

    @Serializable
    private data class ChatCompletionResponse(
        val choices: List<Choice> = emptyList(),
        val usage: Usage? = null,
    ) {
        @Serializable
        data class Choice(val message: Message)

        @Serializable
        data class Message(val content: String? = null)

        @Serializable
        data class Usage(
            @SerialName("prompt_tokens") val promptTokens: Int? = null,
            @SerialName("completion_tokens") val completionTokens: Int? = null,
            @SerialName("total_tokens") val totalTokens: Int? = null,
        )
    }

    @Serializable
    private data class TranscriptionResponse(
        val text: String = "",
        val usage: Usage? = null,
    ) {
        @Serializable
        data class Usage(
            val seconds: Double? = null,
            @SerialName("total_tokens") val totalTokens: Int? = null,
        )
    }

    @Serializable
    private data class ErrorEnvelope(val error: ErrorDetail? = null) {
        @Serializable
        data class ErrorDetail(val message: String? = null)
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://openrouter.ai/api/v1"
        const val DEFAULT_REASONING_EFFORT = "high"
        const val DEFAULT_WEEKLY_GENERATION_LIMIT = 100
        const val DEFAULT_WEEKLY_TRANSCRIPTION_LIMIT_SECONDS = 30.0 * 60.0
        const val DEFAULT_RETRY_DELAY_MILLIS = 1_500L

        private val json = Json { ignoreUnknownKeys = true }
        private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
        private val serbianTravelKeys = setOf(
            "cueRU", "cueEN", "serbianCyrillic", "serbianLatin", "pronunciation", "usage",
        )

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .build()

        private fun normalizedKey(raw: String?): String? =
            raw?.trim()?.takeIf { it.isNotEmpty() }

        internal fun formatFromMimeType(mimeType: String): String = when (mimeType.lowercase()) {
            "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/aac" -> "m4a"
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
            "audio/ogg", "audio/opus" -> "ogg"
            "audio/webm" -> "webm"
            "audio/flac" -> "flac"
            else -> "m4a"
        }

        internal fun buildChatRequestBody(
            model: String,
            reasoningEffort: String,
            systemPrompt: String,
            userPrompt: String,
            fields: List<FieldDefinition>,
            temperature: Double = 0.4,
        ): String {
            val payload = buildJsonObject {
                put("model", JsonPrimitive(model))
                put(
                    "messages",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("system"))
                                put("content", JsonPrimitive(systemPrompt))
                            },
                        )
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("user"))
                                put("content", JsonPrimitive(userPrompt))
                            },
                        )
                    },
                )
                put(
                    "reasoning",
                    buildJsonObject {
                        put("effort", JsonPrimitive(reasoningEffort))
                    },
                )
                put("response_format", structuredResponseFormat(fields))
                put(
                    "provider",
                    buildJsonObject {
                        put("require_parameters", JsonPrimitive(true))
                        put("zdr", JsonPrimitive(true))
                        put("data_collection", JsonPrimitive("deny"))
                    },
                )
                put("temperature", JsonPrimitive(temperature))
                put(
                    "usage",
                    buildJsonObject {
                        put("include", JsonPrimitive(true))
                    },
                )
            }
            return payload.toString()
        }

        internal fun buildEditRequestBody(
            model: String,
            reasoningEffort: String,
            systemPrompt: String,
            userPrompt: String,
            fields: List<FieldDefinition>,
            temperature: Double = 0.3,
        ): String {
            val payload = buildJsonObject {
                put("model", JsonPrimitive(model))
                put(
                    "messages",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("system"))
                                put("content", JsonPrimitive(systemPrompt))
                            },
                        )
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("user"))
                                put("content", JsonPrimitive(userPrompt))
                            },
                        )
                    },
                )
                put(
                    "reasoning",
                    buildJsonObject {
                        put("effort", JsonPrimitive(reasoningEffort))
                    },
                )
                put("response_format", structuredEditResponseFormat(fields))
                put(
                    "provider",
                    buildJsonObject {
                        put("require_parameters", JsonPrimitive(true))
                        put("zdr", JsonPrimitive(true))
                        put("data_collection", JsonPrimitive("deny"))
                    },
                )
                put("temperature", JsonPrimitive(temperature))
                put(
                    "usage",
                    buildJsonObject {
                        put("include", JsonPrimitive(true))
                    },
                )
            }
            return payload.toString()
        }

        internal fun buildTranscriptionRequestBody(
            model: String,
            audioBytes: ByteArray,
            format: String,
            language: String? = null,
        ): String {
            val encoded = Base64.getEncoder().encodeToString(audioBytes)
            val payload = buildJsonObject {
                put("model", JsonPrimitive(model))
                put(
                    "input_audio",
                    buildJsonObject {
                        put("data", JsonPrimitive(encoded))
                        put("format", JsonPrimitive(format))
                    },
                )
                put(
                    "provider",
                    buildJsonObject {
                        put("zdr", JsonPrimitive(true))
                        put("data_collection", JsonPrimitive("deny"))
                    },
                )
                if (language != null) {
                    put("language", JsonPrimitive(language))
                }
            }
            return payload.toString()
        }

        private fun structuredFieldObject(fields: List<FieldDefinition>): JsonObject {
            val isSerbianTravel = fields.map { it.key }.toSet().containsAll(serbianTravelKeys)
            val fieldProperties = buildJsonObject {
                for (field in fields) {
                    val desc = buildString {
                        append(field.displayName)
                        if (!field.placeholder.isNullOrEmpty()) {
                            append(": ")
                            append(field.placeholder)
                        }
                        if (isSerbianTravel && field.key == "pronunciation") {
                            append(". Russian Cyrillic reading hint with marked stress.")
                        }
                    }
                    put(
                        field.key,
                        buildJsonObject {
                            put("type", JsonPrimitive("string"))
                            if (field.isRequired) {
                                put("minLength", JsonPrimitive(1))
                            }
                            put("description", JsonPrimitive(desc))
                        },
                    )
                }
            }
            val requiredKeys = JsonArray(fields.filter { it.isRequired }.map { JsonPrimitive(it.key) })
            return buildJsonObject {
                put("type", JsonPrimitive("object"))
                put("properties", fieldProperties)
                put("required", requiredKeys)
                put("additionalProperties", JsonPrimitive(false))
            }
        }

        private fun structuredResponseFormat(fields: List<FieldDefinition>): JsonObject {
            val fieldObject = structuredFieldObject(fields)
            val rowObject = buildJsonObject {
                put("type", JsonPrimitive("object"))
                put("properties", buildJsonObject { put("fields", fieldObject) })
                put("required", JsonArray(listOf(JsonPrimitive("fields"))))
                put("additionalProperties", JsonPrimitive(false))
            }
            val rootSchema = buildJsonObject {
                put("type", JsonPrimitive("object"))
                put(
                    "properties",
                    buildJsonObject {
                        put(
                            "cards",
                            buildJsonObject {
                                put("type", JsonPrimitive("array"))
                                put("items", rowObject)
                                put("minItems", JsonPrimitive(1))
                            },
                        )
                    },
                )
                put("required", JsonArray(listOf(JsonPrimitive("cards"))))
                put("additionalProperties", JsonPrimitive(false))
            }
            return buildJsonObject {
                put("type", JsonPrimitive("json_schema"))
                put(
                    "json_schema",
                    buildJsonObject {
                        put("name", JsonPrimitive("recall_flashcards"))
                        put("strict", JsonPrimitive(true))
                        put("schema", rootSchema)
                    },
                )
            }
        }

        private fun structuredEditResponseFormat(fields: List<FieldDefinition>): JsonObject {
            val fieldObject = structuredFieldObject(fields)
            val rootSchema = buildJsonObject {
                put("type", JsonPrimitive("object"))
                put("properties", buildJsonObject { put("fields", fieldObject) })
                put("required", JsonArray(listOf(JsonPrimitive("fields"))))
                put("additionalProperties", JsonPrimitive(false))
            }
            return buildJsonObject {
                put("type", JsonPrimitive("json_schema"))
                put(
                    "json_schema",
                    buildJsonObject {
                        put("name", JsonPrimitive("recall_flashcard_edit"))
                        put("strict", JsonPrimitive(true))
                        put("schema", rootSchema)
                    },
                )
            }
        }
    }
}
