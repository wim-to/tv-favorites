package to.wim.tvfavorites.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import to.wim.tvfavorites.model.Favorite

class FavoriteLimitsTest {
    private fun fav(id: String, title: String = id, url: String = "https://x/$id") = Favorite(id = id, title = title, url = url, serviceId = "netflix")

    @Test
    fun `a title of 500 and a link of 2000 characters fit, one more does not`() {
        assertFalse(FavoriteLimits.titleTooLong("a".repeat(500)))
        assertTrue(FavoriteLimits.titleTooLong("a".repeat(501)))
        assertFalse(FavoriteLimits.linkTooLong("h".repeat(2000)))
        assertTrue(FavoriteLimits.linkTooLong("h".repeat(2001)))
    }

    @Test
    fun `spaces around are not counted, as they are not stored`() {
        assertFalse(FavoriteLimits.titleTooLong("  " + "a".repeat(500) + "  "))
        assertFalse(FavoriteLimits.linkTooLong(" " + "h".repeat(2000) + " "))
    }

    @Test
    fun `a too-long title is shortened, a too-long link is left out, the order stays`() {
        val items =
            listOf(
                fav("a"),
                fav("long-title", title = "t".repeat(501)),
                fav("b"),
                fav("long-link", url = "https://x/" + "p".repeat(2000)),
                fav("c"),
            )
        val fitting = FavoriteLimits.fitting(items)
        assertEquals(listOf("a", "long-title", "b", "c"), fitting.map { it.id })
        assertEquals(500, fitting[1].title.length)
        assertTrue(fitting.all(FavoriteLimits::fits))
        assertTrue(FavoriteLimits.fits(fav("ok", title = "t".repeat(500))))
    }
}
