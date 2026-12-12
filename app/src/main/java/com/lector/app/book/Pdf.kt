package com.lector.app.book

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

/**
 * Opens a PDF *as text*: extracts embedded text, and for scanned pages (no text layer)
 * runs on-device OCR. The result is cached next to the file so later opens are instant.
 */
object Pdf {

    private const val OCR_MIN_CHARS = 12 // pages with less are treated as scanned

    fun read(context: Context, file: File): BookContent {
        val cache = File(file.absolutePath + ".lector.txt")
        if (cache.exists() && cache.length() > 0) {
            return fromText(cache.readText(Charsets.UTF_8))
        }
        val text = runCatching { extract(context, file) }.getOrNull()
        if (text.isNullOrBlank()) {
            return BookContent(
                listOf(
                    Chapter(
                        null,
                        listOf(Block.Paragraph("No se pudo extraer el texto de este PDF. Puede estar protegido o dañado.")),
                    ),
                ),
            )
        }
        runCatching { cache.writeText(text, Charsets.UTF_8) }
        return fromText(text)
    }

    private fun fromText(text: String): BookContent {
        val paragraphs = text
            .split(Regex("\n[ \\t]*\n"))
            .map { it.replace(Regex("[ \\t]*\n[ \\t]*"), " ").trim() }
            .filter { it.isNotEmpty() }
            .map { Block.Paragraph(it) as Block }
        return BookContent(listOf(Chapter(null, paragraphs.ifEmpty { listOf(Block.Paragraph("(PDF sin texto)")) })))
    }

    private fun extract(context: Context, file: File): String {
        val sb = StringBuilder()
        PDDocument.load(file).use { doc ->
            val stripper = PDFTextStripper()
            val pages = doc.numberOfPages
            val scanned = ArrayList<Int>()
            for (p in 1..pages) {
                stripper.startPage = p
                stripper.endPage = p
                val pageText = runCatching { stripper.getText(doc) }.getOrDefault("")
                if (pageText.trim().length >= OCR_MIN_CHARS) {
                    sb.append(pageText.trim()).append("\n\n")
                } else {
                    scanned.add(p)
                    sb.append("\u0000$p\u0000\n\n") // placeholder to fill via OCR
                }
            }
            if (scanned.isNotEmpty()) {
                val ocr = ocrPages(context, file, scanned)
                var result = sb.toString()
                for ((page, pageText) in ocr) {
                    result = result.replace("\u0000$page\u0000", pageText.trim())
                }
                // Drop any placeholders that OCR could not fill.
                result = result.replace(Regex("\u0000\\d+\u0000"), "")
                return result
            }
        }
        return sb.toString()
    }

    private fun ocrPages(context: Context, file: File, pages: List<Int>): Map<Int, String> {
        val out = HashMap<Int, String>()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                for (p in pages) {
                    val index = p - 1
                    if (index < 0 || index >= renderer.pageCount) continue
                    runCatching {
                        renderer.openPage(index).use { page ->
                            val scale = 2
                            val bmp = Bitmap.createBitmap(page.width * scale, page.height * scale, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val image = InputImage.fromBitmap(bmp, 0)
                            val result = Tasks.await(recognizer.process(image))
                            out[p] = result.text
                            bmp.recycle()
                        }
                    }
                }
            }
        }
        recognizer.close()
        return out
    }
}
