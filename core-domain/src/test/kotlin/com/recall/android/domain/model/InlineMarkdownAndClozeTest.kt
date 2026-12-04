package com.recall.android.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineMarkdownAndClozeTest {
    @Test
    fun parsesBoldItalicBoldItalicAndCode() {
        val segments = InlineMarkdown.parse("Use **bold**, _italic_, ***both***, and `val x = 1`!")
        assertEquals("Use bold, italic, both, and val x = 1!", segments.joinToString("") { it.text })
        assertTrue(segments.any { it.text == "bold" && it.bold && !it.italic })
        assertTrue(segments.any { it.text == "italic" && it.italic && !it.bold })
        assertTrue(segments.any { it.text == "both" && it.bold && it.italic })
        assertTrue(segments.any { it.text == "val x = 1" && it.code })
    }

    @Test
    fun preservesSnakeCaseUnderscoresAndRejectsLinksAndStrikethrough() {
        val snake = InlineMarkdown.parse("field_name_value")
        assertEquals(1, snake.size)
        assertFalse(snake[0].italic)
        assertEquals("field_name_value", snake[0].text)

        val link = InlineMarkdown.parse("See [site](https://example.com) and **bold**")
        assertEquals(1, link.size)
        assertEquals("See [site](https://example.com) and **bold**", link[0].text)

        val strike = InlineMarkdown.parse("~~old~~ **new**")
        assertEquals(1, strike.size)
        assertEquals("~~old~~ **new**", strike[0].text)
    }

    @Test
    fun clozeParserHandlesMultipleGroupsAndHints() {
        val text = "The {{c1::mitochondria::organelle}} produces {{c2::ATP}}."
        val parsed = ClozeParser.parse(text)
        assertEquals(2, parsed.size)
        assertEquals(listOf(1, 2), ClozeParser.groups(text))
        assertEquals("organelle", parsed[0].hint)
        assertEquals(null, parsed[1].hint)

        assertEquals("The [organelle] produces ATP.", ClozeParser.renderPrompt(text, activeGroup = 1))
        assertEquals("The mitochondria produces [...].", ClozeParser.renderPrompt(text, activeGroup = 2))
        assertEquals("The mitochondria produces ATP.", ClozeParser.renderAnswer(text))

        val promptSegments = ClozeParser.renderSegments(text, activeGroup = 1, revealed = false)
        assertTrue(promptSegments.any { it.text == "[organelle]" && it.isClozeBlank })

        val answerSegments = ClozeParser.renderSegments(text, activeGroup = 1, revealed = true)
        assertTrue(answerSegments.any { it.text == "mitochondria" && it.isClozeRevealed })
    }

    @Test
    fun clozeParserDetectsNestedClozeAndStripsBrokenArtifacts() {
        val nested = "{{c1::outer {{c2::inner}}}}"
        assertTrue(ClozeParser.hasNestedCloze(nested))
        assertEquals("broken text", ClozeParser.stripArtifacts("{{c1::broken text}}"))
    }
}
