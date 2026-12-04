package com.recall.android.domain.importers

/**
 * Paste / Quizlet text importer: one row per card, fields separated by tab/comma/semicolon
 * or custom separator. Extra columns are joined into the last field.
 * Exact 1:1 port of iOS `PasteImporter.swift`.
 */
class PasteImporter : CardImporter {
    override val identifier: ImporterIdentifier = ImporterIdentifier.PASTE
    override val displayName: String = "Paste notes"
    override val fileExtensions: List<String> = emptyList()

    override fun parse(text: String, options: ImportOptions): ImportResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) throw ImportException.Empty()

        val rawRows = splitRows(trimmed, options.rowSeparator).toMutableList()
        if (options.skipsHeaderRow && rawRows.isNotEmpty()) {
            rawRows.removeAt(0)
        }

        val keys = options.fieldKeys.ifEmpty { listOf("front", "back") }
        val cards = mutableListOf<ImportedCardDraft>()
        val skipped = mutableListOf<ImportSkippedRow>()

        rawRows.forEachIndexed { index, row ->
            val line = row.trim(' ', '\r')
            if (line.isEmpty()) return@forEachIndexed

            var columns = line.split(options.fieldSeparator).map { it.trim(' ') }
            // Fallback to common separators when configured separator didn't split multi-field rows.
            if (columns.size == 1 && keys.size > 1) {
                for (fallback in listOf('\t', ',', ';')) {
                    if (fallback == options.fieldSeparator) continue
                    val alt = line.split(fallback)
                        .filter { it.isNotEmpty() }
                        .map { it.trim(' ') }
                    if (alt.size > 1) {
                        columns = alt
                        break
                    }
                }
            }

            if (columns.none { it.isNotEmpty() }) return@forEachIndexed

            val values = LinkedHashMap<String, String>(keys.size)
            keys.forEachIndexed { i, key ->
                values[key] = if (i < keys.size - 1) {
                    if (i < columns.size) columns[i] else ""
                } else {
                    if (columns.size > i) columns.subList(i, columns.size).joinToString(" ") else ""
                }
            }

            if (values.values.none { it.isNotEmpty() }) {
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

    private fun splitRows(text: String, rowSeparator: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val isBreak = ch == rowSeparator || ch == '\n' || ch == '\r'
            if (isBreak) {
                if (current.isNotEmpty()) {
                    result += current.toString()
                    current.setLength(0)
                }
                if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') {
                    i++
                }
            } else {
                current.append(ch)
            }
            i++
        }
        if (current.isNotEmpty()) {
            result += current.toString()
        }
        return result
    }
}
