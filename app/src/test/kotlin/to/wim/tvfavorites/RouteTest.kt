package to.wim.tvfavorites

import org.junit.Assert.assertEquals
import org.junit.Test
import to.wim.tvfavorites.logic.SharedLink
import to.wim.tvfavorites.ui.phone.Route

class RouteTest {
    @Test
    fun `the open pages come back as they were`() {
        val stack = listOf(Route.Home, Route.Settings, Route.Services, Route.GroupOrder, Route.Edit("abc"), Route.Add(SharedLink("https://x.org/a?b=1", "A \"title\"")))
        assertEquals(stack, Route.decodeStack(stack.map { it.encode() }))
    }

    @Test
    fun `what can't be read is left out and the list is always first`() {
        assertEquals(listOf(Route.Home, Route.Settings), Route.decodeStack(listOf(listOf("nonsense"), listOf("add", "only-a-link"), emptyList(), listOf("settings"))))
        assertEquals(listOf(Route.Home), Route.decodeStack(emptyList()))
    }
}
