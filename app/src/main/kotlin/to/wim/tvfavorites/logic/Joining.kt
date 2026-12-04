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
     * What to add to [theirs] (the list of the TV being joined). Only a list that was on this
     * phone alone ([ownList], null when the phone was sharing another TV's list) is brought along:
     * a list shared with another TV belongs to that TV's household and never moves into this one.
     */
    fun carryOver(ownList: Library?, theirs: Library): CarryOver {
        if (ownList == null) return CarryOver()
        val start = Ordering.positionForNew(theirs.favorites) - ownList.favorites.size
        return CarryOver(
            favorites =
                Ordering.withoutDuplicates(theirs.favorites, Ordering.sorted(ownList.favorites))
                    .mapIndexed { i, f -> f.copy(position = start + i) },
            overrides = ownList.overrides.filterKeys { it !in theirs.overrides },
            groupOrder = ownList.groupOrder.takeIf { theirs.groupOrder.isEmpty() && it.isNotEmpty() },
        )
    }
}
