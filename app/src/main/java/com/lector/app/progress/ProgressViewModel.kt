package com.lector.app.progress

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lector.app.data.AppDatabase
import com.lector.app.data.Book
import com.lector.app.data.ReadingDay
import com.lector.app.data.SavedWord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ProgressState(
    val wpm: Int = 0,
    val totalMinutes: Long = 0,
    val finishedCount: Int = 0,
    val weekSeconds: List<Pair<String, Long>> = emptyList(),
    val todayMinutes: Long = 0,
    val current: Book? = null,
    val savedWords: List<SavedWord> = emptyList(),
)

class ProgressViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)

    val state: StateFlow<ProgressState> = combine(
        db.readingDayDao().observeRecent(14),
        db.bookDao().observeFinishedCount(),
        db.bookDao().observeCurrent(),
        db.savedWordDao().observeAll(),
    ) { days, finished, current, words ->
        val totalSeconds = days.sumOf { it.seconds }
        val totalWords = days.sumOf { it.words }
        val wpm = if (totalSeconds > 60) (totalWords * 60 / totalSeconds).toInt() else 0
        ProgressState(
            wpm = wpm,
            totalMinutes = totalSeconds / 60,
            finishedCount = finished,
            weekSeconds = lastSevenDays(days),
            todayMinutes = (days.firstOrNull { it.day == com.lector.app.reader.ReaderViewModel.today() }?.seconds ?: 0) / 60,
            current = current,
            savedWords = words,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ProgressState())

    private fun lastSevenDays(days: List<ReadingDay>): List<Pair<String, Long>> {
        val labels = listOf("L", "M", "X", "J", "V", "S", "D")
        val byDay = days.associateBy { it.day }
        val cal = java.util.Calendar.getInstance()
        val out = ArrayList<Pair<String, Long>>()
        // Build last 7 days ending today.
        val tmp = java.util.Calendar.getInstance()
        tmp.add(java.util.Calendar.DAY_OF_MONTH, -6)
        repeat(7) {
            val key = tmp.get(java.util.Calendar.YEAR) * 10000 +
                (tmp.get(java.util.Calendar.MONTH) + 1) * 100 + tmp.get(java.util.Calendar.DAY_OF_MONTH)
            val dow = (tmp.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7 // Mon=0
            out.add(labels[dow] to (byDay[key]?.seconds ?: 0))
            tmp.add(java.util.Calendar.DAY_OF_MONTH, 1)
        }
        return out
    }
}
