package to.wim.tvfavorites.logic

/** The TV's pages. */
enum class TvRoute { Home, Pair, Settings, Services, Rows, RowOrder, Nuvio }

/** Where Back (and Done) leads on the TV. */
object TvNavigation {
    private val underSettings = setOf(TvRoute.Services, TvRoute.Rows, TvRoute.RowOrder, TvRoute.Nuvio)

    /**
     * The page before [route]. The code to connect a phone opens from Home and from Settings, and
     * goes back to the page it was opened from ([pairFrom]).
     */
    fun back(route: TvRoute, pairFrom: TvRoute): TvRoute =
        when (route) {
            TvRoute.Pair -> if (pairFrom == TvRoute.Settings) TvRoute.Settings else TvRoute.Home
            in underSettings -> TvRoute.Settings
            else -> TvRoute.Home
        }
}
