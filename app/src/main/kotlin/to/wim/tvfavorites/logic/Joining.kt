package to.wim.tvfavorites.logic

import to.wim.tvfavorites.model.Favorite
import to.wim.tvfavorites.model.Library
import to.wim.tvfavorites.model.ServiceOverride

/** What a phone brings along when it joins a TV's list. */
data class CarryOver(
    val favorites: List<Favorite> = emptyList(),
    val overrides: Map<String, ServiceOverride> = emptyMap(),
    /** Null when the TV's own order stays. */
    val groupOrder: List<String>? = null,
) {
    val isEmpty: Boolean get() = favorites.isEmpty() && overrides.isEmpty() && groupOrder == null
}

object Joining {
    /**
     * Whether to ask before joining: only a phone that isn't sharing a list yet copies its own
     * favorites into the TV's list, where everyone with that TV's code can read them.
     */
    fun asksFirst(connected: Boolean, ownFavorites: Int): Boolean = !connected && ownFavorites > 0

    /**
     * What to add to [theirs] (the list of the TV being joined). Only a list that was on this
     * phone alone ([ownList], null when the phone was sharing another TV's list) is brought along:
     * a list shared with another TV belongs to that TV's household and never moves into this one.
     * A favorite the shared list would refuse is made to fit or left out ([FavoriteLimits.fitting]).
     */
    fun carryOver(ownList: Library?, theirs: Library): CarryOver {
        if (ownList == null) return CarryOver()
        // The shared list refuses a title or link that is too long, and one refusal would stop the whole copy.
        val own = FavoriteLimits.fitting(ownList.favorites)
        val start = Ordering.positionForNew(theirs.favorites) - own.size
        return CarryOver(
            favorites =
                Ordering.withoutDuplicates(theirs.favorites, Ordering.sorted(own))
                    .mapIndexed { i, f -> f.copy(position = start + i) },
            overrides = ownList.overrides.filterKeys { it !in theirs.overrides },
            groupOrder = ownList.groupOrder.takeIf { theirs.groupOrder.isEmpty() && it.isNotEmpty() },
        )
    }
}
