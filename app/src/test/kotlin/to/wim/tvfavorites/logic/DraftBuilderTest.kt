package to.wim.tvfavorites.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftBuilderTest {
    @Test
    fun `draft prefers the page, then the share text, then the path`() {
        val link = SharedLink("https://www.vrt.be/vrtmax/a-z/de-mol/", "De Mol")
        val generic = PageMetadata(title = "VRT MAX", description = "Kijk gratis naar alles van VRT.", imageUrl = "https://vrt.be/logo.png")
        val draft = DraftBuilder.build(link, link.url, generic)
        assertEquals("De Mol", draft.title)
        assertEquals("vrtmax", draft.serviceId)
        // The landing page's general description and logo say nothing about the show.
        assertEquals("", draft.description)
        assertEquals("", draft.imageUrl)

        val page = PageMetadata(title = "De Mol | VRT MAX", description = "Wie is de mol?", imageUrl = "https://vrt.be/mol.jpg")
        val full = DraftBuilder.build(link, link.url, page)
        assertEquals("Wie is de mol?", full.description)
        assertEquals("https://vrt.be/mol.jpg", full.imageUrl)
    }

    @Test
    fun `the landscape picture is preferred over a portrait one`() {
        val html =
            """
            <head>
            <meta property="og:title" content="De Mol">
            <meta property="og:image" content="https://img.vrt.be/tall.jpg">
            <meta property="og:image:width" content="600"><meta property="og:image:height" content="900">
            <meta property="og:image" content="https://img.vrt.be/wide.jpg">
            <meta property="og:image:width" content="1920"><meta property="og:image:height" content="1080">
            </head>
            """.trimIndent()
        assertEquals("https://img.vrt.be/wide.jpg", PageMetadataParser.parse(html, "https://www.vrt.be/").imageUrl)
        // A picture without a size is used as it is; schema.org pictures count too.
        val ld = """<head><meta property="og:title" content="Thuis"></head><body><script type="application/ld+json">{"image":"https:\/\/cdn.x.be\/thuis.jpg"}</script></body>"""
        assertEquals("https://cdn.x.be/thuis.jpg", PageMetadataParser.parse(ld, "https://www.x.be/").imageUrl)
        // Only a portrait picture: still better than none.
        val tall = """<head><meta property="og:image" content="https://a/t.jpg"><meta property="og:image:width" content="2"><meta property="og:image:height" content="3"></head>"""
        assertEquals("https://a/t.jpg", PageMetadataParser.parse(tall, "https://a/").imageUrl)
    }

    @Test
    fun `a sign-in or start page the site sent the visitor to doesn't replace the shared link`() {
        val link = SharedLink("https://www.streamz.be/streamz/de-mol~1", "De Mol")
        val wall = PageMetadata(title = "Streamz", description = "Alles van Streamz.", canonicalUrl = "https://www.streamz.be/")
        assertEquals(link.url, DraftBuilder.build(link, "https://www.streamz.be/streamz/aanmelden", wall).url)
        assertEquals(link.url, DraftBuilder.build(link, "https://www.streamz.be/", wall).url)
        assertEquals(link.url, DraftBuilder.build(link, "https://www.streamz.be/start?next=https%3A%2F%2Fwww.streamz.be%2Fstreamz%2Fde-mol~1", wall).url)
    }

    @Test
    fun `a short link still becomes the page's own link, also when the page only names the site`() {
        val link = SharedLink("https://link.vtmgo.be/abc", "")
        val bare = PageMetadata(title = "VTM GO")
        assertEquals("https://www.vtmgo.be/vtmgo/afspelen/de-mol~1", DraftBuilder.build(link, "https://www.vtmgo.be/vtmgo/afspelen/de-mol~1", bare).url)
        // A page about the show keeps its own link even when it is a short path.
        val show = PageMetadata(title = "Dark | Netflix", canonicalUrl = "https://www.netflix.com/title/1")
        assertEquals("https://www.netflix.com/title/1", DraftBuilder.build(SharedLink("https://www.netflix.com/be/title/1", ""), "https://www.netflix.com/be/title/1", show).url)
    }

    @Test
    fun `a sign-in page is recognised by the name of the service that answered`() {
        // The shared link's path isn't one the app knows, so only its host names it; the page that answers is VRT MAX's.
        val link = SharedLink("https://www.vrt.be/s/abc", "De Mol")
        val wall = PageMetadata(title = "VRT MAX", description = "Kijk gratis naar alles van VRT.", imageUrl = "https://vrt.be/logo.png")
        val draft = DraftBuilder.build(link, "https://www.vrt.be/vrtmax/aanmelden", wall)
        assertEquals(listOf(link.url, "", ""), listOf(draft.url, draft.description, draft.imageUrl))
    }

    @Test
    fun `a page with only the site's name has nothing to look up again`() {
        val link = SharedLink("https://www.netflix.com/title/80057281", "Fargo - Season 2")
        assertFalse(DraftBuilder.isUseful(link, link.url, PageMetadata(title = "Netflix", description = "Watch films", siteName = "Netflix")))
        assertTrue(DraftBuilder.isUseful(link, link.url, PageMetadata(title = "Stranger Things | Netflix", siteName = "Netflix")))
    }

    @Test
    fun `a new lookup keeps what was typed while it ran`() {
        val asked = Draft("https://a.be/x", "a.be", "Old", "Old text", "https://a.be/old.jpg")
        val now = asked.copy(description = "Typed")
        val fresh = asked.copy(title = "New", description = "Found", imageUrl = "")
        assertEquals(asked.copy(title = "New", description = "Typed"), DraftBuilder.refreshed(asked, now, fresh))
    }
}
