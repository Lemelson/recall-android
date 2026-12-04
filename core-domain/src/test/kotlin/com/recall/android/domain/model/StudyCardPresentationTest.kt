package com.recall.android.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyCardPresentationTest {
    @Test
    fun serbianTravelForwardAndReverseProjectionsIncludeExamplesAndHideHintsOnReversePrompt() {
        val values: CardFieldValues = mapOf(
            "cueRU" to CardContent.text("Спасибо"),
            "cueEN" to CardContent.text("Thank you"),
            "exampleRU" to CardContent.text("Спасибо большое за помощь!"),
            "serbianCyrillic" to CardContent.text("Хвала"),
            "serbianLatin" to CardContent.text("Hvala"),
            "exampleSR" to CardContent.text("Hvala puno na pomoći!"),
            "pronunciation" to CardContent.text("Хва́ла"),
            "usage" to CardContent.text("Универсальное спасибо"),
        )

        val forward = StudyCardPresentation.create(NoteTypeBlueprint.SERBIAN_TRAVEL, values, ReviewDirection.FORWARD)
        assertEquals(listOf("cueRU", "cueEN", "exampleRU"), forward.promptFace.fieldKeys)
        assertEquals(
            listOf("serbianCyrillic", "serbianLatin", "exampleSR", "pronunciation", "usage"),
            forward.answerFace.fieldKeys,
        )
        assertEquals(listOf("Хвала", "Hvala"), forward.acceptedAnswers)
        assertNull(forward.promptSpeech)
        assertEquals(
            StudyCardPresentation.Speech("Hvala\nHvala puno na pomoći!", "sr-RS"),
            forward.answerSpeech,
        )

        val reverse = StudyCardPresentation.create(NoteTypeBlueprint.SERBIAN_TRAVEL, values, ReviewDirection.REVERSE)
        assertEquals(listOf("serbianCyrillic", "serbianLatin", "exampleSR"), reverse.promptFace.fieldKeys)
        assertEquals(listOf("cueRU", "cueEN", "exampleRU"), reverse.answerFace.fieldKeys)
        assertEquals(listOf("Спасибо", "Thank you"), reverse.acceptedAnswers)
        assertEquals(
            StudyCardPresentation.Speech("Hvala\nHvala puno na pomoći!", "sr-RS"),
            reverse.promptSpeech,
        )
        assertNull(reverse.answerSpeech)
    }

    @Test
    fun basicBlueprintSupportsOptionalRichBilingualFields() {
        val values: CardFieldValues = mapOf(
            "front" to CardContent.text("Ubiquitous"),
            "exampleFront" to CardContent.text("Smartphones are ubiquitous today."),
            "back" to CardContent.text("Вездесущий"),
            "exampleBack" to CardContent.text("Смартфоны сегодня вездесущи."),
            "explanation" to CardContent.text("Formal adjective; often paired with technology or trends."),
        )

        val forward = StudyCardPresentation.create(NoteTypeBlueprint.BASIC, values, ReviewDirection.FORWARD)
        assertEquals(listOf("front", "exampleFront"), forward.promptFace.fieldKeys)
        assertEquals(listOf("back", "exampleBack", "explanation"), forward.answerFace.fieldKeys)
        assertEquals(listOf("Вездесущий"), forward.acceptedAnswers)

        val reverse = StudyCardPresentation.create(NoteTypeBlueprint.BASIC, values, ReviewDirection.REVERSE)
        assertEquals(listOf("back", "exampleBack"), reverse.promptFace.fieldKeys)
        assertEquals(listOf("front", "exampleFront"), reverse.answerFace.fieldKeys)
        assertEquals(listOf("Ubiquitous"), reverse.acceptedAnswers)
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
