package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HangulDao {
    @Query("SELECT * FROM card_progress")
    fun observeAllProgress(): Flow<List<CardProgressEntity>>

    @Query("SELECT * FROM card_progress")
    suspend fun getAllProgressSnapshot(): List<CardProgressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(progress: CardProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllProgress(items: List<CardProgressEntity>)

    @Query("DELETE FROM card_progress")
    suspend fun clearAllProgress()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReviewLog(log: ReviewLogEntity)

    @Query("SELECT COUNT(*) FROM review_logs WHERE reviewedAtMillis >= :sinceMillis")
    fun observeReviewCountSince(sinceMillis: Long): Flow<Int>

    @Query("SELECT * FROM review_logs ORDER BY reviewedAtMillis DESC LIMIT 200")
    fun observeRecentLogs(): Flow<List<ReviewLogEntity>>

    @Query("DELETE FROM review_logs")
    suspend fun clearAllLogs()
}
