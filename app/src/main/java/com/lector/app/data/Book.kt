package com.lector.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class BookFormat { TXT, EPUB, PDF, HTML, UNKNOWN }

@Entity(tableName = "books")
data class Book(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val filePath: String,
    val format: BookFormat,
    val coverColor: Long,
    val addedAt: Long,
    val lastReadAt: Long = 0L,
    val progress: Float = 0f,
    /** Reading position: chapter index. */
    val chapterIndex: Int = 0,
    /** Scroll offset within the chapter (paragraph index). */
    val paragraphIndex: Int = 0,
    val finished: Boolean = false,
) {
    val isStarted: Boolean get() = lastReadAt > 0L
}
