package com.recall.android.domain.importers

/**
 * RFC-4180 compliant CSV/TSV importer with quoted fields, `""` escaping,
 * embedded newlines inside quoted cells, and custom separators (including Quizlet tab exports).
 * Exact 1:1 port of iOS `CSVImporter.swift`.
 */
class CSVImporter : CardImporter {
    override val identifier: ImporterIdentifier = ImporterIdentifier.CSV
    override val displayName: String = "CSV (Docs / Excel)"
    override val fileExtensions: List<String> = listOf("csv", "tsv", "txt")

    override fun parse(text: String, options: ImportOptions): ImportResult {
        if (text.trim().isEmpty()) throw ImportException.Empty()

        val rows = parseRows(text, options.fieldSeparator).toMutableList()
        if (options.skipsHeaderRow && rows.isNotEmpty()) {
            rows.removeAt(0)
        }

        val keys = options.fieldKeys.ifEmpty { listOf("front", "back") }
        val cards = mutableListOf<ImportedCardDraft>()
        val skipped = mutableListOf<ImportSkippedRow>()

        rows.forEachIndexed { index, columns ->
            if (columns.none { it.trim().isNotEmpty() }) return@forEachIndexed

            val values = LinkedHashMap<String, String>(keys.size)
            keys.forEachIndexed { i, key ->
                values[key] = if (i < columns.size) columns[i].trim(' ') else ""
            }

            if (values.values.none { it.trim().isNotEmpty() }) {
                skipped += ImportSkippedRow(rowNumber = index + 1, reason = "no data")
                return@forEachIndexed
            }

            val missing = options.missingRequiredKey(values)
            if (missing != null) {
                skipped += ImportSkippedRow(
                    rowNumber = index + 1,
                    reason = "missing ${options.displayName(missing)}",
                )
                return@forEachIndexed
            }

            cards += ImportedCardDraft(fieldValues = values)
        }

        if (cards.isEmpty() && skipped.isEmpty()) throw ImportException.NoUsableRows()
        return ImportResult(cards = cards, skippedRows = skipped)
    }

    private fun parseRows(text: String, separator: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        val field = StringBuilder()
        var insideQuotes = false
        var i = 0
        val n = text.length

        while (i < n) {
            val ch = text[i]
            if (insideQuotes) {
                if (ch == '"') {
                    if (i + 1 < n && text[i + 1] == '"') {
                        field.append('"')
                        i += 2
                    } else {
                        insideQuotes = false
                        i += 1
                    }
                } else {
                    field.append(ch)
                    i += 1
                }
            } else {
                when (ch) {
                    '"' -> {
                        insideQuotes = true
                        i += 1
                    }
                    separator -> {
                        current += field.toString()
                        field.setLength(0)
                        i += 1
                    }
                    '\r' -> {
                        current += field.toString()
                        field.setLength(0)
                        rows += current
                        current = mutableListOf()
                        i += if (i + 1 < n && text[i + 1] == '\n') 2 else 1
                    }
                    '\n' -> {
                        current += field.toString()
                        field.setLength(0)
                        rows += current
                        current = mutableListOf()
                        i += 1
                    }
                    else -> {
                        field.append(ch)
                        i += 1
                    }
                }
            }
        }

        if (field.isNotEmpty() || current.isNotEmpty()) {
            current += field.toString()
            rows += current
        }

        return rows.filter { it.isNotEmpty() }
    }
}
