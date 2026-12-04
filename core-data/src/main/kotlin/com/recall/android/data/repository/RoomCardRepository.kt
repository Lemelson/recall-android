package com.recall.android.data.repository

import androidx.room.withTransaction
import com.recall.android.data.local.CardEntity
import com.recall.android.data.local.EntityMappers
import com.recall.android.data.local.EntityMappers.toDomain
import com.recall.android.data.local.RecallDatabase
import com.recall.android.data.local.ReviewStateEntity
import com.recall.android.domain.model.Card
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.CardWithReviewStates
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.NoteTypeRegistry
import com.recall.android.domain.model.ReviewDirection
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.scheduling.SchedulerIdentifier
import com.recall.android.domain.scheduling.SchedulerRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.Normalizer
import java.util.UUID

sealed class CardRepositoryException(message: String) : Exception(message) {
    class MissingRequiredField(val fieldDisplayName: String) :
        CardRepositoryException("A card is missing the required \"$fieldDisplayName\" field.")

    class DuplicateCard : CardRepositoryException("This card is already in the deck.")

    class IncompatibleDeck :
        CardRepositoryException("Cards can only be moved to a deck that uses the same card template.")

    class NotFound(val id: String) : CardRepositoryException("Record not found: $id")
}

class RoomCardRepository(
    private val db: RecallDatabase,
    private val schedulers: SchedulerRegistry = SchedulerRegistry.shared,
    private val noteTypes: NoteTypeRegistry = NoteTypeRegistry.shared,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : CardRepository {
    private val deckDao = db.deckDao()
    private val cardDao = db.cardDao()
    private val reviewStateDao = db.reviewStateDao()
    private val reviewLogDao = db.reviewLogDao()

    override fun observeCards(deckId: String): Flow<List<CardWithReviewStates>> =
        cardDao.observeCardsWithStates(deckId).map { list -> list.map { it.toDomain() } }

    override fun observeCard(cardId: String): Flow<CardWithReviewStates?> =
        cardDao.observeCardWithStates(cardId).map { it?.toDomain() }

    override suspend fun getCard(cardId: String): CardWithReviewStates? =
        cardDao.getCardWithStates(cardId)?.toDomain()

    suspend fun searchCards(deckId: String, query: String): List<CardWithReviewStates> {
        val trimmed = query.trim().lowercase()
        val all = cardDao.getCardsWithStatesByDeck(deckId).map { it.toDomain() }
        if (trimmed.isEmpty()) return all
        return all.filter { item ->
            item.card.fieldValues.values.any { it.text.lowercase().contains(trimmed) } ||
                item.card.tags.any { it.lowercase().contains(trimmed) }
        }
    }

    override suspend fun addCard(
        deckId: String,
        fieldValues: CardFieldValues,
        reverse: Boolean,
        tags: List<String>,
    ): Card = db.withTransaction {
        val deck = deckDao.getDeck(deckId) ?: throw CardRepositoryException.NotFound(deckId)
        val noteTypeId = NoteTypeIdentifier(deck.noteTypeId)
        val blueprint = noteTypes.blueprintOrBasic(noteTypeId)
        validateRequiredFields(fieldValues, blueprint)

        val candidateSig = signature(fieldValues, blueprint)
        val existingCards = cardDao.getCardsWithStatesByDeck(deckId)
        if (existingCards.any { signature(EntityMappers.decodeFieldValues(it.card.fieldValuesJson), blueprint) == candidateSig }) {
            throw CardRepositoryException.DuplicateCard()
        }

        val now = nowProvider()
        val cardId = UUID.randomUUID().toString()
        val cleanedTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cardEntity = CardEntity(
            id = cardId,
            deckId = deckId,
            createdAtMillis = now,
            updatedAtMillis = now,
            noteTypeId = deck.noteTypeId,
            fieldValuesJson = EntityMappers.encodeFieldValues(fieldValues),
            tagsJson = EntityMappers.encodeTags(cleanedTags),
            isFrozen = false,
        )
        cardDao.upsert(cardEntity)

        val scheduler = schedulers.schedulerOrDefault(SchedulerIdentifier(deck.schedulerType))
        val directions = buildList {
            add(ReviewDirection.FORWARD)
            if (reverse && blueprint.supportsReverse) add(ReviewDirection.REVERSE)
        }
        val states = directions.map { direction ->
            val snapshot = scheduler.newReviewState(now)
            ReviewStateEntity(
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
        reviewStateDao.upsertAll(states)
        deckDao.touch(deckId, now)
        cardEntity.toDomain()
    }

    override suspend fun addCards(
        deckId: String,
        rows: List<CardFieldValues>,
        reverse: Boolean,
        tagsByRow: List<List<String>>,
    ): Int = db.withTransaction {
        if (rows.isEmpty()) return@withTransaction 0
        val deck = deckDao.getDeck(deckId) ?: throw CardRepositoryException.NotFound(deckId)
        val noteTypeId = NoteTypeIdentifier(deck.noteTypeId)
        val blueprint = noteTypes.blueprintOrBasic(noteTypeId)
        val scheduler = schedulers.schedulerOrDefault(SchedulerIdentifier(deck.schedulerType))

        for (values in rows) {
            validateRequiredFields(values, blueprint)
        }

        val knownSignatures = cardDao.getCardsWithStatesByDeck(deckId)
            .mapTo(HashSet()) { signature(EntityMappers.decodeFieldValues(it.card.fieldValuesJson), blueprint) }

        val uniqueRows = ArrayList<Pair<CardFieldValues, List<String>>>(rows.size)
        rows.forEachIndexed { idx, values ->
            val sig = signature(values, blueprint)
            if (knownSignatures.add(sig)) {
                val rowTags = tagsByRow.getOrNull(idx).orEmpty()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                uniqueRows += values to rowTags
            }
        }
        if (uniqueRows.isEmpty()) return@withTransaction 0

        val directions = buildList {
            add(ReviewDirection.FORWARD)
            if (reverse && blueprint.supportsReverse) add(ReviewDirection.REVERSE)
        }
        val now = nowProvider()
        val cardEntities = ArrayList<CardEntity>(uniqueRows.size)
        val stateEntities = ArrayList<ReviewStateEntity>(uniqueRows.size * directions.size)

        uniqueRows.forEachIndexed { idx, (values, rowTags) ->
            val cardId = UUID.randomUUID().toString()
            val ts = now + idx
            cardEntities += CardEntity(
                id = cardId,
                deckId = deckId,
                createdAtMillis = ts,
                updatedAtMillis = ts,
                noteTypeId = deck.noteTypeId,
                fieldValuesJson = EntityMappers.encodeFieldValues(values),
                tagsJson = EntityMappers.encodeTags(rowTags),
                isFrozen = false,
            )
            for (direction in directions) {
                val snapshot = scheduler.newReviewState(ts)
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

        cardDao.upsertAll(cardEntities)
        reviewStateDao.upsertAll(stateEntities)
        deckDao.touch(deckId, now)
        uniqueRows.size
    }

    override suspend fun updateCard(
        cardId: String,
        fieldValues: CardFieldValues,
        tags: List<String>?,
    ) {
        db.withTransaction {
            val existing = cardDao.getCard(cardId) ?: throw CardRepositoryException.NotFound(cardId)
            val blueprint = noteTypes.blueprintOrBasic(NoteTypeIdentifier(existing.noteTypeId))
            validateRequiredFields(fieldValues, blueprint)

            val candidateSig = signature(fieldValues, blueprint)
            val deckCards = cardDao.getCardsWithStatesByDeck(existing.deckId)
            if (deckCards.any {
                    it.card.id != cardId &&
                        signature(EntityMappers.decodeFieldValues(it.card.fieldValuesJson), blueprint) == candidateSig
                }
            ) {
                throw CardRepositoryException.DuplicateCard()
            }

            val now = nowProvider()
            val updatedTagsJson = if (tags != null) {
                EntityMappers.encodeTags(tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct())
            } else {
                existing.tagsJson
            }
            cardDao.update(
                existing.copy(
                    fieldValuesJson = EntityMappers.encodeFieldValues(fieldValues),
                    tagsJson = updatedTagsJson,
                    updatedAtMillis = now,
                ),
            )
            deckDao.touch(existing.deckId, now)
        }
    }

    override suspend fun moveCard(cardId: String, targetDeckId: String) {
        db.withTransaction {
            val card = cardDao.getCard(cardId) ?: throw CardRepositoryException.NotFound(cardId)
            if (card.deckId == targetDeckId) return@withTransaction
            val targetDeck = deckDao.getDeck(targetDeckId)
                ?: throw CardRepositoryException.NotFound(targetDeckId)
            if (card.noteTypeId != targetDeck.noteTypeId) {
                throw CardRepositoryException.IncompatibleDeck()
            }
            val blueprint = noteTypes.blueprintOrBasic(NoteTypeIdentifier(targetDeck.noteTypeId))
            val candidateSig = signature(EntityMappers.decodeFieldValues(card.fieldValuesJson), blueprint)
            val targetCards = cardDao.getCardsWithStatesByDeck(targetDeckId)
            if (targetCards.any {
                    it.card.id != cardId &&
                        signature(EntityMappers.decodeFieldValues(it.card.fieldValuesJson), blueprint) == candidateSig
                }
            ) {
                throw CardRepositoryException.DuplicateCard()
            }

            val now = nowProvider()
            cardDao.moveCard(cardId, targetDeckId, now)
            reviewStateDao.updateDeckIdForCard(cardId, targetDeckId)
            deckDao.touch(card.deckId, now)
            deckDao.touch(targetDeckId, now)
        }
    }

    override suspend fun setFrozen(cardId: String, frozen: Boolean) {
        db.withTransaction {
            val now = nowProvider()
            cardDao.setFrozen(cardId, frozen, now)
            reviewStateDao.setSuspendedForCard(cardId, frozen)
        }
    }

    override suspend fun resetProgress(cardId: String) {
        db.withTransaction {
            val card = cardDao.getCard(cardId) ?: return@withTransaction
            val deck = deckDao.getDeck(card.deckId) ?: return@withTransaction
            val scheduler = schedulers.schedulerOrDefault(SchedulerIdentifier(deck.schedulerType))
            val now = nowProvider()
            val states = reviewStateDao.getByCardId(cardId)
            val resetStates = states.map { state ->
                val fresh = scheduler.newReviewState(now)
                state.copy(
                    stateRaw = fresh.state.rawValue,
                    dueAtMillis = fresh.dueAtMillis,
                    intervalSeconds = fresh.intervalSeconds,
                    easeFactor = fresh.easeFactor,
                    repetitions = fresh.repetitions,
                    lapses = fresh.lapses,
                    lastReviewedAtMillis = fresh.lastReviewedAtMillis,
                    schedulerStateJson = EntityMappers.encodeDoubleMap(fresh.schedulerState),
                )
            }
            if (resetStates.isNotEmpty()) {
                reviewStateDao.upsertAll(resetStates)
            }
        }
    }

    override suspend fun deleteCard(cardId: String) {
        db.withTransaction {
            val card = cardDao.getCard(cardId)
            reviewLogDao.deleteByCardId(cardId)
            cardDao.deleteById(cardId)
            if (card != null) {
                deckDao.touch(card.deckId, nowProvider())
            }
        }
    }

    companion object {
        internal fun validateRequiredFields(values: CardFieldValues, blueprint: NoteTypeBlueprint) {
            val missing = blueprint.fields
                .filter { it.isRequired }
                .firstOrNull { values[it.key]?.isEmpty != false }
            if (missing != null) {
                throw CardRepositoryException.MissingRequiredField(missing.displayName)
            }
        }

        internal fun signature(values: CardFieldValues, blueprint: NoteTypeBlueprint): String =
            blueprint.fields.joinToString("\u001F") { field ->
                "${field.key}=${normalize(values[field.key]?.text.orEmpty())}"
            }

        private fun normalize(text: String): String {
            val nfkc = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase()
            val tokens = mutableListOf<String>()
            val current = StringBuilder()
            var i = 0
            while (i < nfkc.length) {
                val cp = nfkc.codePointAt(i)
                if (Character.isLetterOrDigit(cp)) {
                    current.appendCodePoint(cp)
                } else if (current.isNotEmpty()) {
                    tokens += current.toString()
                    current.setLength(0)
                }
                i += Character.charCount(cp)
            }
            if (current.isNotEmpty()) tokens += current.toString()
            return tokens.joinToString(" ")
        }
    }
}
