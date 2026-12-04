package com.recall.android.domain.model

import kotlinx.serialization.Serializable

/**
 * One styled run produced by [InlineMarkdown] or [ClozeParser].
 * UI layers map these immutable runs directly to Compose `AnnotatedString`.
 */
@Serializable
data class StyledSegment(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val code: Boolean = false,
    val isClozeBlank: Boolean = false,
    val isClozeRevealed: Boolean = false,
)

/**
 * One parsed Anki/Recall cloze deletion `{{cN::answer}}` or `{{cN::answer::hint}}`.
 */
@Serializable
data class ClozeDeletion(
    val startIndex: Int,
    val endIndexExclusive: Int,
    val group: Int,
    val answer: String,
    val hint: String? = null,
)

/**
 * Cloze deletion parser and renderer supporting `{{c1::answer}}` and `{{c1::answer::hint}}`.
 */
object ClozeParser {
    private val clozeRegex = Regex("""\{\{c(\d+)::(.*?)(?:::(.*?))?\}\}""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val openArtifactRegex = Regex("""\{\{c\d+::""")

    fun parse(text: String): List<ClozeDeletion> =
        clozeRegex.findAll(text).mapNotNull { match ->
            val group = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val answer = match.groupValues[2]
            val rawHint = match.groups[3]?.value
            ClozeDeletion(
                startIndex = match.range.first,
                endIndexExclusive = match.range.last + 1,
                group = group,
                answer = answer,
                hint = rawHint?.takeIf { it.isNotEmpty() },
            )
        }.toList()

    fun containsCloze(text: String): Boolean = parse(text).isNotEmpty()

    fun hasNestedCloze(text: String): Boolean =
        parse(text).any { it.answer.contains("{{c") || it.hint?.contains("{{c") == true }

    /** Distinct cloze group numbers in ascending order (e.g., `[1, 2]`). */
    fun groups(text: String): List<Int> = parse(text).map { it.group }.distinct().sorted()

    /** Answers for a specific cloze group (or all groups if [activeGroup] is null). */
    fun answersForGroup(text: String, activeGroup: Int? = null): List<String> =
        parse(text)
            .filter { activeGroup == null || it.group == activeGroup }
            .map { it.answer.trim() }
            .filter { it.isNotEmpty() }

    /**
     * Renders the prompt face of a cloze card.
     * Deletions matching [activeGroup] (or all deletions when [activeGroup] is null)
     * become `[hint]` or `[...]`; all other deletions reveal their answer.
     */
    fun renderPrompt(text: String, activeGroup: Int? = null): String {
        val matches = parse(text)
        if (matches.isEmpty()) {
            return if (text.contains("{{c")) stripArtifacts(text) else text
        }
        val sb = StringBuilder(text.length)
        var cursor = 0
        for (m in matches) {
            sb.append(text, cursor, m.startIndex)
            if (activeGroup == null || m.group == activeGroup) {
                sb.append('[').append(m.hint ?: "...").append(']')
            } else {
                sb.append(m.answer)
            }
            cursor = m.endIndexExclusive
        }
        sb.append(text, cursor, text.length)
        val rendered = sb.toString()
        return if (rendered.contains("{{c")) stripArtifacts(rendered) else rendered
    }

    /** Renders the answer face with every cloze deletion revealed. */
    fun renderAnswer(text: String): String {
        val matches = parse(text)
        if (matches.isEmpty()) {
            return if (text.contains("{{c")) stripArtifacts(text) else text
        }
        val sb = StringBuilder(text.length)
        var cursor = 0
        for (m in matches) {
            sb.append(text, cursor, m.startIndex)
            sb.append(m.answer)
            cursor = m.endIndexExclusive
        }
        sb.append(text, cursor, text.length)
        val rendered = sb.toString()
        return if (rendered.contains("{{c")) stripArtifacts(rendered) else rendered
    }

    /**
     * Parses cloze + inline markdown into styled segments so UI can highlight
     * active blanks (on prompt) or revealed cloze answers (on answer).
     */
    fun renderSegments(
        text: String,
        activeGroup: Int? = null,
        revealed: Boolean = false,
    ): List<StyledSegment> {
        val matches = parse(text)
        if (matches.isEmpty()) {
            val cleaned = if (text.contains("{{c")) stripArtifacts(text) else text
            return InlineMarkdown.parse(cleaned)
        }
        val result = mutableListOf<StyledSegment>()
        var cursor = 0
        for (m in matches) {
            if (m.startIndex > cursor) {
                result += InlineMarkdown.parse(text.substring(cursor, m.startIndex))
            }
            val isTarget = activeGroup == null || m.group == activeGroup
            when {
                isTarget && !revealed -> {
                    result += StyledSegment(
                        text = "[${m.hint ?: "..."}]",
                        bold = true,
                        isClozeBlank = true,
                    )
                }
                isTarget && revealed -> {
                    result += InlineMarkdown.parse(m.answer).map {
                        it.copy(bold = true, isClozeRevealed = true)
                    }
                }
                else -> {
                    result += InlineMarkdown.parse(m.answer)
                }
            }
            cursor = m.endIndexExclusive
        }
        if (cursor < text.length) {
            result += InlineMarkdown.parse(text.substring(cursor))
        }
        return result
    }

    /** Removes broken cloze markup fragments (`{{cN::` without close and dangling `}}`). */
    fun stripArtifacts(text: String): String =
        text.replace(openArtifactRegex, "").replace("}}", "")
}

/**
 * Safe, presentation-only inline Markdown parser for card text.
 *
 * Interprets only `***bold italic***`, `**bold**`, `*italic*`, `_italic_`, and `` `code` ``.
 * Never interprets block syntax (headings, lists, blockquotes), HTML, links, images,
 * or strikethrough. Whitespace is preserved because it is meaningful in language examples.
 */
object InlineMarkdown {
    private val linkOrImageRegex = Regex("""!?\[[^\]]*\]\([^)]+\)""")
    private val strikethroughRegex = Regex("""~~.+?~~""")

    /**
     * Parses [source] into a list of [StyledSegment]s.
     * Unsupported syntax (links, images, strikethrough) falls back to literal text
     * so untrusted or imported text cannot inject unexpected formatting.
     */
    fun parse(source: String): List<StyledSegment> {
        if (source.isEmpty()) return emptyList()
        if (linkOrImageRegex.containsMatchIn(source) || strikethroughRegex.containsMatchIn(source)) {
            return listOf(StyledSegment(text = source))
        }

        val segments = mutableListOf<StyledSegment>()
        val plainBuffer = StringBuilder()
        var i = 0
        val n = source.length

        fun flushPlain() {
            if (plainBuffer.isNotEmpty()) {
                segments += StyledSegment(text = plainBuffer.toString())
                plainBuffer.setLength(0)
            }
        }

        while (i < n) {
            // Inline code: `...` (no nesting inside code spans)
            if (source[i] == '`') {
                val end = source.indexOf('`', i + 1)
                if (end > i + 1) {
                    flushPlain()
                    segments += StyledSegment(text = source.substring(i + 1, end), code = true)
                    i = end + 1
                    continue
                }
            }

            // Bold italic: ***...*** or ___...___
            if (source.startsWith("***", i) || source.startsWith("___", i)) {
                val delim = source.substring(i, i + 3)
                val end = findClosingDelimiter(source, delim, i + 3)
                if (end != -1) {
                    flushPlain()
                    segments += StyledSegment(
                        text = source.substring(i + 3, end),
                        bold = true,
                        italic = true,
                    )
                    i = end + 3
                    continue
                }
            }

            // Bold: **...** or __...__
            if (source.startsWith("**", i) || source.startsWith("__", i)) {
                val delim = source.substring(i, i + 2)
                val end = findClosingDelimiter(source, delim, i + 2)
                if (end != -1) {
                    flushPlain()
                    segments += StyledSegment(
                        text = source.substring(i + 2, end),
                        bold = true,
                    )
                    i = end + 2
                    continue
                }
            }

            // Italic: *...* or _..._ (avoid matching intraword snake_case underscores)
            if (source[i] == '*' || source[i] == '_') {
                val ch = source[i]
                val prevIsWord = i > 0 && source[i - 1].isLetterOrDigit()
                val nextIsSpace = i + 1 >= n || source[i + 1].isWhitespace()
                if (!(ch == '_' && prevIsWord) && !nextIsSpace) {
                    val end = findSingleDelimiter(source, ch, i + 1)
                    if (end != -1) {
                        flushPlain()
                        segments += StyledSegment(
                            text = source.substring(i + 1, end),
                            italic = true,
                        )
                        i = end + 1
                        continue
                    }
                }
            }

            plainBuffer.append(source[i])
            i++
        }

        flushPlain()
        return segments
    }

    /** Strips inline markdown markers and returns plain readable text. */
    fun plainText(source: String): String = parse(source).joinToString("") { it.text }

    private fun findClosingDelimiter(source: String, delim: String, startIndex: Int): Int {
        val idx = source.indexOf(delim, startIndex)
        if (idx <= startIndex) return -1
        // Reject empty or whitespace-only delimited span
        if (source.substring(startIndex, idx).isBlank()) return -1
        return idx
    }

    private fun findSingleDelimiter(source: String, ch: Char, startIndex: Int): Int {
        var idx = startIndex
        while (idx < source.length) {
            if (source[idx] == ch) {
                val nextSame = idx + 1 < source.length && source[idx + 1] == ch
                val prevSame = idx > startIndex && source[idx - 1] == ch
                val prevSpace = source[idx - 1].isWhitespace()
                val nextIsWord = idx + 1 < source.length && source[idx + 1].isLetterOrDigit()
                if (!nextSame && !prevSame && !prevSpace && !(ch == '_' && nextIsWord) && idx > startIndex) {
                    return idx
                }
            }
            idx++
        }
        return -1
    }
}
