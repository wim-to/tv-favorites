package to.wim.tvfavorites.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

// Design kit for this app.
// Components keep Material 3's own shape scale (MaterialTheme.shapes); these are the app-level
// containers the scale has no role for.

object AppShapes {
    /** Grouped settings, banners and other full-width containers. */
    val Group: Shape = RoundedCornerShape(24.dp)

    val GroupCorner = 20.dp
    val TileCorner = 4.dp

    /** Rows and cards inside a list. */
    val Item: Shape = RoundedCornerShape(GroupCorner)

    /** A tile inside a group; the group itself has the corners of [Item]. */
    val Tile: Shape = RoundedCornerShape(TileCorner)

    /** The gap between two tiles of a group. */
    val TileGap = 2.dp

    /** The card at the top of a page. */
    val Hero: Shape = RoundedCornerShape(28.dp)
}
