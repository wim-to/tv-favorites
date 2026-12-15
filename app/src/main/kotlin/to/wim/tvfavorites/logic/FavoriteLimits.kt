package to.wim.tvfavorites.logic

import to.wim.tvfavorites.model.Favorite

/**
 * The longest title and link the shared list accepts: the same numbers as in
 * `firebase/firestore.rules`, which refuse a favorite that is longer, and as in the messages
 * `title_too_long` and `link_too_long`.
 */
object FavoriteLimits {
    const val TITLE = 500
    const val LINK = 2000

    /** Counted as the list stores them: without the spaces around. */
    fun titleTooLong(title: String): Boolean = title.trim().length > TITLE

    fun linkTooLong(url: String): Boolean = url.trim().length > LINK

    fun fits(item: Favorite): Boolean = !titleTooLong(item.title) && !linkTooLong(item.url)

    /**
     * The favorites as the shared list accepts them. A title that is too long is shortened (the
     * favorite still works, and pairing deletes the phone's own copy afterwards); a link that is
     * too long can't be shortened without breaking it and is left out. The others still go.
     */
    fun fitting(items: List<Favorite>): List<Favorite> =
        items
            .map { if (titleTooLong(it.title)) it.copy(title = it.title.trim().take(TITLE).trimEnd()) else it }
            .filter(::fits)
}
