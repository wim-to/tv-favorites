package to.wim.tvfavorites.logic

/** A row of cards on the TV: its key and the ids of its favorites, in the order they are shown. */
data class CardRow(val key: String, val ids: List<String>)

/** Where the remote is on the TV's home screen: the names of the places that can have the focus. */
object TvFocus {
    const val CONNECT = "connect"
    const val SETTINGS = "settings"

    fun card(rowKey: String, id: String): String = "$rowKey/$id"

    /**
     * Where the remote belongs now that the rows went from [before] to [now], when it was on [last]
     * (null: nowhere yet). On the same card, or the one that took its place when it is gone; with
     * the row gone too, on the row that took its place. Null when there is no card to go to.
     */
    fun target(before: List<CardRow>, now: List<CardRow>, last: String?): String? {
        if (last == CONNECT || last == SETTINGS) return last
        val first = now.firstOrNull { it.ids.isNotEmpty() } ?: return null
        val rowIndex = before.indexOfFirst { row -> row.ids.any { card(row.key, it) == last } }
        if (rowIndex < 0) {
            val still = now.any { row -> row.ids.any { card(row.key, it) == last } }
            return if (still) last else card(first.key, first.ids.first())
        }
        val old = before[rowIndex]
        val index = old.ids.indexOfFirst { card(old.key, it) == last }
        val row = now.firstOrNull { it.key == old.key && it.ids.isNotEmpty() }
        if (row == null) {
            val next = now.getOrNull(rowIndex.coerceAtMost(now.lastIndex))?.takeIf { it.ids.isNotEmpty() } ?: first
            return card(next.key, next.ids.first())
        }
        return if (old.ids[index] in row.ids) last else card(row.key, row.ids[index.coerceAtMost(row.ids.lastIndex)])
    }
}
