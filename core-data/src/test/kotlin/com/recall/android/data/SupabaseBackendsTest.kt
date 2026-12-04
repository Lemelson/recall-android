package com.recall.android.data

import com.recall.android.data.repository.AccessTokenProvider
import com.recall.android.data.repository.SharingException
import com.recall.android.data.repository.SupabaseAuthRepository
import com.recall.android.data.repository.SupabaseConfig
import com.recall.android.data.repository.SupabaseSharingRepository
import com.recall.android.data.repository.SupabaseSocialRepository
import com.recall.android.data.services.InMemorySecureKeyStore
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.ProfileUpdate
import com.recall.android.domain.model.ShareCode
import com.recall.android.domain.model.SharedCardPayload
import com.recall.android.domain.model.SharedDeckPayload
import com.recall.android.domain.repository.SecureKeyStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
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

class SupabaseBackendsTest {
    private lateinit var server: MockWebServer
    private val json = Json { ignoreUnknownKeys = true }

    private val fakeTokenProvider = object : AccessTokenProvider {
        override suspend fun validAccessToken(forceRefresh: Boolean): String = "jwt-user-token"
    }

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
    fun configRejectsPlaceholdersEmptyAndInsecureUrls() {
        assertFalse(SupabaseConfig.fromRaw(null, null).isConfigured)
        assertFalse(SupabaseConfig.fromRaw("", "").isConfigured)
        assertFalse(SupabaseConfig.fromRaw("https://your-project.supabase.co", "real-key").isConfigured)
        assertFalse(SupabaseConfig.fromRaw("https://abc123.supabase.co", "your-anon-key").isConfigured)
        assertFalse(SupabaseConfig.fromRaw("http://abc123.supabase.co", "real-key").isConfigured)
        assertFalse(SupabaseConfig.fromRaw("https://localhost:54321", "real-key").isConfigured)
        assertFalse(SupabaseConfig.fromRaw("https://127.0.0.1:54321", "real-key").isConfigured)

        val valid = SupabaseConfig.fromRaw("https://recallprod.supabase.co/", "eyJhbGciOiJIUzI1NiJ9.valid")
        assertTrue(valid.isConfigured)
        assertEquals("https://recallprod.supabase.co", valid.baseUrl)
    }

