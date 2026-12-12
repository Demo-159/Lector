package com.lector.app.book

/** A block of content inside a chapter: a paragraph of text, a heading, or an image. */
sealed interface Block {
    data class Paragraph(val text: String) : Block
    data class Heading(val text: String) : Block
    /** Image stored as an absolute file path on disk (extracted from the book). */
    data class Image(val path: String) : Block
}

data class Chapter(
    val title: String?,
    val blocks: List<Block>,
)

data class BookContent(
    val chapters: List<Chapter>,
) {
    val isEmpty: Boolean get() = chapters.all { it.blocks.isEmpty() }
}

/** Metadata extracted while importing, before the book is stored. */
data class BookMeta(
    val title: String,
    val author: String,
)
