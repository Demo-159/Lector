package com.lector.app.dict

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DictionaryScreen() {
    val vm: DictionaryViewModel = viewModel()
    val query by vm.query.collectAsState()
    val result by vm.result.collectAsState()
    val notFound by vm.notFound.collectAsState()
    val saved by vm.saved.collectAsState()

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Diccionario", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            TextField(
                value = query,
                onValueChange = vm::setQuery,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Busca cualquier palabra…") },
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text("Funciona sin conexión · también al tocar una palabra mientras lees", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        result?.let { def ->
            item {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface).padding(18.dp),
                ) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                        Text(def.word, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 28.sp)
                        Spacer(Modifier.width(10.dp))
                        Text(def.type, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(def.def, fontFamily = FontFamily.Serif, fontSize = 17.sp, lineHeight = 25.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { vm.save(def) }) { Text("Guardar palabra") }
                }
            }
        }
        if (notFound) {
            item {
                Text(
                    "No encontré «$query» en el diccionario de la demo. En la app completa tendrás el diccionario entero de español descargado en el móvil.",
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 22.sp,
                )
            }
        }

        if (saved.isNotEmpty()) {
            item {
                Text("GUARDADAS", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    saved.forEach { w ->
                        Box(
                            Modifier.clip(RoundedCornerShape(19.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { vm.setQuery(w.word) }.padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(w.word, fontFamily = FontFamily.Serif, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
}
