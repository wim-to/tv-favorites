package to.wim.tvfavorites.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import to.wim.tvfavorites.model.Favorite
import to.wim.tvfavorites.model.Library
import to.wim.tvfavorites.model.ServiceOverride

class JoiningTest {
    private fun fav(id: String, position: Long) = Favorite(id = id, title = id, url = "https://x/$id", serviceId = "netflix", position = position)

    private val theirs =
        Library(
            favorites = listOf(fav("t1", 0), fav("t2", 1)),
            overrides = mapOf("netflix" to ServiceOverride(packageName = "tv.netflix")),
            groupOrder = listOf("netflix"),
        )

    @Test
    fun `a phone with its own favorites is asked before it joins`() {
        val tv = Household("h1", "k1")
        assertEquals(JoinQuestion.AddOwnList, Joining.question(current = null, scanned = tv, favorites = 2))
        assertEquals(JoinQuestion.None, Joining.question(current = null, scanned = tv, favorites = 0))
        assertEquals(JoinQuestion.None, Joining.question(current = null, scanned = tv, favorites = null))
    }

    @Test
    fun `a phone that shares another TV's list is asked before it leaves it`() {
        val old = Household("h1", "k1")
        val new = Household("h2", "k2")
        assertEquals(JoinQuestion.LeaveSharedList, Joining.question(current = old, scanned = new, favorites = 80))
        // Not loaded yet: the list may well have favorites.
        assertEquals(JoinQuestion.LeaveSharedList, Joining.question(current = old, scanned = new, favorites = null))
        assertEquals(JoinQuestion.None, Joining.question(current = old, scanned = new, favorites = 0))
        // The same TV again only repairs the connection.
        assertEquals(JoinQuestion.None, Joining.question(current = old, scanned = old, favorites = 80))
    }

    @Test
    fun `a list shared with another TV is never brought along`() {
        val carry = Joining.carryOver(ownList = null, theirs = theirs)
        assertTrue(carry.isEmpty)
        assertTrue(Joining.carryOver(ownList = null, theirs = Library()).isEmpty)
    }

    @Test
    fun `the phone's own list is added in front, without what the TV already has`() {
        val own =
            Library(
                favorites = listOf(fav("m2", 5), fav("m1", 2), fav("t1", 9)),
                overrides = mapOf("netflix" to ServiceOverride(packageName = "mine"), "vrtmax" to ServiceOverride(packageName = "be.vrt")),
                groupOrder = listOf("vrtmax", "netflix"),
            )
        val carry = Joining.carryOver(own, theirs)
        assertEquals(listOf("m1", "m2"), carry.favorites.map { it.id })
        assertEquals(listOf(-4L, -3L), carry.favorites.map { it.position })
        // The TV's own choices win.
        assertEquals(setOf("vrtmax"), carry.overrides.keys)
        assertEquals(null, carry.groupOrder)
    }

    @Test
    fun `the phone's order is used when the TV has none`() {
        val own = Library(groupOrder = listOf("vrtmax"))
        assertEquals(listOf("vrtmax"), Joining.carryOver(own, Library()).groupOrder)
    }

    @Test
    fun `an empty phone brings nothing`() {
        assertTrue(Joining.carryOver(Library(), theirs).isEmpty)
    }

    @Test
    fun `a too-long title is shortened, a too-long link is left out, the others still go`() {
        val own =
            Library(
                favorites =
                    listOf(
                        fav("m1", 1),
                        fav("long-title", 2).copy(title = "t".repeat(501)),
                        fav("long-link", 3).copy(url = "https://x/" + "p".repeat(2000)),
                        fav("m2", 4),
                    ),
            )
        val carry = Joining.carryOver(own, theirs)
        assertEquals(listOf("m1", "long-title", "m2"), carry.favorites.map { it.id })
        assertEquals(500, carry.favorites[1].title.length)
        assertEquals(listOf(-4L, -3L, -2L), carry.favorites.map { it.position })
    }

    @Test
    fun `a favorite the TV's list still has is not put back as it was on the phone`() {
        val old = theirs.favorites.first().copy(url = "https://example.org/old-link", title = "Old")
        assertTrue(Joining.carryOver(ownList = Library(listOf(old)), theirs = theirs).favorites.isEmpty())
    }
}
