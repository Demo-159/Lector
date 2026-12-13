package com.lector.app

import com.lector.app.data.BookFormat
import com.lector.app.discover.RemoteBooks
import com.lector.app.discover.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteParsingTest {

    private val md5a = "0123456789abcdef0123456789abcdef"
    private val md5b = "fedcba9876543210fedcba9876543210"

    @Test
    fun parsesLibgenLiTable() {
        val html = """
            <table class="table table-striped" id="tablelibgen">
            <thead><tr>
              <th>ID / Time add. / Title / Series</th><th>Author(s)</th><th>Publisher</th><th>Year</th>
              <th>Language</th><th>Pages</th><th>Size</th><th>Ext.</th><th>Mirrors</th>
            </tr></thead>
            <tbody>
            <tr>
              <td><b><a href="series.php?id=9">Viajes extraordinarios</a></b><br>
                <a href="edition.php?id=123">Veinte mil leguas de viaje submarino</a>
                <i><font color="green">9788491051466</font></i>
                <nobr><span class="badge">f 1</span></nobr></td>
              <td>Verne, Julio</td><td>Alianza</td><td><nobr>2016</nobr></td>
              <td>Spanish</td><td>500</td>
              <td><nobr><a href="/file.php?id=55">1 MB</a></nobr></td>
              <td>epub</td>
              <td><nobr><a href="/ads.php?md5=${md5a.uppercase()}" title="libgen">[1]</a>
                <a href="https://annas-archive.gl/md5/$md5a">[2]</a></nobr></td>
            </tr>
            <tr>
              <td><a href="edition.php?id=124">Le tour du monde en quatre-vingts jours</a></td>
              <td>Jules Verne</td><td></td><td>1873</td>
              <td>French</td><td>200</td><td>2 MB</td><td>mobi</td>
              <td><a href="/ads.php?md5=$md5b">[1]</a></td>
            </tr>
            </tbody></table>
        """.trimIndent()

        val books = RemoteBooks.parseLibgen(html, "libgen.li")
        assertEquals(2, books.size)
        val a = books[0]
        assertEquals("md5:$md5a", a.sourceId)
        assertEquals("Veinte mil leguas de viaje submarino", a.title)
        assertEquals("Verne, Julio", a.author)
        assertEquals("es", a.language)
        assertEquals(BookFormat.EPUB, a.format)
        assertEquals("libgen://$md5a", a.downloadUrl)
        assertEquals("https://libgen.li/ads.php?md5=$md5a", a.externalUrl)
        assertEquals(Source.LIBGEN, a.source)

        // Unsupported formats stay listed but only open on the web.
        val b = books[1]
        assertNull(b.format)
        assertNull(b.downloadUrl)
        assertEquals("fr", b.language)
    }

    @Test
    fun parsesAnnasCardsIncludingCommentedOnes() {
        val html = """
            <div class="h-[110px] flex flex-col justify-center">
              <a href="/md5/$md5a" class="js-vim-focus custom-a flex items-center">
                <div class="flex-none"><img src="cover.jpg"></div>
                <div class="relative top-[-1px] pl-4 grow overflow-hidden">
                  <div class="line-clamp-[2] text-xs text-gray-500">Spanish [es], .epub, 🚀/lgli/zlib, 0.5MB, 📕 Book (fiction)</div>
                  <h3 class="text-xl font-bold">Crónica de una muerte anunciada</h3>
                  <div class="truncate italic">Debolsillo, 2014</div>
                  <div class="truncate italic">Gabriel Garc&iacute;a M&aacute;rquez</div>
                </div>
              </a>
            </div>
            <div class="h-[110px]"><!--
              <a href="/md5/$md5b" class="js-vim-focus custom-a">
                <div class="text-xs text-gray-500">English [en], .pdf, 🚀/zlib, 3MB</div>
                <h3>Chronicle of a Death Foretold</h3>
                <div class="truncate italic">Gabriel García Márquez</div>
              </a>
            --></div>
        """.trimIndent()

        val books = RemoteBooks.parseAnnas(html, "annas-archive.gl")
        assertEquals(2, books.size)
        val a = books[0]
        assertEquals("md5:$md5a", a.sourceId)
        assertEquals("Crónica de una muerte anunciada", a.title)
        assertEquals("Gabriel García Márquez", a.author)
        assertEquals("es", a.language)
        assertEquals(BookFormat.EPUB, a.format)
        // Mirrored on LibGen ("lgli"), so it downloads directly.
        assertEquals("libgen://$md5a", a.downloadUrl)
        assertEquals("https://annas-archive.gl/md5/$md5a", a.externalUrl)

        val b = books[1]
        assertEquals("Chronicle of a Death Foretold", b.title)
        assertEquals(BookFormat.PDF, b.format)
        // Only on Z-Library: browser only.
        assertNull(b.downloadUrl)
    }

    @Test
    fun parsesAnnasNewLayoutWithAuthorLink() {
        val html = """
            <div class="flex pt-3 pb-3 border-b">
              <a href="/md5/$md5a" class="custom-a"><img src="c.jpg"></a>
              <div class="max-w-full">
                <a href="/md5/$md5a" class="line-clamp-[3] font-semibold text-lg js-vim-focus">El túnel</a>
                <a href="/search?q=%22Ernesto%20Sabato%22" class="line-clamp-[2]"><span class="icon-[mdi--user-edit]"></span> Ernesto Sabato</a>
                <div class="text-gray-800 font-semibold text-sm">Spanish [es] · EPUB · 0.3MB · 1948 · 📕 Book (fiction) · 🚀/lgrs/zlib</div>
              </div>
            </div>
        """.trimIndent()

        val books = RemoteBooks.parseAnnas(html, "annas-archive.pk")
        assertEquals(1, books.size)
        assertEquals("El túnel", books[0].title)
        assertEquals("Ernesto Sabato", books[0].author)
        assertEquals(BookFormat.EPUB, books[0].format)
        assertTrue(books[0].downloadUrl!!.startsWith("libgen://"))
    }
}
