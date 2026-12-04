package com.recall.android.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DeckDao {
    @Query("SELECT * FROM decks WHERE isArchived = 0 ORDER BY updatedAtMillis DESC")
    fun observeActiveDecks(): Flow<List<DeckEntity>>

    @Query("SELECT * FROM decks ORDER BY isArchived ASC, updatedAtMillis DESC")
    fun observeAllDecks(): Flow<List<DeckEntity>>

    @Query("SELECT * FROM decks WHERE id = :deckId LIMIT 1")
    fun observeDeck(deckId: String): Flow<DeckEntity?>

    @Query("SELECT * FROM decks WHERE id = :deckId LIMIT 1")
    suspend fun getDeck(deckId: String): DeckEntity?

    @Query("SELECT * FROM decks ORDER BY updatedAtMillis DESC")
    suspend fun getAllDecks(): List<DeckEntity>

    @Query("SELECT name FROM decks")
    suspend fun getAllDeckNames(): List<String>

    @Query("SELECT COUNT(*) FROM decks")
    suspend fun countDecks(): Int

    @Query("SELECT * FROM decks WHERE isArchived = 0 AND name LIKE '%' || :query || '%' ORDER BY updatedAtMillis DESC")
    suspend fun searchActiveDecks(query: String): List<DeckEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(deck: DeckEntity)

    @Update
    suspend fun update(deck: DeckEntity)

    @Query("UPDATE decks SET name = :newName, updatedAtMillis = :updatedAtMillis WHERE id = :deckId")
    suspend fun rename(deckId: String, newName: String, updatedAtMillis: Long)

    @Query("UPDATE decks SET isArchived = :archived, updatedAtMillis = :updatedAtMillis WHERE id = :deckId")
    suspend fun setArchived(deckId: String, archived: Boolean, updatedAtMillis: Long)

    @Query("UPDATE decks SET updatedAtMillis = :updatedAtMillis WHERE id = :deckId")
    suspend fun touch(deckId: String, updatedAtMillis: Long)

    @Query("DELETE FROM decks WHERE id = :deckId")
    suspend fun deleteById(deckId: String)

    @Query("DELETE FROM decks")
    suspend fun deleteAll()
}

@Dao
interface CardDao {
    @Transaction
    @Query("SELECT * FROM cards WHERE deckId = :deckId ORDER BY createdAtMillis ASC")
    fun observeCardsWithStates(deckId: String): Flow<List<CardWithStatesRelation>>

    @Transaction
    @Query("SELECT * FROM cards WHERE id = :cardId LIMIT 1")
    fun observeCardWithStates(cardId: String): Flow<CardWithStatesRelation?>

    @Transaction
    @Query("SELECT * FROM cards WHERE id = :cardId LIMIT 1")
    suspend fun getCardWithStates(cardId: String): CardWithStatesRelation?

    @Transaction
    @Query("SELECT * FROM cards WHERE deckId = :deckId ORDER BY createdAtMillis ASC")
    suspend fun getCardsWithStatesByDeck(deckId: String): List<CardWithStatesRelation>

    @Transaction
    @Query("SELECT * FROM cards ORDER BY createdAtMillis ASC")
    fun observeAllCardsWithStates(): Flow<List<CardWithStatesRelation>>

    @Query("SELECT * FROM cards WHERE id = :cardId LIMIT 1")
    suspend fun getCard(cardId: String): CardEntity?

