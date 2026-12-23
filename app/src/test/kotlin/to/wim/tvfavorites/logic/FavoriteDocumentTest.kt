package to.wim.tvfavorites.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FavoriteDocumentTest {
    private val stored =
        mapOf(
            "title" to "Dark",
            "url" to "https://www.netflix.com/title/1",
            "serviceId" to "netflix",
            "description" to "Time travel",
            "imageUrl" to "https://i/1.jpg",
            "position" to 3L,
            "addedAt" to 7L,
        )

    @Test
    fun `a favorite is read as it was stored`() {
        val item = FavoriteDocument.read("a", stored)!!
        assertEquals(listOf("a", "Dark", "https://www.netflix.com/title/1", "netflix", "Time travel", "https://i/1.jpg"), listOf(item.id, item.title, item.url, item.serviceId, item.description, item.imageUrl))
        assertEquals(3L to 7L, item.position to item.addedAt)
    }

    @Test
    fun `a field of the wrong kind doesn't stop the list from loading`() {
        val odd = stored + mapOf("position" to "x", "addedAt" to 1.0, "description" to 5, "serviceId" to listOf("netflix"), "imageUrl" to true)
        val item = FavoriteDocument.read("a", odd)!!
        assertEquals("Dark", item.title)
        assertEquals(0L to 1L, item.position to item.addedAt)
        assertEquals(listOf("", "other", ""), listOf(item.description, item.serviceId, item.imageUrl))
    }

    @Test
    fun `without a title or a link there is no favorite`() {
        assertNull(FavoriteDocument.read("a", stored - "title"))
        assertNull(FavoriteDocument.read("a", stored + ("url" to 5)))
    }

    @Test
    fun `a picture is only ever a web address`() {
        assertEquals("", FavoriteDocument.read("a", stored + ("imageUrl" to "file:///sdcard/DCIM/1.jpg"))!!.imageUrl)
        assertEquals("", FavoriteDocument.read("a", stored + ("imageUrl" to "content://media/external/images/1"))!!.imageUrl)
        // Favorites saved by 0.1.x may only have a poster.
        assertEquals("https://i/p.jpg", FavoriteDocument.read("a", stored - "imageUrl" + ("posterUrl" to "https://i/p.jpg"))!!.imageUrl)
        assertEquals("https://i/p.jpg", FavoriteDocument.read("a", stored + mapOf("imageUrl" to "", "posterUrl" to "https://i/p.jpg"))!!.imageUrl)
    }

    @Test
    fun `the row with everything keeps its own key`() {
        assertEquals("other", FavoriteDocument.read("a", stored + ("serviceId" to "all"))!!.serviceId)
        assertEquals("other", FavoriteDocument.read("a", stored - "serviceId")!!.serviceId)
        assertEquals("other", ServiceCatalog.serviceIdFor("https://all/show"))
        assertEquals("example.com", ServiceCatalog.serviceIdFor("https://www.example.com/show"))
    }
}
