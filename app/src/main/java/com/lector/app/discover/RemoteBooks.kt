package com.lector.app.discover

import android.content.Context
import com.lector.app.book.Books
import com.lector.app.book.Epub
import com.lector.app.book.Html
import com.lector.app.data.AppDatabase
import com.lector.app.data.Book
import com.lector.app.data.BookFormat
import kotlinx.coroutines.CancellationException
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
    /** Direct file URL, or `libgen://<md5>` to be resolved through a LibGen mirror. */
    val downloadUrl: String?,
    val format: BookFormat?,
    val source: Source,
    val coverColor: Long,
    /** Page to open in the browser (book page or the site's search). */
    val externalUrl: String? = null,
) {
    val sourceLabel: String get() = source.label
    val formatLabel: String get() = when (format) {
        BookFormat.EPUB -> "EPUB"
        BookFormat.TXT -> "TXT"
        BookFormat.PDF -> "PDF"
        BookFormat.HTML -> "HTML"
        else -> if (externalUrl != null) "WEB" else "—"
    }
}

data class SearchOutcome(val books: List<RemoteBook>, val failed: List<Source>)

object RemoteBooks {

    private const val UA = "Mozilla/5.0 (Linux; Android 14) LectorApp/0.1"
    private const val MAX_PER_SOURCE = 25

    // Shadow-library domains change often; the first one that answers is remembered.
    private val LIBGEN_MIRRORS = listOf("libgen.li", "libgen.gl", "libgen.bz", "libgen.la", "libgen.vg")
    private val ANNAS_MIRRORS = listOf("annas-archive.gl", "annas-archive.pk", "annas-archive.gd")
    private const val ZLIB_HOST = "z-library.sk"

    @Volatile private var libgenHost: String? = null
    @Volatile private var annasHost: String? = null

