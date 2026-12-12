package com.lector.app.reader

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lector.app.book.Block
import com.lector.app.dict.Definition
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun ReaderScreen(bookId: String, onBack: () -> Unit) {
    val vm: ReaderViewModel = viewModel()
    LaunchedEffect(bookId) { vm.load(bookId) }

    val state by vm.state.collectAsState()
    val settings by vm.settings.collectAsState()
    val palette = paletteFor(settings.theme)

    // Keep screen on while reading.
    val context = LocalContext.current
    val activity = context as? Activity
    LaunchedEffect(settings.keepScreenOn) {
        activity?.window?.let {
            if (settings.keepScreenOn) it.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else it.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var sheet by remember { mutableStateOf(ReaderSheet.NONE) }
    var wordDef by remember { mutableStateOf<Definition?>(null) }
    var wordMissing by remember { mutableStateOf<String?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .background(palette.bg),
    ) {
        if (state.loading) {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = Accent)
            return@Box
        }
        val content = state.content
        val chapter = content?.chapters?.getOrNull(state.chapterIndex)
        if (content == null || chapter == null) {
            Text(
                "No se pudo abrir el libro.",
                Modifier.align(Alignment.Center).padding(24.dp),
                color = palette.ink,
            )
            return@Box
        }

        val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.startParagraph.coerceAtMost((chapter.blocks.size - 1).coerceAtLeast(0)))

        // Save progress as the reader scrolls, and count words read.
        var lastFirst by remember(state.chapterIndex) { mutableIntStateOf(state.startParagraph) }
        var pendingWords by remember { mutableIntStateOf(0) }
        LaunchedEffect(listState, state.chapterIndex) {
            snapshotIndexFlow(listState).distinctUntilChanged().collect { first ->
                if (first > lastFirst) {
                    for (b in lastFirst until first) {
                        chapter.blocks.getOrNull(b)?.let { pendingWords += ReaderViewModel.wordCount(it) }
                    }
                }
                lastFirst = first
                vm.saveProgress(state.chapterIndex, first)
            }
        }

        // Track reading time across resume/pause.
        val lifecycleOwner = LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
            var resumedAt = System.currentTimeMillis()
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> resumedAt = System.currentTimeMillis()
                    Lifecycle.Event.ON_PAUSE -> {
                        val secs = (System.currentTimeMillis() - resumedAt) / 1000
                        vm.recordReading(secs.coerceAtMost(3600), pendingWords.toLong())
                        pendingWords = 0
                    }
                    else -> {}
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                val secs = (System.currentTimeMillis() - resumedAt) / 1000
                vm.recordReading(secs.coerceAtMost(3600), pendingWords.toLong())
            }
        }

        val textColor = palette.ink
        val baseStyle = TextStyle(
            color = textColor,
            fontSize = settings.fontSizeSp.sp,
            lineHeight = (settings.fontSizeSp * settings.lineSpacing.multiplier).sp,
            fontFamily = fontFamilyFor(settings.font),
            textAlign = TextAlign.Justify,
        )

        Column(Modifier.fillMaxSize()) {
            // Top bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(palette.bar)
                    .windowInsetsPadding(WindowInsets.systemBars.only(androidx.compose.foundation.layout.WindowInsetsSides.Top))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = textColor)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        state.book?.title ?: "",
                        color = textColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 15.sp,
                    )
                    chapter.title?.let {
                        Text(it, color = textColor.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
                    }
                }
                IconButton(onClick = { sheet = ReaderSheet.INDEX }) {
                    Icon(Icons.AutoMirrored.Filled.List, "Índice", tint = textColor)
                }
                IconButton(onClick = { /* marcador (v2) */ }) {
                    Icon(Icons.Filled.BookmarkBorder, "Marcador", tint = textColor)
                }
            }

            // Content
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 16.dp),
            ) {
                itemsIndexed(chapter.blocks) { _, block ->
                    when (block) {
                        is Block.Heading -> Text(
                            block.text,
                            style = baseStyle.copy(fontWeight = FontWeight.Bold, fontSize = (settings.fontSizeSp + 5).sp, textAlign = TextAlign.Start),
                            modifier = Modifier.padding(top = 10.dp, bottom = 8.dp),
                        )
                        is Block.Paragraph -> TappableText(
                            text = block.text,
                            style = baseStyle,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            onWord = { w ->
                                val def = vm.lookup(w)
                                if (def != null) { wordDef = def; wordMissing = null }
                                else { wordDef = null; wordMissing = w }
                                sheet = ReaderSheet.WORD
                            },
                        )
                        is Block.Image -> Spacer(Modifier.height(4.dp))
                    }
                }
                item {
                    val hasNext = state.chapterIndex < content.chapters.size - 1
                    Spacer(Modifier.height(16.dp))
                    if (hasNext) {
                        androidx.compose.material3.TextButton(onClick = { vm.goToChapter(state.chapterIndex + 1) }) {
                            Text("Siguiente capítulo →", color = Accent)
                        }
                    } else {
                        Text("Fin del libro", color = textColor.copy(alpha = 0.5f), fontSize = 13.sp, modifier = Modifier.padding(8.dp))
                    }
                    Spacer(Modifier.height(32.dp))
                }
            }

            // Bottom bar
            val progress = vm.progressFor(state.chapterIndex, lastFirst)
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(palette.bar)
                    .windowInsetsPadding(WindowInsets.systemBars.only(androidx.compose.foundation.layout.WindowInsetsSides.Bottom))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Capítulo ${state.chapterIndex + 1} de ${content.chapters.size}", color = textColor.copy(alpha = 0.7f), fontSize = 12.sp)
                    Text("${(progress * 100).toInt()} %", color = textColor.copy(alpha = 0.7f), fontSize = 12.sp)
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = Accent,
                    trackColor = textColor.copy(alpha = 0.18f),
                )
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    ReaderAction(Icons.Filled.TextFields, "Letra y color", textColor) { sheet = ReaderSheet.SETTINGS }
                    ReaderAction(Icons.Filled.MenuBook, "Diccionario", textColor) { wordDef = null; wordMissing = null; sheet = ReaderSheet.WORD }
                    ReaderAction(Icons.AutoMirrored.Filled.List, "Índice", textColor) { sheet = ReaderSheet.INDEX }
                    ReaderAction(Icons.AutoMirrored.Filled.VolumeUp, "Escuchar", textColor) { /* TTS (v2) */ }
                }
            }
        }

        // Warm light overlay
        if (settings.warmLight) {
            Box(Modifier.fillMaxSize().background(WarmOverlay).graphicsLayer { })
        }
    }

    when (sheet) {
        ReaderSheet.SETTINGS -> SettingsSheet(settings, vm) { sheet = ReaderSheet.NONE }
        ReaderSheet.WORD -> WordSheet(wordDef, wordMissing, onSave = { wordDef?.let(vm::saveWord) }, onLookup = { q ->
            val d = vm.lookup(q); if (d != null) { wordDef = d; wordMissing = null } else { wordDef = null; wordMissing = q }
        }) { sheet = ReaderSheet.NONE }
        ReaderSheet.INDEX -> IndexSheet(state, onChapter = { vm.goToChapter(it); sheet = ReaderSheet.NONE }) { sheet = ReaderSheet.NONE }
        ReaderSheet.NONE -> {}
    }
}

enum class ReaderSheet { NONE, SETTINGS, WORD, INDEX }

@Composable
private fun ReaderAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(76.dp)
            .padding(vertical = 4.dp),
    ) {
        IconButton(onClick = onClick) { Icon(icon, label, tint = tint) }
        Text(label, color = tint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun snapshotIndexFlow(listState: androidx.compose.foundation.lazy.LazyListState) =
    androidx.compose.runtime.snapshotFlow { listState.firstVisibleItemIndex }
