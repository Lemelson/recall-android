package com.recall.android.domain.importers

import kotlinx.serialization.Serializable

/**
 * Type-safe identifier for a card importer plugin.
 */
@Serializable
@JvmInline
value class ImporterIdentifier(val rawValue: String) {
    companion object {
        val PASTE = ImporterIdentifier("paste")
        val CSV = ImporterIdentifier("csv")
    }
}

/**
 * One imported card draft with field values keyed by `FieldDefinition.key`.
 */
@Serializable
data class ImportedCardDraft(
    val fieldValues: Map<String, String>,
    val tags: List<String> = emptyList(),
    val reverse: Boolean? = null,
)

/**
 * Details of a skipped row during import.
 */
@Serializable
data class ImportSkippedRow(
    val rowNumber: Int,
    val reason: String,
) {
    fun toWarningMessage(): String = "Row $rowNumber skipped — $reason"
}

/**
 * Result of parsing an import source.
 */
@Serializable
data class ImportResult(
    val cards: List<ImportedCardDraft>,
    val skippedRows: List<ImportSkippedRow> = emptyList(),
    val warnings: List<String> = skippedRows.map { it.toWarningMessage() },
) {
    /**
     * Compact UI summary matching iOS `ImportResult.warningSummary`:
     * e.g. `"3 rows skipped — missing back"` when all rows share the same reason,
     * or `"3 rows skipped"` when reasons differ.
     */
    val warningSummary: String?
        get() {
            if (warnings.isEmpty()) return null
            val base = if (warnings.size == 1) "1 row skipped" else "${warnings.size} rows skipped"
            val reasons = warnings.mapNotNull { warning ->
                val idx = warning.indexOf(" — ")
                if (idx >= 0) warning.substring(idx + 3) else null
            }
            if (reasons.size == warnings.size) {
                val distinct = reasons.toSet()
                if (distinct.size == 1) {
                    return "$base — ${distinct.first()}"
                }
            }
            return base
        }
}

/**
 * Parsing options for text/CSV importers.
 */
data class ImportOptions(
    val fieldSeparator: Char = '\t',
    val rowSeparator: Char = '\n',
    val fieldKeys: List<String> = listOf("front", "back"),
    val skipsHeaderRow: Boolean = false,
    val requiredFieldKeys: List<String> = emptyList(),
    val fieldDisplayNames: Map<String, String> = emptyMap(),
) {
    fun displayName(key: String): String = fieldDisplayNames[key] ?: key

    /**
     * Returns the first missing/blank required field key, or null if valid.
     * Trims newlines too so quoted CSV cells containing only line breaks count as empty.
     */
    fun missingRequiredKey(values: Map<String, String>): String? =
        requiredFieldKeys.firstOrNull { key -> (values[key] ?: "").trim().isEmpty() }
}

sealed class ImportException(message: String) : Exception(message) {
    class Empty : ImportException("Import input is empty.")
    class NoUsableRows : ImportException("No usable card rows were found.")
}

/**
 * Contract for text/tabular card importers.
 */
interface CardImporter {
    val identifier: ImporterIdentifier
    val displayName: String
    val fileExtensions: List<String>

    @Throws(ImportException::class)
    fun parse(text: String, options: ImportOptions = ImportOptions()): ImportResult
}

/**
 * Thread-safe registry of card importers.
 */
class ImporterRegistry {
    private val lock = Any()
    private val storage = LinkedHashMap<ImporterIdentifier, CardImporter>()

    fun register(importer: CardImporter) {
        synchronized(lock) {
            storage[importer.identifier] = importer
        }
    }

    fun importer(id: ImporterIdentifier): CardImporter? =
        synchronized(lock) { storage[id] }

    val all: List<CardImporter>
        get() = synchronized(lock) { storage.values.toList() }

    fun registerBuiltins() {
        register(PasteImporter())
        register(CSVImporter())
    }

    companion object {
        val shared: ImporterRegistry = ImporterRegistry().apply { registerBuiltins() }
    }
}
