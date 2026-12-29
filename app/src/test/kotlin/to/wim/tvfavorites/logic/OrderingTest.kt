package to.wim.tvfavorites.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import to.wim.tvfavorites.model.Favorite

class OrderingTest {
    private fun fav(id: String, service: String, position: Long) = Favorite(id = id, title = id, url = "https://x/$id", serviceId = service, position = position)

    private val list = listOf(fav("a", "netflix", 0), fav("b", "vrtmax", 1), fav("c", "netflix", 2), fav("d", "vrtmax", 3))

    private fun apply(changes: List<Favorite>): List<String> {
        val byId = changes.associateBy { it.id }
        return Ordering.sorted(list.map { byId[it.id] ?: it }).map { it.id }
    }

    @Test
    fun `move renumbers and returns only changed items`() {
        val changes = Ordering.move(list, 3, 0)
        assertEquals(listOf("d", "a", "b", "c"), apply(changes))
        assertEquals(4, changes.size)
        assertTrue(Ordering.move(list, 1, 1).isEmpty())
    }

    @Test
    fun `moving within a service keeps the other services in place`() {
        val changes = Ordering.moveWithin(list, "netflix", 1, 0)
        assertEquals(listOf("c", "b", "a", "d"), apply(changes))
        assertTrue(changes.none { it.serviceId == "vrtmax" })
    }

    @Test
    fun `new items go first`() {
        assertEquals(-1L, Ordering.positionForNew(list))
        assertEquals(0L, Ordering.positionForNew(emptyList()))
    }

    @Test
    fun `groups follow the first favorite of each service`() {
        val groups = Ordering.groups(list, nameOf = { it.uppercase() })
        assertEquals(listOf("netflix", "vrtmax"), groups.map { it.serviceId })
        assertEquals(listOf("a", "c"), groups[0].items.map { it.id })
        assertEquals("NETFLIX", groups[0].name)
    }

    @Test
    fun `groups follow the user's order, unknown ones after`() {
        val extra = list + fav("e", "goplay", 4)
        assertEquals(listOf("goplay", "netflix", "vrtmax"), Ordering.groups(extra, order = listOf("goplay")).map { it.serviceId })
        assertEquals(listOf("vrtmax", "goplay", "netflix"), Ordering.groups(extra, order = listOf("vrtmax", "goplay", "gone")).map { it.serviceId })
    }

    @Test
    fun `moving a group keeps services without favorites in the stored order`() {
        val shown = listOf("netflix", "vrtmax", "goplay")
        assertEquals(listOf("goplay", "netflix", "vrtmax", "old"), Ordering.moveGroup(shown, listOf("old"), 2, 0))
        assertEquals(listOf("old"), Ordering.moveGroup(shown, listOf("old"), 1, 1))
    }

    @Test
    fun `duplicates are recognised by link`() {
        val incoming = listOf(fav("x", "netflix", 0).copy(url = "https://x/a/"), fav("y", "netflix", 0).copy(url = "https://x/new"))
        assertEquals(listOf("y"), Ordering.withoutDuplicates(list, incoming).map { it.id })
    }

    @Test
    fun `an edit of the text keeps what changed elsewhere meanwhile`() {
        val opened = Favorite(id = "1", title = "Dark", url = "https://old.example/1", serviceId = "netflix", imageUrl = "https://i/old.jpg", position = 1)
        val now = opened.copy(url = "https://www.netflix.com/title/1", imageUrl = "https://i/new.jpg", position = 5)
        val saved = Ordering.withText(listOf(now), opened.copy(title = "Dark (2017)", description = "Time travel"))
        assertEquals(now.copy(title = "Dark (2017)", description = "Time travel"), saved)
        assertEquals(null, Ordering.withText(emptyList(), opened))
    }

    @Test
    fun `saving an edit writes only what was changed in the form`() {
        val opened = Draft("https://x.org/a", "x.org", "Title", "Text", "https://x.org/a.jpg")
        // Another device changed the title and the picture while the form was open.
        val now = fav("a", "x.org", 0).copy(url = opened.url, title = "New title", description = "Text", imageUrl = "https://x.org/b.jpg")
        val saved = opened.copy(description = "Better text ")
        assertEquals(now.copy(description = "Better text"), Ordering.withChanges(now, opened, saved))
        assertEquals("Mine", Ordering.withChanges(now, opened, opened.copy(title = "Mine")).title)
    }
}
