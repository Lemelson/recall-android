package com.recall.android.data

import com.recall.android.data.ai.InMemoryAIUsageTracker
import com.recall.android.data.ai.OpenRouterAICardService
import com.recall.android.data.services.InMemorySecureKeyStore
import com.recall.android.domain.ai.AICardGenerationMode
import com.recall.android.domain.ai.AICardGenerationRequest
import com.recall.android.domain.ai.AIException
import com.recall.android.domain.model.CardContent
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.SecureKeyStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class OpenRouterAICardServiceTest {
    private lateinit var server: MockWebServer
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun generateCards_sendsExpectedRequestFormatAndParsesJsonCards() = runTest {
        val innerJson = """{"cards":[{"fields":{"front":"Capital of Serbia","back":"Belgrade"}},{"fields":{"front":"River in Belgrade","back":"Danube and Sava"}}]}"""
        val escapedInner = json.encodeToString(String.serializer(), innerJson)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"choices":[{"message":{"content":$escapedInner}}],"usage":{"prompt_tokens":120,"completion_tokens":80,"total_tokens":200}}"""),
        )

        val keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_OPENROUTER_API_KEY to "sk-or-test-key"))
        val tracker = InMemoryAIUsageTracker()
        val service = OpenRouterAICardService(
            keyStore = keyStore,
            usageTracker = tracker,
            baseUrl = server.url("/api/v1").toString(),
            retryDelayMillis = 0L,
        )

        val result = service.generateCards(
            AICardGenerationRequest(
                mode = AICardGenerationMode.Prompt("Belgrade facts"),
                desiredCount = 2,
            ),
        )

        assertEquals(2, result.cards.size)
        assertEquals("Capital of Serbia", result.cards[0].front)
        assertEquals("Belgrade", result.cards[0].back)
        assertEquals(200, result.usage.totalTokens)

        val recorded = server.takeRequest()
        assertEquals("/api/v1/chat/completions", recorded.path)
        assertEquals("Bearer sk-or-test-key", recorded.getHeader("Authorization"))
        assertEquals("Recall", recorded.getHeader("X-Title"))

        val bodyObj = json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertEquals(UserSettings.DEFAULT_OPENROUTER_MODEL, bodyObj["model"]!!.jsonPrimitive.content)
        assertEquals("high", bodyObj["reasoning"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        assertTrue(bodyObj["provider"]!!.jsonObject["zdr"]!!.jsonPrimitive.boolean)
        assertEquals("deny", bodyObj["provider"]!!.jsonObject["data_collection"]!!.jsonPrimitive.content)
        assertEquals("json_schema", bodyObj["response_format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(2, bodyObj["messages"]!!.jsonArray.size)

        val usage = service.getWeeklyUsage()
        assertEquals(1, usage.generationRequests)
        assertEquals(200, usage.tokensUsed)
    }

    @Test
    fun generateCards_retriesOnceOn503AndSucceeds() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"error":{"message":"Upstream unavailable"}}"""))
        val innerJson = """{"cards":[{"fields":{"front":"2+2","back":"4"}}]}"""
        val escapedInner = json.encodeToString(String.serializer(), innerJson)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"choices":[{"message":{"content":$escapedInner}}],"usage":{"total_tokens":42}}"""),
        )

        val keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_OPENROUTER_API_KEY to "sk-or-retry"))
        val tracker = InMemoryAIUsageTracker()
        val service = OpenRouterAICardService(
            keyStore = keyStore,
            usageTracker = tracker,
            baseUrl = server.url("/api/v1").toString(),
            retryDelayMillis = 0L,
        )

        val result = service.generateCards(
            AICardGenerationRequest(mode = AICardGenerationMode.Prompt("Math"), desiredCount = 1),
        )

        assertEquals(1, result.cards.size)
        assertEquals("4", result.cards[0].back)
        assertEquals(2, server.requestCount)
        assertEquals(1, service.getWeeklyUsage().generationRequests)
    }

    @Test
    fun generateCards_enforcesWeeklyQuotaCap() = runTest {
        val innerJson = """{"cards":[{"fields":{"front":"Q1","back":"A1"}}]}"""
        val escapedInner = json.encodeToString(String.serializer(), innerJson)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"choices":[{"message":{"content":$escapedInner}}],"usage":{"total_tokens":50}}"""),
        )

        val keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_OPENROUTER_API_KEY to "sk-or-quota"))
        val tracker = InMemoryAIUsageTracker()
        val service = OpenRouterAICardService(
            keyStore = keyStore,
            usageTracker = tracker,
            baseUrl = server.url("/api/v1").toString(),
            weeklyGenerationLimit = 1,
            retryDelayMillis = 0L,
        )

        service.generateCards(AICardGenerationRequest(mode = AICardGenerationMode.Prompt("First"), desiredCount = 1))
        val quota = service.getQuotaStatus()
        assertTrue(quota.isGenerationQuotaExceeded)

        try {
            service.generateCards(AICardGenerationRequest(mode = AICardGenerationMode.Prompt("Second"), desiredCount = 1))
            fail("Expected quota limit exception")
        } catch (e: AIException.Http) {
            assertEquals(429, e.statusCode)
        }
        assertEquals(1, server.requestCount)
    }

    @Test
    fun generateCards_throwsNotConfiguredWhenKeyMissing() = runTest {
        val keyStore = InMemorySecureKeyStore()
        val service = OpenRouterAICardService(
            keyStore = keyStore,
            usageTracker = InMemoryAIUsageTracker(),
            baseUrl = server.url("/api/v1").toString(),
            retryDelayMillis = 0L,
        )

        assertFalse(service.getQuotaStatus().isConfigured)

        try {
            service.generateCards(AICardGenerationRequest(mode = AICardGenerationMode.Prompt("Test"), desiredCount = 1))
            fail("Expected AIException.NotConfigured")
        } catch (_: AIException.NotConfigured) {
            // Expected
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun generateCards_validatesSerbianTravelCardFields() = runTest {
        val validSerbianJson = """{"cards":[{"fields":{"cueRU":"Повторите, пожалуйста.","cueEN":"Please repeat.","serbianCyrillic":"Молим вас, поновите.","serbianLatin":"Molim vas, ponovite.","pronunciation":"Мо\u0301лим вас, понови\u0301те.","usage":"Вежливая просьба повторить сказанное."}}]}"""
        val escapedInner = json.encodeToString(String.serializer(), validSerbianJson)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"choices":[{"message":{"content":$escapedInner}}],"usage":{"total_tokens":150}}"""),
        )

        val keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_OPENROUTER_API_KEY to "sk-or-sr"))
        val service = OpenRouterAICardService(
            keyStore = keyStore,
            usageTracker = InMemoryAIUsageTracker(),
            baseUrl = server.url("/api/v1").toString(),
            retryDelayMillis = 0L,
        )

        val result = service.generateCards(
            AICardGenerationRequest(
                mode = AICardGenerationMode.Prompt("Polite travel phrase"),
                desiredCount = 1,
                fields = NoteTypeBlueprint.SERBIAN_TRAVEL.fields,
            ),
        )

        assertEquals(1, result.cards.size)
        assertEquals("Molim vas, ponovite.", result.cards[0].fields["serbianLatin"])
    }

    @Test
    fun transcribeAudio_postsBase64AndTracksSeconds() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"text":"Photosynthesis converts light into chemical energy.","usage":{"seconds":12.5}}"""),
        )

        val keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_OPENROUTER_API_KEY to "sk-or-audio"))
        val service = OpenRouterAICardService(
            keyStore = keyStore,
            usageTracker = InMemoryAIUsageTracker(),
            baseUrl = server.url("/api/v1").toString(),
            retryDelayMillis = 0L,
        )

        val result = service.transcribeAudio(byteArrayOf(1, 2, 3, 4), mimeType = "audio/mp4")
        assertEquals("Photosynthesis converts light into chemical energy.", result.transcript)
        assertEquals(12.5, result.durationSeconds, 0.001)
        assertEquals(12.5, service.getWeeklyUsage().transcriptionSeconds, 0.001)

        val recorded = server.takeRequest()
        assertEquals("/api/v1/audio/transcriptions", recorded.path)
        val bodyObj = json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertEquals(UserSettings.DEFAULT_TRANSCRIPTION_MODEL, bodyObj["model"]!!.jsonPrimitive.content)
        assertEquals("m4a", bodyObj["input_audio"]!!.jsonObject["format"]!!.jsonPrimitive.content)
    }

    @Test
    fun editCard_updatesBasicCardWithExamplesAndRecordsUsage() = runTest {
        val editedJson = """{"fields":{"front":"Serendipity","back":"Счастливая случайность","exampleFront":"Finding that bookshop in Belgrade was pure serendipity.","exampleBack":"Найти тот книжный магазин в Белграде было чистой счастливой случайностью.","explanation":"Used for pleasant, unexpected discoveries."}}"""
        val escapedInner = json.encodeToString(String.serializer(), editedJson)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"choices":[{"message":{"content":$escapedInner}}],"usage":{"prompt_tokens":90,"completion_tokens":70,"total_tokens":160}}"""),
        )

        val keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_OPENROUTER_API_KEY to "sk-or-edit"))
        val service = OpenRouterAICardService(
            keyStore = keyStore,
            usageTracker = InMemoryAIUsageTracker(),
            baseUrl = server.url("/api/v1").toString(),
            retryDelayMillis = 0L,
        )

        val updated = service.editCard(
            existingFields = mapOf(
                "front" to CardContent.text("Serendipity"),
                "back" to CardContent.text("Счастливая случайность"),
            ),
            blueprint = NoteTypeBlueprint.BASIC,
            instruction = "Add an example sentence and explanation",
        )

        assertEquals("Finding that bookshop in Belgrade was pure serendipity.", updated["exampleFront"]?.text)
        assertEquals("Найти тот книжный магазин в Белграде было чистой счастливой случайностью.", updated["exampleBack"]?.text)
        assertTrue(updated["explanation"]!!.text.contains("unexpected discoveries"))
        assertEquals(160, service.getWeeklyUsage().tokensUsed)
    }
}
