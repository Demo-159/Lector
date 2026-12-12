package com.lector.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** One row per calendar day with seconds read and words seen (for WPM estimate). */
@Entity(tableName = "reading_days")
data class ReadingDay(
    @PrimaryKey val day: Int, // yyyyMMdd
    val seconds: Long = 0,
    val words: Long = 0,
)

@Dao
interface ReadingDayDao {
    @Query("SELECT * FROM reading_days ORDER BY day DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ReadingDay>>

    @Query("SELECT * FROM reading_days WHERE day = :day")
    suspend fun get(day: Int): ReadingDay?

    @Query("INSERT OR REPLACE INTO reading_days(day, seconds, words) VALUES(:day, :seconds, :words)")
    suspend fun put(day: Int, seconds: Long, words: Long)

    @Query("SELECT COALESCE(SUM(seconds),0) FROM reading_days")
    fun observeTotalSeconds(): Flow<Long>

    @Query("SELECT COALESCE(SUM(words),0) FROM reading_days")
    suspend fun totalWords(): Long

    @Query("SELECT COALESCE(SUM(seconds),0) FROM reading_days")
    suspend fun totalSeconds(): Long
}
