package com.lector.app.discover

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiscoverState(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<RemoteBook> = emptyList(),
    val error: String? = null,
    val searched: Boolean = false,
    val sources: Set<Source> = Source.entries.toSet(),
    /** Sources that didn't answer in the last search. */
    val failedSources: List<Source> = emptyList(),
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

    fun setQuery(q: String) { _state.update { it.copy(query = q) } }

    fun toggleSource(source: Source) {
        val current = _state.value.sources
        val next = if (source in current) current - source else current + source
        if (next.isEmpty()) return
        _state.update { it.copy(sources = next) }
        if (_state.value.searched) search()
    }

    fun search() {
        val q = _state.value.query.trim()
        if (q.isEmpty()) return
        val sources = _state.value.sources
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, searched = true, results = emptyList(), failedSources = emptyList()) }
            try {
                val outcome = RemoteBooks.search(q, sources)
                val have = outcome.books.filter { RemoteBooks.alreadyHave(getApplication(), it) }.map { it.sourceId }
                _downloaded.update { it + have }
                val error = when {
                    outcome.books.isNotEmpty() -> null
                    outcome.failed.size == sources.size -> "No se pudo buscar. Revisa tu conexión."
                    else -> "Sin resultados."
                }
                _state.update { it.copy(loading = false, results = outcome.books, failedSources = outcome.failed, error = error) }
            } catch (e: CancellationException) {
                // A newer search replaced this one; it owns the state now.
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = "No se pudo buscar. Revisa tu conexión.") }
            }
        }
    }

    fun download(remote: RemoteBook, onDone: (bookId: String) -> Unit = {}) {
        if (remote.downloadUrl == null) return
        if (_downloading.value.contains(remote.sourceId)) return
        viewModelScope.launch {
            _downloading.update { it + remote.sourceId }
            val book = try {
                RemoteBooks.download(getApplication(), remote)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } finally {
                _downloading.update { it - remote.sourceId }
            }
            if (book != null) {
                _downloaded.update { it + remote.sourceId }
                onDone(book.id)
            } else {
                val hint = if (remote.externalUrl != null) " Prueba «Ver en web»." else ""
                _state.update { it.copy(error = "No se pudo descargar «${remote.title}».$hint") }
            }
        }
    }
}
