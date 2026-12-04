package com.recall.android.data.repository

import com.recall.android.data.local.EntityMappers.toDomain
import com.recall.android.data.local.RecallDatabase
import com.recall.android.data.local.StarterDecksCatalog
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.DeckComment
import com.recall.android.domain.model.DeckRating
import com.recall.android.domain.model.LeaderboardEntry
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.ProfileUpdate
import com.recall.android.domain.model.PublishedDeck
import com.recall.android.domain.model.ShareCode
import com.recall.android.domain.model.SharedDeckPayload
import com.recall.android.domain.model.UserProfile
import com.recall.android.domain.repository.AuthRepository
import com.recall.android.domain.repository.SecureKeyStore
import com.recall.android.domain.repository.SharingRepository
import com.recall.android.domain.repository.SocialRepository
import com.recall.android.domain.scheduling.SchedulerIdentifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Validated Supabase endpoint + anon key configuration.
 * Matches iOS `SocialConfiguration.swift`: rejects empty values, `your-*` placeholders,
 * clear-text HTTP, and loopback hosts in production.
 */
data class SupabaseConfig(
    val baseUrl: String?,
    val anonKey: String?,
) {
    val isConfigured: Boolean
        get() = baseUrl != null && !anonKey.isNullOrEmpty()

    companion object {
        val UNCONFIGURED = SupabaseConfig(baseUrl = null, anonKey = null)

        fun fromRaw(
            rawUrl: String?,
            rawAnonKey: String?,
            allowInsecureForTests: Boolean = false,
        ): SupabaseConfig {
            val validatedUrl = validateUrl(rawUrl, allowInsecureForTests)
            val validatedKey = validateAnonKey(rawAnonKey)
            return if (validatedUrl != null && validatedKey != null) {
                SupabaseConfig(baseUrl = validatedUrl, anonKey = validatedKey)
            } else {
                UNCONFIGURED
            }
        }

        private fun validateUrl(raw: String?, allowInsecureForTests: Boolean): String? {
            val trimmed = raw?.trim()?.trimEnd('/') ?: return null
            if (trimmed.isEmpty()) return null
            val parsed: HttpUrl = trimmed.toHttpUrlOrNull() ?: return null
            val host = parsed.host.lowercase()
            if (host.isEmpty() || host.startsWith("your-") || host.contains("your-project")) return null

            if (!allowInsecureForTests) {
                if (parsed.scheme.lowercase() != "https") return null
                if (host == "localhost" ||
                    host.endsWith(".localhost") ||
                    host == "::1" ||
                    host == "0.0.0.0" ||
                    host.startsWith("127.")
                ) {
                    return null
                }
            }
            return trimmed
        }

        private fun validateAnonKey(raw: String?): String? {
            val trimmed = raw?.trim() ?: return null
            if (trimmed.isEmpty()) return null
            if (trimmed.contains("your-", ignoreCase = true) || trimmed.contains("placeholder", ignoreCase = true)) {
                return null
            }
            return trimmed
        }
    }
}

interface AccessTokenProvider {
    suspend fun validAccessToken(forceRefresh: Boolean = false): String
}

private val supabaseJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

private fun defaultSupabaseHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .writeTimeout(30, TimeUnit.SECONDS)
    .build()

// MARK: - Supabase Auth