    @Test
    fun sharingRepositoryPublishesCodeWithConflictRetryAndFetchesByCode() = runTest {
        val samplePayload = SharedDeckPayload(
            name = "Physics Laws",
            cards = listOf(SharedCardPayload.basic("F = ?", "m * a")),
        )
        val encodedPayload = json.encodeToString(SharedDeckPayload.serializer(), samplePayload)

        // First publish hits 409 collision, second succeeds with 201, then fetch returns payload
        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"message":"duplicate key"}"""))
        server.enqueue(MockResponse().setResponseCode(201).setBody(""))
        server.enqueue(MockResponse().setResponseCode(200).setBody(encodedPayload))
        server.enqueue(MockResponse().setResponseCode(200).setBody("null"))

        val codes = ArrayDeque(listOf(ShareCode("23456789"), ShareCode("ABCDEFGH")))
        val config = SupabaseConfig.fromRaw(
            rawUrl = server.url("").toString(),
            rawAnonKey = "anon-key-test",
            allowInsecureForTests = true,
        )
        val repo = SupabaseSharingRepository(
            config = config,
            localExporter = { samplePayload },
            localImporter = { _, _ ->
                Deck(id = "d1", name = samplePayload.name, createdAtMillis = 0L, updatedAtMillis = 0L)
            },
            tokenProvider = fakeTokenProvider,
            codeGenerator = { codes.removeFirst() },
        )

        val publishedCode = repo.publishShareCode("deck-1")
        assertEquals("ABCDEFGH", publishedCode.rawValue)

        val req1 = server.takeRequest()
        assertEquals("/rest/v1/shared_decks", req1.path)
        assertEquals("Bearer jwt-user-token", req1.getHeader("Authorization"))
        assertEquals("return=minimal", req1.getHeader("Prefer"))

        val req2 = server.takeRequest()
        val req2Body = json.parseToJsonElement(req2.body.readUtf8()).jsonObject
        assertEquals("ABCDEFGH", req2Body["code"]!!.jsonPrimitive.content)
        assertEquals(1, req2Body["card_count"]!!.jsonPrimitive.int)

        val fetched = repo.fetchByShareCode(ShareCode("ABCDEFGH"))
        assertEquals("Physics Laws", fetched.name)
        assertEquals(1, fetched.cards.size)

        val fetchReq = server.takeRequest()
        assertEquals("/rest/v1/rpc/fetch_shared_deck", fetchReq.path)
        assertEquals("Bearer anon-key-test", fetchReq.getHeader("Authorization"))

        try {
            repo.fetchByShareCode(ShareCode("ZZZZZZZZ"))
            fail("Expected SharingException.CodeNotFound")
        } catch (_: SharingException.CodeNotFound) {
            // Expected
        }
    }

    @Test
    fun socialRepositoryUpsertsRatingAndReadsSummary() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""[{"average":4.5,"count":12,"your_stars":5}]"""))

        val config = SupabaseConfig.fromRaw(
            rawUrl = server.url("").toString(),
            rawAnonKey = "anon-key-test",
            allowInsecureForTests = true,
        )
        val repo = SupabaseSocialRepository(
            config = config,
            tokenProvider = fakeTokenProvider,
            deckExporter = { _, _ -> error("not used") },
            ownerKey = "owner-install-1",
        )

        // Stars outside 1..5 are clamped to 5
        repo.rateDeck("serbian-01-survival", 9)

        val rateReq = server.takeRequest()
        assertEquals("/rest/v1/deck_ratings?on_conflict=deck_id%2Cowner_id", rateReq.path)
        assertEquals("resolution=merge-duplicates,return=minimal", rateReq.getHeader("Prefer"))
        assertEquals("Bearer jwt-user-token", rateReq.getHeader("Authorization"))
        val rateBody = json.parseToJsonElement(rateReq.body.readUtf8()).jsonObject
        assertEquals("serbian-01-survival", rateBody["deck_id"]!!.jsonPrimitive.content)
        assertEquals(5, rateBody["stars"]!!.jsonPrimitive.int)

        val summary = repo.ratingSummary("serbian-01-survival")
        assertEquals(4.5, summary.average, 0.001)
        assertEquals(12, summary.count)
        assertEquals(5, summary.yourStars)

        val summaryReq = server.takeRequest()
        assertEquals("/rest/v1/rpc/deck_rating_summary", summaryReq.path)
    }

    @Test
    fun authRepositorySignsInRefreshesOn401AndUpdatesProfile() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"access_token":"tok-1","refresh_token":"ref-1","expires_in":3600,"user":{"id":"u-1","email":"artem@example.com","user_metadata":{"display_name":"Artem","avatar_emoji":"🦊"}}}""",
            ),
        )
        // First PUT hits 401 -> triggers refresh -> retries PUT with refreshed token
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"expired"}"""))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"access_token":"tok-2","refresh_token":"ref-2","expires_in":3600,"user":{"id":"u-1","email":"artem@example.com"}}""",
            ),
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"id":"u-1","email":"artem@example.com","user_metadata":{"display_name":"Artem Updated","avatar_emoji":"🦉"}}""",
            ),
        )

        val keyStore = InMemorySecureKeyStore()
        val config = SupabaseConfig.fromRaw(
            rawUrl = server.url("").toString(),
            rawAnonKey = "anon-key-test",
            allowInsecureForTests = true,
        )
        val auth = SupabaseAuthRepository(config = config, keyStore = keyStore)

        val signedIn = auth.signIn("artem@example.com", "password123")
        assertEquals("Artem", signedIn.displayName)
        assertTrue(signedIn.isRemote)
        assertEquals("tok-1", keyStore.getSecret(SecureKeyStore.KEY_AUTH_ACCESS_TOKEN))

        val updated = auth.updateProfile(ProfileUpdate(displayName = "Artem Updated", emojiAvatar = "🦉"))
        assertEquals("Artem Updated", updated.displayName)
        assertEquals("🦉", updated.emojiAvatar)
        assertEquals("tok-2", keyStore.getSecret(SecureKeyStore.KEY_AUTH_ACCESS_TOKEN))
        assertEquals("ref-2", keyStore.getSecret(SecureKeyStore.KEY_AUTH_REFRESH_TOKEN))
    }
}
