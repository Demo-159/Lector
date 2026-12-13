package com.lector.app.discover

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lector.app.ui.BookCover

@Composable
fun DiscoverScreen(onOpenBook: (String) -> Unit) {
    val vm: DiscoverViewModel = viewModel()
    val state by vm.state.collectAsState()
    val downloading by vm.downloading.collectAsState()
    val downloaded by vm.downloaded.collectAsState()
    val context = LocalContext.current

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Buscar libros", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            TextField(
                value = state.query,
                onValueChange = vm::setQuery,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Título o autor…") },
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.search() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            SourceChips(selected = state.sources, onToggle = vm::toggleSource)
            Spacer(Modifier.height(6.dp))
            Text(
                "Project Gutenberg es gratis y legal. LibGen, Anna's Archive y Z-Library " +
                    "pueden contener obras con derechos de autor: úsalos bajo tu responsabilidad.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (state.loading) {
            item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        }
        state.error?.let { err ->
            item { Text(err, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 12.dp)) }
        }
        if (!state.loading && state.failedSources.isNotEmpty()) {
            item {
                Text(
                    "Sin respuesta de: ${state.failedSources.joinToString { it.label }}. " +
                        "Puede que estén caídas o bloqueadas en tu red.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(state.results, key = { it.sourceId }) { book ->
            ResultRow(
                book = book,
                busy = downloading.contains(book.sourceId),
                have = downloaded.contains(book.sourceId),
                onDownload = { vm.download(book) { bid -> onOpenBook(bid) } },
                onOpen = { onOpenBook(RemoteBooks.bookIdFor(book.sourceId)) },
                onOpenExternal = { url ->
                    runCatching {
                        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(i)
                    }
                },
            )
        }

        if (!state.loading && !state.searched) {
            item { Suggestions(onSearch = { vm.setQuery(it); vm.search() }) }
        }
    }
}

@Composable
private fun SourceChips(selected: Set<Source>, onToggle: (Source) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    ) {
        Source.values().forEach { s ->
            FilterChip(
                selected = s in selected,
                onClick = { onToggle(s) },
                label = { Text(s.label, fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(),
            )
        }
    }
}

@Composable
private fun ResultRow(
    book: RemoteBook,
    busy: Boolean,
    have: Boolean,
    onDownload: () -> Unit,
    onOpen: () -> Unit,
    onOpenExternal: (String) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
    ) {
        Row {
            BookCover(book.title, book.coverColor, Modifier.size(width = 58.dp, height = 87.dp), fontSize = 9)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(book.title, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    buildString {
                        append(book.author)
                        if (book.language == "es") append(" · español")
                        else if (book.language.isNotBlank()) append(" · ${book.language}")
                        append(" · ${book.sourceLabel}")
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Pill(book.formatLabel)
            }
        }
        Spacer(Modifier.height(10.dp))
        when {
            have -> OutlinedButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Check, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("En tu biblioteca · Abrir")
            }
            busy -> OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.size(8.dp)); Text("Descargando…")
            }
            book.downloadUrl != null && book.externalUrl != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onDownload, modifier = Modifier.weight(1f)) { Text("Descargar y leer") }
                OutlinedButton(onClick = { onOpenExternal(book.externalUrl) }) {
                    Icon(Icons.Filled.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Ver en web")
                }
            }
            book.downloadUrl != null -> Button(onClick = onDownload, modifier = Modifier.fillMaxWidth()) { Text("Descargar y leer") }
            book.externalUrl != null -> OutlinedButton(onClick = { onOpenExternal(book.externalUrl) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Abrir en navegador")
            }
            else -> Text("Sin formato descargable", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Pill(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun Suggestions(onSearch: (String) -> Unit) {
    Column(Modifier.padding(top = 10.dp)) {
        Text("Prueba a buscar", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        listOf("Don Quijote", "Julio Verne", "Benito Pérez Galdós", "Shakespeare", "Jane Austen", "Edgar Allan Poe").forEach {
            Text(
                it,
                fontFamily = FontFamily.Serif,
                fontSize = 17.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().clickable { onSearch(it) }.padding(vertical = 10.dp),
            )
        }
    }
}
