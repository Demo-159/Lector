package com.lector.app.book

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/** Parses EPUB (a zip of XHTML) into [BookContent] and [BookMeta], without external libraries. */
object Epub {

    fun readMeta(file: File): BookMeta {
        ZipFile(file).use { zip ->
            val opfPath = findOpfPath(zip) ?: return fallbackMeta(file)
            val opf = zip.getEntry(opfPath)?.let { readText(zip, it) } ?: return fallbackMeta(file)
            return extractMeta(opf, file)
        }
    }

    fun read(file: File): Pair<BookMeta, BookContent> {
        ZipFile(file).use { zip ->
            val opfPath = findOpfPath(zip)
            if (opfPath == null) {
                return fallbackMeta(file) to readAllHtmlFallback(zip)
            }
            val opf = zip.getEntry(opfPath)?.let { readText(zip, it) }
                ?: return fallbackMeta(file) to readAllHtmlFallback(zip)
            val meta = extractMeta(opf, file)
            val baseDir = opfPath.substringBeforeLast('/', "")

            val manifest = parseManifest(opf) // id -> href
            val spine = parseSpine(opf)       // ordered idrefs

            val chapters = ArrayList<Chapter>()
            val hrefs = if (spine.isNotEmpty()) {
                spine.mapNotNull { manifest[it] }
            } else {
                // No spine: take every xhtml/html entry in zip order.
                zip.entries().toList()
                    .map { it.name }
                    .filter { it.endsWith(".xhtml", true) || it.endsWith(".html", true) || it.endsWith(".htm", true) }
            }

            for (href in hrefs) {
                val clean = href.substringBefore('#')
                val full = resolve(baseDir, clean)
                val entry = zip.getEntry(full) ?: zip.getEntry(clean) ?: continue
                val html = readText(zip, entry)
                val blocks = Html.toBlocks(html)
                if (blocks.isNotEmpty()) {
                    val title = (blocks.firstOrNull() as? Block.Heading)?.text
                    chapters.add(Chapter(title, blocks))
                }
            }
            if (chapters.isEmpty()) return meta to readAllHtmlFallback(zip)
            return meta to BookContent(chapters)
        }
    }

    private fun readAllHtmlFallback(zip: ZipFile): BookContent {
        val blocks = ArrayList<Block>()
        zip.entries().toList()
            .filter { it.name.endsWith(".xhtml", true) || it.name.endsWith(".html", true) || it.name.endsWith(".htm", true) }
            .sortedBy { it.name }
            .forEach { blocks.addAll(Html.toBlocks(readText(zip, it))) }
        return BookContent(listOf(Chapter(null, blocks)))
    }

    private fun findOpfPath(zip: ZipFile): String? {
        val container = zip.getEntry("META-INF/container.xml") ?: return firstOpf(zip)
        val xml = readText(zip, container)
        val m = Regex("(?i)rootfile[^>]*full-path=\"([^\"]+)\"").find(xml)
        return m?.groupValues?.get(1) ?: firstOpf(zip)
    }

    private fun firstOpf(zip: ZipFile): String? =
        zip.entries().toList().map { it.name }.firstOrNull { it.endsWith(".opf", true) }

    private fun extractMeta(opf: String, file: File): BookMeta {
        val title = Regex("(?is)<dc:title[^>]*>(.*?)</dc:title>").find(opf)?.groupValues?.get(1)
            ?.let { Html.decodeEntities(stripTags(it)).trim() }
            ?.takeIf { it.isNotEmpty() }
            ?: file.nameWithoutExtension
        val author = Regex("(?is)<dc:creator[^>]*>(.*?)</dc:creator>").find(opf)?.groupValues?.get(1)
            ?.let { Html.decodeEntities(stripTags(it)).trim() }
            ?.takeIf { it.isNotEmpty() }
            ?: "Autor desconocido"
        return BookMeta(title, author)
    }

    private fun parseManifest(opf: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        for (m in Regex("(?is)<item\\s+([^>]*?)/?>").findAll(opf)) {
            val attrs = m.groupValues[1]
            val id = Regex("id=\"([^\"]+)\"").find(attrs)?.groupValues?.get(1) ?: continue
            val href = Regex("href=\"([^\"]+)\"").find(attrs)?.groupValues?.get(1) ?: continue
            map[id] = Html.decodeEntities(href)
        }
        return map
    }

    private fun parseSpine(opf: String): List<String> {
        val spineBlock = Regex("(?is)<spine[^>]*>(.*?)</spine>").find(opf)?.groupValues?.get(1) ?: return emptyList()
        return Regex("(?is)<itemref\\s+([^>]*?)/?>").findAll(spineBlock).mapNotNull { m ->
            Regex("idref=\"([^\"]+)\"").find(m.groupValues[1])?.groupValues?.get(1)
        }.toList()
    }

    private fun resolve(baseDir: String, href: String): String {
        if (baseDir.isEmpty()) return href
        if (href.startsWith("/")) return href.trimStart('/')
        val parts = ArrayList<String>()
        (baseDir.split('/') + href.split('/')).forEach { seg ->
            when (seg) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
                else -> parts.add(seg)
            }
        }
        return parts.joinToString("/")
    }

    private fun stripTags(s: String) = Regex("(?s)<[^>]+>").replace(s, "")

    private fun readText(zip: ZipFile, entry: ZipEntry): String =
        zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }

    private fun fallbackMeta(file: File) = BookMeta(file.nameWithoutExtension, "Autor desconocido")
}
