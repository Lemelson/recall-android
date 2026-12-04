package com.recall.android.data

import com.recall.android.data.local.StarterDecksCatalog
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.NoteTypeRegistry
import com.recall.android.domain.scheduling.SchedulerIdentifier
import com.recall.android.domain.scheduling.SchedulerRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StarterDecksCatalogTest {
    @Test
    fun starterDecksAreNonEmptyWithUniqueIdsAndValidTemplates() {
        val decks = StarterDecksCatalog.decks
        assertTrue("Expected at least 10 starter decks", decks.size >= 10)
        assertEquals("Deck IDs must be unique", decks.size, decks.map { it.id }.toSet().size)

        for (deck in decks) {
            assertTrue("Deck ${deck.id} must have title", deck.title.isNotBlank())
            assertTrue("Deck ${deck.id} must have cards", deck.cardCount > 0)
            val payload = deck.payload
            assertNotNull("Deck ${deck.id} must have install payload", payload)
            assertEquals(deck.cardCount, payload!!.cards.size)

            val noteType = NoteTypeRegistry.shared.blueprint(NoteTypeIdentifier(payload.noteTypeId))
            assertNotNull("Deck ${deck.id} references unknown noteType ${payload.noteTypeId}", noteType)

            val scheduler = SchedulerRegistry.shared.scheduler(SchedulerIdentifier(payload.schedulerType))
            assertNotNull("Deck ${deck.id} references unknown scheduler ${payload.schedulerType}", scheduler)

            val requiredKeys = noteType!!.fields.filter { it.isRequired }.map { it.key }
            payload.cards.forEachIndexed { idx, card ->
                for (key in requiredKeys) {
                    assertTrue(
                        "Deck ${deck.id} card #${idx + 1} missing required field $key",
                        !card.fields[key].isNullOrBlank(),
                    )
                }
            }
        }
    }

    @Test
    fun serbianTravelDecksLoadAndPassStrictValidation() {
        assertNull("All bundled Serbian resources should load cleanly", StarterDecksCatalog.availabilityNotice)
        val serbian = StarterDecksCatalog.serbianDecks
        assertTrue("Expected at least 3 Serbian decks, got ${serbian.size}", serbian.size >= 3)

        val countsById = serbian.associate { it.id to it.cardCount }
        assertEquals(90, countsById["serbian-01-survival"])
        assertEquals(45, countsById["serbian-02-social"])
        assertEquals(30, countsById["serbian-03-dating"])

        for (deck in serbian) {
            StarterDecksCatalog.validateSerbianDeck(deck)
            assertEquals(NoteTypeIdentifier.SERBIAN_TRAVEL.rawValue, deck.payload!!.noteTypeId)
            assertEquals(SchedulerIdentifier.LANGUAGE.rawValue, deck.payload!!.schedulerType)
        }
    }

    @Test
    fun catalogSearchAndInitialSeedWork() {
        val serbianMatches = StarterDecksCatalog.search("serbian")
        assertTrue(serbianMatches.size >= 3)

        val medicineMatches = StarterDecksCatalog.search("medical")
        assertTrue(medicineMatches.any { it.id == "medical-terminology" })

        val seeds = StarterDecksCatalog.initialSeedPayloads()
        assertTrue("Initial seed should contain starter decks", seeds.size >= 2)
        assertTrue(seeds.any { it.first == "serbian-01-survival" })
    }
}
