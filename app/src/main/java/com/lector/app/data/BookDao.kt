package com.lector.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY CASE WHEN lastReadAt > 0 THEN 0 ELSE 1 END, lastReadAt DESC, addedAt DESC")
    fun observeAll(): Flow<List<Book>>

    @Query("SELECT * FROM books WHERE lastReadAt > 0 AND finished = 0 ORDER BY lastReadAt DESC LIMIT 1")
    fun observeCurrent(): Flow<Book?>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun get(id: String): Book?

    @Query("SELECT * FROM books WHERE id = :id")
    fun observe(id: String): Flow<Book?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(book: Book)

    @Update
    suspend fun update(book: Book)

    @Query("UPDATE books SET progress = :progress, chapterIndex = :chapter, paragraphIndex = :paragraph, lastReadAt = :now, finished = :finished WHERE id = :id")
    suspend fun updateProgress(id: String, progress: Float, chapter: Int, paragraph: Int, now: Long, finished: Boolean)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COUNT(*) FROM books")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM books WHERE finished = 1")
    fun observeFinishedCount(): Flow<Int>
}
