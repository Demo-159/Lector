package com.lector.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ReaderTheme(val label: String) {
    CLARO("Blanco"), SEPIA("Sepia"), OSCURO("Gris noche"), NEGRO("Negro");
}

enum class ReaderFont(val label: String) {
    CLASICA("Clásica"), MODERNA("Moderna"), LEGIBLE("Legible");
}

enum class LineSpacing(val label: String, val multiplier: Float) {
    POCO("Poco", 1.35f), NORMAL("Normal", 1.6f), MUCHO("Mucho", 1.95f);
}

data class ReadingSettings(
    val theme: ReaderTheme = ReaderTheme.SEPIA,
    val fontSizeSp: Int = 19,
    val font: ReaderFont = ReaderFont.CLASICA,
    val lineSpacing: LineSpacing = LineSpacing.NORMAL,
    val warmLight: Boolean = false,
    val keepScreenOn: Boolean = true,
    val volumeKeysTurnPage: Boolean = true,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "reading_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val fontSize = intPreferencesKey("font_size")
        val font = stringPreferencesKey("font")
        val spacing = stringPreferencesKey("spacing")
        val warm = booleanPreferencesKey("warm")
        val keepOn = booleanPreferencesKey("keep_on")
        val volume = booleanPreferencesKey("volume_keys")
    }

    val settings: Flow<ReadingSettings> = context.dataStore.data.map { p ->
        ReadingSettings(
            theme = p[Keys.theme]?.let { runCatching { ReaderTheme.valueOf(it) }.getOrNull() } ?: ReaderTheme.SEPIA,
            fontSizeSp = p[Keys.fontSize] ?: 19,
            font = p[Keys.font]?.let { runCatching { ReaderFont.valueOf(it) }.getOrNull() } ?: ReaderFont.CLASICA,
            lineSpacing = p[Keys.spacing]?.let { runCatching { LineSpacing.valueOf(it) }.getOrNull() } ?: LineSpacing.NORMAL,
            warmLight = p[Keys.warm] ?: false,
            keepScreenOn = p[Keys.keepOn] ?: true,
            volumeKeysTurnPage = p[Keys.volume] ?: true,
        )
    }

    suspend fun update(transform: (ReadingSettings) -> ReadingSettings) {
        context.dataStore.edit { p ->
            val current = ReadingSettings(
                theme = p[Keys.theme]?.let { runCatching { ReaderTheme.valueOf(it) }.getOrNull() } ?: ReaderTheme.SEPIA,
                fontSizeSp = p[Keys.fontSize] ?: 19,
                font = p[Keys.font]?.let { runCatching { ReaderFont.valueOf(it) }.getOrNull() } ?: ReaderFont.CLASICA,
                lineSpacing = p[Keys.spacing]?.let { runCatching { LineSpacing.valueOf(it) }.getOrNull() } ?: LineSpacing.NORMAL,
                warmLight = p[Keys.warm] ?: false,
                keepScreenOn = p[Keys.keepOn] ?: true,
                volumeKeysTurnPage = p[Keys.volume] ?: true,
            )
            val next = transform(current)
            p[Keys.theme] = next.theme.name
            p[Keys.fontSize] = next.fontSizeSp
            p[Keys.font] = next.font.name
            p[Keys.spacing] = next.lineSpacing.name
            p[Keys.warm] = next.warmLight
            p[Keys.keepOn] = next.keepScreenOn
            p[Keys.volume] = next.volumeKeysTurnPage
        }
    }
}
