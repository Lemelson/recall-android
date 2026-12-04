package com.recall.android.domain.ai

import com.recall.android.domain.model.AIProvider
import com.recall.android.domain.model.CardContent
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.TranscriptionProvider
import com.recall.android.domain.model.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateDetectorAndAITest {
    @Test
    fun stopwordsPreventFalsePositivesOnSimilarQuestionFrames() {
        val existing = listOf(CardText(id = "e1", front = "Where is the bank?", back = "Gde je banka?"))
        val candidates = listOf(CardText(id = "c1", front = "Where is the station?", back = "Gde je stanica?"))

        val matches = DuplicateDetector.findDuplicates(candidates, existing)
        assertTrue("Expected no duplicate match, got $matches", matches.isEmpty())
    }

    @Test
    fun detectsMultilingualVariantAndIntraBatchDuplicates() {
        val existing = listOf(
            CardText(
                id = "e1",
                prompts = listOf("Спасибо", "Thank you"),
                answers = listOf("Хвала", "Hvala"),
            ),
        )
        val candidates = listOf(
            CardText(
                id = "c1",
                prompts = listOf("Благодарю", "Thank you!"),
                answers = listOf("Хвала пуно", "Hvala puno"),
            ),
            CardText(id = "c2", front = "Mitochondria powerhouse cell", back = "ATP synthesis"),
            CardText(id = "c3", front = "Mitochondria powerhouse cell", back = "ATP synthesis"),
        )

        val matches = DuplicateDetector.findDuplicates(candidates, existing)
        assertEquals(2, matches.size)
        assertEquals(1.0, matches[0].score, 0.001)
        assertTrue(matches.any { it.candidate.id == "c1" && it.match.id == "e1" })
        assertTrue(matches.any { it.candidate.id == "c3" && it.match.id == "c2" })
    }

    @Test
    fun aiPromptsValidateStrictJsonAndSerbianStressMarks() {
        val validJson = """{"cards":[{"fields":{"front":"Capital of France?","back":"**Paris**"}}]}"""
        val parsed = AIPrompts.parseCards(validJson)
        assertEquals(1, parsed.size)
        assertEquals("Capital of France?", parsed[0].front)

        // Rejects HTML inside field
        var rejectedHtml = false
        try {
            AIPrompts.parseCards("""{"cards":[{"fields":{"front":"<b>Bold</b>","back":"ok"}}]}""")
        } catch (e: AIException.InvalidCard) {
            rejectedHtml = true
        }
        assertTrue(rejectedHtml)

        // Rejects outer markdown fences in strict mode
        var rejectedFence = false
        try {
            AIPrompts.parseCards("```json\n$validJson\n```", allowsOuterFences = false)
        } catch (e: AIException.Decoding) {
            rejectedFence = true
        }
        assertTrue(rejectedFence)

        // Validates Serbian Travel combining acute accent U+0301
        val serbianFields = NoteTypeBlueprint.SERBIAN_TRAVEL.fields
        val validSerbian = """
            {"cards":[{"fields":{
                "cueRU":"Спасибо",
                "cueEN":"Thank you",
                "serbianCyrillic":"Хвала",
                "serbianLatin":"Hvala",
                "pronunciation":"Хва\u0301ла",
                "usage":"Вежливая благодарность"
            }}]}
        """.trimIndent()
        assertEquals(1, AIPrompts.parseCards(validSerbian, fields = serbianFields).size)

        val missingStress = validSerbian.replace("Хва\\u0301ла", "Хвала")
        var rejectedStress = false
        try {
            AIPrompts.parseCards(missingStress, fields = serbianFields)
        } catch (e: AIException.InvalidCard) {
            rejectedStress = true
        }
        assertTrue(rejectedStress)
    }

    @Test
    fun aiPromptsSupportRichBilingualFieldsAndCardEditing() {
        val basicPrompt = AIPrompts.systemPrompt(NoteTypeBlueprint.BASIC.fields)
        assertTrue(basicPrompt.contains("exampleFront"))
        assertTrue(basicPrompt.contains("exampleBack"))
        assertTrue(basicPrompt.contains("explanation"))

        val serbianPrompt = AIPrompts.systemPrompt(NoteTypeBlueprint.SERBIAN_TRAVEL.fields)
        assertTrue(serbianPrompt.contains("exampleSR"))
        assertTrue(serbianPrompt.contains("exampleRU"))

        val richBasicJson = """
            {"cards":[{"fields":{
                "front":"Resilient",
                "back":"Устойчивый",
                "exampleFront":"Belgrade has a resilient café culture.",
                "exampleBack":"В Белграде устойчивая культура кофеен.",
                "explanation":"Used for people, systems, or habits recovering quickly."
            }}]}
        """.trimIndent()
        val parsedBasic = AIPrompts.parseCards(richBasicJson, fields = NoteTypeBlueprint.BASIC.fields)
        assertEquals(1, parsedBasic.size)
        assertEquals("Belgrade has a resilient café culture.", parsedBasic[0].exampleFront)
        assertEquals("В Белграде устойчивая культура кофеен.", parsedBasic[0].exampleBack)
        assertTrue(parsedBasic[0].explanation.contains("recovering quickly"))

        val existing = mapOf(
            "front" to CardContent(text = "Kafa", imageReference = "img://kafa.png"),
            "back" to CardContent.text("Кофе"),
        )
        val editUserPrompt = AIPrompts.buildCardEditPrompt(
            existingFields = existing,
            blueprint = NoteTypeBlueprint.BASIC,
            instruction = "Add a Belgrade example sentence and explain domaća kafa",
        )
        assertTrue(editUserPrompt.contains("Kafa"))
        assertTrue(editUserPrompt.contains("domaća kafa"))

        val editedResponse = """
            ```json
            {"fields":{
                "front":"Kafa",
                "back":"Кофе",
                "exampleFront":"Hoćemo li na domaću kafu?",
                "exampleBack":"Пойдём выпьем домашнего кофе?",
                "explanation":"Domaća kafa is traditional Serbian Turkish-style coffee."
            }}
            ```
        """.trimIndent()
        val edited = AIPrompts.parseEditedCard(
            content = editedResponse,
            blueprint = NoteTypeBlueprint.BASIC,
            existingFields = existing,
        )
        assertEquals("img://kafa.png", edited["front"]?.imageReference)
        assertEquals("Hoćemo li na domaću kafu?", edited["exampleFront"]?.text)
        assertEquals("Пойдём выпьем домашнего кофе?", edited["exampleBack"]?.text)
        assertTrue(edited["explanation"]!!.text.contains("Turkish-style"))
    }

    @Test
    fun aiModelCatalogListsAnthropicAndOpenRouterModelsWithDefaults() {
        assertEquals("claude-opus-5-5", AIModelCatalog.DEFAULT_ANTHROPIC_MODEL_ID)
        assertEquals(AIProvider.ANTHROPIC, UserSettings().aiProvider)
        assertEquals("claude-opus-5-5", UserSettings().anthropicModel)
        assertEquals(TranscriptionProvider.DEEPGRAM, UserSettings().transcriptionProvider)
        assertEquals("nova-3", UserSettings().deepgramModel)
        assertEquals("ru,en,sr", UserSettings().deepgramLanguageHints)

        val anthropicIds = AIModelCatalog.modelsFor(AIProvider.ANTHROPIC).map { it.id }
        assertEquals(
            listOf(
                "claude-opus-5-5",
                "claude-sonnet-5-5",
                "claude-haiku-5-5",
                "claude-fable-5-2",
                "claude-opus-4-6",
                "claude-sonnet-4-6",
            ),
            anthropicIds,
        )
        val openRouterIds = AIModelCatalog.modelsFor(AIProvider.OPENROUTER).map { it.id }
        assertEquals(
            listOf(
                "deepseek/deepseek-v4-flash-0731",
                "anthropic/claude-opus-5-5",
                "openai/gpt-4.1-mini",
            ),
            openRouterIds,
        )
        assertNotNull(AIModelCatalog.findById("claude-opus-5-5"))
        assertTrue(AIModelCatalog.findById("claude-opus-5-5")!!.isDefault)
    }
}
