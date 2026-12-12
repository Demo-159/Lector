package com.lector.app.dict

import android.content.Context
import org.json.JSONObject

data class Definition(val word: String, val type: String, val def: String)

/** Offline Spanish dictionary loaded from assets. Online lookup can be layered on top later. */
object Dictionary {
    @Volatile
    private var entries: Map<String, Definition>? = null

    private fun load(context: Context): Map<String, Definition> {
        entries?.let { return it }
        return synchronized(this) {
            entries ?: run {
                val map = LinkedHashMap<String, Definition>()
                runCatching {
                    val json = context.assets.open("dictionary_es.json")
                        .use { it.readBytes().toString(Charsets.UTF_8) }
                    val obj = JSONObject(json)
                    for (key in obj.keys()) {
                        val o = obj.getJSONObject(key)
                        map[key.lowercase()] = Definition(key, o.optString("tipo", ""), o.optString("def", ""))
                    }
                }
                map.also { entries = it }
            }
        }
    }

    fun normalize(raw: String): String =
        raw.trim().lowercase()
            .trim('.', ',', ';', ':', '«', '»', '"', '“', '”', '‘', '’',
                '!', '?', '¡', '¿', '(', ')', '[', ']', '—', '-', '…', '*', '\'')

    fun lookup(context: Context, raw: String): Definition? {
        val key = normalize(raw)
        if (key.isEmpty()) return null
        val dict = load(context)
        dict[key]?.let { return it }
        // Try removing a trailing plural / common inflection.
        for (suffix in listOf("es", "s", "a", "o")) {
            if (key.length > suffix.length + 2 && key.endsWith(suffix)) {
                dict[key.dropLast(suffix.length)]?.let { return it }
            }
        }
        return null
    }

    fun count(context: Context): Int = load(context).size
}