    @Query("SELECT COUNT(*) FROM cards WHERE deckId = :deckId")
    suspend fun countCardsInDeck(deckId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(card: CardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(cards: List<CardEntity>)

    @Update
    suspend fun update(card: CardEntity)

    @Query("UPDATE cards SET deckId = :targetDeckId, updatedAtMillis = :updatedAtMillis WHERE id = :cardId")
    suspend fun moveCard(cardId: String, targetDeckId: String, updatedAtMillis: Long)

    @Query("UPDATE cards SET isFrozen = :frozen, updatedAtMillis = :updatedAtMillis WHERE id = :cardId")
    suspend fun setFrozen(cardId: String, frozen: Boolean, updatedAtMillis: Long)

    @Query("DELETE FROM cards WHERE id = :cardId")
    suspend fun deleteById(cardId: String)

    @Query("DELETE FROM cards")
    suspend fun deleteAll()
}

@Dao
interface ReviewStateDao {
    @Query("SELECT * FROM review_states WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ReviewStateEntity?

    @Query("SELECT * FROM review_states WHERE cardId = :cardId")
    suspend fun getByCardId(cardId: String): List<ReviewStateEntity>

    @Query("SELECT * FROM review_states WHERE deckId = :deckId")
    fun observeByDeck(deckId: String): Flow<List<ReviewStateEntity>>

    @Query(
        """
        SELECT rs.* FROM review_states rs
        INNER JOIN decks d ON d.id = rs.deckId
        WHERE d.isArchived = 0 AND rs.isSuspended = 0 AND rs.stateRaw != 'notStudied'
        """,
    )
    fun observeScheduledActiveStates(): Flow<List<ReviewStateEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM review_states
        WHERE deckId = :deckId AND isSuspended = 0 AND stateRaw = 'learning' AND dueAtMillis <= :nowMillis
        """,
    )
    suspend fun countDueLearning(deckId: String, nowMillis: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM review_states
        WHERE deckId = :deckId AND isSuspended = 0
          AND (stateRaw = 'review' OR stateRaw = 'mastered') AND dueAtMillis <= :nowMillis
        """,
    )
    suspend fun countDueReview(deckId: String, nowMillis: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM review_states
        WHERE deckId = :deckId AND isSuspended = 0 AND stateRaw = 'notStudied'
        """,
    )
    suspend fun countNotStudied(deckId: String): Int

    @Query(
        """
        SELECT * FROM review_states
        WHERE deckId = :deckId AND isSuspended = 0 AND stateRaw = 'learning' AND dueAtMillis <= :nowMillis
        ORDER BY dueAtMillis ASC
        """,
    )
    suspend fun getDueLearning(deckId: String, nowMillis: Long): List<ReviewStateEntity>

    @Query(
        """
        SELECT * FROM review_states
        WHERE deckId = :deckId AND isSuspended = 0
          AND (stateRaw = 'review' OR stateRaw = 'mastered') AND dueAtMillis <= :nowMillis
        ORDER BY dueAtMillis ASC
        LIMIT :limit
        """,
    )
    suspend fun getDueReview(deckId: String, nowMillis: Long, limit: Int): List<ReviewStateEntity>

    @Query(
        """
        SELECT * FROM review_states
        WHERE deckId = :deckId AND isSuspended = 0 AND stateRaw = 'notStudied'
        ORDER BY dueAtMillis ASC
        LIMIT :limit
        """,
    )
    suspend fun getNotStudied(deckId: String, limit: Int): List<ReviewStateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: ReviewStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(states: List<ReviewStateEntity>)

    @Update
    suspend fun update(state: ReviewStateEntity)

    @Query("UPDATE review_states SET deckId = :targetDeckId WHERE cardId = :cardId")
    suspend fun updateDeckIdForCard(cardId: String, targetDeckId: String)

    @Query("UPDATE review_states SET isSuspended = :suspended WHERE cardId = :cardId")
    suspend fun setSuspendedForCard(cardId: String, suspended: Boolean)

    @Query("DELETE FROM review_states")
    suspend fun deleteAll()
}

@Dao
interface StudySessionDao {
    @Query("SELECT * FROM study_sessions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StudySessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: StudySessionEntity)

    @Query("UPDATE study_sessions SET endedAtMillis = :endedAtMillis WHERE id = :sessionId")
    suspend fun endSession(sessionId: String, endedAtMillis: Long)

    @Query(
        """
        UPDATE study_sessions
        SET cardsReviewed = cardsReviewed + :reviewedDelta,
            cardsLearned = cardsLearned + :learnedDelta
        WHERE id = :sessionId
        """,
    )
    suspend fun addCounters(sessionId: String, reviewedDelta: Int, learnedDelta: Int)

    @Query("DELETE FROM study_sessions")
    suspend fun deleteAll()
}

@Dao
interface ReviewLogDao {
    @Query("SELECT * FROM review_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ReviewLogEntity?

    @Query("SELECT * FROM review_logs ORDER BY timestampMillis ASC")
    suspend fun getAllSorted(): List<ReviewLogEntity>

    @Query("SELECT * FROM review_logs WHERE deckId = :deckId ORDER BY timestampMillis DESC")
    fun observeByDeck(deckId: String): Flow<List<ReviewLogEntity>>

    @Query("SELECT * FROM review_logs WHERE timestampMillis >= :sinceMillis ORDER BY timestampMillis ASC")
    fun observeSince(sinceMillis: Long): Flow<List<ReviewLogEntity>>

    @Query("SELECT * FROM review_logs WHERE timestampMillis >= :sinceMillis ORDER BY timestampMillis ASC")
    suspend fun getSince(sinceMillis: Long): List<ReviewLogEntity>

    @Query("SELECT timestampMillis FROM review_logs")
    fun observeAllTimestamps(): Flow<List<Long>>

    @Query("SELECT timestampMillis FROM review_logs")
    suspend fun getAllTimestamps(): List<Long>

    @Query(
        """
        SELECT COUNT(*) FROM review_logs
        WHERE deckId = :deckId AND timestampMillis >= :startOfDayMillis AND stateBeforeRaw = 'notStudied'
        """,
    )
    suspend fun countIntroducedSince(deckId: String, startOfDayMillis: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM review_logs
        WHERE deckId = :deckId AND timestampMillis >= :startOfDayMillis
          AND (stateBeforeRaw = 'review' OR stateBeforeRaw = 'mastered')
        """,
    )
    suspend fun countReviewsDoneSince(deckId: String, startOfDayMillis: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ReviewLogEntity)

    @Query("DELETE FROM review_logs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM review_logs WHERE deckId = :deckId")
    suspend fun deleteByDeckId(deckId: String)

    @Query("DELETE FROM review_logs WHERE cardId = :cardId")
    suspend fun deleteByCardId(cardId: String)

    @Query("DELETE FROM review_logs")
    suspend fun deleteAll()
}

@Dao
interface UserSettingsDao {
    @Query("SELECT * FROM user_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<UserSettingsEntity?>

    @Query("SELECT * FROM user_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): UserSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: UserSettingsEntity)

    @Query("DELETE FROM user_settings")
    suspend fun deleteAll()
}

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profiles WHERE isSignedIn = 1 ORDER BY joinedAtMillis ASC LIMIT 1")
    fun observeSignedInProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profiles WHERE isSignedIn = 1 ORDER BY joinedAtMillis ASC LIMIT 1")
    suspend fun getSignedInProfile(): UserProfileEntity?

    @Query("SELECT * FROM user_profiles ORDER BY joinedAtMillis ASC LIMIT 1")
    suspend fun getFirstProfile(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)

    @Query("DELETE FROM user_profiles WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM user_profiles")
    suspend fun deleteAll()
}

@Dao
interface SocialDao {
    @Query("SELECT * FROM published_decks ORDER BY publishedAtMillis DESC")
    suspend fun getAllPublishedDecks(): List<PublishedDeckEntity>

    @Query("SELECT * FROM published_decks WHERE deckId = :deckId LIMIT 1")
    suspend fun getPublishedDeckByDeckId(deckId: String): PublishedDeckEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPublishedDeck(deck: PublishedDeckEntity)

    @Query("DELETE FROM published_decks WHERE deckId = :deckId")
    suspend fun deletePublishedDeckByDeckId(deckId: String)

    @Query("DELETE FROM published_decks")
    suspend fun deleteAllPublishedDecks()

    @Query("SELECT * FROM deck_ratings WHERE catalogDeckId = :catalogDeckId LIMIT 1")
    suspend fun getRating(catalogDeckId: String): DeckRatingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRating(rating: DeckRatingEntity)

    @Query("DELETE FROM deck_ratings")
    suspend fun deleteAllRatings()

    @Query("SELECT * FROM deck_comments WHERE catalogDeckId = :catalogDeckId ORDER BY createdAtMillis DESC")
    suspend fun getComments(catalogDeckId: String): List<DeckCommentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComment(comment: DeckCommentEntity)

    @Query("DELETE FROM deck_comments WHERE id = :commentId")
    suspend fun deleteCommentById(commentId: String)

    @Query("DELETE FROM deck_comments")
    suspend fun deleteAllComments()
}

@Dao
interface AIUsageDao {
    @Query("SELECT * FROM ai_usage WHERE id = 1 LIMIT 1")
    suspend fun getUsage(): AIUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(usage: AIUsageEntity)

    @Query("DELETE FROM ai_usage")
    suspend fun deleteAll()
}
