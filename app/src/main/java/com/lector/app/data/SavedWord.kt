package com.lector.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_words")
data class SavedWord(
    @PrimaryKey val word: String,
    val definition: String,
    val savedAt: Long,
)

@Dao
interface SavedWordDao {
    @Query("SELECT * FROM saved_words ORDER BY savedAt DESC")
    fun observeAll(): Flow<List<SavedWord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(word: SavedWord)

    @Query("DELETE FROM saved_words WHERE word = :word")
    suspend fun delete(word: String)
}
