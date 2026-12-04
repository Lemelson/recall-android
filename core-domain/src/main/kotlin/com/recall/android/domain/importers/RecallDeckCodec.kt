package com.recall.android.domain.importers

import com.recall.android.domain.model.SharedDeckPayload
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

sealed class RecallDeckCodecException(message: String) : Exception(message) {
    class UnsupportedVersion(val version: Int) : RecallDeckCodecException(
        "This deck was exported by a newer version of Recall (format $version). Update the app to import it.",
    )

    class Corrupted(val detail: String) : RecallDeckCodecException(
        "The file doesn't look like a Recall deck ($detail).",
    )
}

/**
 * JSON codec for `.recalldeck` files, wire-compatible with iOS `RecallDeckFile`.
 */
object RecallDeckCodec {
    const val FILE_EXTENSION = "recalldeck"

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val unsafeFileNameChars = setOf('/', '\\', ':', '?', '%', '*', '|', '"', '<', '>')

    fun encodeToString(deck: SharedDeckPayload): String =
        json.encodeToString(SharedDeckPayload.serializer(), deck)

    fun encodeToBytes(deck: SharedDeckPayload): ByteArray =
        encodeToString(deck).encodeToByteArray()

    @Throws(RecallDeckCodecException::class)
    fun decodeFromString(rawJson: String): SharedDeckPayload {
        val deck = try {
            json.decodeFromString(SharedDeckPayload.serializer(), rawJson)
        } catch (e: Exception) {
            throw RecallDeckCodecException.Corrupted(e.message ?: e::class.simpleName.orEmpty())
        }
        val unsupported = deck.unsupportedFormatVersion
        if (unsupported != null) {
            throw RecallDeckCodecException.UnsupportedVersion(unsupported)
        }
        return deck
    }

    @Throws(RecallDeckCodecException::class)
    fun decodeFromBytes(bytes: ByteArray): SharedDeckPayload =
        decodeFromString(bytes.decodeToString())

    /** Filesystem-safe export filename with `.recalldeck` extension. */
    fun fileName(deck: SharedDeckPayload): String {
        val base = deck.name
            .filterNot { it in unsafeFileNameChars }
            .trim()
        return "${base.ifEmpty { "Deck" }}.$FILE_EXTENSION"
    }
}
