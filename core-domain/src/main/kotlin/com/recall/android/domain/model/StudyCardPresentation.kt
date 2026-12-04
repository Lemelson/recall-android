package com.recall.android.domain.model

import java.text.Normalizer

/**
 * Direction-aware, UI-independent projection of one card review.
 * Keeps reverse rendering, cloze handling, typed answers, and speech selection
 * deterministic and directly testable on the JVM.
 */
data class StudyCardPresentation(
    val promptFace: CardFace,
    val answerFace: CardFace,
    val acceptedAnswers: List<String>,
    val promptSpeech: Speech?,
    val answerSpeech: Speech?,
    val isCloze: Boolean = false,
    val clozeActiveGroup: Int? = null,
) {
    data class Speech(
        val text: String,
        val languageCode: String,
    )

    companion object {
        fun create(
            blueprint: NoteTypeBlueprint,
            values: CardFieldValues,
            direction: ReviewDirection,
            clozeGroup: Int? = null,
        ): StudyCardPresentation {
            val rawPrompt = if (direction == ReviewDirection.FORWARD) blueprint.front else blueprint.back
            val rawAnswer = if (direction == ReviewDirection.FORWARD) blueprint.back else blueprint.front

            val promptText = values.renderedText(rawPrompt)
            val isClozeCard = blueprint.id == NoteTypeIdentifier.CLOZE || ClozeParser.containsCloze(promptText)
            val resolvedClozeGroup = if (isClozeCard) {
                clozeGroup ?: ClozeParser.groups(promptText).firstOrNull()
            } else {
                null
            }

            val acceptedAnswers = if (isClozeCard) {
                ClozeParser.answersForGroup(promptText, resolvedClozeGroup)
            } else {
                rawAnswer.acceptedAnswerKeys().mapNotNull { key ->
                    values[key]?.text?.trim()?.takeIf { it.isNotEmpty() }
                }
            }

            return StudyCardPresentation(
                promptFace = rawPrompt.promptProjection(),
                answerFace = rawAnswer,
                acceptedAnswers = acceptedAnswers,
                promptSpeech = rawPrompt.speechFrom(values),
                answerSpeech = rawAnswer.speechFrom(values),
                isCloze = isClozeCard,
                clozeActiveGroup = resolvedClozeGroup,
            )
        }
    }
}

/**
 * Evaluates typed answers against accepted answers for a card review.
 * Case, surrounding punctuation, and repeated whitespace are ignored.
 * Diacritics (such as Serbian `c`, `č`, `ć`) are intentionally preserved.
 */
object TypedAnswerEvaluator {
    fun isCorrect(guess: String, acceptedAnswers: List<String>): Boolean {
        val normalizedGuess = normalize(guess)
        if (normalizedGuess.isEmpty()) return false
        return acceptedAnswers.any { normalize(it) == normalizedGuess }
    }

    /**
     * Normalizes text for typed-answer comparison:
     * - Canonical NFC composition (preserves diacritics like č/ć/đ/š/ž)
     * - Replaces Unicode punctuation and symbols with spaces
     * - Lowercases and collapses repeated whitespace
     */
    fun normalize(text: String): String {
        val nfc = Normalizer.normalize(text, Normalizer.Form.NFC)
        val sb = StringBuilder(nfc.length)
        var i = 0
        while (i < nfc.length) {
            val cp = nfc.codePointAt(i)
            if (isPunctuationOrSymbol(cp)) {
                sb.append(' ')
            } else {
                sb.appendCodePoint(cp)
            }
            i += Character.charCount(cp)
        }
        return sb.toString()
            .lowercase()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    private fun isPunctuationOrSymbol(codePoint: Int): Boolean {
        return when (Character.getType(codePoint).toByte()) {
            Character.CONNECTOR_PUNCTUATION,
            Character.DASH_PUNCTUATION,
            Character.START_PUNCTUATION,
            Character.END_PUNCTUATION,
            Character.INITIAL_QUOTE_PUNCTUATION,
            Character.FINAL_QUOTE_PUNCTUATION,
            Character.OTHER_PUNCTUATION,
            Character.MATH_SYMBOL,
            Character.CURRENCY_SYMBOL,
            Character.MODIFIER_SYMBOL,
            Character.OTHER_SYMBOL,
            -> true
            else -> false
        }
    }
}

private fun CardFace.promptProjection(): CardFace = CardFace(
    fieldKeys = promptFieldKeys ?: fieldKeys,
    promptFieldKeys = null,
    answerFieldKeys = answerFieldKeys,
    speechFieldKeys = speechFieldKeys,
    speechLanguageCode = speechLanguageCode,
)

private fun CardFace.acceptedAnswerKeys(): List<String> = answerFieldKeys ?: fieldKeys

private fun CardFace.speechFrom(values: CardFieldValues): StudyCardPresentation.Speech? {
    val lang = speechLanguageCode ?: return null
    val text = speechFieldKeys
        .mapNotNull { key -> values[key]?.text?.trim()?.takeIf { it.isNotEmpty() } }
        .joinToString("\n")
    if (text.isEmpty()) return null
    return StudyCardPresentation.Speech(text = text, languageCode = lang)
}
