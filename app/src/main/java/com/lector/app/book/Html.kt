package com.lector.app.book

/** Minimal, dependency-free HTML/XHTML to text-block conversion for EPUB chapters. */
object Html {

    private val scriptStyle = Regex("(?is)<(script|style)[^>]*>.*?</\\1>")
    private val comments = Regex("(?s)<!--.*?-->")
    private val headingOpen = Regex("(?i)<h[1-6][^>]*>")
    private val tag = Regex("(?s)<[^>]+>")
    private val whitespaceRun = Regex("[ \\t\\x0B\\f\\r]+")
    private val blankLines = Regex("\\n{2,}")

    private val entities = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
        "nbsp" to " ", "mdash" to "—", "ndash" to "–", "hellip" to "…",
        "laquo" to "«", "raquo" to "»", "iexcl" to "¡", "iquest" to "¿",
        "aacute" to "á", "eacute" to "é", "iacute" to "í", "oacute" to "ó", "uacute" to "ú",
        "Aacute" to "Á", "Eacute" to "É", "Iacute" to "Í", "Oacute" to "Ó", "Uacute" to "Ú",
        "ntilde" to "ñ", "Ntilde" to "Ñ", "uuml" to "ü", "Uuml" to "Ü",
        "ldquo" to "“", "rdquo" to "”", "lsquo" to "‘", "rsquo" to "’",
        "deg" to "°", "copy" to "©", "reg" to "®", "trade" to "™", "euro" to "€", "pound" to "£",
    )

    fun decodeEntities(input: String): String {
        if (input.indexOf('&') < 0) return input
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (c == '&') {
                val semi = input.indexOf(';', i + 1)
                if (semi in (i + 1)..(i + 12)) {
                    val name = input.substring(i + 1, semi)
                    val replaced = when {
                        name.startsWith("#x") || name.startsWith("#X") ->
                            name.substring(2).toIntOrNull(16)?.let { cp -> safeChar(cp) }
                        name.startsWith("#") ->
                            name.substring(1).toIntOrNull()?.let { cp -> safeChar(cp) }
                        else -> entities[name]
                    }
                    if (replaced != null) {
                        sb.append(replaced)
                        i = semi + 1
                        continue
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun safeChar(cp: Int): String? =
        if (cp in 0..0x10FFFF) String(Character.toChars(cp)) else null

    /** Convert an (X)HTML document body into text blocks (headings + paragraphs). */
    fun toBlocks(html: String): List<Block> {
        var s = html
        s = comments.replace(s, "")
        s = scriptStyle.replace(s, "")
        // Mark headings so we can label them.
        s = headingOpen.replace(s, "\u0001")
        s = Regex("(?i)</h[1-6]>").replace(s, "\u0001\n\n")
        // Block-level breaks.
        s = Regex("(?i)<br\\s*/?>").replace(s, "\n")
        s = Regex("(?i)</(p|div|li|tr|section|article|blockquote|figcaption|h[1-6])>").replace(s, "\n\n")
        s = Regex("(?i)<(p|div|li|tr|section|article|blockquote)[^>]*>").replace(s, "\n")
        s = tag.replace(s, "")
        s = decodeEntities(s)
        s = s.replace(' ', ' ')

        val blocks = ArrayList<Block>()
        for (rawLine in s.split('\n')) {
            var line = whitespaceRun.replace(rawLine, " ").trim()
            if (line.isEmpty()) continue
            if (line.startsWith('\u0001')) {
                line = line.replace("\u0001", "").trim()
                if (line.isNotEmpty()) blocks.add(Block.Heading(line))
            } else {
                line = line.replace("\u0001", "").trim()
                if (line.isNotEmpty()) blocks.add(Block.Paragraph(line))
            }
        }
        return blocks
    }
}
