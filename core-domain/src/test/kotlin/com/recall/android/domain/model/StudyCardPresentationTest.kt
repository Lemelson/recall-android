package com.recall.android.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyCardPresentationTest {
    @Test
    fun serbianTravelForwardAndReverseProjectionsHideHintsOnReversePrompt() {
        val values: CardFieldValues = mapOf(
            "cueRU" to CardContent.text("Спасибо"),
            "cueEN" to CardContent.text("Thank you"),
            "serbianCyrillic" to CardContent.text("Хвала"),
            "serbianLatin" to CardContent.text("Hvala"),
            "pronunciation" to CardContent.text("Хва́ла"),
            "usage" to CardContent.text("Универсальное спасибо"),
        )

        val forward = StudyCardPresentation.create(NoteTypeBlueprint.SERBIAN_TRAVEL, values, ReviewDirection.FORWARD)
        assertEquals(listOf("cueRU", "cueEN"), forward.promptFace.fieldKeys)
        assertEquals(listOf("Хвала", "Hvala"), forward.acceptedAnswers)
        assertNull(forward.promptSpeech)
        assertEquals(StudyCardPresentation.Speech("Hvala", "sr-RS"), forward.answerSpeech)

        val reverse = StudyCardPresentation.create(NoteTypeBlueprint.SERBIAN_TRAVEL, values, ReviewDirection.REVERSE)
        assertEquals(listOf("serbianCyrillic", "serbianLatin"), reverse.promptFace.fieldKeys)
        assertEquals(listOf("Спасибо", "Thank you"), reverse.acceptedAnswers)
        assertEquals(StudyCardPresentation.Speech("Hvala", "sr-RS"), reverse.promptSpeech)
        assertNull(reverse.answerSpeech)
    }

    @Test
    fun clozePresentationExtractsAcceptedAnswersForActiveGroup() {
        val values: CardFieldValues = mapOf(
            "text" to CardContent.text("Water boils at {{c1::100°C}} at {{c2::sea level}}."),
        )
        val pres = StudyCardPresentation.create(NoteTypeBlueprint.CLOZE, values, ReviewDirection.FORWARD, clozeGroup = 2)
        assertTrue(pres.isCloze)
        assertEquals(2, pres.clozeActiveGroup)
        assertEquals(listOf("sea level"), pres.acceptedAnswers)
    }

    @Test
    fun typedAnswerEvaluatorIgnoresCasePunctuationAndWhitespaceButPreservesDiacritics() {
        assertTrue(TypedAnswerEvaluator.isCorrect("  hvala! ", listOf("Хвала", "Hvala")))
        assertTrue(TypedAnswerEvaluator.isCorrect("ćao,   kako si?", listOf("Ćao, kako si")))
        assertFalse(TypedAnswerEvaluator.isCorrect("cao, kako si", listOf("Ćao, kako si")))
        assertFalse(TypedAnswerEvaluator.isCorrect("c", listOf("č", "ć")))
        assertFalse(TypedAnswerEvaluator.isCorrect("   !!!  ", listOf("hello")))
    }
}
