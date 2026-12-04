package com.recall.android.domain.importers

import java.util.Locale

/**
 * Auto-detects column separator for file imports: first by extension (`.tsv`/`.tab` -> `\t`),
 * then by counting unquoted separators in the first non-blank line.
 * Exact 1:1 port of iOS `SeparatorSniffer.swift`.
 */
object SeparatorSniffer {
    private val tabExtensions = setOf("tsv", "tab")

    /** Candidate order matters: tab wins ties since commas/semicolons often occur inside text. */
    private val candidates = listOf('\t', ',', ';')

    fun sniff(fileExtension: String?, text: String): Char? {
        val ext = fileExtension?.trim()?.lowercase(Locale.US)?.removePrefix(".")
        if (ext != null && ext in tabExtensions) return '\t'

        val firstLine = text.lineSequence().firstOrNull { it.trim().isNotEmpty() } ?: return null

        val counts = mutableMapOf<Char, Int>()
        var insideQuotes = false
        for (ch in firstLine) {
            if (ch == '"') {
                insideQuotes = !insideQuotes
                continue
            }
            if (insideQuotes) continue
            if (ch in candidates) {
                counts[ch] = (counts[ch] ?: 0) + 1
            }
        }

        var bestSeparator: Char? = null
        var bestCount = 0
        for (candidate in candidates) {
            val count = counts[candidate] ?: 0
            if (count > bestCount) {
                bestSeparator = candidate
                bestCount = count
            }
        }
        return bestSeparator
    }
}
