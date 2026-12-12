package com.lector.app.reader

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.Text

/** Text whose individual words are tappable, to open the dictionary. */
@Composable
fun TappableText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    onWord: (String) -> Unit,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        style = style,
        onTextLayout = { layout = it },
        modifier = modifier.pointerInput(text) {
            detectTapGestures { pos ->
                val lr = layout ?: return@detectTapGestures
                val offset = lr.getOffsetForPosition(pos)
                val word = wordAt(text, offset)
                if (word.isNotBlank()) onWord(word)
            }
        },
    )
}

private fun wordAt(text: String, offset: Int): String {
    if (text.isEmpty()) return ""
    val i = offset.coerceIn(0, text.length - 1)
    fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’' || c == '-'
    if (!isWordChar(text[i])) {
        // Tapped on a space/punctuation: try the char before.
        if (i > 0 && isWordChar(text[i - 1])) return wordAt(text, i - 1)
        return ""
    }
    var start = i
    while (start > 0 && isWordChar(text[start - 1])) start--
    var end = i
    while (end < text.length && isWordChar(text[end])) end++
    return text.substring(start, end)
}
