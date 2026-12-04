package com.recall.android.data.repository

import androidx.room.withTransaction
import com.recall.android.data.local.CardEntity
import com.recall.android.data.local.DeckEntity
import com.recall.android.data.local.EntityMappers
import com.recall.android.data.local.EntityMappers.toDomain
import com.recall.android.data.local.EntityMappers.toEntity
import com.recall.android.data.local.RecallDatabase
import com.recall.android.data.local.ReviewStateEntity
import com.recall.android.data.local.StarterDecksCatalog
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.NoteTypeRegistry
import com.recall.android.domain.model.ReviewDirection
import com.recall.android.domain.model.SharedDeckPayload
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.scheduling.LearningAlgorithmPreset
import com.recall.android.domain.scheduling.SchedulerConfig
import com.recall.android.domain.scheduling.SchedulerIdentifier
import com.recall.android.domain.scheduling.SchedulerRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class RoomDeckRepository(
    private val db: RecallDatabase,
    private val schedulers: SchedulerRegistry = SchedulerRegistry.shared,
    private val noteTypes: NoteTypeRegistry = NoteTypeRegistry.shared,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : DeckRepository {
    private val deckDao = db.deckDao()
    private val cardDao = db.cardDao()
    private val reviewStateDao = db.reviewStateDao()
    private val reviewLogDao = db.reviewLogDao()
    private val socialDao = db.socialDao()

    override fun observeDecks(includeArchived: Boolean): Flow<List<Deck>> {
        val source = if (includeArchived) deckDao.observeAllDecks() else deckDao.observeActiveDecks()
        return source.map { entities -> entities.map { it.toDomain() } }
    }

    override fun observeDeck(deckId: String): Flow<Deck?> =
        deckDao.observeDeck(deckId).map { it?.toDomain() }

    override suspend fun getDeck(deckId: String): Deck? =
        deckDao.getDeck(deckId)?.toDomain()

    suspend fun searchDecks(query: String): List<Deck> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return deckDao.getAllDecks().filter { !it.isArchived }.map { it.toDomain() }
        return deckDao.searchActiveDecks(trimmed).map { it.toDomain() }
    }

    override suspend fun createDeck(
        name: String,
        schedulerType: SchedulerIdentifier,
        noteTypeId: NoteTypeIdentifier,
        newCardsPerDayLimit: Int,
        reviewsPerDayLimit: Int,
        colorHex: String?,
    ): Deck {
        val scheduler = schedulers.schedulerOrDefault(schedulerType)
        val blueprint = noteTypes.blueprintOrBasic(noteTypeId)
        val now = nowProvider()
        val deck = Deck(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { "Untitled Deck" },
            createdAtMillis = now,
            updatedAtMillis = now,
            newCardsPerDayLimit = newCardsPerDayLimit.coerceAtLeast(0),
            reviewsPerDayLimit = reviewsPerDayLimit.coerceAtLeast(0),
            colorHex = colorHex,
            schedulerType = scheduler.identifier,
            schedulerConfig = scheduler.defaultConfig,
            noteTypeId = blueprint.id,
        )
        deckDao.upsert(deck.toEntity())
        return deck
    }

    override suspend fun renameDeck(deckId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        deckDao.rename(deckId, trimmed, nowProvider())
    }

    override suspend fun updateDeckOptions(
        deckId: String,
        schedulerType: SchedulerIdentifier,
        schedulerConfig: SchedulerConfig,
        newCardsPerDayLimit: Int,
        reviewsPerDayLimit: Int,
        colorHex: String?,
    ) {
        val existing = deckDao.getDeck(deckId) ?: return
        val scheduler = schedulers.schedulerOrDefault(schedulerType)
        val updated = existing.copy(
            schedulerType = scheduler.identifier.rawValue,
            schedulerConfigJson = EntityMappers.encodeSchedulerConfig(schedulerConfig),
            newCardsPerDayLimit = newCardsPerDayLimit.coerceAtLeast(0),
            reviewsPerDayLimit = reviewsPerDayLimit.coerceAtLeast(0),
            colorHex = colorHex ?: existing.colorHex,
            updatedAtMillis = nowProvider(),
        )
        deckDao.upsert(updated)
    }

    override suspend fun applyPreset(deckId: String, preset: LearningAlgorithmPreset) {
        val existing = deckDao.getDeck(deckId) ?: return
        val scheduler = schedulers.schedulerOrDefault(preset.id)
        val updated = existing.copy(
            schedulerType = scheduler.identifier.rawValue,
            schedulerConfigJson = EntityMappers.encodeSchedulerConfig(scheduler.defaultConfig),
            newCardsPerDayLimit = preset.recommendedNewCardsPerDay ?: existing.newCardsPerDayLimit,
            updatedAtMillis = nowProvider(),
        )
        deckDao.upsert(updated)
    }

    override suspend fun setArchived(deckId: String, archived: Boolean) {
        deckDao.setArchived(deckId, archived, nowProvider())
    }

    override suspend fun duplicateDeck(deckId: String): Deck = db.withTransaction {
        val source = deckDao.getDeck(deckId)
            ?: throw IllegalArgumentException("Deck not found: $deckId")
        val existingNames = deckDao.getAllDeckNames().toSet()
        val copyName = duplicateName(source.name, existingNames)
        val now = nowProvider()
        val copyId = UUID.randomUUID().toString()
        val copyEntity = source.copy(
            id = copyId,
            name = copyName,
            createdAtMillis = now,
            updatedAtMillis = now,
            isPublished = false,
            publishedAtMillis = null,
            shareCode = null,
            sharedAtMillis = null,
            sourceLibraryId = null,
            ratingSum = 0,
            ratingCount = 0,
            studiersCount = 0,
        )
        deckDao.upsert(copyEntity)

        val scheduler = schedulers.schedulerOrDefault(SchedulerIdentifier(copyEntity.schedulerType))
        val cardsWithStates = cardDao.getCardsWithStatesByDeck(deckId)
        val newCards = ArrayList<CardEntity>(cardsWithStates.size)
        val newStates = ArrayList<ReviewStateEntity>(cardsWithStates.size * 2)

        for (item in cardsWithStates) {
            val newCardId = UUID.randomUUID().toString()
            newCards += item.card.copy(
                id = newCardId,
                deckId = copyId,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
            val directions = item.reviewStates
                .map { ReviewDirection.fromRaw(it.directionRaw) ?: ReviewDirection.FORWARD }
                .distinct()
                .sortedBy { it.rawValue }
                .ifEmpty { listOf(ReviewDirection.FORWARD) }

            for (direction in directions) {
                val snapshot = scheduler.newReviewState(now)
                newStates += ReviewStateEntity(
                    id = UUID.randomUUID().toString(),
                    cardId = newCardId,
                    deckId = copyId,
                    directionRaw = direction.rawValue,
                    isSuspended = item.card.isFrozen,
                    stateRaw = snapshot.state.rawValue,
                    dueAtMillis = snapshot.dueAtMillis,
                    intervalSeconds = snapshot.intervalSeconds,
                    easeFactor = snapshot.easeFactor,
                    repetitions = snapshot.repetitions,
                    lapses = snapshot.lapses,
                    lastReviewedAtMillis = snapshot.lastReviewedAtMillis,
                    schedulerStateJson = EntityMappers.encodeDoubleMap(snapshot.schedulerState),
                )
            }
        }
        if (newCards.isNotEmpty()) cardDao.upsertAll(newCards)
        if (newStates.isNotEmpty()) reviewStateDao.upsertAll(newStates)
        copyEntity.toDomain()
    }

    override suspend fun deleteDeck(deckId: String) {
        db.withTransaction {
            reviewLogDao.deleteByDeckId(deckId)
            socialDao.deletePublishedDeckByDeckId(deckId)
            deckDao.deleteById(deckId)
        }
    }

    /**
     * Installs a bundled starter deck by catalog ID into Room as a full local deck.
     */
    suspend fun installStarterDeck(catalogDeckId: String): Deck {
        val entry = StarterDecksCatalog.deckById(catalogDeckId)
            ?: throw IllegalArgumentException("Starter deck not found: $catalogDeckId")
        val payload = entry.payload
            ?: throw IllegalStateException("Starter deck has no payload: $catalogDeckId")
        return installPayload(payload, sourceLibraryId = entry.id, colorHex = formatColorHex(entry.tintHex))
    }

    /**
     * Installs a portable [SharedDeckPayload] as a new local deck in one atomic transaction.
     */
    suspend fun installPayload(
        payload: SharedDeckPayload,
        sourceLibraryId: String? = null,
        colorHex: String? = null,
    ): Deck = db.withTransaction {
        val unsupported = payload.unsupportedFormatVersion
        if (unsupported != null) {
            throw DeckImportException.UnsupportedFormatVersion(unsupported)
        }
        val noteTypeId = NoteTypeIdentifier(payload.noteTypeId)
        val blueprint = noteTypes.blueprint(noteTypeId)
            ?: throw DeckImportException.UnsupportedNoteType(payload.noteTypeId)
        if (payload.cards.isEmpty()) {
            throw DeckImportException.EmptyDeck()
        }
        val requiredFields = blueprint.fields.filter { it.isRequired }
        payload.cards.forEachIndexed { idx, row ->
            val missing = requiredFields.firstOrNull { field ->
                row.fields[field.key]?.trim().isNullOrEmpty()
            }
            if (missing != null) {
                throw DeckImportException.MissingRequiredField(idx + 1, missing.displayName)
            }
        }
        val newLimit = payload.newCardsPerDayLimit ?: 20
        val reviewLimit = payload.reviewsPerDayLimit ?: 0
        if (newLimit < 0) throw DeckImportException.InvalidDailyLimit("new-card", newLimit)
        if (reviewLimit < 0) throw DeckImportException.InvalidDailyLimit("review", reviewLimit)

        val scheduler = schedulers.schedulerOrDefault(SchedulerIdentifier(payload.schedulerType))
        val existingNames = deckDao.getAllDeckNames().toSet()
        val uniqueDeckName = uniqueInstallName(payload.name.trim().ifEmpty { "Imported Deck" }, existingNames)
        val now = nowProvider()
        val deckId = UUID.randomUUID().toString()

        val deckEntity = DeckEntity(
            id = deckId,
            name = uniqueDeckName,
            createdAtMillis = now,
            updatedAtMillis = now,
            newCardsPerDayLimit = newLimit,
            reviewsPerDayLimit = reviewLimit,
            sourceLibraryId = sourceLibraryId,
            colorHex = colorHex,
            schedulerType = scheduler.identifier.rawValue,
            schedulerConfigJson = EntityMappers.encodeSchedulerConfig(scheduler.defaultConfig),
            noteTypeId = blueprint.id.rawValue,
        )
        deckDao.upsert(deckEntity)

        val cardEntities = ArrayList<CardEntity>(payload.cards.size)
        val stateEntities = ArrayList<ReviewStateEntity>(payload.cards.size * 2)

        payload.cards.forEachIndexed { idx, row ->
            val fieldValues = row.fields
                .filterValues { it.isNotEmpty() }
                .mapValues { (_, text) -> com.recall.android.domain.model.CardContent.text(text) }
            if (fieldValues.isEmpty()) return@forEachIndexed

            val cardId = UUID.randomUUID().toString()
            val cardTimestamp = now + idx
            cardEntities += CardEntity(
                id = cardId,
                deckId = deckId,
                createdAtMillis = cardTimestamp,
                updatedAtMillis = cardTimestamp,
                noteTypeId = blueprint.id.rawValue,
                fieldValuesJson = EntityMappers.encodeFieldValues(fieldValues),
                tagsJson = EntityMappers.encodeTags(row.tags),
                isFrozen = false,
            )

            val directions = buildList {
                add(ReviewDirection.FORWARD)
                if (row.reverse == true && blueprint.supportsReverse) {
                    add(ReviewDirection.REVERSE)
                }
            }
            for (direction in directions) {
                val snapshot = scheduler.newReviewState(cardTimestamp)
                stateEntities += ReviewStateEntity(
                    id = UUID.randomUUID().toString(),
                    cardId = cardId,
                    deckId = deckId,
                    directionRaw = direction.rawValue,
                    isSuspended = false,
                    stateRaw = snapshot.state.rawValue,
                    dueAtMillis = snapshot.dueAtMillis,
                    intervalSeconds = snapshot.intervalSeconds,
                    easeFactor = snapshot.easeFactor,
                    repetitions = snapshot.repetitions,
                    lapses = snapshot.lapses,
                    lastReviewedAtMillis = snapshot.lastReviewedAtMillis,
                    schedulerStateJson = EntityMappers.encodeDoubleMap(snapshot.schedulerState),
                )
            }
        }

        if (cardEntities.isNotEmpty()) cardDao.upsertAll(cardEntities)
        if (stateEntities.isNotEmpty()) reviewStateDao.upsertAll(stateEntities)
        deckEntity.toDomain()
    }

    /**
     * Erases all user-owned rows across all Room tables in one transaction (1:1 with iOS `DataErasureService`).
     */
    suspend fun eraseAllData() {
        db.withTransaction {
            reviewLogDao.deleteAll()
            reviewStateDao.deleteAll()
            db.studySessionDao().deleteAll()
            cardDao.deleteAll()
            deckDao.deleteAll()
            socialDao.deleteAllPublishedDecks()
            socialDao.deleteAllComments()
            socialDao.deleteAllRatings()
            db.userProfileDao().deleteAll()
            db.aiUsageDao().deleteAll()
            db.userSettingsDao().deleteAll()
        }
    }

    private fun duplicateName(name: String, existing: Set<String>): String {
        val base = "$name copy"
        if (base !in existing) return base
        var index = 2
        while ("$base $index" in existing) index += 1
        return "$base $index"
    }

    private fun uniqueInstallName(name: String, existing: Set<String>): String {
        if (name !in existing) return name
        var index = 2
        while ("$name $index" in existing) index += 1
        return "$name $index"
    }

    private fun formatColorHex(tintHex: Long): String =
        String.format("#%06X", tintHex and 0xFFFFFFL)
}

sealed class DeckImportException(message: String) : Exception(message) {
    class EmptyDeck : DeckImportException("This deck contains no cards.")
    class UnsupportedFormatVersion(val version: Int) : DeckImportException(
        "This deck was exported by a newer version of Recall (format $version). Update Recall and try again.",
    )
    class UnsupportedNoteType(val noteTypeId: String) : DeckImportException(
        "This deck uses an unsupported card template ($noteTypeId). Update Recall and try again.",
    )
    class MissingRequiredField(val cardIndex: Int, val fieldName: String) : DeckImportException(
        "Card $cardIndex is missing the required \"$fieldName\" field.",
    )
    class InvalidDailyLimit(val limitName: String, val value: Int) : DeckImportException(
        "The deck has an invalid $limitName limit ($value).",
    )
}
