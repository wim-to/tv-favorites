package to.wim.tvfavorites.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class TvNavigationTest {
    @Test
    fun `the code to connect a phone goes back to where it was opened`() {
        assertEquals(TvRoute.Settings, TvNavigation.back(TvRoute.Pair, pairFrom = TvRoute.Settings))
        assertEquals(TvRoute.Home, TvNavigation.back(TvRoute.Pair, pairFrom = TvRoute.Home))
    }

    @Test
    fun `pages under Settings go back to Settings, Settings to Home`() {
        for (page in listOf(TvRoute.Services, TvRoute.Rows, TvRoute.RowOrder, TvRoute.Nuvio)) {
            assertEquals(TvRoute.Settings, TvNavigation.back(page, pairFrom = TvRoute.Home))
        }
        assertEquals(TvRoute.Home, TvNavigation.back(TvRoute.Settings, pairFrom = TvRoute.Settings))
    }
}
