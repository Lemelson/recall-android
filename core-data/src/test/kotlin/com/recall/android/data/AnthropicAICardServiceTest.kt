package com.recall.android.data

import com.recall.android.data.ai.AnthropicAICardService
import com.recall.android.data.ai.CompositeAICardService
import com.recall.android.data.ai.DeepgramTranscriptionService
import com.recall.android.data.ai.InMemoryAIUsageTracker
import com.recall.android.data.ai.OpenRouterAICardService
import com.recall.android.data.services.InMemorySecureKeyStore
import com.recall.android.domain.ai.AICardGenerationMode
import com.recall.android.domain.ai.AICardGenerationRequest
import com.recall.android.domain.ai.AIException
import com.recall.android.domain.model.AIProvider
import com.recall.android.domain.model.CardContent
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.TranscriptionProvider
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.SecureKeyStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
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

class AnthropicAICardServiceTest {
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
    fun generateCards_sendsAnthropicHeadersDefaultOpus55AndParsesSerbianExamples() = runTest {
        val innerJson = """
            ```json
            {"cards":[{"fields":{
                "cueRU":"Можно счёт, пожалуйста?",
                "cueEN":"Could I have the bill, please?",
                "serbianCyrillic":"Може рачун, молим вас?",
                "serbianLatin":"Može račun, molim vas?",
                "pronunciation":"Мо\u0301же ра\u0301чун, мо\u0301лим вас?",
                "usage":"Вежливый запрос счёта в белградской кафане или кафе.",
                "exampleSR":"Izvinite, može račun, molim vas? Plaćam karticom.",
                "exampleRU":"Извините, можно счёт, пожалуйста? Я плачу картой."
            }}]}
            ```
        """.trimIndent()
        val escapedInner = json.encodeToString(String.serializer(), innerJson)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{"id":"msg_01","type":"message","role":"assistant","content":[{"type":"text","text":$escapedInner}],"usage":{"input_tokens":320,"output_tokens":180}}""",
                ),
        )

        val keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_ANTHROPIC_API_KEY to "sk-ant-test-key"))
        val tracker = InMemoryAIUsageTracker()
        val service = AnthropicAICardService(
            keyStore = keyStore,
            usageTracker = tracker,
            baseUrl = server.url("/v1").toString(),
            retryDelayMillis = 0L,
        )

        val result = service.generateCards(
            AICardGenerationRequest(
                mode = AICardGenerationMode.Prompt("Ordering and paying in a Belgrade kafana"),
                desiredCount = 1,
                fields = NoteTypeBlueprint.SERBIAN_TRAVEL.fields,
            ),
        )

        assertEquals(1, result.cards.size)
        val card = result.cards.first()
        assertEquals("Može račun, molim vas?", card.fields["serbianLatin"])
        assertEquals("Izvinite, može račun, molim vas? Plaćam karticom.", card.fields["exampleSR"])
        assertEquals("Извините, можно счёт, пожалуйста? Я плачу картой.", card.fields["exampleRU"])
        assertEquals(320, result.usage.promptTokens)
        assertEquals(180, result.usage.completionTokens)
        assertEquals(500, result.usage.totalTokens)

        val recorded = server.takeRequest()
        assertEquals("/v1/messages", recorded.path)
        assertEquals("sk-ant-test-key", recorded.getHeader("x-api-key"))
        assertEquals(AnthropicAICardService.ANTHROPIC_VERSION, recorded.getHeader("anthropic-version"))
        assertTrue(recorded.getHeader("content-type")!!.startsWith("application/json"))

        val bodyObj = json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertEquals("claude-opus-5-5", bodyObj["model"]!!.jsonPrimitive.content)
        assertEquals(8192, bodyObj["max_tokens"]!!.jsonPrimitive.int)
        assertTrue(bodyObj["system"]!!.jsonPrimitive.content.contains("exampleSR"))
        assertEquals(1, bodyObj["messages"]!!.jsonArray.size)

        val usage = service.getWeeklyUsage()
        assertEquals(1, usage.generationRequests)
        assertEquals(500, usage.tokensUsed)
    }

    @Test
    fun editCard_mutatesSerbianCardWithExamplesAndPreservesMediaRefs() = runTest {
        val editedJson = """
            {"fields":{
                "cueRU":"Привет / Как дела?",
                "cueEN":"Hey / How are you?",
                "serbianCyrillic":"Ћао, како си?",
                "serbianLatin":"Ćao, kako si?",
                "pronunciation":"Ча\u0301о, ка\u0301ко си?",
                "usage":"Неформальное приветствие на «ты» среди друзей. На «вы» говорят: Добар дан, како сте?",
                "exampleSR":"Ćao, kako si? Hoćemo li na kafu u Dorćolu?",
                "exampleRU":"Привет, как дела? Пойдём выпьем кофе на Дорчоле?"
            }}
        """.trimIndent()
        val escaped = json.encodeToString(String.serializer(), editedJson)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"content":[{"type":"text","text":$escaped}],"usage":{"input_tokens":200,"output_tokens":150}}"""),
        )

        val keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_ANTHROPIC_API_KEY to "sk-ant-edit"))
        val tracker = InMemoryAIUsageTracker()
        val service = AnthropicAICardService(
            keyStore = keyStore,
            usageTracker = tracker,
            modelProvider = { "claude-sonnet-5-5" },
            baseUrl = server.url("/v1").toString(),
            retryDelayMillis = 0L,
        )

        val existing = mapOf(
            "cueRU" to CardContent(text = "Привет / Как дела?", imageReference = "img://belgrade.jpg"),
            "cueEN" to CardContent.text("Hey / How are you?"),
            "serbianCyrillic" to CardContent.text("Ћао, како си?"),
            "serbianLatin" to CardContent.text("Ćao, kako si?"),
            "pronunciation" to CardContent.text("Ча́о, ка́ко си?"),
            "usage" to CardContent.text("Неформальное приветствие"),
        )

        val updated = service.editCard(
            existingFields = existing,
            blueprint = NoteTypeBlueprint.SERBIAN_TRAVEL,
            instruction = "Add a Belgrade example sentence with Russian translation and explain formal vs informal",
        )

        assertEquals("img://belgrade.jpg", updated["cueRU"]?.imageReference)
        assertEquals("Ćao, kako si? Hoćemo li na kafu u Dorćolu?", updated["exampleSR"]?.text)
        assertEquals("Привет, как дела? Пойдём выпьем кофе на Дорчоле?", updated["exampleRU"]?.text)
        assertTrue(updated["usage"]!!.text.contains("Добар дан"))
        assertEquals(1, service.getWeeklyUsage().generationRequests)
        assertEquals(350, service.getWeeklyUsage().tokensUsed)

        val recorded = server.takeRequest()
        val bodyObj = json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertEquals("claude-sonnet-5-5", bodyObj["model"]!!.jsonPrimitive.content)
        val userMsg = bodyObj["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonPrimitive.content
        assertTrue(userMsg.contains("Belgrade example sentence"))
    }

    @Test
    fun generateCards_retriesOnceOn529OverloadedAndSucceeds() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(529)
                .setBody("""{"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}"""),
        )
        val innerJson = """{"cards":[{"fields":{"front":"Hvala","back":"Thank you","exampleFront":"Hvala na pomoći!","exampleBack":"Thank you for your help!","explanation":"Universal polite thanks."}}]}"""
        val escaped = json.encodeToString(String.serializer(), innerJson)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"content":[{"type":"text","text":$escaped}],"usage":{"input_tokens":80,"output_tokens":60}}"""),
        )

        val service = AnthropicAICardService(
            keyStore = InMemorySecureKeyStore(),
            usageTracker = InMemoryAIUsageTracker(),
            bundledApiKey = "sk-ant-bundled",
            baseUrl = server.url("/v1").toString(),
            retryDelayMillis = 0L,
        )

        val result = service.generateCards(
            AICardGenerationRequest(mode = AICardGenerationMode.Prompt("Basic Serbian thanks"), desiredCount = 1),
        )

        assertEquals(1, result.cards.size)
        assertEquals("Hvala na pomoći!", result.cards.first().exampleFront)
        assertEquals("Thank you for your help!", result.cards.first().exampleBack)
        assertEquals(2, server.requestCount)
        assertEquals(1, service.getWeeklyUsage().generationRequests)
    }

    @Test
    fun generateCards_enforcesWeeklyQuotaCap() = runTest {
        val innerJson = """{"cards":[{"fields":{"front":"Q1","back":"A1"}}]}"""
        val escaped = json.encodeToString(String.serializer(), innerJson)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"content":[{"type":"text","text":$escaped}],"usage":{"input_tokens":20,"output_tokens":10}}"""),
        )

        val keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_ANTHROPIC_API_KEY to "sk-ant-quota"))
        val service = AnthropicAICardService(
            keyStore = keyStore,
            usageTracker = InMemoryAIUsageTracker(),
            baseUrl = server.url("/v1").toString(),
            weeklyGenerationLimit = 1,
            retryDelayMillis = 0L,
        )

        service.generateCards(AICardGenerationRequest(mode = AICardGenerationMode.Prompt("First"), desiredCount = 1))
        val quota = service.getQuotaStatus()
        assertTrue(quota.isConfigured)
        assertTrue(quota.hasPersonalKey)
        assertTrue(quota.isGenerationQuotaExceeded)

        try {
            service.generateCards(AICardGenerationRequest(mode = AICardGenerationMode.Prompt("Second"), desiredCount = 1))
            fail("Expected weekly quota cap exception")
        } catch (e: AIException.Http) {
            assertEquals(429, e.statusCode)
        }
        assertEquals(1, server.requestCount)
    }

    @Test
    fun generateCards_throwsNotConfiguredWhenKeyMissing() = runTest {
        val service = AnthropicAICardService(
            keyStore = InMemorySecureKeyStore(),
            usageTracker = InMemoryAIUsageTracker(),
            baseUrl = server.url("/v1").toString(),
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
    fun compositeServiceRoutesAndFallsBackAutomaticallyWhenPreferredKeyMissing() = runTest {
        // Only OpenRouter key is configured, even though settings prefer ANTHROPIC + DEEPGRAM -> should fall back to OpenRouter!
        val innerJson = """{"cards":[{"fields":{"front":"Fallback Front","back":"Fallback Back"}}]}"""
        val escaped = json.encodeToString(String.serializer(), innerJson)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"choices":[{"message":{"content":$escaped}}],"usage":{"total_tokens":30}}"""),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"text":"Fallback transcript","usage":{"seconds":4.0}}"""),
        )

        val keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_OPENROUTER_API_KEY to "sk-or-only"))
        val tracker = InMemoryAIUsageTracker()
        val baseUrl = server.url("/api/v1").toString()
        val composite = CompositeAICardService(
            settingsProvider = {
                UserSettings(
                    aiProvider = AIProvider.ANTHROPIC,
                    transcriptionProvider = TranscriptionProvider.DEEPGRAM,
                )
            },
            anthropicService = AnthropicAICardService(keyStore, tracker, baseUrl = baseUrl, retryDelayMillis = 0L),
            openRouterService = OpenRouterAICardService(keyStore, tracker, baseUrl = baseUrl, retryDelayMillis = 0L),
            deepgramService = DeepgramTranscriptionService(keyStore, tracker, baseUrl = baseUrl, retryDelayMillis = 0L),
            usageTracker = tracker,
        )

        assertTrue(composite.getQuotaStatus().isConfigured)
        val gen = composite.generateCards(
            AICardGenerationRequest(mode = AICardGenerationMode.Prompt("Test fallback"), desiredCount = 1),
        )
        assertEquals("Fallback Front", gen.cards.first().front)

        val dictation = composite.transcribeAudio(byteArrayOf(1, 2, 3), mimeType = "audio/mp4")
        assertEquals("Fallback transcript", dictation.transcript)
        assertEquals("/api/v1/chat/completions", server.takeRequest().path)
        assertEquals("/api/v1/audio/transcriptions", server.takeRequest().path)
    }
}
