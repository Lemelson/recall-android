package com.recall.android.data.ai

import com.recall.android.domain.ai.AIDictationResult
import com.recall.android.domain.ai.AIException
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.SecureKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Spokenly-parity Deepgram Nova-3 speech-to-text service:
 * - Calls `POST https://api.deepgram.com/v1/listen?model=nova-3&detect_language=true&smart_format=true&punctuate=true`
 * - Uses `Authorization: Token <apiKey>` and raw audio bytes with resolved `Content-Type`
 * - Parses `results.channels[0].alternatives[0].transcript` and records duration in [AIUsageTracker]
 * - Reads `SecureKeyStore.KEY_DEEPGRAM_API_KEY` falling back to [bundledApiKey]
 */
class DeepgramTranscriptionService(
    private val keyStore: SecureKeyStore,
    private val usageTracker: AIUsageTracker,
    private val modelProvider: suspend () -> String = { UserSettings.DEFAULT_DEEPGRAM_MODEL },
    private val languageHintsProvider: suspend () -> String = { UserSettings.DEFAULT_DEEPGRAM_LANGUAGE_HINTS },
    private val bundledApiKey: String? = null,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val weeklyTranscriptionLimitSeconds: Double = OpenRouterAICardService.DEFAULT_WEEKLY_TRANSCRIPTION_LIMIT_SECONDS,
    private val retryDelayMillis: Long = DEFAULT_RETRY_DELAY_MILLIS,
    private val client: OkHttpClient = defaultClient(),
    private val nowProvider: () -> Long = System::currentTimeMillis,
) {

    suspend fun transcribeAudio(
        audioBytes: ByteArray,
        mimeType: String = "audio/mp4",
        filename: String? = null,
    ): AIDictationResult {
        val apiKey = resolveApiKey() ?: throw AIException.NotConfigured()
        val usage = usageTracker.currentUsage(nowProvider())
        if (usage.transcriptionSeconds >= weeklyTranscriptionLimitSeconds) {
            throw AIException.Http(
                429,
                "Weekly voice dictation limit reached (${(weeklyTranscriptionLimitSeconds / 60).toInt()} min/week).",
            )
        }

        val model = modelProvider().trim().ifEmpty { UserSettings.DEFAULT_DEEPGRAM_MODEL }
        val resolvedContentType = resolveContentType(mimeType = mimeType, filename = filename)
        val url = buildListenUrl(baseUrl = baseUrl, model = model)

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Token $apiKey")
            .header("Content-Type", resolvedContentType)
            .post(audioBytes.toRequestBody(resolvedContentType.toMediaType()))
            .build()

        val responseText = executeWithRetry(request)
        val decoded = try {
            json.decodeFromString(DeepgramResponse.serializer(), responseText)
        } catch (e: Exception) {
            throw AIException.Decoding(e.message ?: e::class.simpleName.orEmpty())
        }

        val transcript = decoded.results
            ?.channels
            ?.firstOrNull()
            ?.alternatives
            ?.firstOrNull()
            ?.transcript
            ?.trim()
            .orEmpty()

        if (transcript.isEmpty()) {
            throw AIException.Empty()
        }

        val durationSeconds = (decoded.metadata?.duration ?: 0.0).coerceAtLeast(0.0)
        usageTracker.recordTranscription(seconds = durationSeconds, nowMillis = nowProvider())

        return AIDictationResult(
            transcript = transcript,
            durationSeconds = durationSeconds,
        )
    }

    suspend fun isConfigured(): Boolean = resolveApiKey() != null

    suspend fun hasPersonalKey(): Boolean =
        normalizedKey(keyStore.getSecret(SecureKeyStore.KEY_DEEPGRAM_API_KEY)) != null

    suspend fun languageHints(): List<String> =
        languageHintsProvider()
            .split(',')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

    private suspend fun resolveApiKey(): String? {
        val personal = normalizedKey(keyStore.getSecret(SecureKeyStore.KEY_DEEPGRAM_API_KEY))
        return personal ?: normalizedKey(bundledApiKey)
    }

    private suspend fun executeWithRetry(request: Request): String =
        try {
            execute(request)
        } catch (error: Throwable) {
            if (!isTransient(error)) throw error
            if (retryDelayMillis > 0L) delay(retryDelayMillis)
            execute(request)
        }

    private suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code !in 200..299) {
                    val detail = runCatching {
                        val err = json.decodeFromString(DeepgramErrorEnvelope.serializer(), body)
                        err.errMsg ?: err.message ?: err.error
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
    private data class DeepgramResponse(
        val metadata: Metadata? = null,
        val results: Results? = null,
    ) {
        @Serializable
        data class Metadata(
            val duration: Double? = null,
        )

        @Serializable
        data class Results(
            val channels: List<Channel> = emptyList(),
        )

        @Serializable
        data class Channel(
            val alternatives: List<Alternative> = emptyList(),
        )

        @Serializable
        data class Alternative(
            val transcript: String = "",
            val confidence: Double? = null,
        )
    }

    @Serializable
    private data class DeepgramErrorEnvelope(
        @SerialName("err_msg") val errMsg: String? = null,
        val message: String? = null,
        val error: String? = null,
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://api.deepgram.com/v1"
        const val DEFAULT_RETRY_DELAY_MILLIS = 1_000L

        private val json = Json { ignoreUnknownKeys = true }

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .build()

        private fun normalizedKey(raw: String?): String? =
            raw?.trim()?.takeIf { it.isNotEmpty() }

        internal fun buildListenUrl(baseUrl: String, model: String): String {
            val parsed = "${baseUrl.trimEnd('/')}/listen".toHttpUrlOrNull()
                ?: throw IllegalArgumentException("Invalid Deepgram baseUrl: $baseUrl")
            return parsed.newBuilder()
                .addQueryParameter("model", model)
                .addQueryParameter("detect_language", "true")
                .addQueryParameter("smart_format", "true")
                .addQueryParameter("punctuate", "true")
                .build()
                .toString()
        }

        internal fun resolveContentType(mimeType: String, filename: String? = null): String {
            val normalizedMime = mimeType.trim().lowercase().substringBefore(';')
            when (normalizedMime) {
                "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/aac" -> return "audio/mp4"
                "audio/wav", "audio/x-wav", "audio/wave" -> return "audio/wav"
                "audio/webm" -> return "audio/webm"
                "audio/ogg", "audio/opus" -> return "audio/ogg"
                "audio/mpeg", "audio/mp3" -> return "audio/mpeg"
                "audio/flac" -> return "audio/flac"
            }
            val ext = filename?.substringAfterLast('.', "")?.lowercase().orEmpty()
            return when (ext) {
                "wav" -> "audio/wav"
                "webm" -> "audio/webm"
                "ogg", "opus" -> "audio/ogg"
                "mp3" -> "audio/mpeg"
                "flac" -> "audio/flac"
                "m4a", "mp4", "aac" -> "audio/mp4"
                else -> if (normalizedMime.startsWith("audio/")) normalizedMime else "audio/mp4"
            }
        }
    }
}
