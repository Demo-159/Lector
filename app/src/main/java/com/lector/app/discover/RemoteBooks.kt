package com.lector.app.discover

import android.content.Context
import com.lector.app.book.Books
import com.lector.app.book.Epub
import com.lector.app.data.AppDatabase
import com.lector.app.data.Book
import com.lector.app.data.BookFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer

data class RemoteBook(
    val sourceId: String,
    val title: String,
    val author: String,
    val language: String,
    val epubUrl: String?,
    val textUrl: String?,
    /** A legal web page to read, borrow or buy the book when there is no free file to download. */
    val infoUrl: String?,
    val source: String,
    val coverColor: Long,
) {
    /** A free, legal file we can download straight into the library. */
    val downloadUrl: String? get() = epubUrl ?: textUrl
    val formatLabel: String get() = when {
        epubUrl != null -> "EPUB"
        textUrl != null -> "TXT"
        infoUrl != null -> "WEB"
        else -> "—"
    }
}

object RemoteBooks {

    private const val UA = "LectorApp/0.1 (Android; ebook reader)"

    /**
     * Searches every source in parallel and merges the results. Project Gutenberg offers free,
     * public-domain files we can download in the app; Open Library and Google Books widen the
     * catalogue (so copyrighted titles like "Crónica de una muerte anunciada" show up) and link
     * out to a legal place to read, borrow or buy them.
     */
    suspend fun search(query: String): List<RemoteBook> = coroutineScope {
        if (query.isBlank()) return@coroutineScope emptyList()
        val tasks = listOf(
            async(Dispatchers.IO) { runCatching { gutendex(query) }.getOrDefault(emptyList()) },
            async(Dispatchers.IO) { runCatching { openLibrary(query) }.getOrDefault(emptyList()) },
            async(Dispatchers.IO) { runCatching { googleBooks(query) }.getOrDefault(emptyList()) },
        )
        val merged = dedup(tasks.awaitAll().flatten())
        // Spanish first, then titles we can download for free, then the rest.
        merged.sortedWith(
            compareByDescending<RemoteBook> { it.language == "es" }
                .thenByDescending { it.downloadUrl != null },
        )
    }

    private fun dedup(books: List<RemoteBook>): List<RemoteBook> {
        val byKey = LinkedHashMap<String, RemoteBook>()
        for (b in books) {
            val key = normalize(b.title) + "|" + normalize(b.author).take(20)
            val existing = byKey[key]
            when {
                existing == null -> byKey[key] = b
                // Prefer the entry we can actually download for free.
                existing.downloadUrl == null && b.downloadUrl != null -> byKey[key] = b
            }
        }
        return byKey.values.toList()
    }

    private fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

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
                    infoUrl = null,
                    source = "Project Gutenberg",
                    coverColor = Books.coverColorFor(title),
                ),
            )
        }
        return out
    }

    /**
     * Open Library (Internet Archive). Huge catalogue including copyrighted titles. We don't try to
     * pull a file from here — some scans are public domain and some are lending-only — so each hit
     * links to its Open Library page, where the reader can read, borrow or buy it legally.
     */
    private fun openLibrary(query: String): List<RemoteBook> {
        val q = URLEncoder.encode(query, "UTF-8")
        val json = httpGet(
            "https://openlibrary.org/search.json?q=$q&limit=20" +
                "&fields=key,title,author_name,language,ebook_access",
        )
        val docs = JSONObject(json).optJSONArray("docs") ?: return emptyList()
        val out = ArrayList<RemoteBook>(docs.length())
        for (i in 0 until docs.length()) {
            val d = docs.getJSONObject(i)
            val title = d.optString("title")
            if (title.isBlank()) continue
            val key = d.optString("key")
            if (key.isBlank()) continue
            val authors = d.optJSONArray("author_name")
            val author = if (authors != null && authors.length() > 0) authors.getString(0) else "Autor desconocido"
            // A work lists every language it was published in; favour Spanish for this app.
            val langs = d.optJSONArray("language")
            val language = when {
                langs == null || langs.length() == 0 -> ""
                (0 until langs.length()).any { langs.getString(it).lowercase() in setOf("spa", "es") } -> "es"
                else -> mapLang(langs.getString(0))
            }
            out.add(
                RemoteBook(
                    sourceId = "openlibrary:$key",
                    title = title,
                    author = author,
                    language = language,
                    epubUrl = null,
                    textUrl = null,
                    infoUrl = "https://openlibrary.org$key",
                    source = "Open Library",
                    coverColor = Books.coverColorFor(title),
                ),
            )
        }
        return out
    }

    /**
     * Google Books. Broadest catalogue of all. Copyrighted titles come back with a preview/buy
     * page; public-domain ones carry a free "read/download" button on that same page. We link to it
     * rather than downloading, so the reader always lands on a legal copy.
     */
    private fun googleBooks(query: String): List<RemoteBook> {
        val q = URLEncoder.encode(query, "UTF-8")
        val json = httpGet("https://www.googleapis.com/books/v1/volumes?q=$q&maxResults=20&country=US")
        val items = JSONObject(json).optJSONArray("items") ?: return emptyList()
        val out = ArrayList<RemoteBook>(items.length())
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            val info = item.optJSONObject("volumeInfo") ?: continue
            val title = info.optString("title")
            if (title.isBlank()) continue
            val authors = info.optJSONArray("authors")
            val author = if (authors != null && authors.length() > 0) authors.getString(0) else "Autor desconocido"
            val language = mapLang(info.optString("language"))
            val link = info.optString("canonicalVolumeLink").ifBlank { info.optString("infoLink") }
            if (link.isBlank()) continue
            out.add(
                RemoteBook(
                    sourceId = "google:${item.optString("id")}",
                    title = title,
                    author = author,
                    language = language,
                    epubUrl = null,
                    textUrl = null,
                    infoUrl = link,
                    source = "Google Books",
                    coverColor = Books.coverColorFor(title),
                ),
            )
        }
        return out
    }

    /** Open Library uses ISO 639-2 codes (spa, eng); the app keys off the 2-letter ones. */
    private fun mapLang(code: String): String = when (code.lowercase()) {
        "spa", "es" -> "es"
        "eng", "en" -> "en"
        "fre", "fra", "fr" -> "fr"
        "ger", "deu", "de" -> "de"
        "ita", "it" -> "it"
        "por", "pt" -> "pt"
        else -> code.lowercase()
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
