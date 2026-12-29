package to.wim.tvfavorites.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvFocusTest {
    private val rows = listOf(CardRow("all", listOf("a", "b", "c")), CardRow("vrtmax", listOf("a", "c")), CardRow("netflix", listOf("b")))

    @Test
    fun `starts on the first card`() {
        assertEquals("all/a", TvFocus.target(emptyList(), rows, null))
        assertNull(TvFocus.target(emptyList(), emptyList(), null))
    }

    @Test
    fun `comes back to the card or button it was on`() {
        assertEquals("vrtmax/c", TvFocus.target(emptyList(), rows, "vrtmax/c"))
        assertEquals("vrtmax/c", TvFocus.target(rows, rows, "vrtmax/c"))
        assertEquals(TvFocus.SETTINGS, TvFocus.target(rows, rows, TvFocus.SETTINGS))
        assertEquals(TvFocus.CONNECT, TvFocus.target(rows, emptyList(), TvFocus.CONNECT))
    }

    @Test
    fun `a deleted card leaves the remote on the one that took its place`() {
        val without = { id: String -> rows.map { it.copy(ids = it.ids - id) }.filter { it.ids.isNotEmpty() } }
        assertEquals("all/c", TvFocus.target(rows, without("b"), "all/b"))
        assertEquals("all/b", TvFocus.target(rows, without("c"), "all/c"))
        // The whole Netflix row is gone: the row before it is the last one now.
        assertEquals("vrtmax/a", TvFocus.target(rows, without("b"), "netflix/b"))
        assertNull(TvFocus.target(rows, emptyList(), "all/a"))
    }

    @Test
    fun `follows a card that moved`() {
        val moved = listOf(CardRow("all", listOf("b", "c", "a"))) + rows.drop(1)
        assertEquals("all/a", TvFocus.target(rows, moved, "all/a"))
    }

    @Test
    fun `a card that is no longer known starts at the beginning`() {
        assertEquals("all/a", TvFocus.target(emptyList(), rows, "all/gone"))
    }
}
