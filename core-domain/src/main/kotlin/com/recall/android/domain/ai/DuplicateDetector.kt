package com.recall.android.domain.ai

import kotlinx.serialization.Serializable
import java.text.Normalizer

/**
 * Text representation of a card for duplicate detection.
 *
 * `prompts`/`answers` keep alternative languages and scripts separate so a match on
 * English or Latinica isn't masked by Russian or Cyrillic in the primary field.
 */
@Serializable
data class CardText(
    val id: String,
    val front: String,
    val back: String,
    val prompts: List<String> = listOf(front),
    val answers: List<String> = listOf(back),
) {
    constructor(id: String, prompts: List<String>, answers: List<String>) : this(
        id = id,
        front = prompts.joinToString("\n"),
        back = answers.joinToString("\n"),
        prompts = prompts,
        answers = answers,
    )
}

/**
 * Near-duplicate match between a candidate card and an existing (or earlier candidate) card.
 */
@Serializable
data class DuplicateMatch(
    val candidate: CardText,
    val match: CardText,
    val score: Double,
    val overlappingWords: List<String>,
) {
    val id: String
        get() = candidate.id
}

/**
 * Pure multilingual near-duplicate detector using exact normalized variant matching
 * and overlap coefficient `|A ∩ B| / min(|A|, |B|)`.
 * Exact 1:1 port of iOS `DuplicateDetector.swift`.
 */
object DuplicateDetector {
    const val DEFAULT_THRESHOLD = 0.6

    private val stopwords: Set<String> = setOf(
        // English
        "a", "an", "am", "are", "at", "can", "could", "do", "does", "how",
        "in", "is", "of", "on", "please", "the", "to", "what", "where",
        // Russian
        "в", "во", "вы", "где", "да", "и", "или", "как", "к", "ко", "ли",
        "мне", "на", "что", "это", "я",
        // Serbian, both scripts
        "da", "gde", "je", "kako", "li", "molim", "šta", "sto",
        "где", "да", "је", "како", "ли", "молим", "шта",
    )

    fun tokens(text: String): Set<String> {
        val folded = widthAndCaseFold(text)
        return splitAlphanumeric(folded)
            .filter { it.length >= 2 && it !in stopwords }
            .toSet()
    }

    fun similarity(a: Set<String>, b: Set<String>): Pair<Double, List<String>> {
        if (a.isEmpty() || b.isEmpty()) return 0.0 to emptyList()
        val shared = a.intersect(b)
        if (shared.isEmpty()) return 0.0 to emptyList()
        val score = shared.size.toDouble() / minOf(a.size, b.size).toDouble()
        return score to shared.toList()
    }

    /**
     * For each candidate, finds its closest match among [existing] and earlier candidates
     * (catching intra-batch duplicates too). Returns matches with `score >= threshold` sorted descending.
     */
    fun findDuplicates(
        candidates: List<CardText>,
        existing: List<CardText>,
        threshold: Double = DEFAULT_THRESHOLD,
    ): List<DuplicateMatch> {
        val existingPrepared = existing.map(::Prepared)
        val seenCandidates = mutableListOf<Prepared>()
        val matches = mutableListOf<DuplicateMatch>()

        for (candidate in candidates) {
            val preparedCandidate = Prepared(candidate)
            var best: DuplicateMatch? = null

            val pool = existingPrepared + seenCandidates
            for (other in pool) {
                if (other.card.id == candidate.id) continue
                val (score, shared) = compare(preparedCandidate, other)
                if (score >= threshold && score > (best?.score ?: 0.0)) {
                    best = DuplicateMatch(
                        candidate = candidate,
                        match = other.card,
                        score = score,
                        overlappingWords = shared,
                    )
                }
            }
            if (best != null) matches += best
            seenCandidates += preparedCandidate
        }

        return matches.sortedByDescending { it.score }
    }

    private fun compare(candidate: Prepared, other: Prepared): Pair<Double, List<String>> {
        if (candidate.combined.isNotEmpty() && candidate.combined == other.combined) {
            return 1.0 to candidate.tokens.sorted()
        }

        val exactVariants = candidate.variants.intersect(other.variants)
        if (exactVariants.isNotEmpty()) {
            return 1.0 to exactVariants.sorted()
        }

        return similarity(candidate.tokens, other.tokens)
    }

    private fun normalized(text: String): String =
        splitAlphanumeric(widthAndCaseFold(text)).joinToString(" ")

    private fun widthAndCaseFold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase()

    private fun splitAlphanumeric(text: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (Character.isLetterOrDigit(cp)) {
                current.appendCodePoint(cp)
            } else if (current.isNotEmpty()) {
                result += current.toString()
                current.setLength(0)
            }
            i += Character.charCount(cp)
        }
        if (current.isNotEmpty()) {
            result += current.toString()
        }
        return result
    }

    private class Prepared(val card: CardText) {
        val combined: String
        val variants: Set<String>
        val tokens: Set<String>

        init {
            val rawVariants = card.prompts + card.answers
            variants = rawVariants.map(::normalized).filter { it.isNotEmpty() }.toSet()
            val joined = rawVariants.joinToString("\n")
            combined = normalized(joined)
            tokens = DuplicateDetector.tokens(joined)
        }
    }
}
