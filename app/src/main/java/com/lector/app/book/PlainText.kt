package com.lector.app.book

import java.io.File

object PlainText {

    fun read(file: File): BookContent {
        val text = file.readText(detectCharset(file))
        val paragraphs = text
            .replace("\r\n", "\n")
            .split(Regex("\n[ \\t]*\n"))
            .map { it.replace('\n', ' ').trim() }
            .filter { it.isNotEmpty() }
            .map { Block.Paragraph(it) as Block }
        return BookContent(listOf(Chapter(null, paragraphs.ifEmpty { listOf(Block.Paragraph("(Archivo vacío)")) })))
    }

    fun readHtml(file: File): BookContent {
        val blocks = Html.toBlocks(file.readText(detectCharset(file)))
        return BookContent(listOf(Chapter(null, blocks.ifEmpty { listOf(Block.Paragraph("(Vacío)")) })))
    }

    private fun detectCharset(file: File) = Charsets.UTF_8
}
