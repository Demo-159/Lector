package com.lector.app.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border as fBorder
import androidx.compose.ui.draw.clip as drawClip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lector.app.data.LineSpacing
import com.lector.app.data.ReaderFont
import com.lector.app.data.ReaderTheme
import com.lector.app.data.ReadingSettings
import com.lector.app.dict.Definition

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(settings: ReadingSettings, vm: ReaderViewModel, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            SheetTitle("Letra y color")

            SectionLabel("Color de fondo")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderTheme.entries.forEach { t ->
                    val pal = paletteFor(t)
                    Column(
                        Modifier
                            .weight(1f)
                            .height(58.dp)
                            .clip()
                            .background(pal.bg, RoundedCornerShape(12.dp))
                            .borderIf(settings.theme == t)
                            .clickable { vm.setTheme(t) }
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("Aa", color = pal.ink, fontFamily = FontFamily.Serif, fontSize = 18.sp)
                        Text(t.label, color = pal.ink, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            SectionLabel("Tamaño")
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { vm.setFontSize(settings.fontSizeSp - 1) }) { Text("A", fontSize = 14.sp) }
                Text(
                    "${settings.fontSizeSp} pt",
                    Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedButton(onClick = { vm.setFontSize(settings.fontSizeSp + 1) }) { Text("A", fontSize = 22.sp) }
            }

            Spacer(Modifier.height(14.dp))
            SectionLabel("Tipo de letra")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderFont.entries.forEach { f ->
                    ChoiceChip(f.label, settings.font == f, Modifier.weight(1f), fontFamilyFor(f)) { vm.setFont(f) }
                }
            }

            Spacer(Modifier.height(14.dp))
            SectionLabel("Espacio entre líneas")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineSpacing.entries.forEach { s ->
                    ChoiceChip(s.label, settings.lineSpacing == s, Modifier.weight(1f)) { vm.setSpacing(s) }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                    .clickable { vm.toggleWarm() }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Luz cálida para la noche", fontSize = 14.sp)
                Text(if (settings.warmLight) "Activada" else "Apagada", fontWeight = FontWeight.Bold, color = if (settings.warmLight) Accent else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordSheet(def: Definition?, missing: String?, onSave: () -> Unit, onLookup: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember(def, missing) { mutableStateOf(def?.word ?: missing ?: "") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            SectionLabel("Diccionario · sin conexión")
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; onLookup(it) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Escribe una palabra…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            if (def != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(def.word, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 28.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(def.type, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text(def.def, fontFamily = FontFamily.Serif, fontSize = 17.sp, lineHeight = 24.sp)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onSave) { Text("Guardar palabra") }
                    OutlinedButton(onClick = {}) { Text("Traducir") }
                }
            } else {
                Text(
                    if ((missing ?: query).isBlank()) "Escribe una palabra o toca una del texto."
                    else "No está en el diccionario sin conexión. En la app completa tendrás el diccionario entero descargado.",
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 22.sp,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndexSheet(state: ReaderState, onChapter: (Int) -> Unit, onDismiss: () -> Unit) {
    val chapters = state.content?.chapters ?: emptyList()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            SheetTitle("Índice")
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                itemsIndexed(chapters) { i, ch ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onChapter(i) }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            ch.title ?: "Capítulo ${i + 1}",
                            fontWeight = if (i == state.chapterIndex) FontWeight.Bold else FontWeight.Normal,
                            color = if (i == state.chapterIndex) Accent else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text("${i + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(text, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(bottom = 12.dp))
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, modifier: Modifier = Modifier, fontFamily: FontFamily? = null, onClick: () -> Unit) {
    Box(
        modifier
            .height(46.dp)
            .clip()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
            .borderIf(selected)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontFamily = fontFamily, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun Modifier.clip(): Modifier = drawClip(RoundedCornerShape(12.dp))

private fun Modifier.borderIf(selected: Boolean): Modifier =
    if (selected) fBorder(2.dp, Accent, RoundedCornerShape(12.dp))
    else fBorder(1.dp, Color(0x33808080), RoundedCornerShape(12.dp))
