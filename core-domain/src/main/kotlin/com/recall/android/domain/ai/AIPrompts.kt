package com.recall.android.domain.ai

import com.recall.android.domain.model.CardContent
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.FieldDefinition
import com.recall.android.domain.model.NoteTypeBlueprint
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer

/**
 * Prompt construction, AI card-edit prompts, and strict JSON response validation
 * for rich bilingual Basic cards, Serbian Travel cards, and custom templates.
 */
object AIPrompts {
    private val json = Json { ignoreUnknownKeys = true }
    private val htmlTagRegex = Regex("""</?[A-Za-z][^>]*>""")
    private val requiredSerbianTravelFieldKeys = setOf(
        "cueRU", "cueEN", "serbianCyrillic", "serbianLatin", "pronunciation", "usage",
    )
    private val richBasicFieldKeys = setOf("exampleFront", "exampleBack", "explanation")

    @Serializable
    private data class CardsPayload(val cards: List<Row>) {
        @Serializable
        data class Row(
            val fields: Map<String, String>? = null,
            val front: String? = null,
            val back: String? = null,
        )
    }

    @Serializable
    private data class SingleCardEditPayload(
        val fields: Map<String, String>? = null,
        val cards: List<CardsPayload.Row>? = null,
    )

    fun systemPrompt(fields: List<FieldDefinition>): String {
        val fieldLines = fields.joinToString("\n") { field ->
            val required = if (field.isRequired) "required" else "optional"
            val hint = field.placeholder?.let { "; expected content: $it" }.orEmpty()
            "- ${field.key}: ${field.displayName} ($required$hint)"
        }
        val shape = fields.joinToString(",") { "\"${it.key}\":\"...\"" }
        val keySet = fields.map { it.key }.toSet()

        val serbianRules = if (isSerbianTravel(fields)) {
            """

            Serbian travel-card requirements:
            - Fill ALL fields for rich bilingual learning: cueRU (Russian meaning), cueEN (English meaning), serbianCyrillic (accurate Serbian Cyrillic), serbianLatin (matching Serbian Latinica), pronunciation (phonetic reading), usage (detailed practical Russian note), exampleSR (natural spoken Serbian/Belgrade example sentence in Latinica using the exact target phrase), and exampleRU (accurate Russian translation of that exact exampleSR sentence).
            - Ensure exampleSR and exampleRU are a strict 1:1 translation pair so learners see the word + example on one side and flip to its exact translation + pronunciation + nuance on the other.
            - Write usage/context in Russian, the primary learner language (include register/formal vs informal, grammar/gender nuances, or real-life Belgrade tips); use English only in cueEN.
            - Pronunciation is a phonetic reading of the Serbian sounds in Russian Cyrillic. Never translate the meaning into Russian. Mark every stressed word with the Unicode combining acute accent U+0301. Do not merely copy the unmarked Serbian Cyrillic field.
            - Cyrillic and Latinica must express exactly the same Serbian phrase.
            """.trimIndent()
        } else {
            ""
        }

        val richBasicRules = if (!isSerbianTravel(fields) && richBasicFieldKeys.any { it in keySet }) {
            """

            Rich bilingual card requirements:
            - Always populate exampleFront with a natural, realistic example sentence using the front term/concept in context.
            - Always populate exampleBack with an accurate translation (or matching answer-side equivalent) of that exact exampleFront sentence.
            - Populate explanation with clear, concise notes covering grammar, register, nuance, common pitfalls, or memory hooks.
            """.trimIndent()
        } else {
            ""
        }

        return buildString {
            appendLine("You are an expert flashcard author for a spaced-repetition app. Write atomic, rich, unambiguous cards.")
            appendLine()
            appendLine("Destination fields:")
            appendLine(fieldLines)
            appendLine()
            appendLine("Rules:")
            appendLine("- Fill every required field and fill all optional example/explanation fields to make every card genuinely useful.")
            appendLine("- Never produce two cards that test the same thing.")
            appendLine("- For language learning, preserve correct native spelling and diacritics. If separate Cyrillic and Latin fields exist, write the same Serbian phrase accurately in both scripts. A pronunciation field is a short learner-friendly reading hint, not a translation.")
            appendLine("- Safe inline Markdown is allowed inside string values only: **bold**, _italic_, and ***bold italic***. Use it sparingly to emphasize key words or phrases.")
            appendLine("- No outer Markdown fences and no HTML.")
            if (richBasicRules.isNotEmpty()) {
                appendLine(richBasicRules)
            }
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

    /**
     * System prompt for AI-powered editing of a single existing card.
     */
    fun cardEditSystemPrompt(blueprint: NoteTypeBlueprint): String {
        val fields = blueprint.fields
        val fieldLines = fields.joinToString("\n") { field ->
            val required = if (field.isRequired) "required" else "optional"
            val hint = field.placeholder?.let { "; expected content: $it" }.orEmpty()
            "- ${field.key}: ${field.displayName} ($required$hint)"
        }
        val shape = fields.joinToString(",") { "\"${it.key}\":\"...\"" }
        val serbianRules = if (isSerbianTravel(fields)) {
            """

            Serbian travel-card requirements:
            - Keep cueRU, cueEN, serbianCyrillic, serbianLatin, pronunciation, and usage consistent with any requested changes.
            - Keep exampleSR (natural Serbian Latinica) and exampleRU (matching Russian translation) tightly aligned.
            - Pronunciation must remain a Russian Cyrillic phonetic reading with Unicode combining acute accent U+0301 on every stressed word.
            """.trimIndent()
        } else {
            ""
        }

        return buildString {
            appendLine("You are an expert flashcard editor for a spaced-repetition app.")
            appendLine("You will receive an existing flashcard (JSON fields) and an edit instruction from the user.")
            appendLine()
            appendLine("Template: ${blueprint.name} (${blueprint.id.rawValue})")
            appendLine("Fields:")
            appendLine(fieldLines)
            appendLine()
            appendLine("Rules:")
            appendLine("- Apply the user's edit instruction faithfully while preserving existing fields that were not asked to change.")
            appendLine("- Keep every required field non-empty and accurate.")
            appendLine("- Safe inline Markdown (**bold**, _italic_, ***bold italic***) is allowed inside values. No HTML.")
            appendLine("- No outer Markdown fences and no surrounding prose.")
            if (serbianRules.isNotEmpty()) {
                appendLine(serbianRules)
            }
            append("- Respond with ONLY valid minified JSON in this exact shape:\n  {\"fields\":{$shape}}")
        }
    }

    /**
     * User prompt containing the existing card's current fields and the user's edit instruction.
     */
    fun buildCardEditPrompt(
        existingFields: CardFieldValues,
        blueprint: NoteTypeBlueprint,
        instruction: String,
    ): String {
        val currentJson = buildJsonObject {
            for (field in blueprint.fields) {
                val text = existingFields[field.key]?.text?.trim().orEmpty()
                put(field.key, JsonPrimitive(text))
            }
        }
        return buildString {
            appendLine("Existing card (${blueprint.name}):")
            appendLine(currentJson.toString())
            appendLine()
            append("Edit instruction: ${instruction.trim()}")
        }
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
        val rawJson = if (allowsOuterFences) extractJsonPayload(trimmed) else trimmed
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

            val cleaned = cleanAndValidateFields(
                source = source,
                knownKeys = knownKeys,
                requiredKeys = requiredKeys,
                fields = fields,
                cardNumber = cardNumber,
            )

            result += AIGeneratedCard(fields = cleaned)
        }
        return result
    }

    /**
     * Parses a single edited card JSON response (`{"fields":{...}}`, `{"cards":[{"fields":{...}}]}`, or flat object)
     * and preserves any existing non-text media references on unchanged field keys.
     */
    @Throws(AIException::class)
    fun parseEditedCard(
        content: String,
        blueprint: NoteTypeBlueprint,
        existingFields: CardFieldValues = emptyMap(),
        allowsOuterFences: Boolean = true,
    ): CardFieldValues {
        val trimmed = content.trim()
        if (!allowsOuterFences && trimmed.startsWith("```")) {
            throw AIException.Decoding("Outer Markdown fences are not allowed.")
        }
        val rawJson = if (allowsOuterFences) extractJsonPayload(trimmed) else trimmed

        val fieldsMap: Map<String, String> = try {
            val wrapped = runCatching {
                json.decodeFromString(SingleCardEditPayload.serializer(), rawJson)
            }.getOrNull()
            when {
                wrapped?.fields != null -> wrapped.fields
                !wrapped?.cards.isNullOrEmpty() && wrapped!!.cards!!.first().fields != null ->
                    wrapped.cards.first().fields!!
                else -> {
                    val element = json.parseToJsonElement(rawJson).jsonObject
                    val targetObj: JsonObject = element["fields"]?.jsonObject ?: element
                    targetObj.mapNotNull { (k, v) ->
                        v.jsonPrimitive.contentOrNull?.let { k to it }
                    }.toMap()
                }
            }
        } catch (e: Exception) {
            throw AIException.Decoding(e.message ?: e::class.simpleName.orEmpty())
        }

        if (fieldsMap.isEmpty()) throw AIException.Empty()

        val knownKeys = blueprint.fields.map { it.key }.toSet()
        val requiredKeys = blueprint.fields.filter { it.isRequired }.map { it.key }
        val cleaned = cleanAndValidateFields(
            source = fieldsMap,
            knownKeys = knownKeys,
            requiredKeys = requiredKeys,
            fields = blueprint.fields,
            cardNumber = 1,
        )

        val merged = LinkedHashMap<String, CardContent>()
        for (field in blueprint.fields) {
            val newText = cleaned[field.key]
            val prev = existingFields[field.key]
            if (newText != null) {
                merged[field.key] = prev?.copy(text = newText) ?: CardContent.text(newText)
            } else if (prev != null && (prev.imageReference != null || prev.audioReference != null || prev.drawingReference != null)) {
                merged[field.key] = prev.copy(text = "")
            }
        }
        return merged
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

    internal fun extractJsonPayload(text: String): String {
        val unfenced = stripFences(text)
        if (unfenced.startsWith("{") && unfenced.endsWith("}")) return unfenced
        val start = unfenced.indexOf('{')
        val end = unfenced.lastIndexOf('}')
        return if (start >= 0 && end > start) unfenced.substring(start, end + 1) else unfenced
    }

    internal fun isSerbianTravel(fields: List<FieldDefinition>): Boolean =
        fields.map { it.key }.toSet().containsAll(requiredSerbianTravelFieldKeys)

    private fun cleanAndValidateFields(
        source: Map<String, String>,
        knownKeys: Set<String>,
        requiredKeys: List<String>,
        fields: List<FieldDefinition>,
        cardNumber: Int,
    ): Map<String, String> {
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
        return cleaned
    }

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
