package to.wim.tvfavorites.logic

/** Where a tile sits in its group; decides which corners are round. */
enum class TilePosition {
    Only,
    First,
    Middle,
    Last,
    ;

    companion object {
        fun of(index: Int, count: Int): TilePosition =
            when {
                count <= 1 -> Only
                index <= 0 -> First
                index >= count - 1 -> Last
                else -> Middle
            }
    }
}

object ScreenLayout {
    /** Above this text size the TV's two columns no longer fit beside each other. */
    const val MAX_FONT_SCALE_FOR_COLUMNS: Float = 1.3f

    /** Two columns on a normal TV; one scrolling column when the text is set much larger. */
    fun twoColumns(fontScale: Float): Boolean = fontScale <= MAX_FONT_SCALE_FOR_COLUMNS
}
