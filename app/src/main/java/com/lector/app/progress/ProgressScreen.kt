package com.lector.app.progress

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun ProgressScreen() {
    val vm: ProgressViewModel = viewModel()
    val state by vm.state.collectAsState()

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text("Progreso", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            Text("Solo lo ves tú · sin rachas que presionen", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(if (state.wpm > 0) "${state.wpm}" else "—", "palabras/min", Modifier.weight(1f))
                StatTile("${state.todayMinutes}", "min hoy", Modifier.weight(1f))
                StatTile("${state.finishedCount}", "libros leídos", Modifier.weight(1f))
            }
        }

        state.current?.let { book ->
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primary).padding(16.dp)) {
                    Text(book.title, color = MaterialTheme.colorScheme.onPrimary, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    val remaining = estimateRemaining(book.progress, state.wpm)
                    Text(
                        if (remaining != null) "A tu ritmo, lo terminas en unos $remaining." else "Sigue leyendo para estimar cuándo lo terminas.",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                    )
                }
            }
        }

        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp)) {
                Text("Esta semana", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(Modifier.height(12.dp))
                WeekBars(state.weekSeconds)
            }
        }

        if (state.savedWords.isNotEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp)) {
                    Text("Palabras guardadas", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(Modifier.height(8.dp))
                    state.savedWords.take(6).forEach { w ->
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text(w.word, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(w.definition, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                    }
                }
            }
        }

        item {
            Text(
                "El progreso se guarda solo, al instante, en cada libro.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(vertical = 14.dp, horizontal = 12.dp)) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = MaterialTheme.colorScheme.primary)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WeekBars(week: List<Pair<String, Long>>) {
    val maxSeconds = (week.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
    Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        week.forEach { (label, secs) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                val frac = (secs.toFloat() / maxSeconds).coerceIn(0.03f, 1f)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((90 * frac).dp)
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                        .background(if (secs > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                )
                Spacer(Modifier.height(6.dp))
                Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun estimateRemaining(progress: Float, wpm: Int): String? {
    if (wpm <= 0 || progress >= 0.99f) return null
    // Rough: assume an average book ~90k words.
    val wordsLeft = (90000 * (1f - progress)).toInt()
    val minutes = wordsLeft / wpm
    return when {
        minutes < 60 -> "$minutes min"
        minutes < 600 -> "${minutes / 60} h ${minutes % 60} min"
        else -> "${minutes / 60} horas"
    }
}