class SupabaseAuthRepository(
    private val config: SupabaseConfig,
    private val keyStore: SecureKeyStore,
    private val client: OkHttpClient = defaultSupabaseHttpClient(),
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : AuthRepository, AccessTokenProvider {

    private val currentUserFlow = MutableStateFlow<UserProfile?>(null)

    override val isRemote: Boolean = true

    override fun observeCurrentUser(): Flow<UserProfile?> = currentUserFlow.asStateFlow()

    override suspend fun validAccessToken(forceRefresh: Boolean): String {
        val access = keyStore.getSecret(SecureKeyStore.KEY_AUTH_ACCESS_TOKEN)
            ?: throw SocialException.NotSignedIn()
        val refresh = keyStore.getSecret(SecureKeyStore.KEY_AUTH_REFRESH_TOKEN)
            ?: throw SocialException.NotSignedIn()
        val expiresAt = keyStore.getSecret(KEY_AUTH_EXPIRES_AT_MILLIS)?.toLongOrNull() ?: 0L
        if (forceRefresh || expiresAt <= nowProvider() + 30_000L) {
            val refreshed = refreshSession(refresh)
            return refreshed.accessToken
        }
        return access
    }

    override suspend fun currentUser(): UserProfile? {
        if (keyStore.getSecret(SecureKeyStore.KEY_AUTH_ACCESS_TOKEN) == null) {
            currentUserFlow.value = null
            return null
        }
        val body = performAuthenticated("/auth/v1/user", "GET", null)
        val user = decodeUser(body)
        currentUserFlow.value = user
        return user
    }

    override suspend fun signIn(email: String, password: String): UserProfile {
        val payload = supabaseJson.encodeToString(CredentialsBody.serializer(), CredentialsBody(email.trim(), password))
        val req = buildRequest(
            path = "/auth/v1/token",
            queryParams = mapOf("grant_type" to "password"),
            method = "POST",
            body = payload,
        )
        val body = execute(req)
        val user = storeLoginSession(body, confirmationRequiredWhenMissing = false)
        currentUserFlow.value = user
        return user
    }

    override suspend fun signUp(email: String, password: String): UserProfile {
        val payload = supabaseJson.encodeToString(CredentialsBody.serializer(), CredentialsBody(email.trim(), password))
        val req = buildRequest(path = "/auth/v1/signup", method = "POST", body = payload)
        val body = execute(req)
        val user = storeLoginSession(body, confirmationRequiredWhenMissing = true)
        currentUserFlow.value = user
        return user
    }

    override suspend fun signOut() {
        val token = keyStore.getSecret(SecureKeyStore.KEY_AUTH_ACCESS_TOKEN)
        var remoteError: Throwable? = null
        if (token != null) {
            try {
                val req = buildRequest(path = "/auth/v1/logout", method = "POST", body = "{}", accessToken = token)
                execute(req)
            } catch (t: Throwable) {
                remoteError = t
            }
        }
        clearSession()
        currentUserFlow.value = null
        if (remoteError != null) throw remoteError
    }

    override suspend fun deleteAccount() {
        performAuthenticated("/rest/v1/rpc/delete_own_account", "POST", "{}")
        clearSession()
        currentUserFlow.value = null
    }

    override suspend fun updateProfile(update: ProfileUpdate): UserProfile {
        val metadata = buildJsonObject {
            update.displayName?.let { put("display_name", JsonPrimitive(it)) }
            update.handle?.let { put("handle", JsonPrimitive(it)) }
            update.emojiAvatar?.let { put("avatar_emoji", JsonPrimitive(it)) }
            update.avatarColorHex?.let { put("avatar_color", JsonPrimitive(it)) }
            when {
                update.clearBio -> put("bio", JsonNull)
                update.bio != null -> put("bio", JsonPrimitive(update.bio))
            }
        }
        val bodyJson = buildJsonObject { put("data", metadata) }.toString()
        val responseBody = performAuthenticated("/auth/v1/user", "PUT", bodyJson)
        val user = decodeUser(responseBody)
        currentUserFlow.value = user
        return user
    }

    private suspend fun performAuthenticated(path: String, method: String, body: String?): String {
        val token = validAccessToken(forceRefresh = false)
        return try {
            execute(buildRequest(path = path, method = method, body = body, accessToken = token))
        } catch (e: SocialException.Http) {
            if (e.statusCode != 401) throw e
            val refreshed = validAccessToken(forceRefresh = true)
            try {
                execute(buildRequest(path = path, method = method, body = body, accessToken = refreshed))
            } catch (e2: SocialException.Http) {
                if (e2.statusCode == 401) {
                    clearSession()
                    currentUserFlow.value = null
                    throw SocialException.NotSignedIn()
                }
                throw e2
            }
        }
    }

    private suspend fun refreshSession(refreshToken: String): StoredSession {
        val payload = supabaseJson.encodeToString(RefreshBody.serializer(), RefreshBody(refreshToken))
        val req = buildRequest(
            path = "/auth/v1/token",
            queryParams = mapOf("grant_type" to "refresh_token"),
            method = "POST",
            body = payload,
        )
        val body = try {
            execute(req)
        } catch (e: SocialException.Http) {
            if (e.statusCode == 400 || e.statusCode == 401) {
                clearSession()
                currentUserFlow.value = null
                throw SocialException.NotSignedIn()
            }
            throw e
        }
        val response = decodeSession(body)
        val session = toStoredSession(response) ?: throw SocialException.InvalidResponse()
        saveSession(session)
        return session
    }

    private suspend fun storeLoginSession(
        body: String,
        confirmationRequiredWhenMissing: Boolean,
    ): UserProfile {
        val response = decodeSession(body)
        val userPayload = response.user ?: throw SocialException.InvalidResponse()
        val session = toStoredSession(response)
            ?: throw if (confirmationRequiredWhenMissing) {
                SocialException.EmailConfirmationRequired()
            } else {
                SocialException.InvalidResponse()
            }
        saveSession(session)
        return mapUser(userPayload)
    }

    private fun decodeSession(body: String): SessionResponse =
        runCatching { supabaseJson.decodeFromString(SessionResponse.serializer(), body) }
            .getOrElse { throw SocialException.InvalidResponse(it.message ?: "Malformed session response") }

    private fun decodeUser(body: String): UserProfile {
        val payload = runCatching { supabaseJson.decodeFromString(UserPayload.serializer(), body) }
            .getOrElse { throw SocialException.InvalidResponse(it.message ?: "Malformed user response") }
        return mapUser(payload)
    }

    private fun toStoredSession(response: SessionResponse): StoredSession? {
        val access = response.accessToken?.takeIf { it.isNotEmpty() } ?: return null
        val refresh = response.refreshToken?.takeIf { it.isNotEmpty() } ?: return null
        val expiresAtMillis = response.expiresAt?.let { (it * 1000.0).toLong() }
            ?: (nowProvider() + ((response.expiresIn ?: 3600.0) * 1000.0).toLong())
        return StoredSession(access, refresh, expiresAtMillis)
    }

    private suspend fun saveSession(session: StoredSession) {
        keyStore.putSecret(SecureKeyStore.KEY_AUTH_ACCESS_TOKEN, session.accessToken)
        keyStore.putSecret(SecureKeyStore.KEY_AUTH_REFRESH_TOKEN, session.refreshToken)
        keyStore.putSecret(KEY_AUTH_EXPIRES_AT_MILLIS, session.expiresAtMillis.toString())
    }

    private suspend fun clearSession() {
        keyStore.removeSecret(SecureKeyStore.KEY_AUTH_ACCESS_TOKEN)
        keyStore.removeSecret(SecureKeyStore.KEY_AUTH_REFRESH_TOKEN)
        keyStore.removeSecret(KEY_AUTH_EXPIRES_AT_MILLIS)
    }

    private fun mapUser(payload: UserPayload): UserProfile {
        val meta = payload.userMetadata
        val displayName = meta?.string("display_name")
            ?: payload.email?.let(UserProfile::suggestedName)
            ?: "Learner"
        val joinedAtMillis = payload.createdAt?.let {
            runCatching { Instant.parse(it).toEpochMilli() }.getOrNull()
        } ?: nowProvider()
        return UserProfile(
            id = payload.id,
            displayName = displayName,
            handle = meta?.string("handle").orEmpty(),
            email = payload.email,
            emojiAvatar = meta?.string("avatar_emoji") ?: UserProfile.DEFAULT_AVATAR_EMOJI,
            avatarColorHex = meta?.string("avatar_color") ?: UserProfile.DEFAULT_AVATAR_COLOR_HEX,
            bio = meta?.string("bio"),
            joinedAtMillis = joinedAtMillis,
            isSignedIn = true,
            isRemote = true,
        )
    }

    private fun buildRequest(
        path: String,
        queryParams: Map<String, String> = emptyMap(),
        method: String,
        body: String? = null,
        accessToken: String? = null,
    ): Request {
        val base = config.baseUrl ?: throw SocialException.NotConfigured()
        val anonKey = config.anonKey ?: throw SocialException.NotConfigured()
        val urlBuilder = (base + path).toHttpUrlOrNull()?.newBuilder()
            ?: throw SocialException.InvalidResponse("Invalid Supabase URL")
        for ((k, v) in queryParams) {
            urlBuilder.addQueryParameter(k, v)
        }
        val reqBuilder = Request.Builder()
            .url(urlBuilder.build())
            .header("apikey", anonKey)
            .header("Authorization", "Bearer ${accessToken ?: anonKey}")
            .header("Content-Type", "application/json")

        val requestBody = body?.toRequestBody(jsonMediaType)
        when (method) {
            "GET" -> reqBuilder.get()
            "POST" -> reqBuilder.post(requestBody ?: "{}".toRequestBody(jsonMediaType))
            "PUT" -> reqBuilder.put(requestBody ?: "{}".toRequestBody(jsonMediaType))
            "DELETE" -> if (requestBody != null) reqBuilder.delete(requestBody) else reqBuilder.delete()
            else -> reqBuilder.method(method, requestBody)
        }
        return reqBuilder.build()
    }

    private suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (response.code !in 200..299) {
                throw SocialException.Http(response.code, null)
            }
            responseBody
        }
    }

    private data class StoredSession(
        val accessToken: String,
        val refreshToken: String,
        val expiresAtMillis: Long,
    )

    @Serializable
    private data class CredentialsBody(val email: String, val password: String)

    @Serializable
    private data class RefreshBody(@SerialName("refresh_token") val refreshToken: String)

    @Serializable
    private data class SessionResponse(
        @SerialName("access_token") val accessToken: String? = null,
        @SerialName("refresh_token") val refreshToken: String? = null,
        @SerialName("expires_in") val expiresIn: Double? = null,
        @SerialName("expires_at") val expiresAt: Double? = null,
        val user: UserPayload? = null,
    )

    @Serializable
    private data class UserPayload(
        val id: String,
        val email: String? = null,
        @SerialName("created_at") val createdAt: String? = null,
        @SerialName("user_metadata") val userMetadata: JsonObject? = null,
    )

    private fun JsonObject.string(key: String): String? {
        val el: JsonElement = this[key] ?: return null
        if (el is JsonNull) return null
        return runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
    }

    companion object {
        const val KEY_AUTH_EXPIRES_AT_MILLIS = "auth_expires_at_millis"
    }
}

