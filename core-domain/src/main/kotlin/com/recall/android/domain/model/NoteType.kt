package com.recall.android.domain.model

import kotlinx.serialization.Serializable

/**
 * Type-safe identifier for a card template (note type).
 */
@Serializable
@JvmInline
value class NoteTypeIdentifier(val rawValue: String) {
    companion object {
        val BASIC = NoteTypeIdentifier("basic")
        val LANGUAGE_TRIPLE = NoteTypeIdentifier("language.triple")
        val SERBIAN_TRAVEL = NoteTypeIdentifier("language.serbian.travel")
        val CLOZE = NoteTypeIdentifier("cloze")
    }
}

/**
 * Named field inside a card template (e.g., "Front side", "Сербская кириллица").
 */
@Serializable
data class FieldDefinition(
    val key: String,
    val displayName: String,
    val isRequired: Boolean = false,
    val placeholder: String? = null,
)

/**
 * Defines which fields appear on one side of a card and in what order.
 */
@Serializable
data class CardFace(
    val fieldKeys: List<String>,
    /**
     * Subset shown when this face is used as the question in a reverse review.
     * Pronunciation and usage notes can therefore stay on the answer without
     * leaking the answer when the same face becomes the prompt.
     */
    val promptFieldKeys: List<String>? = null,
    /**
     * Alternative fields accepted by typed-answer mode. Any one exact normalized
     * value is sufficient (e.g., Serbian Cyrillic OR Latinica).
     */
    val answerFieldKeys: List<String>? = null,
    /** Fields spoken by the pronunciation (TTS) button. */
    val speechFieldKeys: List<String> = emptyList(),
    /** BCP-47 language code used to select an on-device voice. */
    val speechLanguageCode: String? = null,
)

/**
 * Flexible card template defining fields, front/back faces, and reverse support.
 */
