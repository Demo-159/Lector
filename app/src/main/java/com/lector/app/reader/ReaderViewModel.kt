package com.lector.app.reader

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lector.app.book.Block
import com.lector.app.book.BookContent
import com.lector.app.book.Books
import com.lector.app.data.AppDatabase
import com.lector.app.data.Book
import com.lector.app.data.ReadingSettings
import com.lector.app.data.SettingsRepository
import com.lector.app.dict.Definition
import com.lector.app.dict.Dictionary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

data class ReaderState(
    val loading: Boolean = true,
    val book: Book? = null,
    val content: BookContent? = null,
    val chapterIndex: Int = 0,
    val startParagraph: Int = 0,
)

class ReaderViewModel(app: Application) : AndroidViewModel(app) {

    private val db = AppDatabase.get(app)
    private val settingsRepo = SettingsRepository(app)

    private val _state = MutableStateFlow(ReaderState())
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    val settings: StateFlow<ReadingSettings> =
        settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, ReadingSettings())

    private var blockPrefix: IntArray = IntArray(1)
    private var totalBlocks: Int = 1
    private var loadedBookId: String? = null

    fun load(bookId: String) {
        if (loadedBookId == bookId) return
        loadedBookId = bookId
        _state.value = ReaderState(loading = true)
        viewModelScope.launch {
            val book = withContext(Dispatchers.IO) { db.bookDao().get(bookId) } ?: run {
                _state.value = ReaderState(loading = false)
                return@launch
            }
            val content = withContext(Dispatchers.IO) { Books.loadContent(getApplication(), book) }
            computePrefix(content)
            _state.value = ReaderState(
                loading = false,
                book = book,
                content = content,
                chapterIndex = book.chapterIndex.coerceIn(0, (content.chapters.size - 1).coerceAtLeast(0)),
                startParagraph = book.paragraphIndex,
            )
        }
    }

    private fun computePrefix(content: BookContent) {
        val prefix = IntArray(content.chapters.size + 1)
        for (i in content.chapters.indices) {
            prefix[i + 1] = prefix[i] + content.chapters[i].blocks.size.coerceAtLeast(1)
        }
        blockPrefix = prefix
        totalBlocks = prefix.last().coerceAtLeast(1)
    }

    fun goToChapter(index: Int) {
        val content = _state.value.content ?: return
        val clamped = index.coerceIn(0, content.chapters.size - 1)
        _state.value = _state.value.copy(chapterIndex = clamped, startParagraph = 0)
        saveProgress(clamped, 0)
    }

    fun progressFor(chapterIndex: Int, paragraphIndex: Int): Float {
        if (chapterIndex >= blockPrefix.size - 1) return 1f
        val blocksBefore = blockPrefix[chapterIndex] + paragraphIndex
        return (blocksBefore.toFloat() / totalBlocks).coerceIn(0f, 1f)
    }

    fun saveProgress(chapterIndex: Int, paragraphIndex: Int) {
        val book = _state.value.book ?: return
        val content = _state.value.content ?: return
        val progress = progressFor(chapterIndex, paragraphIndex)
        val finished = progress >= 0.985f
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                db.bookDao().updateProgress(
                    id = book.id,
                    progress = progress,
                    chapter = chapterIndex,
                    paragraph = paragraphIndex,
                    now = System.currentTimeMillis(),
                    finished = finished,
                )
            }
        }
        _state.value = _state.value.copy(book = book.copy(
            progress = progress, chapterIndex = chapterIndex, paragraphIndex = paragraphIndex, finished = finished,
            lastReadAt = System.currentTimeMillis(),
        ))
    }

    /** Record elapsed reading time (and words seen) into today's stats. */
    fun recordReading(seconds: Long, words: Long) {
        if (seconds <= 0) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val day = today()
                val existing = db.readingDayDao().get(day)
                db.readingDayDao().put(
                    day,
                    (existing?.seconds ?: 0) + seconds,
                    (existing?.words ?: 0) + words,
                )
            }
        }
    }

    fun lookup(word: String): Definition? = Dictionary.lookup(getApplication(), word)

    fun saveWord(def: Definition) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                db.savedWordDao().save(
                    com.lector.app.data.SavedWord(def.word.lowercase(), def.def, System.currentTimeMillis()),
                )
            }
        }
    }

    fun setTheme(t: com.lector.app.data.ReaderTheme) = update { it.copy(theme = t) }
    fun setFont(f: com.lector.app.data.ReaderFont) = update { it.copy(font = f) }
    fun setSpacing(s: com.lector.app.data.LineSpacing) = update { it.copy(lineSpacing = s) }
    fun setFontSize(size: Int) = update { it.copy(fontSizeSp = size.coerceIn(13, 30)) }
    fun toggleWarm() = update { it.copy(warmLight = !it.warmLight) }

    private fun update(transform: (ReadingSettings) -> ReadingSettings) {
        viewModelScope.launch { settingsRepo.update(transform) }
    }

    companion object {
        fun today(): Int {
            val c = Calendar.getInstance()
            return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
        }

        fun wordCount(block: Block): Int = when (block) {
            is Block.Paragraph -> block.text.count { it == ' ' } + 1
            is Block.Heading -> block.text.count { it == ' ' } + 1
            is Block.Image -> 0
        }
    }
}
