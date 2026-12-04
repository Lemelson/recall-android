package com.recall.android.domain.ai

import com.recall.android.domain.model.FieldDefinition
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.util.UUID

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
        val DEFAULT_BASIC_FIELDS = listOf(
            FieldDefinition(key = "front", displayName = "Front", isRequired = true),
            FieldDefinition(key = "back", displayName = "Back", isRequired = true),
        )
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

    companion object {
        fun basic(front: String, back: String, id: String = UUID.randomUUID().toString()) =
            AIGeneratedCard(id = id, fields = mapOf("front" to front, "back" to back))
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

/**
 * Prompt construction and strict JSON response validation matching iOS `AIPrompts`.
 */
object AIPrompts {
    private val json = Json { ignoreUnknownKeys = true }
    private val htmlTagRegex = Regex("""</?[A-Za-z][^>]*>""")
    private val serbianTravelFieldKeys = setOf(
        "cueRU", "cueEN", "serbianCyrillic", "serbianLatin", "pronunciation", "usage",
    )

    @Serializable
    private data class CardsPayload(val cards: List<Row>) {
        @Serializable
        data class Row(
            val fields: Map<String, String>? = null,
            val front: String? = null,
            val back: String? = null,
        )
    }

    fun systemPrompt(fields: List<FieldDefinition>): String {
        val fieldLines = fields.joinToString("\n") { field ->
            val required = if (field.isRequired) "required" else "optional"
            val hint = field.placeholder?.let { "; expected content: $it" }.orEmpty()
            "- ${field.key}: ${field.displayName} ($required$hint)"
        }
        val shape = fields.joinToString(",") { "\"${it.key}\":\"...\"" }
        val serbianRules = if (isSerbianTravel(fields)) {
            """

            Serbian travel-card requirements:
            - Fill all six fields: Russian meaning, English meaning, accurate Serbian Cyrillic, matching Serbian Latinica, pronunciation, and practical usage/context.
            - Write usage/context in Russian, the primary learner language; use English only in cueEN.
            - Pronunciation is a phonetic reading of the Serbian sounds in Russian Cyrillic. Never translate the meaning into Russian. Mark every stressed word with the Unicode combining acute accent U+0301. Do not merely copy the unmarked Serbian Cyrillic field.
            - Cyrillic and Latinica must express exactly the same Serbian phrase.
            """.trimIndent()
        } else {
            ""
        }

        return buildString {
            appendLine("You are an expert flashcard author for a spaced-repetition app. Write atomic, unambiguous cards.")
            appendLine()
            appendLine("Destination fields:")
            appendLine(fieldLines)
            appendLine()
            appendLine("Rules:")
            appendLine("- Fill every required field. Fill optional fields whenever the requested information exists.")
            appendLine("- Never produce two cards that test the same thing.")
            appendLine("- For language learning, preserve correct native spelling and diacritics. If separate Cyrillic and Latin fields exist, write the same Serbian phrase accurately in both scripts. A pronunciation field is a short learner-friendly reading hint, not a translation.")
            appendLine("- Keep usage notes short and practical.")
            appendLine("- Safe inline Markdown is allowed inside string values only: **bold**, _italic_, and ***bold italic***. Use it sparingly to emphasize the most useful fragments.")
            appendLine("- No outer Markdown fences and no HTML.")
            if (serbianRules.isNotEmpty()) {
                appendLine(serbianRules)
            }
            append("- Respond with ONLY valid minified JSON, no surrounding prose, exactly in this shape:\n  {\"cards\":[{\"fields\":{$shape}}]}")
        }
    }

    fun userPrompt(request: AICardGenerationRequest): String {
        val lines = mutableListOf<String>()
        when (val mode = request.mode) {
            is AICardGenerationMode.Prompt -> {
                lines += "Create up to ${request.clampedDesiredCount} flashcards."
                lines += "Request: ${mode.instruction}"
            }
            is AICardGenerationMode.SourceText -> {
                lines += "Convert the following notes/text into up to ${request.clampedDesiredCount} flashcards."
                lines += "Extract the key facts; do not copy the text verbatim."
                lines += "---\n${mode.text}\n---"
            }
        }
        if (request.existingPrompts.isNotEmpty()) {
            lines += "Avoid duplicating these existing prompts: ${request.existingPrompts.take(40).joinToString(" | ")}"
        }
        return lines.joinToString("\n")
    }

    @Throws(AIException::class)
    fun parseCards(
        content: String,
        fields: List<FieldDefinition> = AICardGenerationRequest.DEFAULT_BASIC_FIELDS,
        allowsOuterFences: Boolean = false,
    ): List<AIGeneratedCard> {
        val trimmed = content.trim()
        if (!allowsOuterFences && trimmed.startsWith("```")) {
            throw AIException.Decoding("Outer Markdown fences are not allowed.")
        }
        val rawJson = if (allowsOuterFences) stripFences(trimmed) else trimmed
        val payload = try {
            json.decodeFromString(CardsPayload.serializer(), rawJson)
        } catch (e: Exception) {
            throw AIException.Decoding(e.message ?: e::class.simpleName.orEmpty())
        }

        if (payload.cards.isEmpty()) throw AIException.Empty()

        val knownKeys = fields.map { it.key }.toSet()
        val requiredKeys = fields.filter { it.isRequired }.map { it.key }
        val result = ArrayList<AIGeneratedCard>(payload.cards.size)

        payload.cards.forEachIndexed { offset, row ->
            val cardNumber = offset + 1
            val source = LinkedHashMap<String, String>()
            row.fields?.let { source.putAll(it) }
            if (source.isEmpty() && fields.size >= 2 && row.front != null && row.back != null) {
                source[fields[0].key] = row.front
                source[fields[1].key] = row.back
            }

            val cleaned = LinkedHashMap<String, String>()
            for ((k, v) in source) {
                if (k !in knownKeys) continue
                val trimmedVal = v.trim()
                if (trimmedVal.isNotEmpty()) cleaned[k] = trimmedVal
            }

            val missing = requiredKeys.firstOrNull { cleaned[it].isNullOrEmpty() }
            if (missing != null) {
                throw AIException.InvalidCard(cardNumber, "missing required field \"$missing\"")
            }

            val htmlField = cleaned.entries.firstOrNull { htmlTagRegex.containsMatchIn(it.value) }?.key
            if (htmlField != null) {
                throw AIException.InvalidCard(cardNumber, "HTML is not allowed in field \"$htmlField\"")
            }

            if (isSerbianTravel(fields)) {
                validateSerbianTravel(cleaned, cardNumber)
            }

            result += AIGeneratedCard(fields = cleaned)
        }
        return result
    }

    fun stripFences(text: String): String {
        var result = text.trim()
        if (result.startsWith("```")) {
            val firstNewline = result.indexOf('\n')
            if (firstNewline >= 0) {
                result = result.substring(firstNewline + 1)
            }
            val closingFence = result.lastIndexOf("```")
            if (closingFence >= 0) {
                result = result.substring(0, closingFence)
            }
        }
        return result.trim()
    }

    private fun isSerbianTravel(fields: List<FieldDefinition>): Boolean =
        fields.map { it.key }.toSet() == serbianTravelFieldKeys

    private fun validateSerbianTravel(values: Map<String, String>, cardNumber: Int) {
        val pronunciation = values["pronunciation"].orEmpty()
        val hasCyrillic = pronunciation.codePoints().anyMatch { it in 0x0400..0x052F }
        if (!hasCyrillic) {
            throw AIException.InvalidCard(
                cardNumber,
                "pronunciation must be a learner-friendly Russian Cyrillic reading hint",
            )
        }
        val hasCombiningAcute = pronunciation.codePoints().anyMatch { it == 0x0301 }
        if (!hasCombiningAcute) {
            throw AIException.InvalidCard(
                cardNumber,
                "pronunciation must include a marked stress using the combining acute accent",
            )
        }
        val russianCue = values["cueRU"].orEmpty()
        val serbianCyrillic = values["serbianCyrillic"].orEmpty()
        if (comparableText(pronunciation) == comparableText(russianCue) &&
            comparableText(serbianCyrillic) != comparableText(russianCue)
        ) {
            throw AIException.InvalidCard(
                cardNumber,
                "pronunciation must represent Serbian sounds, not repeat the Russian translation",
            )
        }
    }

    private fun comparableText(value: String): String {
        val nfd = Normalizer.normalize(value, Normalizer.Form.NFD)
        val sb = StringBuilder(nfd.length)
        var i = 0
        while (i < nfd.length) {
            val cp = nfd.codePointAt(i)
            if (cp != 0x0301 && Character.isLetterOrDigit(cp)) {
                sb.appendCodePoint(cp)
            }
            i += Character.charCount(cp)
        }
        return sb.toString().lowercase()
    }
}
