package to.wim.tvfavorites

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import to.wim.tvfavorites.ui.theme.edgeScroll

/** Dragging a row to the edge of a page 1000 px tall, with edges of 60 px. */
class EdgeScrollTest {
    private fun scroll(
        top: Float,
        bottom: Float = top + 80f,
    ) = edgeScroll(top, bottom, height = 1000f, edge = 60f)

    @Test
    fun `nothing scrolls in the middle of the page`() {
        assertEquals(0f, scroll(400f))
        assertEquals(0f, scroll(60f))
        assertEquals(0f, scroll(860f))
    }

    @Test
    fun `the bottom edge scrolls down, faster further in`() {
        assertTrue(scroll(870f) > 0f)
        assertTrue(scroll(900f) > scroll(870f))
        assertEquals(10f, scroll(1200f))
    }

    @Test
    fun `the top edge scrolls up, faster further in`() {
        assertTrue(scroll(50f) < 0f)
        assertTrue(scroll(10f) < scroll(50f))
        assertEquals(-10f, scroll(-300f))
    }

    @Test
    fun `a row that touches both edges scrolls nothing`() {
        assertEquals(0f, scroll(top = 30f, bottom = 970f))
    }
}
