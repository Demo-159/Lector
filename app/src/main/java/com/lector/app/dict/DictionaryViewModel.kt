package com.lector.app.dict

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lector.app.data.AppDatabase
import com.lector.app.data.SavedWord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DictionaryViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _result = MutableStateFlow<Definition?>(null)
    val result: StateFlow<Definition?> = _result.asStateFlow()

    private val _notFound = MutableStateFlow(false)
    val notFound: StateFlow<Boolean> = _notFound.asStateFlow()

    val saved: StateFlow<List<SavedWord>> =
        db.savedWordDao().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setQuery(q: String) {
        _query.value = q
        if (q.isBlank()) {
            _result.value = null
            _notFound.value = false
            return
        }
        val def = Dictionary.lookup(getApplication(), q)
        _result.value = def
        _notFound.value = def == null
    }

    fun save(def: Definition) {
        viewModelScope.launch {
            db.savedWordDao().save(SavedWord(def.word.lowercase(), def.def, System.currentTimeMillis()))
        }
    }

    fun remove(word: String) {
        viewModelScope.launch { db.savedWordDao().delete(word) }
    }
}
