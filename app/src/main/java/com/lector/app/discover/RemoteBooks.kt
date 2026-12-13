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

enum class Source(val label: String) {
    GUTENBERG("Project Gutenberg"),
    LIBGEN("LibGen"),
    ANNAS("Anna's Archive"),
    ZLIBRARY("Z-Library"),
}

data class RemoteBook(
    val sourceId: String,
    val title: String,
    val author: String,
    val language: String,
    val epubUrl: String?,
    val textUrl: String?,
    val source: Source,
    val coverColor: Long,
    /** When set and no direct URL is available, the result opens in the browser. */
    val externalUrl: String? = null,
    val extraLabel: String? = null,
) {
    val sourceLabel: String get() = source.label
    val downloadUrl: String? get() = epubUrl ?: textUrl
    val formatLabel: String get() = when {
        epubUrl != null -> "EPUB"
        textUrl != null -> "TXT"
        externalUrl != null -> "WEB"
        else -> "—"
    }
}

object RemoteBooks {

    private const val UA = "LectorApp/0.1 (Android; ebook reader)"

    /** Search the given sources in parallel, merging results (Spanish first). */
    suspend fun search(query: String, sources: Set<Source>): List<RemoteBook> = withContext(Dispatchers.IO) {
        if (query.isBlank() || sources.isEmpty()) return@withContext emptyList()
        val merged = coroutineScope {
            sources.map { s ->
                async {
                    runCatching {
                        when (s) {
                            Source.GUTENBERG -> gutendex(query)
                            Source.LIBGEN -> libgen(query)
                            Source.ANNAS -> annas(query)
                            Source.ZLIBRARY -> zlibrary(query)
                        }
                    }.getOrDefault(emptyList())
                }
            }.awaitAll()
        }.flatten()
        // Deduplicate by sourceId; Spanish first; then by source order; then by title.
        merged.distinctBy { it.sourceId }.sortedWith(
            compareByDescending<RemoteBook> { it.language == "es" || it.language == "spa" }
                .thenBy { it.source.ordinal }
                .thenBy { it.title.lowercase() },
        )
    }

