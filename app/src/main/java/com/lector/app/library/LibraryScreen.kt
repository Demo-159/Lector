package com.lector.app.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lector.app.data.Book
import com.lector.app.ui.BookCover

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(onOpenBook: (String) -> Unit) {
    val vm: LibraryViewModel = viewModel()
    val books by vm.books.collectAsState()
    val current by vm.current.collectAsState()
    val importing by vm.importing.collectAsState()
    val message by vm.message.collectAsState()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { runCatching { it } }
        vm.import(uris)
    }

    var toDelete by remember { mutableStateOf<Book?>(null) }

    LaunchedEffect(message) {
        if (message != null) {
            kotlinx.coroutines.delay(2500)
            vm.clearMessage()
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Mis libros", style = MaterialTheme.typography.headlineLarge)
                    Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !importing) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (importing) "Importando…" else "Añadir libro")
                    }
                }
                message?.let {
                    Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                }
                current?.let { ContinueCard(it, onOpenBook); Spacer(Modifier.height(8.dp)) }
                if (books.isEmpty()) {
                    EmptyLibrary()
                } else {
                    Text("Todos (${books.size})", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                }
            }
        }

        items(books, key = { it.id }) { book ->
            Column(
                Modifier.combinedClickable(
                    onClick = { onOpenBook(book.id) },
                    onLongClick = { toDelete = book },
                ),
            ) {
                BookCover(book.title, book.coverColor, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
                Spacer(Modifier.height(5.dp))
                LinearProgressIndicator(
                    progress = { book.progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    statusLine(book),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }

    toDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("¿Quitar «${book.title}»?") },
            text = { Text("Se quitará de tu biblioteca y se borrará el archivo copiado. Esto no afecta al archivo original.") },
            confirmButton = { TextButton(onClick = { vm.delete(book); toDelete = null }) { Text("Quitar") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } },
        )
    }
}

private fun statusLine(book: Book): String {
    val fmt = book.format.name
    return when {
        book.finished -> "Leído · $fmt"
        book.isStarted -> "${(book.progress * 100).toInt()} % · $fmt"
        else -> "Nuevo · $fmt"
    }
}

@Composable
private fun ContinueCard(book: Book, onOpenBook: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onOpenBook(book.id) }
            .padding(16.dp),
    ) {
        Text("SEGUIR LEYENDO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        Row {
            BookCover(book.title, book.coverColor, Modifier.size(width = 66.dp, height = 99.dp), fontSize = 10)
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(book.title, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 2)
                Text(book.author, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { book.progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.height(4.dp))
                Text("${(book.progress * 100).toInt()} % leído", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = { onOpenBook(book.id) }, modifier = Modifier.fillMaxWidth()) {
            Text("Continuar leyendo")
            Spacer(Modifier.size(8.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun EmptyLibrary() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Tu biblioteca está vacía", fontFamily = FontFamily.Serif, fontSize = 20.sp, fontStyle = FontStyle.Italic)
        Spacer(Modifier.height(8.dp))
        Text(
            "Pulsa «Añadir libro» para abrir un archivo de tu móvil, o ve a «Buscar libros» para descargar clásicos gratis.",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text("PDF · EPUB · MOBI · FB2 · TXT · HTML", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
