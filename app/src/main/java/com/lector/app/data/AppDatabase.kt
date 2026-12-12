package com.lector.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class Converters {
    @TypeConverter
    fun formatToString(f: BookFormat): String = f.name

    @TypeConverter
    fun stringToFormat(s: String): BookFormat = runCatching { BookFormat.valueOf(s) }.getOrDefault(BookFormat.UNKNOWN)
}

@Database(
    entities = [Book::class, ReadingDay::class, SavedWord::class],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun readingDayDao(): ReadingDayDao
    abstract fun savedWordDao(): SavedWordDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "lector.db",
            ).fallbackToDestructiveMigration().build().also { instance = it }
        }
    }
}
