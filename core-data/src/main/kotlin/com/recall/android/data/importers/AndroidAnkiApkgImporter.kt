package com.recall.android.data.importers

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.recall.android.domain.importers.AnkiExtractionResult
import com.recall.android.domain.importers.AnkiImportMapper
import com.recall.android.domain.importers.AnkiImportedNote
import com.recall.android.domain.repository.AnkiApkgImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

sealed class AnkiImportException(message: String) : Exception(message) {
    class NotAZip : AnkiImportException("This file doesn't look like an Anki export (.apkg).")
    class NewFormatUnsupported : AnkiImportException(
        "This export uses Anki's new format. In Anki, re-export with \"Support older Anki versions\" enabled and try again.",
    )
    class CollectionMissing : AnkiImportException("No card collection found inside the file.")
    class Database(detail: String) : AnkiImportException("Couldn't read the Anki database ($detail).")
    class Empty : AnkiImportException("The deck contains no readable cards.")
}

/**
 * Extracts legacy Anki `.apkg` / `.colpkg` archives (ZIP + SQLite `collection.anki21` / `collection.anki2`)
 * with 1:1 parity to iOS `AnkiPackage.swift`.
 */
class AndroidAnkiApkgImporter(
    private val context: Context,
) : AnkiApkgImporter {

    override suspend fun extract(apkgBytes: ByteArray): AnkiExtractionResult = withContext(Dispatchers.IO) {
        val collectionBytes = extractCollectionSqlite(apkgBytes)
        val tempFile = File(context.cacheDir, "anki-import-${UUID.randomUUID()}.sqlite")
        try {
            tempFile.writeBytes(collectionBytes)
            val result = readCollectionSqlite(tempFile)
            if (result.notes.isEmpty()) {
                throw AnkiImportException.Empty()
            }
            result
        } finally {
            tempFile.delete()
            File("${tempFile.absolutePath}-wal").delete()
            File("${tempFile.absolutePath}-shm").delete()
            File("${tempFile.absolutePath}-journal").delete()
        }
    }

    private fun extractCollectionSqlite(apkgBytes: ByteArray): ByteArray {
        if (apkgBytes.size < 4 || apkgBytes[0] != 0x50.toByte() || apkgBytes[1] != 0x4B.toByte()) {
            throw AnkiImportException.NotAZip()
        }
        var modernBytes: ByteArray? = null
        var legacyBytes: ByteArray? = null
        var hasNewZstdFormat = false
        var sawAnyEntry = false

        try {
            ZipInputStream(ByteArrayInputStream(apkgBytes)).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    sawAnyEntry = true
                    val name = entry.name
                    when {
                        name == "collection.anki21" -> modernBytes = zis.readBytes()
                        name == "collection.anki2" -> legacyBytes = zis.readBytes()
                        name == "collection.anki21b" -> hasNewZstdFormat = true
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (_: ZipException) {
            throw AnkiImportException.NotAZip()
        }

        if (!sawAnyEntry) throw AnkiImportException.NotAZip()
        return modernBytes
            ?: legacyBytes
            ?: if (hasNewZstdFormat) {
                throw AnkiImportException.NewFormatUnsupported()
            } else {
                throw AnkiImportException.CollectionMissing()
            }
    }

    private fun readCollectionSqlite(dbFile: File): AnkiExtractionResult {
        val db = try {
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            )
        } catch (e: Exception) {
            throw AnkiImportException.Database(e.message ?: "can't open")
        }

        return db.use { database ->
            val notes = mutableListOf<AnkiImportedNote>()
            val warnings = mutableListOf<String>()
            var mediaSkipped = 0
            var blankFirstField = 0

            try {
                database.rawQuery("SELECT flds FROM notes", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val rawFlds = cursor.getString(0) ?: continue
                        val parsed = AnkiImportMapper.parseRawAnkiNoteFields(rawFlds)
                        if (parsed.blankFirstFieldWithBack) {
                            blankFirstField += 1
                            continue
                        }
                        if (parsed.notes.isEmpty()) continue
                        if (parsed.hadMedia) mediaSkipped += 1
                        notes += parsed.notes
                        warnings += parsed.warnings
                    }
                }
            } catch (e: Exception) {
                throw AnkiImportException.Database(e.message ?: "failed reading notes")
            }

            if (blankFirstField > 0) {
                warnings += if (blankFirstField == 1) {
                    "1 card skipped — its first field is empty"
                } else {
                    "$blankFirstField cards skipped — their first field is empty"
                }
            }

            val deckCount = readDeckCount(database)
            AnkiExtractionResult(
                notes = notes,
                mediaSkippedCount = mediaSkipped,
                deckCount = deckCount,
                warnings = warnings,
            )
        }
    }

    private fun readDeckCount(database: SQLiteDatabase): Int = runCatching {
        database.rawQuery("SELECT COUNT(DISTINCT did) FROM cards", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0).coerceAtLeast(1) else 1
        }
    }.getOrDefault(1)
}
