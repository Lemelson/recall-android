package com.recall.android.domain.importers

import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.SharedCardPayload
import com.recall.android.domain.model.SharedDeckPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportersAndCodecTest {
    @Test
    fun separatorSnifferRespectsTsvExtensionAndQuotedFields() {
        assertEquals('\t', SeparatorSniffer.sniff("tsv", "a,b,c"))
        assertEquals('\t', SeparatorSniffer.sniff("csv", "\"Hello, my friend\"\tGreeting"))
        assertEquals(';', SeparatorSniffer.sniff("csv", "alpha;beta;gamma"))
        assertEquals(',', SeparatorSniffer.sniff("csv", "one,two"))
        assertNull(SeparatorSniffer.sniff("txt", "single column only"))
    }

    @Test
    fun pasteImporterHandlesQuizletTabsFallbacksAndRequiredWarnings() {
        val importer = PasteImporter()
        val input = "Front\tBack\napple\tяблоко\nmissing_only\npear,груша\n"
        val result = importer.parse(
            text = input,
            options = ImportOptions(
                fieldSeparator = '\t',
                skipsHeaderRow = true,
                requiredFieldKeys = listOf("front", "back"),
                fieldDisplayNames = mapOf("back" to "Back side"),
            ),
        )
        assertEquals(2, result.cards.size)
        assertEquals("яблоко", result.cards[0].fieldValues["back"])
        assertEquals("груша", result.cards[1].fieldValues["back"])
        assertEquals(1, result.skippedRows.size)
        assertEquals("1 row skipped — missing Back side", result.warningSummary)
    }

    @Test
    fun csvImporterHandlesRfc4180QuotesEscapesAndMultilineCells() {
        val importer = CSVImporter()
        val csv = "\"Question 1\",\"Line 1\nLine \"\"2\"\"\"\r\n\"   \n  \",\"  \"\r\nSimple,Answer"
        val result = importer.parse(
            text = csv,
            options = ImportOptions(fieldSeparator = ',', requiredFieldKeys = listOf("front", "back")),
        )
        assertEquals(2, result.cards.size)
        assertEquals("Line 1\nLine \"2\"", result.cards[0].fieldValues["back"])
        assertEquals("Answer", result.cards[1].fieldValues["back"])
    }

    @Test
    fun ankiImportMapperCleansHtmlExpandsClozeAndMapsFields() {
        val cleaned = AnkiImportMapper.cleanAnkiField("<div>Hello &amp; <b>world</b></div><div>Next<br/>line [sound:a.mp3]<img src=\"x.png\"></div>")
        assertEquals("Hello & world\nNext\nline", cleaned)
        assertTrue(AnkiImportMapper.containsMedia("text [sound:1.mp3]"))
        assertFalse(AnkiImportMapper.containsMedia("plain text"))

        val expanded = AnkiImportMapper.expandCloze("{{c1::Paris}} is in {{c2::France::country}}", "Europe")
        assertTrue(expanded is AnkiClozeExpansion.Cards)
        val cards = (expanded as AnkiClozeExpansion.Cards).cards
        assertEquals(2, cards.size)
        assertEquals("[...] is in France", cards[0].front)
        assertEquals("Paris is in [country]", cards[1].front)
        assertEquals("Paris is in France\nEurope", cards[0].back)

        val nested = AnkiImportMapper.expandCloze("{{c1::outer {{c2::inner}}}}", "")
        assertTrue(nested is AnkiClozeExpansion.Stripped)

        assertTrue(AnkiImportMapper.defaultReverse(NoteTypeIdentifier.SERBIAN_TRAVEL))
        assertFalse(AnkiImportMapper.defaultReverse(NoteTypeIdentifier.BASIC))

        val multiNote = AnkiImportedNote(
            front = "Hello",
            back = "Здраво\nZdravo",
            sourceFields = listOf("Hello", "Здраво", "Zdravo", "Здра́во"),
        )
        val mapped = AnkiImportMapper.fieldValues(multiNote, NoteTypeBlueprint.LANGUAGE_TRIPLE.fields)
        assertEquals("Hello", mapped["meaning"])
        assertEquals("Здраво", mapped["scriptA"])
        assertEquals("Zdravo", mapped["scriptB"])
        assertEquals("Здра́во", mapped["pronunciation"])
    }

    @Test
    fun recallDeckCodecRoundTripsIosWireFormatAndRejectsFutureVersions() {
        val deck = SharedDeckPayload(
            name = "Serbian: Travel / Basics?",
            summary = "Travel phrases",
            authorName = "Recall team",
            noteTypeId = NoteTypeIdentifier.SERBIAN_TRAVEL.rawValue,
            schedulerType = "language",
            newCardsPerDayLimit = 10,
            reviewsPerDayLimit = 0,
            cards = listOf(
                SharedCardPayload(
                    fields = mapOf("cueRU" to "Привет", "serbianLatin" to "Ćao"),
                    tags = listOf("serbian"),
                    reverse = true,
                ),
            ),
            exportedAt = "2026-07-12T20:40:00Z",
        )
        val encoded = RecallDeckCodec.encodeToString(deck)
        assertTrue(encoded.contains("\"noteTypeID\""))
        val decoded = RecallDeckCodec.decodeFromString(encoded)
        assertEquals(deck, decoded)
        assertEquals("Serbian Travel  Basics.recalldeck", RecallDeckCodec.fileName(deck))

        // Format v1 backward compatibility (no reverse, no daily limits, no authorName)
        val v1Json = """
            {
              "formatVersion": 1,
              "name": "Legacy",
              "noteTypeID": "basic",
              "schedulerType": "sm2",
              "cards": [{"fields": {"front": "A", "back": "B"}, "tags": []}],
              "exportedAt": "2025-01-01T00:00:00Z"
            }
        """.trimIndent()
        val v1 = RecallDeckCodec.decodeFromString(v1Json)
        assertEquals(1, v1.formatVersion)
        assertNull(v1.authorName)

        // Future version rejection
        val futureJson = v1Json.replace("\"formatVersion\": 1", "\"formatVersion\": 99")
        var caughtUnsupported = false
        try {
            RecallDeckCodec.decodeFromString(futureJson)
        } catch (e: RecallDeckCodecException.UnsupportedVersion) {
            caughtUnsupported = (e.version == 99)
        }
        assertTrue(caughtUnsupported)
    }
}