    suspend fun search(query: String, sources: Set<Source>): SearchOutcome = withContext(Dispatchers.IO) {
        if (query.isBlank() || sources.isEmpty()) return@withContext SearchOutcome(emptyList(), emptyList())
        val perSource = coroutineScope {
            sources.map { s ->
                async {
                    try {
                        s to when (s) {
                            Source.GUTENBERG -> gutendex(query)
                            Source.LIBGEN -> libgen(query)
                            Source.ANNAS -> annas(query)
                            Source.ZLIBRARY -> zlibrary(query)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        s to null
                    }
                }
            }.awaitAll()
        }
        val failed = perSource.filter { it.second == null }.map { it.first }.sortedBy { it.ordinal }
        val books = perSource.mapNotNull { it.second }.flatten()
            .sortedWith(
                compareByDescending<RemoteBook> { it.language == "es" }
                    .thenBy { it.source.ordinal },
            )
            // LibGen and Anna's share md5 ids; keep the first (LibGen, which downloads directly).
            .distinctBy { it.sourceId }
        SearchOutcome(books, failed)
    }

    // ───────────────────────────── Project Gutenberg ─────────────────────────────

    private fun gutendex(query: String): List<RemoteBook> {
        val q = URLEncoder.encode(query, "UTF-8")
        val root = JSONObject(httpGet("https://gutendex.com/books?search=$q"))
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
                    downloadUrl = epub ?: text,
                    format = when {
                        epub != null -> BookFormat.EPUB
                        text != null -> BookFormat.TXT
                        else -> null
                    },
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
        val path = "/index.php?req=$q&columns%5B%5D=t&columns%5B%5D=a" +
            "&objects%5B%5D=f&topics%5B%5D=l&topics%5B%5D=f&res=50&filesuns=all"
        val (host, html) = firstWorking(LIBGEN_MIRRORS, libgenHost) { h -> httpGet("https://$h$path") }
        libgenHost = host
        return parseLibgen(html, host)
    }

    /** Parses a libgen.li-style results table (`id="tablelibgen"`). */
    internal fun parseLibgen(html: String, host: String): List<RemoteBook> {
        val table = Regex("""<table[^>]*id=["']tablelibgen["'][\s\S]*?</table>""", RegexOption.IGNORE_CASE)
            .find(html)?.value ?: html
        // Map columns by header text so a reordered table still parses.
        val headers = Regex("""<th[^>]*>([\s\S]*?)</th>""", RegexOption.IGNORE_CASE)
            .findAll(table).map { cleanHtml(it.groupValues[1]).lowercase() }.toList()
        fun col(vararg names: String, default: Int) =
            headers.indexOfFirst { h -> names.any { h.contains(it) } }.takeIf { it >= 0 } ?: default
        val titleCol = col("title", "título", default = 0)
        val authorCol = col("author", "autor", default = 1)
        val langCol = col("language", "idioma", default = 4)
        val extCol = col("ext", default = 7)

        val out = ArrayList<RemoteBook>()
        val rowRe = Regex("""<tr[^>]*>([\s\S]*?)</tr>""", RegexOption.IGNORE_CASE)
        val cellRe = Regex("""<td[^>]*>([\s\S]*?)</td>""", RegexOption.IGNORE_CASE)
        for (row in rowRe.findAll(table)) {
            val body = row.groupValues[1]
            val md5 = MD5_RE.find(body)?.groupValues?.get(1)?.lowercase() ?: continue
            val cells = cellRe.findAll(body).map { it.groupValues[1] }.toList()
            if (cells.size <= maxOf(titleCol, authorCol)) continue
            val title = libgenTitle(cells[titleCol])
            if (title.isBlank()) continue
            val format = formatFor(cleanHtml(cells.getOrNull(extCol).orEmpty()))
            out.add(
                RemoteBook(
                    sourceId = "md5:$md5",
                    title = title,
                    author = cleanHtml(cells[authorCol]).ifBlank { "Autor desconocido" },
                    language = languageCode(cleanHtml(cells.getOrNull(langCol).orEmpty())),
                    downloadUrl = if (format != null) "libgen://$md5" else null,
                    format = format,
                    source = Source.LIBGEN,
                    coverColor = Books.coverColorFor(title),
                    externalUrl = "https://$host/ads.php?md5=$md5",
                ),
            )
            if (out.size >= MAX_PER_SOURCE) break
        }
        return out
    }

    private fun libgenTitle(cell: String): String {
        // The title cell also holds series links, ISBNs and badges; prefer the edition link.
        val links = Regex("""<a\s[^>]*href=["']([^"']*)["'][^>]*>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)
            .findAll(cell).map { it.groupValues[1] to cleanHtml(it.groupValues[2]) }
            .filter { it.second.isNotBlank() }.toList()
        val edition = links.firstOrNull { it.first.contains("edition.php") || it.first.contains("book/index.php") }
        val best = edition ?: links.filterNot { it.first.contains("series.php") }.maxByOrNull { it.second.length }
        return best?.second ?: cleanHtml(cell)
    }

    /** Follows a LibGen mirror's `ads.php` page to its `get.php` file link. */
    private fun downloadFromLibgen(md5: String, dest: File): Boolean {
        val hosts = listOfNotNull(libgenHost) + LIBGEN_MIRRORS.filter { it != libgenHost }
        for (host in hosts) {
            val ads = "https://$host/ads.php?md5=$md5"
            val html = runCatching { httpGet(ads) }.getOrNull() ?: continue
            val href = Regex("""href=["']([^"']*get\.php\?[^"']*)["']""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)?.replace("&amp;", "&") ?: continue
            val url = URL(URL(ads), href).toString()
            if (runCatching { download(url, dest) }.isSuccess && looksLikeBook(dest)) {
                libgenHost = host
                return true
            }
        }
        return false
    }

    // ───────────────────────────── Anna's Archive ─────────────────────────────

    private fun annas(query: String): List<RemoteBook> {
        val q = URLEncoder.encode(query, "UTF-8")
        val (host, html) = firstWorking(ANNAS_MIRRORS, annasHost) { h -> httpGet("https://$h/search?q=$q") }
        annasHost = host
        return parseAnnas(html, host)
    }

    /**
     * Parses Anna's Archive search results. Each card is the stretch of HTML between one
     * `/md5/<hash>` link and the next distinct hash, so class-name changes don't break it.
     */
    internal fun parseAnnas(raw: String, host: String): List<RemoteBook> {
        // Extra results are served inside HTML comments for lazy rendering.
        val html = raw.replace("<!--", "").replace("-->", "")
            .replace(Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE), "")
        val firstPos = LinkedHashMap<String, Int>()
        for (m in Regex("""href=["']/md5/([a-fA-F0-9]{32})""").findAll(html)) {
            firstPos.putIfAbsent(m.groupValues[1].lowercase(), m.range.first)
        }
        val starts = firstPos.entries.toList()
        val out = ArrayList<RemoteBook>()
        for ((i, entry) in starts.withIndex()) {
            val md5 = entry.key
            // Back up to the start of the enclosing tag so the first link is whole.
            val from = html.lastIndexOf('<', entry.value).coerceAtLeast(0)
            val to = starts.getOrNull(i + 1)?.value?.let { html.lastIndexOf('<', it) } ?: minOf(html.length, from + 6000)
            val card = html.substring(from, maxOf(from, to))

            val h3 = Regex("""<h3[^>]*>([\s\S]*?)</h3>""", RegexOption.IGNORE_CASE).find(card)?.groupValues?.get(1)
            val linkTexts = Regex("""<a[^>]*href=["']/md5/$md5["'][^>]*>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)
                .findAll(card).map { cleanHtml(it.groupValues[1]) }.filter { it.isNotBlank() }.toList()
            val title = h3?.let(::cleanHtml)?.takeIf { it.isNotBlank() } ?: linkTexts.maxByOrNull { it.length } ?: continue

            val author = Regex("""<a[^>]*href=["']/search\?q=[^"']*["'][^>]*>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)
                .findAll(card).map { cleanHtml(it.groupValues[1]) }.firstOrNull { it.isNotBlank() && it != title }
                ?: Regex("""<div[^>]*italic[^>]*>([\s\S]*?)</div>""", RegexOption.IGNORE_CASE)
                    .findAll(card).map { cleanHtml(it.groupValues[1]) }.lastOrNull { it.isNotBlank() }
                ?: "Autor desconocido"

            val text = cleanHtml(card)
            val language = Regex("""\[([a-z]{2,3})]""").find(text)?.groupValues?.get(1).orEmpty()
            val ext = Regex("""(?:\.|·\s*|,\s*)(epub|pdf|txt|mobi|azw3|fb2|djvu|cbr|cbz)\b""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.get(1)?.lowercase()
            val format = ext?.let(::formatFor)
            // Files mirrored from LibGen ("lgli"/"lgrs") can be fetched directly by md5.
            val onLibgen = Regex("""\blg(li|rs)\b""").containsMatchIn(text)
            out.add(
                RemoteBook(
                    sourceId = "md5:$md5",
                    title = title,
                    author = author,
                    language = languageCode(language),
                    downloadUrl = if (format != null && onLibgen) "libgen://$md5" else null,
                    format = format,
                    source = Source.ANNAS,
                    coverColor = Books.coverColorFor(title),
                    externalUrl = "https://$host/md5/$md5",
                ),
            )
            if (out.size >= MAX_PER_SOURCE) break
        }
        return out
    }

    // ───────────────────────────── Z-Library ─────────────────────────────

    private fun zlibrary(query: String): List<RemoteBook> {
        // Z-Library needs a signed-in account behind Cloudflare: hand the search to the browser.
        val q = URLEncoder.encode(query, "UTF-8").replace("+", "%20")
        return listOf(
            RemoteBook(
                sourceId = "zlib:search:$query",
                title = "Buscar «$query» en Z-Library",
                author = "Se abre en el navegador · requiere cuenta",
                language = "",
                downloadUrl = null,
                format = null,
                source = Source.ZLIBRARY,
                coverColor = Books.coverColorFor("Z$query"),
                externalUrl = "https://$ZLIB_HOST/s/$q",
            ),
        )
    }

    // ───────────────────────────── Download ─────────────────────────────

    /** Download a remote book into the library and return the stored [Book]. */
    suspend fun download(context: Context, remote: RemoteBook): Book? = withContext(Dispatchers.IO) {
        val url = remote.downloadUrl ?: return@withContext null
        val id = idFor(remote.sourceId)
        val ext = when (remote.format) {
            BookFormat.EPUB -> "epub"
            BookFormat.PDF -> "pdf"
            else -> "txt"
        }
        val safeName = remote.title.replace(Regex("[^A-Za-z0-9._ -]"), "_").take(60).ifBlank { "libro" }
        val dest = File(Books.booksDir(context), "$id-$safeName.$ext")

        val ok = if (url.startsWith("libgen://")) {
            downloadFromLibgen(url.removePrefix("libgen://"), dest)
        } else {
            runCatching { download(url, dest) }.isSuccess && looksLikeBook(dest)
        }
        if (!ok) {
            dest.delete()
            return@withContext null
        }

        val format = sniffFormat(dest) ?: remote.format ?: BookFormat.TXT
        val meta = if (format == BookFormat.EPUB) runCatching { Epub.readMeta(dest) }.getOrNull() else null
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

    // ───────────────────────────── Helpers ─────────────────────────────

    private val MD5_RE = Regex("""md5=([a-fA-F0-9]{32})""")

    private fun <T> firstWorking(hosts: List<String>, preferred: String?, fetch: (String) -> T): Pair<String, T> {
        val order = listOfNotNull(preferred) + hosts.filter { it != preferred }
        var last: Exception? = null
        for (h in order) {
            try {
                return h to fetch(h)
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IllegalStateException("No mirrors")
    }

    private fun formatFor(ext: String): BookFormat? = when (ext.trim().lowercase()) {
        "epub" -> BookFormat.EPUB
        "pdf" -> BookFormat.PDF
        "txt" -> BookFormat.TXT
        else -> null
    }

    /** Mirrors answer errors with an HTML page and status 200; reject those. */
    private fun looksLikeBook(file: File): Boolean {
        if (!file.exists() || file.length() < 64) return false
        if (sniffFormat(file) != null) return true
        val head = file.inputStream().use { s -> ByteArray(256).let { it.copyOf(s.read(it).coerceAtLeast(0)) } }
        val start = head.toString(Charsets.UTF_8).trimStart().lowercase()
        return !(start.startsWith("<!doctype") || start.startsWith("<html"))
    }

    private fun sniffFormat(file: File): BookFormat? {
        val head = file.inputStream().use { s -> ByteArray(4).let { it.copyOf(s.read(it).coerceAtLeast(0)) } }
        return when {
            head.size >= 2 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte() -> BookFormat.EPUB
            head.size >= 4 && String(head, Charsets.US_ASCII) == "%PDF" -> BookFormat.PDF
            else -> null
        }
    }

    internal fun cleanHtml(s: String): String =
        Html.decodeEntities(s.replace(Regex("""<[^>]+>"""), " "))
            .replace(' ', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()

    internal fun languageCode(raw: String): String {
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
        val conn = open(urlStr, readTimeout = 15000)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            return conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            conn.disconnect()
        }
    }

    private fun download(urlStr: String, dest: File) {
        val conn = open(urlStr, readTimeout = 60000)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            conn.inputStream.use { input -> java.io.FileOutputStream(dest).use { input.copyTo(it) } }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(urlStr: String, readTimeout: Int): HttpURLConnection {
        var current = urlStr
        repeat(6) {
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = readTimeout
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
        throw RuntimeException("Too many redirects")
    }
}