    // ───────────────────────────── Project Gutenberg ─────────────────────────────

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
                    source = Source.GUTENBERG,
                    coverColor = Books.coverColorFor(title),
                ),
            )
        }
        return out
    }

    // ───────────────────────────── LibGen ─────────────────────────────

    private fun libgen(query: String): List<RemoteBook> {
        val q = URLEncoder.encode(query, "UTF-8")
        // Fiction catalog tends to include EPUB/MOBI; the 'simple' view is easy to parse.
        val html = runCatching {
            httpGet("https://libgen.is/fiction/?q=$q&language=&format=epub")
        }.getOrElse { httpGet("https://libgen.rs/fiction/?q=$q&language=&format=epub") }
        // Each row in the results table is <tr>…</tr>; md5 hashes identify the book.
        val rows = Regex("<tr>([\\s\\S]*?)</tr>", RegexOption.IGNORE_CASE).findAll(html)
        val out = ArrayList<RemoteBook>()
        val md5Re = Regex("""([a-fA-F0-9]{32})""")
        val cellRe = Regex("""<td[^>]*>([\s\S]*?)</td>""", RegexOption.IGNORE_CASE)
        for (row in rows) {
            val cells = cellRe.findAll(row.groupValues[1]).map { it.groupValues[1] }.toList()
            if (cells.size < 5) continue
            val md5 = md5Re.find(row.groupValues[1])?.value?.lowercase() ?: continue
            val author = cleanHtml(cells[0])
            // Second cell holds the title inside an <a>; strip "ISBN/series" tail.
            val titleCell = cells[1]
            val title = cleanHtml(Regex("""<a[^>]*>([\s\S]*?)</a>""").find(titleCell)?.groupValues?.get(1) ?: titleCell)
            if (title.isBlank() || author.isBlank()) continue
            val language = cleanHtml(cells.getOrNull(2).orEmpty())
            val ext = cleanHtml(cells.getOrNull(4).orEmpty()).lowercase().let { raw ->
                raw.substringBefore('/').substringBefore(' ').trim()
            }
            if (ext.isNotEmpty() && ext != "epub" && ext != "txt") continue
            val isEpub = ext.isEmpty() || ext == "epub"
            out.add(
                RemoteBook(
                    sourceId = "libgen:$md5",
                    title = title,
                    author = author,
                    language = languageCode(language),
                    epubUrl = if (isEpub) libgenDownloadRef(md5) else null,
                    textUrl = if (!isEpub) libgenDownloadRef(md5) else null,
                    source = Source.LIBGEN,
                    coverColor = Books.coverColorFor(title),
                    externalUrl = "https://libgen.is/fiction/$md5",
                    extraLabel = if (ext.isNotEmpty()) ext.uppercase() else null,
                ),
            )
            if (out.size >= 25) break
        }
        return out
    }

    /** Resolves library.lol's landing page to the direct download URL just-in-time. */
    private fun libgenDownloadRef(md5: String): String = "libgen://$md5"

    private fun resolveLibgenUrl(md5: String): String? {
        // library.lol is the stable download mirror; its page has a "GET" button to the real file.
        val landings = listOf(
            "http://library.lol/main/$md5",
            "http://library.lol/fiction/$md5",
        )
        for (page in landings) {
            val html = runCatching { httpGet(page) }.getOrNull() ?: continue
            // The main "GET" link: <div id="download"><h2><a href="…">GET</a></h2>
            val link = Regex("""id=["']download["'][\s\S]*?<a\s+href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)
            if (!link.isNullOrBlank()) return link
        }
        return null
    }

    // ───────────────────────────── Anna's Archive ─────────────────────────────

    private fun annas(query: String): List<RemoteBook> {
        val q = URLEncoder.encode(query, "UTF-8")
        val raw = httpGet("https://annas-archive.org/search?q=$q&ext=epub&sort=&lang=es&lang=en")
        // Anna's Archive hides additional results inside HTML comments so the browser renders
        // them lazily; strip the comment markers so our regex can see every card.
        val html = raw.replace("<!--", "").replace("-->", "")
        // Results are a stack of <a href="/md5/HASH" …> blocks containing title/author/lang.
        val entryRe = Regex(
            """<a[^>]*href=["']/md5/([a-fA-F0-9]{32})["'][\s\S]*?</a>""",
            RegexOption.IGNORE_CASE,
        )
        val out = ArrayList<RemoteBook>()
        for (m in entryRe.findAll(html)) {
            val md5 = m.groupValues[1].lowercase()
            val block = m.value
            // Title: the biggest <h3> in the card.
            val title = cleanHtml(
                Regex("""<h3[^>]*>([\s\S]*?)</h3>""", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1)
                    ?: Regex("""<div[^>]*truncate[^>]*>([\s\S]*?)</div>""", RegexOption.IGNORE_CASE)
                        .find(block)?.groupValues?.get(1)
                    ?: continue,
            )
            if (title.isBlank()) continue
            // Author line comes in a smaller <div>; language is a plain-text tag near the start.
            val author = cleanHtml(
                Regex("""<div[^>]*italic[^>]*>([\s\S]*?)</div>""", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1)
                    ?: "",
            ).ifBlank { "Autor desconocido" }
            val language = Regex("""\[([a-z]{2,3})(?:,[a-z]{2,3})*]""").find(block)?.groupValues?.get(1).orEmpty()
            val ext = Regex("""\.(epub|txt|pdf)\b""", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1)?.lowercase()
            out.add(
                RemoteBook(
                    sourceId = "annas:$md5",
                    title = title,
                    author = author,
                    language = languageCode(language),
                    epubUrl = null,
                    textUrl = null,
                    source = Source.ANNAS,
                    coverColor = Books.coverColorFor(title),
                    externalUrl = "https://annas-archive.org/md5/$md5",
                    extraLabel = ext?.uppercase(),
                ),
            )
            if (out.size >= 25) break
        }
        return out
    }

    // ───────────────────────────── Z-Library ─────────────────────────────

    private fun zlibrary(query: String): List<RemoteBook> {
        // Z-Library's search requires account sign-in and rotates domains behind Cloudflare,
        // so we surface one synthetic result that opens its search page in the browser.
        val q = URLEncoder.encode(query, "UTF-8")
        return listOf(
            RemoteBook(
                sourceId = "zlib:search:$query",
                title = "Buscar «$query» en Z-Library",
                author = "Requiere cuenta Z-Library",
                language = "",
                epubUrl = null,
                textUrl = null,
                source = Source.ZLIBRARY,
                coverColor = Books.coverColorFor("Z$query"),
                externalUrl = "https://z-library.sk/s/$q",
            ),
        )
    }

    // ───────────────────────────── Download ─────────────────────────────

    /** Download a remote book into the library and return the stored [Book]. */
    suspend fun download(context: Context, remote: RemoteBook): Book? = withContext(Dispatchers.IO) {
        val url = resolveDownload(remote) ?: return@withContext null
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

    /** Some sources produce a placeholder URL that must be resolved to a real file link. */
    private fun resolveDownload(remote: RemoteBook): String? {
        val url = remote.downloadUrl ?: return null
        if (url.startsWith("libgen://")) return resolveLibgenUrl(url.removePrefix("libgen://"))
        return url
    }

    suspend fun alreadyHave(context: Context, remote: RemoteBook): Boolean = withContext(Dispatchers.IO) {
        AppDatabase.get(context).bookDao().get(idFor(remote.sourceId)) != null
    }

    fun bookIdFor(sourceId: String): String = idFor(sourceId)

    private fun idFor(sourceId: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        return md.digest(sourceId.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
    }

    // ───────────────────────────── Helpers ─────────────────────────────

    private fun cleanHtml(s: String): String =
        s.replace(Regex("""<[^>]+>"""), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun languageCode(raw: String): String {
        val l = raw.trim().lowercase()
        return when {
            l.isEmpty() -> ""
            l == "es" || l == "spa" || l.startsWith("span") || l.startsWith("castellano") || l.startsWith("español") -> "es"
            l == "en" || l == "eng" || l.startsWith("engl") -> "en"
            l.length <= 3 -> l
            else -> l.take(2)
        }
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