@Serializable
data class NoteTypeBlueprint(
    val id: NoteTypeIdentifier,
    val name: String,
    val fields: List<FieldDefinition>,
    val front: CardFace,
    val back: CardFace,
    val supportsReverse: Boolean,
) {
    fun field(key: String): FieldDefinition? = fields.firstOrNull { it.key == key }

    val primaryFieldKey: String
        get() = fields.firstOrNull()?.key ?: "front"

    companion object {
        /** Default front/back question-answer template with optional bilingual example and explanation fields. */
        val BASIC = NoteTypeBlueprint(
            id = NoteTypeIdentifier.BASIC,
            name = "Basic",
            fields = listOf(
                FieldDefinition(
                    key = "front",
                    displayName = "Front side",
                    isRequired = true,
                    placeholder = "Enter text here",
                ),
                FieldDefinition(
                    key = "back",
                    displayName = "Back side",
                    isRequired = true,
                    placeholder = "Enter text here",
                ),
                FieldDefinition(
                    key = "exampleFront",
                    displayName = "Example sentence",
                    isRequired = false,
                    placeholder = "Natural example sentence in context",
                ),
                FieldDefinition(
                    key = "exampleBack",
                    displayName = "Example translation",
                    isRequired = false,
                    placeholder = "Translation of the example sentence",
                ),
                FieldDefinition(
                    key = "explanation",
                    displayName = "Explanation / notes",
                    isRequired = false,
                    placeholder = "Grammar, usage nuance, or extra notes",
                ),
            ),
            front = CardFace(
                fieldKeys = listOf("front", "exampleFront"),
                promptFieldKeys = listOf("front", "exampleFront"),
                answerFieldKeys = listOf("front"),
            ),
            back = CardFace(
                fieldKeys = listOf("back", "exampleBack", "explanation"),
                promptFieldKeys = listOf("back", "exampleBack"),
                answerFieldKeys = listOf("back"),
            ),
            supportsReverse = true,
        )

        /** Language template with meaning on front and script + transliteration + pronunciation on back. */
        val LANGUAGE_TRIPLE = NoteTypeBlueprint(
            id = NoteTypeIdentifier.LANGUAGE_TRIPLE,
            name = "Language (script + transliteration + pronunciation)",
            fields = listOf(
                FieldDefinition(
                    key = "meaning",
                    displayName = "Meaning",
                    isRequired = true,
                    placeholder = "Значение",
                ),
                FieldDefinition(
                    key = "scriptA",
                    displayName = "Script",
                    isRequired = true,
                    placeholder = "Кириллица",
                ),
                FieldDefinition(
                    key = "scriptB",
                    displayName = "Transliteration",
                    placeholder = "Latinica",
                ),
                FieldDefinition(
                    key = "pronunciation",
                    displayName = "Pronunciation",
                    placeholder = "Произношение",
                ),
            ),
            front = CardFace(fieldKeys = listOf("meaning")),
            back = CardFace(fieldKeys = listOf("scriptA", "scriptB", "pronunciation")),
            supportsReverse = true,
        )

        /**
         * Purpose-built RU/EN -> Serbian travel template. The real Serbian scripts
         * are the answer; the reading hint and usage note are supporting material,
         * not accepted typed answers and not shown on a reverse prompt.
         */
        val SERBIAN_TRAVEL = NoteTypeBlueprint(
            id = NoteTypeIdentifier.SERBIAN_TRAVEL,
            name = "Serbian travel (RU + EN + pronunciation)",
            fields = listOf(
                FieldDefinition(
                    key = "cueRU",
                    displayName = "По-русски",
                    isRequired = true,
                    placeholder = "Что вы хотите сказать",
                ),
                FieldDefinition(
                    key = "cueEN",
                    displayName = "English",
                    isRequired = true,
                    placeholder = "English meaning",
                ),
                FieldDefinition(
                    key = "serbianCyrillic",
                    displayName = "Сербская кириллица",
                    isRequired = true,
                    placeholder = "Српска ћирилица",
                ),
                FieldDefinition(
                    key = "serbianLatin",
                    displayName = "Latinica",
                    isRequired = true,
                    placeholder = "Srpska latinica",
                ),
                FieldDefinition(
                    key = "pronunciation",
                    displayName = "Подсказка чтения",
                    isRequired = true,
                    placeholder = "Русскими буквами, с отмеченным ударением",
                ),
                FieldDefinition(
                    key = "usage",
                    displayName = "Контекст",
                    isRequired = true,
                    placeholder = "Когда и как употреблять",
                ),
                FieldDefinition(
                    key = "exampleSR",
                    displayName = "Пример (SR)",
                    isRequired = false,
                    placeholder = "Естественный пример предложения на сербском",
                ),
                FieldDefinition(
                    key = "exampleRU",
                    displayName = "Перевод примера (RU)",
                    isRequired = false,
                    placeholder = "Перевод этого примера на русский",
                ),
            ),
            front = CardFace(
                fieldKeys = listOf("cueRU", "cueEN", "exampleRU"),
                promptFieldKeys = listOf("cueRU", "cueEN", "exampleRU"),
                answerFieldKeys = listOf("cueRU", "cueEN"),
            ),
            back = CardFace(
                fieldKeys = listOf("serbianCyrillic", "serbianLatin", "exampleSR", "pronunciation", "usage"),
                promptFieldKeys = listOf("serbianCyrillic", "serbianLatin", "exampleSR"),
                answerFieldKeys = listOf("serbianCyrillic", "serbianLatin"),
                speechFieldKeys = listOf("serbianLatin", "exampleSR"),
                speechLanguageCode = "sr-RS",
            ),
            supportsReverse = true,
        )

        /** Cloze deletion template supporting `{{c1::answer::optional hint}}` syntax. */
        val CLOZE = NoteTypeBlueprint(
            id = NoteTypeIdentifier.CLOZE,
            name = "Cloze deletion",
            fields = listOf(
                FieldDefinition(
                    key = "text",
                    displayName = "Text",
                    isRequired = true,
                    placeholder = "The capital of France is {{c1::Paris}}",
                ),
                FieldDefinition(
                    key = "extra",
                    displayName = "Back Extra",
                    isRequired = false,
                    placeholder = "Optional explanation or context",
                ),
            ),
            front = CardFace(fieldKeys = listOf("text")),
            back = CardFace(fieldKeys = listOf("text", "extra")),
            supportsReverse = false,
        )
    }
}

/**
 * Thread-safe registry of card templates.
 */
class NoteTypeRegistry {
    private val lock = Any()
    private val storage = LinkedHashMap<NoteTypeIdentifier, NoteTypeBlueprint>()

    fun register(blueprint: NoteTypeBlueprint) {
        synchronized(lock) {
            storage[blueprint.id] = blueprint
        }
    }

    fun blueprint(id: NoteTypeIdentifier): NoteTypeBlueprint? =
        synchronized(lock) { storage[id] }

    fun blueprintOrBasic(id: NoteTypeIdentifier): NoteTypeBlueprint =
        blueprint(id) ?: NoteTypeBlueprint.BASIC

    val all: List<NoteTypeBlueprint>
        get() = synchronized(lock) { storage.values.toList() }

    /** Registers all built-in templates (idempotent). */
    fun registerBuiltins() {
        register(NoteTypeBlueprint.BASIC)
        register(NoteTypeBlueprint.LANGUAGE_TRIPLE)
        register(NoteTypeBlueprint.SERBIAN_TRAVEL)
        register(NoteTypeBlueprint.CLOZE)
    }

    companion object {
        val shared: NoteTypeRegistry = NoteTypeRegistry().apply { registerBuiltins() }
    }
}
