package com.lector.app.discover

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DiscoverState(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<RemoteBook> = emptyList(),
    val error: String? = null,
    val searched: Boolean = false,
)

class DiscoverViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(DiscoverState())
    val state: StateFlow<DiscoverState> = _state.asStateFlow()

    /** sourceIds currently downloading, and those already downloaded this session. */
    private val _downloading = MutableStateFlow<Set<String>>(emptySet())
    val downloading: StateFlow<Set<String>> = _downloading.asStateFlow()

    private val _downloaded = MutableStateFlow<Set<String>>(emptySet())
    val downloaded: StateFlow<Set<String>> = _downloaded.asStateFlow()

    private var searchJob: Job? = null

    fun setQuery(q: String) { _state.value = _state.value.copy(query = q) }

    fun search() {
        val q = _state.value.query.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null, searched = true)
            val result = runCatching { RemoteBooks.search(q) }
            _state.value = result.fold(
                onSuccess = { list -> _state.value.copy(loading = false, results = list, error = if (list.isEmpty()) "Sin resultados." else null) },
                onFailure = { _state.value.copy(loading = false, error = "No se pudo buscar. Revisa tu conexión.") },
            )
            // Mark ones already in the library.
            val have = result.getOrDefault(emptyList()).filter { RemoteBooks.alreadyHave(getApplication(), it) }.map { it.sourceId }
            _downloaded.value = _downloaded.value + have
        }
    }

    fun download(remote: RemoteBook, onDone: (bookId: String) -> Unit = {}) {
        if (remote.downloadUrl == null) return
        if (_downloading.value.contains(remote.sourceId)) return
        viewModelScope.launch {
            _downloading.value = _downloading.value + remote.sourceId
            val book = runCatching { RemoteBooks.download(getApplication(), remote) }.getOrNull()
            _downloading.value = _downloading.value - remote.sourceId
            if (book != null) {
                _downloaded.value = _downloaded.value + remote.sourceId
                onDone(book.id)
            } else {
                _state.value = _state.value.copy(error = "No se pudo descargar «${remote.title}».")
            }
        }
    }
}
