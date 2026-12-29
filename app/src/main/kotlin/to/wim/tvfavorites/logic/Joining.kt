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

enum class JoinQuestion {
    None,

    /** The favorites on this phone go into the TV's list, where everyone with that TV's code can read them. */
    AddOwnList,

    /**
     * The phone shares another TV's list and would stop showing it. When that TV was replaced or
     * reset, nothing else may know the key of that list, so it has to be a choice.
     */
    LeaveSharedList,
}

object Joining {
    /**
     * What to ask before this phone joins the TV of [scanned]. [current] is the list it shares now
     * (null for a list on this phone alone), [favorites] how many it shows (null while loading).
     */
    fun question(current: Household?, scanned: Household, favorites: Int?): JoinQuestion =
        when {
            current == scanned -> JoinQuestion.None
            current == null -> if ((favorites ?: 0) > 0) JoinQuestion.AddOwnList else JoinQuestion.None
            else -> if (favorites == 0) JoinQuestion.None else JoinQuestion.LeaveSharedList
        }

    /**
     * What to add to [theirs] (the list of the TV being joined). Only a list that was on this
     * phone alone ([ownList], null when the phone was sharing another TV's list) is brought along:
     * a list shared with another TV belongs to that TV's household and never moves into this one.
     * A favorite the shared list would refuse is made to fit or left out ([FavoriteLimits.fitting]).
     */
    fun carryOver(ownList: Library?, theirs: Library): CarryOver {
        if (ownList == null) return CarryOver()
        // The shared list refuses a title or link that is too long, and one refusal would stop the whole copy.
        // A favorite the TV's list still has under the same id was changed there since: that one stays.
        val known = theirs.favorites.map { it.id }.toSet()
        val own = FavoriteLimits.fitting(ownList.favorites)
        val start = Ordering.positionForNew(theirs.favorites) - own.size
        return CarryOver(
            favorites =
                Ordering.withoutDuplicates(theirs.favorites, Ordering.sorted(own).filter { it.id !in known })
                    .mapIndexed { i, f -> f.copy(position = start + i) },
            overrides = ownList.overrides.filterKeys { it !in theirs.overrides },
            groupOrder = ownList.groupOrder.takeIf { theirs.groupOrder.isEmpty() && it.isNotEmpty() },
        )
    }
}
