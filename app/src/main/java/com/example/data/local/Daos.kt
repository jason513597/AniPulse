package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY updatedAt DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT infoHash FROM bookmarks")
    fun observeBookmarkedHashes(): Flow<List<String>>

    @Query("SELECT * FROM bookmarks")
    suspend fun getAllBookmarksOnce(): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks WHERE infoHash = :infoHash LIMIT 1")
    suspend fun getByInfoHash(infoHash: String): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(bookmarks: List<BookmarkEntity>)

    @Query("UPDATE bookmarks SET tag = :tag, notes = :notes, episodeCurrent = :episodeCurrent, episodeTotal = :episodeTotal, updatedAt = :updatedAt WHERE infoHash = :infoHash")
    suspend fun updateTagNotesAndProgress(
        infoHash: String,
        tag: String,
        notes: String?,
        episodeCurrent: Int,
        episodeTotal: Int,
        updatedAt: Long
    )

    @Query("UPDATE bookmarks SET episodeCurrent = :episodeCurrent, updatedAt = :updatedAt WHERE infoHash = :infoHash")
    suspend fun updateEpisodeCurrent(infoHash: String, episodeCurrent: Int, updatedAt: Long)

    @Query("UPDATE bookmarks SET tag = :tag, updatedAt = :updatedAt WHERE infoHash IN (:infoHashes)")
    suspend fun updateTagBatch(infoHashes: List<String>, tag: String, updatedAt: Long)

    @Query("DELETE FROM bookmarks WHERE infoHash = :infoHash")
    suspend fun deleteByInfoHash(infoHash: String)

    @Query("DELETE FROM bookmarks WHERE infoHash IN (:infoHashes)")
    suspend fun deleteByHashes(infoHashes: List<String>)
}

@Dao
interface FeedDao {
    @Query("SELECT * FROM feeds ORDER BY isBuiltIn DESC, updatedAt DESC")
    fun observeAllFeeds(): Flow<List<FeedEntity>>

    @Query("SELECT * FROM feeds")
    suspend fun getAllFeedsOnce(): List<FeedEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(feed: FeedEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(feeds: List<FeedEntity>)

    @Query("UPDATE feeds SET enabled = :enabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean, updatedAt: Long)

    @Query("UPDATE feeds SET lastFetchedAt = :fetchedAt, itemCount = :itemCount WHERE id = :id")
    suspend fun updateFetchStats(id: String, fetchedAt: Long, itemCount: Int)

    @Query("DELETE FROM feeds WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ParseHistoryDao {
    @Query("SELECT * FROM parse_history ORDER BY parsedAt DESC LIMIT 20")
    fun observeRecent(): Flow<List<ParseHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ParseHistoryEntity)

    @Query("DELETE FROM parse_history")
    suspend fun clearAll()
}

@Dao
interface WatchRuleDao {
    @Query("SELECT * FROM watch_rules ORDER BY createdAt DESC")
    fun observeAllRules(): Flow<List<WatchRuleEntity>>

    @Query("SELECT * FROM watch_rules WHERE enabled = 1")
    suspend fun getEnabledRulesOnce(): List<WatchRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: WatchRuleEntity)

    @Query("UPDATE watch_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE watch_rules SET lastMatchedTitle = :title, lastMatchedHash = :hash, lastCheckedAt = :checkedAt WHERE id = :id")
    suspend fun updateMatchState(id: String, title: String?, hash: String?, checkedAt: Long)

    @Query("DELETE FROM watch_rules WHERE id = :id")
    suspend fun deleteById(id: String)
}
