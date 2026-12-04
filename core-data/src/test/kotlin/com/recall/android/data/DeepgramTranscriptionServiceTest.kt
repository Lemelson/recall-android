package com.recall.android.data

import com.recall.android.data.ai.DeepgramTranscriptionService
import com.recall.android.data.ai.InMemoryAIUsageTracker
import com.recall.android.data.services.InMemorySecureKeyStore
import com.recall.android.domain.ai.AIException
import com.recall.android.domain.repository.SecureKeyStore
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class DeepgramTranscriptionServiceTest {
    private lateinit var server: MockWebServer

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
    fun transcribeAudio_sendsNova3ParamsTokenHeaderAndParsesRussianSerbianTranscript() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "metadata": {"duration": 8.4, "channels": 1},
                      "results": {
                        "channels": [{
                          "alternatives": [{
                            "transcript": "Добавь пример на сербском: Može jedna domaća kafa?",
                            "confidence": 0.99
                          }]
                        }]
                      }
                    }
                    """.trimIndent(),
                ),
        )

        val keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_DEEPGRAM_API_KEY to "dg-test-secret"))
        val tracker = InMemoryAIUsageTracker()
        val service = DeepgramTranscriptionService(
            keyStore = keyStore,
            usageTracker = tracker,
            baseUrl = server.url("/v1").toString(),
            retryDelayMillis = 0L,
        )

        val audioBytes = byteArrayOf(0x00, 0x01, 0x02, 0x03, 0x04)
        val result = service.transcribeAudio(audioBytes, mimeType = "audio/wav")

        assertEquals("Добавь пример на сербском: Može jedna domaća kafa?", result.transcript)
        assertEquals(8.4, result.durationSeconds, 0.001)
        assertEquals(8.4, tracker.currentUsage().transcriptionSeconds, 0.001)

        val recorded = server.takeRequest()
        val url = recorded.requestUrl!!
        assertEquals("/v1/listen", url.encodedPath)
        assertEquals("nova-3", url.queryParameter("model"))
        assertEquals("true", url.queryParameter("detect_language"))
        assertEquals("true", url.queryParameter("smart_format"))
        assertEquals("true", url.queryParameter("punctuate"))
        assertEquals("Token dg-test-secret", recorded.getHeader("Authorization"))
        assertTrue(recorded.getHeader("Content-Type")!!.startsWith("audio/wav"))
        assertEquals(audioBytes.size.toLong(), recorded.bodySize)
    }

    @Test
    fun transcribeAudio_usesBundledKeyAndResolvesContentTypeFromFilename() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{"metadata":{"duration":3.2},"results":{"channels":[{"alternatives":[{"transcript":"Dobro jutro, Beograde!"}]}]}}""",
                ),
        )

        val service = DeepgramTranscriptionService(
            keyStore = InMemorySecureKeyStore(),
            usageTracker = InMemoryAIUsageTracker(),
            bundledApiKey = "dg-bundled-key",
            baseUrl = server.url("/v1").toString(),
            retryDelayMillis = 0L,
        )

        assertTrue(service.isConfigured())
        assertFalse(service.hasPersonalKey())

        val result = service.transcribeAudio(
            audioBytes = byteArrayOf(9, 8, 7),
            mimeType = "application/octet-stream",
            filename = "voice_note.webm",
        )
        assertEquals("Dobro jutro, Beograde!", result.transcript)

        val recorded = server.takeRequest()
        assertEquals("Token dg-bundled-key", recorded.getHeader("Authorization"))
        assertTrue(recorded.getHeader("Content-Type")!!.startsWith("audio/webm"))
    }

    @Test
    fun transcribeAudio_handlesAuthErrorEmptyTranscriptAndMissingKey() = runTest {
        // Missing key
        val unconfigured = DeepgramTranscriptionService(
            keyStore = InMemorySecureKeyStore(),
            usageTracker = InMemoryAIUsageTracker(),
            baseUrl = server.url("/v1").toString(),
            retryDelayMillis = 0L,
        )
        try {
            unconfigured.transcribeAudio(byteArrayOf(1, 2))
            fail("Expected AIException.NotConfigured")
        } catch (_: AIException.NotConfigured) {
            // Expected
        }

        // HTTP 401 auth error (no retry)
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"err_code":"INVALID_AUTH","err_msg":"Invalid credentials."}"""),
        )
        val service = DeepgramTranscriptionService(
            keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_DEEPGRAM_API_KEY to "bad-key")),
            usageTracker = InMemoryAIUsageTracker(),
            baseUrl = server.url("/v1").toString(),
            retryDelayMillis = 0L,
        )
        try {
            service.transcribeAudio(byteArrayOf(1, 2))
            fail("Expected AIException.Http")
        } catch (e: AIException.Http) {
            assertEquals(401, e.statusCode)
            assertTrue(e.message!!.contains("Invalid credentials"))
        }
        assertEquals(1, server.requestCount)

        // Empty transcript
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"metadata":{"duration":1.0},"results":{"channels":[{"alternatives":[{"transcript":"   "}]}]}}"""),
        )
        try {
            service.transcribeAudio(byteArrayOf(1, 2))
            fail("Expected AIException.Empty")
        } catch (_: AIException.Empty) {
            // Expected
        }
    }

    @Test
    fun transcribeAudio_retriesOnceOn503AndEnforcesWeeklyLimit() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"err_msg":"Temporarily unavailable"}"""))
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"metadata":{"duration":60.0},"results":{"channels":[{"alternatives":[{"transcript":"Hvala lepo"}]}]}}"""),
        )

        val tracker = InMemoryAIUsageTracker()
        val service = DeepgramTranscriptionService(
            keyStore = InMemorySecureKeyStore(mapOf(SecureKeyStore.KEY_DEEPGRAM_API_KEY to "dg-retry")),
            usageTracker = tracker,
            baseUrl = server.url("/v1").toString(),
            weeklyTranscriptionLimitSeconds = 60.0,
            retryDelayMillis = 0L,
        )

        val first = service.transcribeAudio(byteArrayOf(1, 2, 3), mimeType = "audio/mp4")
        assertEquals("Hvala lepo", first.transcript)
        assertEquals(2, server.requestCount)

        try {
            service.transcribeAudio(byteArrayOf(1, 2, 3), mimeType = "audio/mp4")
            fail("Expected weekly transcription limit")
        } catch (e: AIException.Http) {
            assertEquals(429, e.statusCode)
        }
        assertEquals(2, server.requestCount)
    }
}
