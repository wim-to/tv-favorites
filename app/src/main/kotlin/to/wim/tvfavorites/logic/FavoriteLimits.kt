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

    /** The favorites the shared list accepts; one that is too long is left out, the others still go. */
    fun fitting(items: List<Favorite>): List<Favorite> = items.filter(::fits)
}
