package com.recall.android.domain.importers

import com.recall.android.domain.model.ClozeParser
import com.recall.android.domain.model.FieldDefinition
import com.recall.android.domain.model.NoteTypeIdentifier
import kotlinx.serialization.Serializable

/**
 * One cleaned note extracted from an Anki `.apkg` / `.colpkg` collection.
 */
@Serializable
data class AnkiImportedNote(
    val front: String,
    val back: String,
    val sourceFields: List<String>? = null,
)

/**
 * Result of extracting an Anki `.apkg` archive.
 */
@Serializable
data class AnkiExtractionResult(
    val notes: List<AnkiImportedNote>,
    val mediaSkippedCount: Int = 0,
    val deckCount: Int = 1,
    val warnings: List<String> = emptyList(),
)

/**
 * Result of expanding an Anki cloze note into one or more cards.
 */
sealed interface AnkiClozeExpansion {
    data object NotCloze : AnkiClozeExpansion
    data class Cards(val cards: List<AnkiImportedNote>) : AnkiClozeExpansion
    data class Stripped(val note: AnkiImportedNote, val warning: String?) : AnkiClozeExpansion
}

/**
 * Pure mapping, HTML/media cleaning, and cloze expansion rules for Anki imports.
 * Exact 1:1 port of iOS `AnkiImportMapper.swift` + cleaning/cloze helpers from `AnkiPackage.swift`.
 */
object AnkiImportMapper {
    const val FIELD_SEPARATOR = '\u001F'
    const val CLOZE_CARD_CAP = 20

    private val soundTagRegex = Regex("""\[sound:[^\]]*\]""", RegexOption.IGNORE_CASE)
    private val imgTagRegex = Regex("""<img[^>]*>""", RegexOption.IGNORE_CASE)
    private val brTagRegex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val divPairRegex = Regex("""</div>\s*<div[^>]*>""", RegexOption.IGNORE_CASE)
    private val blockTagRegex = Regex("""</?(div|p|ul|ol|li)[^>]*>""", RegexOption.IGNORE_CASE)
    private val anyHtmlTagRegex = Regex("""<[^>]+>""")

    /**
     * Language templates default to bidirectional cards; generic/unknown templates
     * stay forward-only by default.
     */
    fun defaultReverse(noteTypeId: NoteTypeIdentifier): Boolean =
        noteTypeId == NoteTypeIdentifier.LANGUAGE_TRIPLE ||
            noteTypeId == NoteTypeIdentifier.SERBIAN_TRAVEL

    /**
     * Two-field templates keep Anki's first field on front and aggregated remaining
     * fields on back. Multi-field templates preserve positional mapping from `sourceFields`.
     */
    fun fieldValues(
        note: AnkiImportedNote,
        destinationFields: List<FieldDefinition>,
    ): Map<String, String> {
        val source = if (destinationFields.size == 2) {
            listOf(note.front, note.back)
        } else {
            note.sourceFields ?: listOf(note.front, note.back)
        }

        val values = LinkedHashMap<String, String>()
        destinationFields.forEachIndexed { index, field ->
            if (index < source.size) {
                val text = source[index].trim()
                if (text.isNotEmpty()) {
                    values[field.key] = text
                }
            }
        }
        return values
    }

    /** Detects whether raw Anki HTML contains stripped audio or image references. */
    fun containsMedia(raw: String): Boolean =
        raw.contains("[sound:", ignoreCase = true) || raw.contains("<img", ignoreCase = true)