// MARK: - Supabase Social

class SupabaseSocialRepository(
    private val config: SupabaseConfig,
    private val tokenProvider: AccessTokenProvider,
    private val deckExporter: suspend (deckId: String, summary: String?) -> DeckExportInfo,
    private val onDeckPublishedLocally: (suspend (deckId: String, publishedAtMillis: Long) -> Unit)? = null,
    private val onDeckUnpublishedLocally: (suspend (deckId: String) -> Unit)? = null,
    private val ownerKey: String = UUID.randomUUID().toString(),
    private val starterCatalog: List<PublishedDeck> = StarterDecksCatalog.decks,
    private val client: OkHttpClient = defaultSupabaseHttpClient(),
    private val zoneIdProvider: () -> ZoneId = ZoneId::systemDefault,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : SocialRepository {

    data class DeckExportInfo(
        val deck: Deck,
        val payload: SharedDeckPayload,
    )

    override val isRemote: Boolean = true

    override suspend fun catalog(): List<PublishedDeck> {
        requireConfigured()
        val req = buildRequest(
            path = "/rest/v1/published_decks",
            queryParams = mapOf(
                "select" to "deck_id,title,category,symbol,tint_hex,summary,card_count,author_name,share_code,payload,published_at",
                "order" to "published_at.desc",
            ),
            method = "GET",
        )
        val body = execute(req)
        val rows = runCatching {
            supabaseJson.decodeFromString(ListSerializer(RemoteCatalogRow.serializer()), body)
        }.getOrElse { throw SocialException.InvalidResponse(it.message ?: "Malformed catalog") }

        val remoteDecks = rows.mapNotNull { row ->
            val payload = row.payload
            if (payload.unsupportedFormatVersion != null ||
                row.cardCount != payload.cards.size ||
                row.cardCount <= 0
            ) {
                return@mapNotNull null
            }
            val normalizedPayload = payload.copy(
                name = row.title,
                summary = row.summary ?: payload.summary,
                authorName = row.authorName ?: payload.authorName,
            )
            val publishedAtMillis = row.publishedAt?.let {
                runCatching { Instant.parse(it).toEpochMilli() }.getOrNull()
            } ?: 0L
            PublishedDeck(
                id = row.deckId.lowercase(),
                deckId = row.deckId,
                title = row.title,
                category = row.category,
                symbol = row.symbol,
                tintHex = row.tintHex,
                summary = normalizedPayload.summary,
                authorName = normalizedPayload.authorName ?: "Community",
                shareCode = row.shareCode,
                cardCount = row.cardCount,
                curated = false,
                schedulerType = normalizedPayload.schedulerType,
                publishedAtMillis = publishedAtMillis,
                payload = normalizedPayload,
            )
        }
        return mergeCatalog(bundled = starterCatalog, remote = remoteDecks)
    }

    override suspend fun searchCatalog(query: String): List<PublishedDeck> {
        val term = query.trim().lowercase()
        if (term.isEmpty()) return emptyList()
        return catalog().filter { deck ->
            deck.id.lowercase().contains(term) ||
                deck.title.lowercase().contains(term) ||
                deck.category.lowercase().contains(term) ||
                (deck.summary?.lowercase()?.contains(term) == true) ||
                deck.authorName.lowercase().contains(term)
        }
    }

    override suspend fun publishDeck(
        deckId: String,
        category: String,
        summary: String?,
    ): PublishedDeck {
        requireConfigured()
        val exportInfo = deckExporter(deckId, summary)
        val deck = exportInfo.deck
        val payload = exportInfo.payload
        if (payload.cards.isEmpty() || payload.unsupportedFormatVersion != null) {
            throw SocialException.InvalidResponse("Deck payload is empty or unsupported.")
        }
        val now = nowProvider()
        val isLanguageDeck = deck.schedulerType == SchedulerIdentifier.LANGUAGE ||
            deck.noteTypeId == NoteTypeIdentifier.LANGUAGE_TRIPLE ||
            deck.noteTypeId == NoteTypeIdentifier.SERBIAN_TRAVEL
        val resolvedCategory = if (category == "Community" && isLanguageDeck) "Languages" else category
        val symbol = if (isLanguageDeck) "character.bubble.fill" else "rectangle.stack.fill"
        val tintHex = LocalSocialRepository.parseTintHex(deck.colorHex) ?: 0x6C5CE7L

        val row = PublishDeckBody(
            deckId = deck.id,
            title = deck.name,
            category = resolvedCategory,
            symbol = symbol,
            tintHex = tintHex,
            summary = summary ?: payload.summary,
            cardCount = payload.cards.size,
            authorName = payload.authorName ?: "Recall learner",
            shareCode = deck.shareCode,
            payload = payload,
            publishedAt = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(now)),
        )
        performAuthenticated(
            path = "/rest/v1/published_decks",
            queryParams = mapOf("on_conflict" to "deck_id"),
            method = "POST",
            body = supabaseJson.encodeToString(PublishDeckBody.serializer(), row),
            prefer = "resolution=merge-duplicates,return=minimal",
        )
        onDeckPublishedLocally?.invoke(deck.id, now)
        return PublishedDeck(
            id = deck.id.lowercase(),
            deckId = deck.id,
            title = deck.name,
            category = resolvedCategory,
            symbol = symbol,
            tintHex = tintHex,
            summary = row.summary,
            authorName = row.authorName,
            shareCode = deck.shareCode,
            cardCount = payload.cards.size,
            curated = false,
            schedulerType = deck.schedulerType.rawValue,
            publishedAtMillis = now,
            payload = payload,
        )
    }

    override suspend fun unpublishDeck(deckId: String) {
        requireConfigured()
        performAuthenticated(
            path = "/rest/v1/published_decks",
            queryParams = mapOf("deck_id" to "eq.$deckId"),
            method = "DELETE",
        )
        onDeckUnpublishedLocally?.invoke(deckId)
    }

    override suspend fun rateDeck(catalogDeckId: String, stars: Int) {
        requireConfigured()
        val clamped = stars.coerceIn(1, 5)
        val payload = supabaseJson.encodeToString(
            RateDeckBody.serializer(),
            RateDeckBody(deckId = catalogDeckId, ownerKey = ownerKey, stars = clamped),
        )
        performAuthenticated(
            path = "/rest/v1/deck_ratings",
            queryParams = mapOf("on_conflict" to "deck_id,owner_id"),
            method = "POST",
            body = payload,
            prefer = "resolution=merge-duplicates,return=minimal",
        )
    }

    override suspend fun ratingSummary(catalogDeckId: String): DeckRating {
        requireConfigured()
        val token = optionalAccessToken()
        val payload = supabaseJson.encodeToString(
            RatingSummaryParams.serializer(),
            RatingSummaryParams(deckId = catalogDeckId),
        )
        val req = buildRequest(
            path = "/rest/v1/rpc/deck_rating_summary",
            method = "POST",
            body = payload,
            accessToken = token,
        )
        val body = execute(req)
        val rows = runCatching {
            supabaseJson.decodeFromString(ListSerializer(RatingSummaryRow.serializer()), body)
        }.getOrElse { throw SocialException.InvalidResponse(it.message ?: "Malformed rating summary") }
        val row = rows.firstOrNull() ?: throw SocialException.InvalidResponse("Empty rating summary")
        return DeckRating(
            deckId = catalogDeckId,
            average = row.average,
            count = row.count,
            yourStars = row.yourStars,
        )
    }

    override suspend fun comments(catalogDeckId: String): List<DeckComment> {
        requireConfigured()
        val token = optionalAccessToken()
        val req = buildRequest(
            path = "/rest/v1/deck_comments",
            queryParams = mapOf(
                "deck_id" to "eq.$catalogDeckId",
                "select" to "id,deck_id,owner_id,author_name,text,created_at",
                "order" to "created_at.desc",
            ),
            method = "GET",
            accessToken = token,
        )
        val body = execute(req)
        val rows = decodeComments(body)
        val currentUserId = token?.let(::extractSubFromJwt)
        return rows.map { it.toDomain(currentUserId) }
    }

    override suspend fun addComment(catalogDeckId: String, text: String): DeckComment {
        requireConfigured()
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 2_000) {
            throw SocialException.InvalidResponse("Comment must be between 1 and 2,000 characters.")
        }
        val payload = supabaseJson.encodeToString(
            AddCommentBody.serializer(),
            AddCommentBody(deckId = catalogDeckId, text = trimmed),
        )
        val body = performAuthenticated(
            path = "/rest/v1/deck_comments",
            method = "POST",
            body = payload,
            prefer = "return=representation",
        )
        val row = decodeComments(body).firstOrNull()
            ?: throw SocialException.InvalidResponse("Empty comment response")
        return row.toDomain(row.ownerId)
    }

    override suspend fun deleteComment(commentId: String) {
        requireConfigured()
        performAuthenticated(
            path = "/rest/v1/deck_comments",
            queryParams = mapOf("id" to "eq.$commentId"),
            method = "DELETE",
        )
    }

    override suspend fun recordStudyActivity(dayEpochMillis: Long, reviewCount: Int) {
        requireConfigured()
        if (reviewCount <= 0) return
        val localDate = Instant.ofEpochMilli(dayEpochMillis).atZone(zoneIdProvider()).toLocalDate()
        val body = supabaseJson.encodeToString(
            RecordActivityParams.serializer(),
            RecordActivityParams(
                activityDate = localDate.toString(),
                reviewsCount = reviewCount.coerceAtMost(10_000),
            ),
        )
        performAuthenticated(
            path = "/rest/v1/rpc/record_study_activity",
            method = "POST",
            body = body,
        )
    }

    override suspend fun leaderboard(): List<LeaderboardEntry> {
        requireConfigured()
        val token = optionalAccessToken()
        val req = buildRequest(
            path = "/rest/v1/rpc/streak_leaderboard",
            method = "POST",
            body = "{}",
            accessToken = token,
        )
        val body = execute(req)
        val rows = runCatching {
            supabaseJson.decodeFromString(ListSerializer(LeaderboardRow.serializer()), body)
        }.getOrElse { throw SocialException.InvalidResponse(it.message ?: "Malformed leaderboard") }
        val currentUserId = token?.let(::extractSubFromJwt)?.lowercase()
        return rows.map { row ->
            LeaderboardEntry(
                id = row.userId,
                displayName = row.displayName,
                avatarEmoji = row.avatarEmoji ?: "🎓",
                streakDays = row.streakDays,
                isYou = row.userId.lowercase() == currentUserId,
                isSample = false,
            )
        }
    }

    private fun requireConfigured() {
        if (!config.isConfigured) throw SocialException.NotConfigured()
    }

    private suspend fun optionalAccessToken(): String? = try {
        tokenProvider.validAccessToken(forceRefresh = false)
    } catch (_: SocialException.NotSignedIn) {
        null
    }

    private suspend fun performAuthenticated(
        path: String,
        queryParams: Map<String, String> = emptyMap(),
        method: String,
        body: String? = null,
        prefer: String? = null,
    ): String {
        val token = tokenProvider.validAccessToken(forceRefresh = false)
        return try {
            execute(buildRequest(path, queryParams, method, body, prefer, token))
        } catch (e: SocialException.Http) {
            if (e.statusCode != 401) throw e
            val refreshed = tokenProvider.validAccessToken(forceRefresh = true)
            execute(buildRequest(path, queryParams, method, body, prefer, refreshed))
        }
    }

    private fun buildRequest(
        path: String,
        queryParams: Map<String, String> = emptyMap(),
        method: String,
        body: String? = null,
        prefer: String? = null,
        accessToken: String? = null,
    ): Request {
        val base = config.baseUrl ?: throw SocialException.NotConfigured()
        val anonKey = config.anonKey ?: throw SocialException.NotConfigured()
        val urlBuilder = (base + path).toHttpUrlOrNull()?.newBuilder()
            ?: throw SocialException.InvalidResponse("Invalid URL")
        for ((k, v) in queryParams) {
            urlBuilder.addQueryParameter(k, v)
        }
        val builder = Request.Builder()
            .url(urlBuilder.build())
            .header("apikey", anonKey)
            .header("Authorization", "Bearer ${accessToken ?: anonKey}")
            .header("Content-Type", "application/json")
        if (prefer != null) {
            builder.header("Prefer", prefer)
        }
        val requestBody = body?.toRequestBody(jsonMediaType)
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post(requestBody ?: "{}".toRequestBody(jsonMediaType))
            "DELETE" -> if (requestBody != null) builder.delete(requestBody) else builder.delete()
            else -> builder.method(method, requestBody)
        }
        return builder.build()
    }

    private suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (response.code !in 200..299) {
                throw SocialException.Http(response.code, responseBody.take(200).ifEmpty { null })
            }
            responseBody
        }
    }

    private fun decodeComments(body: String): List<RemoteCommentRow> =
        runCatching { supabaseJson.decodeFromString(ListSerializer(RemoteCommentRow.serializer()), body) }
            .getOrElse { throw SocialException.InvalidResponse(it.message ?: "Malformed comments") }

    private fun mergeCatalog(
        bundled: List<PublishedDeck>,
        remote: List<PublishedDeck>,
    ): List<PublishedDeck> {
        val latestRemote = remote.associateBy { it.id }
        val seen = HashSet<String>()
        val result = ArrayList<PublishedDeck>(bundled.size + remote.size)
        for (deck in bundled) {
            if (seen.add(deck.id)) {
                result += latestRemote[deck.id] ?: deck
            }
        }
        for (deck in remote) {
            if (seen.add(deck.id)) {
                result += latestRemote[deck.id] ?: deck
            }
        }
        return result
    }

    private fun extractSubFromJwt(jwt: String): String? {
        val parts = jwt.split('.')
        if (parts.size != 3) return null
        return runCatching {
            val decoded = String(Base64.getUrlDecoder().decode(parts[1]), Charsets.UTF_8)
            val obj = supabaseJson.decodeFromString(JsonObject.serializer(), decoded)
            obj["sub"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
    }

    @Serializable
    private data class RemoteCatalogRow(
        @SerialName("deck_id") val deckId: String,
        val title: String,
        val category: String,
        val symbol: String,
        @SerialName("tint_hex") val tintHex: Long,
        val summary: String? = null,
        @SerialName("card_count") val cardCount: Int,
        @SerialName("author_name") val authorName: String? = null,
        @SerialName("share_code") val shareCode: String? = null,
        val payload: SharedDeckPayload,
        @SerialName("published_at") val publishedAt: String? = null,
    )

    @Serializable
    private data class PublishDeckBody(
        @SerialName("deck_id") val deckId: String,
        val title: String,
        val category: String,
        val symbol: String,
        @SerialName("tint_hex") val tintHex: Long,
        val summary: String? = null,
        @SerialName("card_count") val cardCount: Int,
        @SerialName("author_name") val authorName: String,
        @SerialName("share_code") val shareCode: String? = null,
        val payload: SharedDeckPayload,
        @SerialName("published_at") val publishedAt: String,
    )

    @Serializable
    private data class RateDeckBody(
        @SerialName("deck_id") val deckId: String,
        @SerialName("owner_key") val ownerKey: String,
        val stars: Int,
    )

    @Serializable
    private data class RatingSummaryParams(
        @SerialName("p_deck_id") val deckId: String,
    )

    @Serializable
    private data class RatingSummaryRow(
        val average: Double,
        val count: Int,
        @SerialName("your_stars") val yourStars: Int? = null,
    )

    @Serializable
    private data class RemoteCommentRow(
        val id: String,
        @SerialName("deck_id") val deckId: String,
        @SerialName("owner_id") val ownerId: String,
        @SerialName("author_name") val authorName: String,
        val text: String,
        @SerialName("created_at") val createdAt: String,
    ) {
        fun toDomain(currentUserId: String?): DeckComment = DeckComment(
            id = id,
            deckId = deckId,
            authorName = authorName,
            text = text,
            createdAtMillis = runCatching { Instant.parse(createdAt).toEpochMilli() }.getOrDefault(0L),
            isMine = currentUserId != null && ownerId.equals(currentUserId, ignoreCase = true),
        )
    }

    @Serializable
    private data class AddCommentBody(
        @SerialName("deck_id") val deckId: String,
        val text: String,
    )

    @Serializable
    private data class RecordActivityParams(
        @SerialName("p_activity_date") val activityDate: String,
        @SerialName("p_reviews_count") val reviewsCount: Int,
    )

    @Serializable
    private data class LeaderboardRow(
        @SerialName("user_id") val userId: String,
        @SerialName("display_name") val displayName: String,
        @SerialName("avatar_emoji") val avatarEmoji: String? = null,
        @SerialName("streak_days") val streakDays: Int,
    )
}

// MARK: - Local & Supabase Sharing

class LocalSharingRepository(
    private val db: RecallDatabase,
    private val deckRepository: RoomDeckRepository,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : SharingRepository {
    override val isRemoteCodeSharingConfigured: Boolean = false

    override suspend fun exportDeck(deckId: String): SharedDeckPayload {
        val deck = db.deckDao().getDeck(deckId)?.toDomain()
            ?: throw IllegalArgumentException("Deck not found: $deckId")
        val cards = db.cardDao().getCardsWithStatesByDeck(deckId).map { it.toDomain() }
        val authorName = db.userProfileDao().getSignedInProfile()?.displayName
        return LocalSocialRepository.buildSharedPayload(
            deck = deck,
            cardsWithStates = cards,
            authorName = authorName,
            exportedAtMillis = nowProvider(),
        )
    }

    override suspend fun importDeck(payload: SharedDeckPayload, sourceLibraryId: String?): Deck =
        deckRepository.installPayload(payload, sourceLibraryId = sourceLibraryId)

    override suspend fun publishShareCode(deckId: String): ShareCode {
        throw SharingException.NotConfigured()
    }

    override suspend fun fetchByShareCode(code: ShareCode): SharedDeckPayload {
        throw SharingException.NotConfigured()
    }
}

class SupabaseSharingRepository(
    private val config: SupabaseConfig,
    private val localExporter: suspend (deckId: String) -> SharedDeckPayload,
    private val localImporter: suspend (payload: SharedDeckPayload, sourceLibraryId: String?) -> Deck,
    private val tokenProvider: AccessTokenProvider? = null,
    private val onShareCodePersisted: (suspend (deckId: String, code: ShareCode) -> Unit)? = null,
    private val codeGenerator: () -> ShareCode = { ShareCode.generate() },
    private val client: OkHttpClient = defaultSupabaseHttpClient(),
) : SharingRepository {

    override val isRemoteCodeSharingConfigured: Boolean
        get() = config.isConfigured

    override suspend fun exportDeck(deckId: String): SharedDeckPayload = localExporter(deckId)

    override suspend fun importDeck(payload: SharedDeckPayload, sourceLibraryId: String?): Deck =
        localImporter(payload, sourceLibraryId)

    override suspend fun publishShareCode(deckId: String): ShareCode {
        if (!config.isConfigured) throw SharingException.NotConfigured()
        val provider = tokenProvider ?: throw SharingException.AuthenticationRequired()
        val payload = localExporter(deckId)
        var lastError: Throwable = SharingException.InvalidResponse()
        repeat(3) {
            val code = codeGenerator()
            try {
                insertSharedDeck(payload, code, provider)
                onShareCodePersisted?.invoke(deckId, code)
                return code
            } catch (e: SharingException.Http) {
                if (e.statusCode == 409) {
                    lastError = e
                } else {
                    throw e
                }
            }
        }
        throw lastError
    }

    override suspend fun fetchByShareCode(code: ShareCode): SharedDeckPayload {
        if (!config.isConfigured) throw SharingException.NotConfigured()
        val body = supabaseJson.encodeToString(FetchCodeParams.serializer(), FetchCodeParams(code.rawValue))
        val req = buildRequest(path = "/rest/v1/rpc/fetch_shared_deck", method = "POST", body = body)
        val responseBody = execute(req).trim()
        if (responseBody.isEmpty() || responseBody == "null") {
            throw SharingException.CodeNotFound()
        }
        val payload = runCatching {
            supabaseJson.decodeFromString(SharedDeckPayload.serializer(), responseBody)
        }.getOrElse { throw SharingException.InvalidResponse(it.message ?: "Malformed shared deck") }

        val unsupported = payload.unsupportedFormatVersion
        if (unsupported != null) {
            throw SharingException.UnsupportedFormat(unsupported)
        }
        return payload
    }

    private suspend fun insertSharedDeck(
        payload: SharedDeckPayload,
        code: ShareCode,
        provider: AccessTokenProvider,
    ) {
        val body = supabaseJson.encodeToString(
            InsertSharedDeckRow.serializer(),
            InsertSharedDeckRow(
                code = code.rawValue,
                title = payload.name,
                cardCount = payload.cards.size,
                payload = payload,
            ),
        )
        val token = try {
            provider.validAccessToken(forceRefresh = false)
        } catch (_: SocialException.NotSignedIn) {
            throw SharingException.AuthenticationRequired()
        }
        try {
            execute(buildRequest("/rest/v1/shared_decks", "POST", body, prefer = "return=minimal", accessToken = token))
        } catch (e: SharingException.Http) {
            if (e.statusCode != 401) throw e
            val refreshed = try {
                provider.validAccessToken(forceRefresh = true)
            } catch (_: SocialException.NotSignedIn) {
                throw SharingException.AuthenticationRequired()
            }
            execute(
                buildRequest("/rest/v1/shared_decks", "POST", body, prefer = "return=minimal", accessToken = refreshed),
            )
        }
    }

    private fun buildRequest(
        path: String,
        method: String,
        body: String,
        prefer: String? = null,
        accessToken: String? = null,
    ): Request {
        val base = config.baseUrl ?: throw SharingException.NotConfigured()
        val anonKey = config.anonKey ?: throw SharingException.NotConfigured()
        val url = (base + path).toHttpUrlOrNull() ?: throw SharingException.InvalidResponse("Invalid URL")
        val builder = Request.Builder()
            .url(url)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer ${accessToken ?: anonKey}")
            .header("Content-Type", "application/json")
        if (prefer != null) builder.header("Prefer", prefer)
        builder.method(method, body.toRequestBody(jsonMediaType))
        return builder.build()
    }

    private suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (response.code !in 200..299) {
                throw SharingException.Http(response.code, responseBody.take(200).ifEmpty { null })
            }
            responseBody
        }
    }

    @Serializable
    private data class FetchCodeParams(@SerialName("p_code") val code: String)

    @Serializable
    private data class InsertSharedDeckRow(
        val code: String,
        val title: String,
        @SerialName("card_count") val cardCount: Int,
        val payload: SharedDeckPayload,
    )
}

