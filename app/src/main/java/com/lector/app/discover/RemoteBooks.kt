package com.lector.app.discover

import android.content.Context
import com.lector.app.book.Books
import com.lector.app.book.Epub
import com.lector.app.data.AppDatabase
import com.lector.app.data.Book
import com.lector.app.data.BookFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

data class RemoteBook(
    val sourceId: String,
    val title: String,
    val author: String,
    val language: String,
    val epubUrl: String?,
    val textUrl: String?,
    val source: String,
    val coverColor: Long,
) {
    val downloadUrl: String? get() = epubUrl ?: textUrl
    val formatLabel: String get() = when {
        epubUrl != null -> "EPUB"
        textUrl != null -> "TXT"
        else -> "—"
    }
}

object RemoteBooks {

    private const val UA = "LectorApp/0.1 (Android; ebook reader)"

    suspend fun search(query: String): List<RemoteBook> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching { gutendex(query) }.getOrDefault(emptyList())
    }

    private fun gutendex(query: String): List<RemoteBook> {
        val q = URLEncoder.encode(query, "UTF-8")
        val json = httpGet("https://gutendex.com/books?search=$q")
        val root = JSONObject(json)
        val results = root.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<RemoteBook>(results.length())
        for (i in 0 until results.length()) {
            val b = results.getJSONObject(i)
            val title = b.optString("title")
            if (title.isBlank()) continue
            val authors = b.optJSONArray("authors")
            val author = if (authors != null && authors.length() > 0)
                authors.getJSONObject(0).optString("name") else "Autor desconocido"
            val langs = b.optJSONArray("languages")
            val language = if (langs != null && langs.length() > 0) langs.getString(0) else ""
            val formats = b.optJSONObject("formats") ?: JSONObject()
            var epub: String? = null
            var text: String? = null
            val keys = formats.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val url = formats.optString(k)
                when {
                    k.startsWith("application/epub+zip") && epub == null -> epub = url
                    k.startsWith("text/plain") && !url.endsWith(".zip") && text == null -> text = url
                }
            }
            out.add(
                RemoteBook(
                    sourceId = "gutenberg:${b.optInt("id")}",
                    title = title,
                    author = author,
                    language = language,
                    epubUrl = epub,
                    textUrl = text,
                    source = "Project Gutenberg",
                    coverColor = Books.coverColorFor(title),
                ),
            )
        }
        // Spanish first, then the rest.
        return out.sortedByDescending { it.language == "es" }
    }

    /** Download a remote book into the library and return the stored [Book]. */
    suspend fun download(context: Context, remote: RemoteBook): Book? = withContext(Dispatchers.IO) {
        val url = remote.downloadUrl ?: return@withContext null
        val isEpub = remote.epubUrl != null
        val id = idFor(remote.sourceId)
        val ext = if (isEpub) "epub" else "txt"
        val safeName = remote.title.replace(Regex("[^A-Za-z0-9._ -]"), "_").take(60).ifBlank { "libro" }
        val dest = File(Books.booksDir(context), "$id-$safeName.$ext")

        download(url, dest)

        val format = if (isEpub) BookFormat.EPUB else BookFormat.TXT
        val meta = if (isEpub) runCatching { Epub.readMeta(dest) }.getOrNull() else null
        val book = Book(
            id = id,
            title = meta?.title ?: remote.title,
            author = meta?.author ?: remote.author,
            filePath = dest.absolutePath,
            format = format,
            coverColor = remote.coverColor,
            addedAt = System.currentTimeMillis(),
        )
        AppDatabase.get(context).bookDao().upsert(book)
        book
    }

    suspend fun alreadyHave(context: Context, remote: RemoteBook): Boolean = withContext(Dispatchers.IO) {
        AppDatabase.get(context).bookDao().get(idFor(remote.sourceId)) != null
    }

    fun bookIdFor(sourceId: String): String = idFor(sourceId)

    private fun idFor(sourceId: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        return md.digest(sourceId.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
    }

    private fun httpGet(urlStr: String): String {
        val conn = open(urlStr)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            return conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            conn.disconnect()
        }
    }

    private fun download(urlStr: String, dest: File) {
        val conn = open(urlStr)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            conn.inputStream.use { input -> dest.outputStream.use { input.copyTo(it) } }
        } finally {
            conn.disconnect()
        }
    }

    private val File.outputStream get() = java.io.FileOutputStream(this)

    private fun open(urlStr: String): HttpURLConnection {
        var current = urlStr
        repeat(5) {
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Accept", "*/*")
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location") ?: return conn
                conn.disconnect()
                current = URL(URL(current), loc).toString()
            } else {
                return conn
            }
        }
        return URL(current).openConnection() as HttpURLConnection
    }
}
