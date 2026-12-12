package com.lector.app.book

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.lector.app.data.AppDatabase
import com.lector.app.data.Book
import com.lector.app.data.BookFormat
import java.io.File
import java.security.MessageDigest

object Books {

    private val coverPalette = longArrayOf(
        0xFF8B2E2A, 0xFF2F4858, 0xFFC9A15A, 0xFF4E6E58,
        0xFF5B4B8A, 0xFF7A4B2A, 0xFF1D3B53, 0xFF3E5B3A, 0xFF5A3E6B,
    )

    fun booksDir(context: Context): File =
        File(context.filesDir, "books").apply { mkdirs() }

    fun coverColorFor(key: String): Long {
        var h = 0
        for (c in key) h = h * 31 + c.code
        return coverPalette[((h % coverPalette.size) + coverPalette.size) % coverPalette.size]
    }

    fun detectFormat(name: String): BookFormat = when (name.substringAfterLast('.', "").lowercase()) {
        "txt", "text", "md" -> BookFormat.TXT
        "epub" -> BookFormat.EPUB
        "pdf" -> BookFormat.PDF
        "htm", "html", "xhtml" -> BookFormat.HTML
        else -> BookFormat.UNKNOWN
    }

    /** Copy an opened document into internal storage and register it. Returns the stored book, or null. */
    suspend fun importFromUri(context: Context, uri: Uri): Book? {
        val displayName = queryName(context, uri) ?: "libro"
        var format = detectFormat(displayName)
        val safeName = displayName.replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "libro" }
        val id = idFor(displayName, System.currentTimeMillis())
        val dest = File(booksDir(context), "$id-$safeName")

        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { out -> input.copyTo(out) }
        } ?: return null

        if (format == BookFormat.UNKNOWN) format = sniff(dest)

        val meta = when (format) {
            BookFormat.EPUB -> runCatching { Epub.readMeta(dest) }.getOrNull()
            else -> null
        } ?: BookMeta(dest.nameWithoutExtension.substringAfter('-').ifBlank { displayName }, "Autor desconocido")

        val book = Book(
            id = id,
            title = meta.title,
            author = meta.author,
            filePath = dest.absolutePath,
            format = format,
            coverColor = coverColorFor(meta.title),
            addedAt = System.currentTimeMillis(),
        )
        AppDatabase.get(context).bookDao().upsert(book)
        return book
    }

    fun loadContent(context: Context, book: Book): BookContent {
        val file = File(book.filePath)
        if (!file.exists()) return BookContent(listOf(Chapter(null, listOf(Block.Paragraph("No se encontró el archivo del libro.")))))
        return when (book.format) {
            BookFormat.EPUB -> runCatching { Epub.read(file).second }.getOrElse { errorContent(it) }
            BookFormat.TXT -> runCatching { PlainText.read(file) }.getOrElse { errorContent(it) }
            BookFormat.HTML -> runCatching { PlainText.readHtml(file) }.getOrElse { errorContent(it) }
            BookFormat.PDF -> runCatching { Pdf.read(context, file) }.getOrElse { errorContent(it) }
            BookFormat.UNKNOWN -> runCatching { PlainText.read(file) }.getOrElse { errorContent(it) }
        }
    }

    private fun errorContent(t: Throwable) =
        BookContent(listOf(Chapter(null, listOf(Block.Paragraph("No se pudo abrir este libro (${t.message ?: "error"})."))) ))

    private fun sniff(file: File): BookFormat {
        val head = file.inputStream().use { ins -> ByteArray(4).also { ins.read(it) } }
        return when {
            head.size >= 2 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte() -> BookFormat.EPUB // "PK" zip
            head.size >= 4 && head[0] == 0x25.toByte() && head[1] == 0x50.toByte() &&
                head[2] == 0x44.toByte() && head[3] == 0x46.toByte() -> BookFormat.PDF // "%PDF"
            else -> BookFormat.TXT
        }
    }

    private fun queryName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    private fun idFor(name: String, time: Long): String {
        val md = MessageDigest.getInstance("SHA-1")
        val bytes = md.digest("$name:$time".toByteArray())
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }
}