    /**
     * Strips Anki HTML/media tags, preserves block-level newlines, decodes basic HTML entities,
     * and collapses empty lines.
     */
    fun cleanAnkiField(raw: String): String {
        var text = raw
        text = text.replace(soundTagRegex, "")
        text = text.replace(imgTagRegex, "")
        text = text.replace(brTagRegex, "\n")
        text = text.replace(divPairRegex, "\n")
        text = text.replace(blockTagRegex, "\n")
        text = text.replace(anyHtmlTagRegex, "")

        val entities = listOf(
            "&nbsp;" to " ",
            "&amp;" to "&",
            "&lt;" to "<",
            "&gt;" to ">",
            "&quot;" to "\"",
            "&#39;" to "'",
            "&apos;" to "'",
        )
        for ((entity, replacement) in entities) {
            text = text.replace(entity, replacement)
        }

        return text.lineSequence()
            .map { it.trim(' ', '\t', '\r') }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    /**
     * Expands an Anki cloze note into one front/back card per cloze group `cN`.
     * Protects against nested cloze markup and caps expansion at [CLOZE_CARD_CAP] cards.
     */
    fun expandCloze(front: String, back: String): AnkiClozeExpansion {
        val matches = ClozeParser.parse(front)
        if (matches.isEmpty()) {
            if (!front.contains("{{c")) return AnkiClozeExpansion.NotCloze
            return AnkiClozeExpansion.Stripped(
                note = AnkiImportedNote(front = ClozeParser.stripArtifacts(front), back = back),
                warning = null,
            )
        }

        if (ClozeParser.hasNestedCloze(front)) {
            return AnkiClozeExpansion.Stripped(
                note = AnkiImportedNote(front = ClozeParser.stripArtifacts(front), back = back),
                warning = "A nested cloze note was imported as a single card",
            )
        }

        val groups = ClozeParser.groups(front)
        val revealed = ClozeParser.renderAnswer(front)
        if (groups.size > CLOZE_CARD_CAP) {
            return AnkiClozeExpansion.Stripped(
                note = AnkiImportedNote(front = revealed, back = back),
                warning = "A cloze note with ${groups.size} blanks was imported as a single card",
            )
        }

        val fullBack = if (back.isEmpty()) revealed else "$revealed\n$back"
        val cards = groups.map { group ->
            AnkiImportedNote(
                front = ClozeParser.renderPrompt(front, activeGroup = group),
                back = fullBack,
            )
        }
        return AnkiClozeExpansion.Cards(cards)
    }

    /**
     * Parses a raw `notes.flds` string (fields joined by U+001F) into notes,
     * reporting whether media was skipped or the first field was blank.
     */
    fun parseRawAnkiNoteFields(rawFlds: String): ParsedRawAnkiNote {
        val rawFields = rawFlds.split(FIELD_SEPARATOR)
        val cleaned = rawFields.map(::cleanAnkiField)
        val front = cleaned.firstOrNull().orEmpty()
        val back = cleaned.drop(1).filter { it.isNotEmpty() }.joinToString("\n")
        val hasMedia = rawFields.any(::containsMedia)

        if (front.isEmpty()) {
            return ParsedRawAnkiNote(
                notes = emptyList(),
                hadMedia = hasMedia,
                blankFirstFieldWithBack = back.isNotEmpty(),
                warnings = emptyList(),
            )
        }

        return when (val expansion = expandCloze(front, back)) {
            is AnkiClozeExpansion.NotCloze -> ParsedRawAnkiNote(
                notes = listOf(AnkiImportedNote(front = front, back = back, sourceFields = cleaned)),
                hadMedia = hasMedia,
                blankFirstFieldWithBack = false,
                warnings = emptyList(),
            )
            is AnkiClozeExpansion.Cards -> ParsedRawAnkiNote(
                notes = expansion.cards,
                hadMedia = hasMedia,
                blankFirstFieldWithBack = false,
                warnings = emptyList(),
            )
            is AnkiClozeExpansion.Stripped -> ParsedRawAnkiNote(
                notes = listOf(expansion.note),
                hadMedia = hasMedia,
                blankFirstFieldWithBack = false,
                warnings = listOfNotNull(expansion.warning),
            )
        }
    }
}

data class ParsedRawAnkiNote(
    val notes: List<AnkiImportedNote>,
    val hadMedia: Boolean,
    val blankFirstFieldWithBack: Boolean,
    val warnings: List<String>,
)