// MARK: - Composite (Automatic Remote -> Local Fallback)

class CompositeSocialRepository(
    private val config: SupabaseConfig,
    private val local: LocalSocialRepository,
    private val remote: SupabaseSocialRepository?,
) : SocialRepository {
    private val active: SocialRepository
        get() = if (config.isConfigured && remote != null) remote else local

    override val isRemote: Boolean
        get() = active.isRemote

    override suspend fun catalog(): List<PublishedDeck> = active.catalog()
    override suspend fun searchCatalog(query: String): List<PublishedDeck> = active.searchCatalog(query)
    override suspend fun publishDeck(deckId: String, category: String, summary: String?): PublishedDeck =
        active.publishDeck(deckId, category, summary)
    override suspend fun unpublishDeck(deckId: String) = active.unpublishDeck(deckId)
    override suspend fun rateDeck(catalogDeckId: String, stars: Int) = active.rateDeck(catalogDeckId, stars)
    override suspend fun ratingSummary(catalogDeckId: String): DeckRating = active.ratingSummary(catalogDeckId)
    override suspend fun comments(catalogDeckId: String): List<DeckComment> = active.comments(catalogDeckId)
    override suspend fun addComment(catalogDeckId: String, text: String): DeckComment =
        active.addComment(catalogDeckId, text)
    override suspend fun deleteComment(commentId: String) = active.deleteComment(commentId)
    override suspend fun recordStudyActivity(dayEpochMillis: Long, reviewCount: Int) =
        active.recordStudyActivity(dayEpochMillis, reviewCount)
    override suspend fun leaderboard(): List<LeaderboardEntry> = active.leaderboard()
}

