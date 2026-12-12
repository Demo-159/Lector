package com.lector.app.library

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lector.app.book.Books
import com.lector.app.data.AppDatabase
import com.lector.app.data.Book
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)

    val books: StateFlow<List<Book>> =
        db.bookDao().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val current: StateFlow<Book?> =
        db.bookDao().observeCurrent().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _importing.value = true
            var ok = 0
            for (uri in uris) {
                val book = runCatching { Books.importFromUri(getApplication(), uri) }.getOrNull()
                if (book != null) ok++
            }
            _importing.value = false
            _message.value = when {
                ok == 0 -> "No se pudo importar el archivo."
                ok == 1 -> "Libro añadido."
                else -> "$ok libros añadidos."
            }
        }
    }

    fun clearMessage() { _message.value = null }

    fun delete(book: Book) {
        viewModelScope.launch {
            runCatching { java.io.File(book.filePath).delete() }
            db.bookDao().delete(book.id)
        }
    }
}
