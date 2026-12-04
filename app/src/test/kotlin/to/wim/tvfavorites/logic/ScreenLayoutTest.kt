package to.wim.tvfavorites.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenLayoutTest {
    @Test
    fun `a single tile is round on every corner`() {
        assertEquals(TilePosition.Only, TilePosition.of(0, 1))
    }

    @Test
    fun `the tiles of a group know their place`() {
        assertEquals(TilePosition.First, TilePosition.of(0, 3))
        assertEquals(TilePosition.Middle, TilePosition.of(1, 3))
        assertEquals(TilePosition.Last, TilePosition.of(2, 3))
    }

    @Test
    fun `two tiles are first and last`() {
        assertEquals(TilePosition.First, TilePosition.of(0, 2))
        assertEquals(TilePosition.Last, TilePosition.of(1, 2))
    }

    @Test
    fun `normal and slightly larger text keeps two columns`() {
        assertTrue(ScreenLayout.twoColumns(1.0f))
        assertTrue(ScreenLayout.twoColumns(1.3f))
    }

    @Test
    fun `much larger text gets one column`() {
        assertFalse(ScreenLayout.twoColumns(1.5f))
        assertFalse(ScreenLayout.twoColumns(2.0f))
    }
}