class CompositeAuthRepository(
    private val config: SupabaseConfig,
    private val local: LocalAuthRepository,
    private val remote: SupabaseAuthRepository?,
) : AuthRepository {
    private val active: AuthRepository
        get() = if (config.isConfigured && remote != null) remote else local

    override val isRemote: Boolean
        get() = active.isRemote

    override fun observeCurrentUser(): Flow<UserProfile?> = active.observeCurrentUser()
    override suspend fun currentUser(): UserProfile? = active.currentUser()
    override suspend fun signIn(email: String, password: String): UserProfile = active.signIn(email, password)
    override suspend fun signUp(email: String, password: String): UserProfile = active.signUp(email, password)
    override suspend fun signOut() = active.signOut()
    override suspend fun deleteAccount() = active.deleteAccount()
    override suspend fun updateProfile(update: ProfileUpdate): UserProfile = active.updateProfile(update)
}

class CompositeSharingRepository(
    private val config: SupabaseConfig,
    private val local: LocalSharingRepository,
    private val remote: SupabaseSharingRepository?,
) : SharingRepository {
    private val active: SharingRepository
        get() = if (config.isConfigured && remote != null) remote else local

    override val isRemoteCodeSharingConfigured: Boolean
        get() = active.isRemoteCodeSharingConfigured

    override suspend fun exportDeck(deckId: String): SharedDeckPayload = active.exportDeck(deckId)
    override suspend fun importDeck(payload: SharedDeckPayload, sourceLibraryId: String?): Deck =
        active.importDeck(payload, sourceLibraryId)
    override suspend fun publishShareCode(deckId: String): ShareCode = active.publishShareCode(deckId)
    override suspend fun fetchByShareCode(code: ShareCode): SharedDeckPayload = active.fetchByShareCode(code)
}
