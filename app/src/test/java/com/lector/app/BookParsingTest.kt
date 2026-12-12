package com.lector.app

import com.lector.app.book.Block
import com.lector.app.book.Epub
import com.lector.app.book.Html
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BookParsingTest {

    @Test
    fun decodesEntities() {
        assertEquals("él & «ella»", Html.decodeEntities("&eacute;l &amp; &laquo;ella&raquo;"))
        assertEquals("A—B", Html.decodeEntities("A&#x2014;B"))
        assertEquals("ñ", Html.decodeEntities("&ntilde;"))
    }

    @Test
    fun htmlToBlocksSplitsParagraphsAndHeadings() {
        val html = """
            <html><body>
            <h1>Capítulo I</h1>
            <p>Primer párrafo con <b>negrita</b>.</p>
            <p>Segundo párrafo.</p>
            <script>ignorar()</script>
            </body></html>
        """.trimIndent()
        val blocks = Html.toBlocks(html)
        assertTrue(blocks.any { it is Block.Heading && it.text == "Capítulo I" })
        val paras = blocks.filterIsInstance<Block.Paragraph>()
        assertEquals("Primer párrafo con negrita.", paras[0].text)
        assertEquals("Segundo párrafo.", paras[1].text)
        assertTrue(blocks.none { it is Block.Paragraph && it.text.contains("ignorar") })
    }

    @Test
    fun parsesMinimalEpub() {
        val epub = File.createTempFile("test", ".epub")
        ZipOutputStream(epub.outputStream()).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("META-INF/container.xml", """
                <?xml version="1.0"?>
                <container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>
            """.trimIndent())
            put("OEBPS/content.opf", """
                <?xml version="1.0"?>
                <package><metadata>
                  <dc:title>Mi Libro</dc:title>
                  <dc:creator>Una Autora</dc:creator>
                </metadata>
                <manifest>
                  <item id="c1" href="c1.xhtml" media-type="application/xhtml+xml"/>
                  <item id="c2" href="c2.xhtml" media-type="application/xhtml+xml"/>
                </manifest>
                <spine>
                  <itemref idref="c1"/>
                  <itemref idref="c2"/>
                </spine></package>
            """.trimIndent())
            put("OEBPS/c1.xhtml", "<html><body><h1>Uno</h1><p>Hola mundo.</p></body></html>")
            put("OEBPS/c2.xhtml", "<html><body><h1>Dos</h1><p>Adiós mundo.</p></body></html>")
        }

        val (meta, content) = Epub.read(epub)
        assertEquals("Mi Libro", meta.title)
        assertEquals("Una Autora", meta.author)
        assertEquals(2, content.chapters.size)
        assertEquals("Uno", content.chapters[0].title)
        assertTrue(content.chapters[0].blocks.any { it is Block.Paragraph && it.text == "Hola mundo." })
        assertTrue(content.chapters[1].blocks.any { it is Block.Paragraph && it.text == "Adiós mundo." })
        epub.delete()
    }
}
