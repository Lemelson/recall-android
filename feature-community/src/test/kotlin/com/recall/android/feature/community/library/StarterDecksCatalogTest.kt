package com.recall.android.feature.community.library

import com.recall.android.domain.model.PublishedDeck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StarterDecksCatalogTest {

    @Test
    fun `contains 10 bundled starter decks with non-empty payloads`() {
        val decks = StarterDecksCatalog.decks
        assertEquals(10, decks.size)
        assertEquals(10, decks.map { it.id }.toSet().size)
        decks.forEach { deck ->
            assertTrue("Deck ${deck.id} must be curated", deck.curated)
            assertNotNull("Deck ${deck.id} must include install payload", deck.payload)
            assertTrue("Deck ${deck.id} must contain cards", deck.payload!!.cards.isNotEmpty())
            assertEquals(deck.cardCount, deck.payload!!.cards.size)
        }
    }

    @Test
    fun `mergeWithCatalog preserves bundled payload when remote omits cards`() {
        val remoteOverride = PublishedDeck(
            id = "spanish-essentials",
            title = "Spanish Essentials (Updated)",
            category = "Languages",
            authorName = "Recall team",
            cardCount = 40,
            curated = true,
            averageRating = 4.9,
            ratingCount = 21,
            payload = null,
        )
        val remoteCommunity = PublishedDeck(
            id = "community-bio-101",
            title = "Cell Biology 101",
            category = "Science",
            authorName = "Alex",
            cardCount = 25,
            curated = false,
            averageRating = 4.7,
            ratingCount = 12,
        )

        val merged = StarterDecksCatalog.mergeWithCatalog(listOf(remoteOverride, remoteCommunity))
        assertEquals(11, merged.size)

        val spanish = merged.first { it.id == "spanish-essentials" }
        assertEquals("Spanish Essentials (Updated)", spanish.title)
        assertEquals(4.9, spanish.averageRating, 0.001)
        assertNotNull(spanish.payload)
        assertFalse(spanish.payload!!.cards.isEmpty())

        assertTrue(merged.any { it.id == "community-bio-101" && !it.curated })
    }

    @Test
    fun `previewPair formats both basic and serbian travel cards`() {
        val spanishCard = StarterDecksCatalog.decks.first { it.id == "spanish-essentials" }.payload!!.cards.first()
        val (sFront, sBack) = StarterDecksCatalog.previewPair(spanishCard)
        assertEquals("hello", sFront)
        assertEquals("hola", sBack)

        val serbianCard = StarterDecksCatalog.decks.first { it.id == "serbian-01-survival" }.payload!!.cards.first()
        val (srFront, srBack) = StarterDecksCatalog.previewPair(serbianCard)
        assertTrue(srFront.isNotBlank())
        assertTrue(srBack.contains("Ćao"))
    }
}
