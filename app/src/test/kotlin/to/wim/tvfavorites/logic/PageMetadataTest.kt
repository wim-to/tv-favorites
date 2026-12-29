package to.wim.tvfavorites.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageMetadataTest {
    private val html =
        """
        <html><head>
        <title>Ignored when og:title exists</title>
        <meta property="og:title" content="Watch Dark | Netflix Official Site">
        <meta content="A family saga with a supernatural twist &amp; more." property="og:description" />
        <meta property='og:image' content='/images/dark.jpg'>
        <meta property="og:site_name" content="Netflix">
        </head><body><meta property="og:title" content="not in head"></body></html>
        """.trimIndent()

    @Test
    fun `reads open graph tags in any attribute order and quote style`() {
        val page = PageMetadataParser.parse(html, "https://www.netflix.com/be/title/80100172")
        assertEquals("Watch Dark | Netflix Official Site", page.title)
        assertEquals("A family saga with a supernatural twist & more.", page.description)
        assertEquals("https://www.netflix.com/images/dark.jpg", page.imageUrl)
        assertEquals("Netflix", page.siteName)
    }

    @Test
    fun `falls back to the title tag and decodes entities`() {
        val page = PageMetadataParser.parse("<head><title>Caf&eacute; &#8211; VRT MAX</title></head>", "https://www.vrt.be/")
        assertEquals("Café – VRT MAX", page.title)
    }

    @Test
    fun `cleans site names and filler from titles`() {
        assertEquals("Dark", Titles.clean("Watch Dark | Netflix Official Site", "Netflix"))
        assertEquals("De Mol", Titles.clean("De Mol - VRT MAX", "VRT MAX"))
        assertEquals("Thuis", Titles.clean("Kijk Thuis op VTM GO", "VTM GO"))
        assertEquals("Mission: Impossible - Dead Reckoning", Titles.clean("Mission: Impossible - Dead Reckoning", "Prime Video"))
    }

    @Test
    fun `a page titled only with the site name is generic`() {
        assertTrue(Titles.isGeneric("VRT MAX", "VRT MAX"))
        assertTrue(Titles.isGeneric("", "GoPlay"))
        assertFalse(Titles.isGeneric("De Slimste Mens", "GoPlay"))
    }

    @Test
    fun `normalize ignores case, accents and punctuation`() {
        assertEquals("pokemon the series", Titles.normalize("Pokémon: The Series!"))
    }

    @Test
    fun `a character code that doesn't exist stays as it is`() {
        assertEquals("A &#x110000; &#99999999; é", PageMetadataParser.decodeEntities("A &#x110000; &#99999999; &#233;"))
    }

    @Test
    fun `a site name inside another word isn't taken for the site's name`() {
        assertEquals("Carte blanche", Titles.clean("Carte blanche | ARTE", "Arte"))
        assertEquals("De Mol", Titles.clean("De Mol - VRT MAX", "VRT MAX"))
        assertEquals("Dark", Titles.clean("Dark | Netflix Official Site", "Netflix"))
    }

    @Test
    fun `a very long description is shortened and a picture is only ever a web address`() {
        val long = "a".repeat(100_000)
        val page = PageMetadataParser.parse("""<head><meta property="og:description" content="$long"><meta property="og:image" content="file:///sdcard/1.jpg"><meta property="og:image" content="https://i/1.jpg"></head>""", "https://x.org/a")
        assertEquals(PageMetadataParser.MAX_DESCRIPTION, page.description.length)
        assertEquals("https://i/1.jpg", page.imageUrl)
        val data = PageMetadataParser.parse("""<head><meta property="og:image" content="data:image/png;base64,${"A".repeat(5000)}"></head>""", "https://x.org/a")
        assertEquals("", data.imageUrl)
    }

    @Test
    fun `a page made to keep the phone busy is read quickly`() {
        val size = 1_500_000
        val pages =
            listOf("<script type='application/ld+json'>", "<title ", "<meta ", "<link rel='canonical' ", "<meta a='", "&").map { it.repeat(size / it.length) } +
                // One tag that is a single long word, and schema data that never names a picture.
                listOf("<head><meta " + "a".repeat(size) + "></head>", "<link " + "a-".repeat(size / 2) + ">") +
                ("<script type='application/ld+json'>" + "\"image\":{".repeat(size / 9) + "</script>")
        for (page in pages) {
            val opener = page.take(40)
            val started = System.nanoTime()
            PageMetadataParser.parse(page, "https://x.org/a")
            val seconds = (System.nanoTime() - started) / 1e9
            assertTrue("$opener took $seconds s", seconds < 5)
        }
    }

    @Test
    fun `schema data and the title tag are still read`() {
        val html = """<head><title lang="nl">De Mol</title><script type="application/ld+json">{"image":"https:\/\/i\/mol.jpg"}</script></head>"""
        val page = PageMetadataParser.parse(html, "https://x.org/a")
        assertEquals("De Mol", page.title)
        assertEquals("https://i/mol.jpg", page.imageUrl)
    }

    @Test
    fun `a page is read in the character set it says it uses`() {
        val latin = """<head><meta charset="iso-8859-1"><title>Café</title></head>""".toByteArray(Charsets.ISO_8859_1)
        assertEquals(Charsets.ISO_8859_1, PageMetadataParser.charsetOf(null, latin))
        assertEquals("Café", PageMetadataParser.parse(String(latin, PageMetadataParser.charsetOf(null, latin)), "https://x.org/a").title)
        assertEquals(charset("windows-1252"), PageMetadataParser.charsetOf("windows-1252", latin))
        assertEquals(Charsets.UTF_8, PageMetadataParser.charsetOf(null, "<head><title>Café</title></head>".toByteArray()))
        assertEquals(Charsets.UTF_8, PageMetadataParser.charsetOf("no-such-set", latin))
    }

    @Test
    fun `tags far into a large page are still read`() {
        val html = "<head><style>" + "a{}".repeat(300_000) + """</style><meta property="og:title" content="De Mol"></head><body>""" + "<p>x</p>".repeat(50_000) +
            """<script type="application/ld+json">{"image":"https://i/mol.jpg"}</script></body>"""
        val page = PageMetadataParser.parse(html, "https://x.org/a")
        assertEquals("De Mol" to "https://i/mol.jpg", page.title to page.imageUrl)
    }

    @Test
    fun `a page that names a character set it can't be in is read as UTF-8`() {
        assertEquals(Charsets.UTF_8, PageMetadataParser.charsetOf(null, """<meta charset="utf-16"><title>Café</title>""".toByteArray()))
        assertEquals(Charsets.UTF_8, PageMetadataParser.charsetOf("iso-8859-1", byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "<title>Café</title>".toByteArray()))
    }

    @Test
    fun `a very long title is cut and a very long own link is ignored`() {
        val html = "<head><meta property=\"og:title\" content=\"${"a".repeat(300_000)}\"><meta property=\"og:url\" content=\"https://x.org/${"b".repeat(300_000)}\"></head>"
        val page = PageMetadataParser.parse(html, "https://x.org/a")
        assertEquals(FavoriteLimits.TITLE, page.title.length)
        assertEquals("", page.canonicalUrl)
    }

    @Test
    fun `a site name of any length is cut`() {
        val html = "<head><meta property=\"og:title\" content=\"b\"><meta property=\"og:site_name\" content=\"${"c ".repeat(100_000)}\"></head>"
        assertTrue(PageMetadataParser.parse(html, "https://x.org/a").siteName.length <= 100)
    }
}
