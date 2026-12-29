package to.wim.tvfavorites.ui.tv

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.RadioButton
import androidx.tv.material3.RadioButtonDefaults
import androidx.tv.material3.Text
import to.wim.tvfavorites.R
import to.wim.tvfavorites.logic.ScreenLayout
import to.wim.tvfavorites.logic.TilePosition
import to.wim.tvfavorites.ui.theme.rememberAppVersion

/** Shapes and sizes of the TV's look (docs/design.md). */
object TvLook {
    /** The outer corners of a group of tiles; also a tile that has the remote's focus. */
    val GroupCorner = 20.dp

    /** The corners between two tiles of the same group. */
    val InnerCorner = 4.dp

    /** The gap between two tiles of the same group. */
    val TileGap = 2.dp

    val Card = RoundedCornerShape(28.dp)

    /** Room around tiles, so a focused tile can grow without being cut off by the scroll area. */
    val Gutter = 12.dp

    /** The width of the left column. */
    val Side = 372.dp

    /** How much a tile or button grows when the remote's focus is on it. */
    const val FOCUS_SCALE = 1.03f
}

/** The tone of tiles and cards on a page: one step above the background. */
@Composable
fun tileTone(): Color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer

/** The tone of tiles inside a dialog, which itself is a step above the page's tiles. */
@Composable
fun dialogTileTone(): Color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHighest

private fun tileShape(position: TilePosition): Shape {
    val top = if (position == TilePosition.Only || position == TilePosition.First) TvLook.GroupCorner else TvLook.InnerCorner
    val bottom = if (position == TilePosition.Only || position == TilePosition.Last) TvLook.GroupCorner else TvLook.InnerCorner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** What a tile shows at its end. */
enum class TileEnd { None, Chevron, Radio, Moving }

/**
 * One tile of a group. The remote's focus is the one accent: the focused tile takes the primary
 * colour, becomes fully round and grows a little.
 */
@Composable
fun TvTile(
    position: TilePosition,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    @DrawableRes icon: Int? = null,
    end: TileEnd = TileEnd.None,
    selected: Boolean = false,
    enabled: Boolean = true,
    tone: Color = tileTone(),
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val scheme = MaterialTheme.colorScheme
    val round = RoundedCornerShape(TvLook.GroupCorner)
    val shape = tileShape(position)
    ListItem(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        leadingContent =
            icon?.let {
                { Icon(painterResource(it), contentDescription = null, modifier = Modifier.align(Alignment.Center).size(24.dp)) }
            },
        trailingContent =
            when (end) {
                TileEnd.None -> null
                TileEnd.Chevron -> {
                    { Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, modifier = Modifier.size(24.dp)) }
                }
                TileEnd.Moving -> {
                    { Icon(painterResource(R.drawable.ic_swap_vert), contentDescription = null, modifier = Modifier.size(24.dp)) }
                }
                TileEnd.Radio -> {
                    {
                        val onTile = if (focused) scheme.onPrimary else scheme.primary
                        RadioButton(
                            selected = selected,
                            onClick = null,
                            colors =
                                RadioButtonDefaults.colors(
                                    selectedColor = onTile,
                                    unselectedColor = if (focused) onTile else scheme.onSurfaceVariant,
                                ),
                        )
                    }
                }
            },
        modifier = modifier,
        interactionSource = interactions,
        shape =
            ListItemDefaults.shape(
                shape = shape,
                focusedShape = round,
                pressedShape = round,
                selectedShape = shape,
                disabledShape = shape,
                focusedSelectedShape = round,
                focusedDisabledShape = round,
                pressedSelectedShape = round,
            ),
        colors =
            ListItemDefaults.colors(
                containerColor = tone,
                contentColor = scheme.onSurface,
                focusedContainerColor = scheme.primary,
                focusedContentColor = scheme.onPrimary,
                pressedContainerColor = scheme.primary,
                pressedContentColor = scheme.onPrimary,
                selectedContainerColor = tone,
                selectedContentColor = scheme.onSurface,
                disabledContainerColor = tone,
                disabledContentColor = scheme.onSurface.copy(alpha = 0.38f),
                focusedSelectedContainerColor = scheme.primary,
                focusedSelectedContentColor = scheme.onPrimary,
                pressedSelectedContainerColor = scheme.primary,
                pressedSelectedContentColor = scheme.onPrimary,
            ),
        scale =
            ListItemDefaults.scale(
                focusedScale = TvLook.FOCUS_SCALE,
                focusedSelectedScale = TvLook.FOCUS_SCALE,
            ),
    )
}

/** Tiles that belong together, [TvLook.TileGap] apart. */
@Composable
fun TvTileGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(TvLook.TileGap), content = content)
}

@Composable
fun TvSectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, bottom = 10.dp).semantics { heading() },
    )
}

/** A tonal pill button that takes the primary colour while it has the focus, like the tiles. */
@Composable
fun TvPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    tone: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors =
            ButtonDefaults.colors(
                containerColor = tone,
                contentColor = scheme.onSurface,
                focusedContainerColor = scheme.primary,
                focusedContentColor = scheme.onPrimary,
                pressedContainerColor = scheme.primary,
                pressedContentColor = scheme.onPrimary,
            ),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text)
    }
}

@Composable
fun TvTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.semantics { heading() },
    )
}

/** The app's name and version, at the bottom of the left column of Settings. */
@Composable
fun TvFooter(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.footer, stringResource(R.string.app_name), rememberAppVersion()),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp),
    )
}

/**
 * A page below the home screen: the title and [side] on the left, [main] on the right. With much
 * larger text the two no longer fit beside each other and everything becomes one scrolling
 * column. 48 × 27 dp stays free around it for TV overscan.
 */
@Composable
fun TvPage(
    title: String,
    side: @Composable ColumnScope.() -> Unit,
    footer: Boolean = false,
    main: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val background = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    if (ScreenLayout.twoColumns(LocalDensity.current.fontScale)) {
        Row(
            background.padding(start = 48.dp, top = 27.dp, end = 48.dp - TvLook.Gutter, bottom = 27.dp),
            horizontalArrangement = Arrangement.spacedBy(44.dp - TvLook.Gutter),
        ) {
            // With larger text or a longer language the column can be taller than the screen: it
            // scrolls to the focused button. The footer's page (Settings) is short and keeps it at the bottom.
            Column(Modifier.width(TvLook.Side).fillMaxHeight().then(if (footer) Modifier else Modifier.verticalScroll(rememberScrollState()))) {
                TvTitle(title)
                Spacer(Modifier.height(24.dp))
                side()
                if (footer) {
                    Spacer(Modifier.weight(1f))
                    TvFooter()
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(scroll)
                    .padding(start = TvLook.Gutter, top = 68.dp, end = TvLook.Gutter, bottom = TvLook.Gutter),
                content = main,
            )
        }
    } else {
        Column(
            background
                .verticalScroll(scroll)
                .padding(horizontal = 48.dp, vertical = 27.dp)
                .widthIn(max = 720.dp),
        ) {
            TvTitle(title)
            Spacer(Modifier.height(24.dp))
            side()
            Spacer(Modifier.height(24.dp))
            main()
            if (footer) {
                Spacer(Modifier.height(24.dp))
                TvFooter()
            }
        }
    }
}

/** The explanation of a page, in the left column under the title. */
@Composable
fun TvPageBody(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/**
 * Puts the remote on this item once it is on screen: a card in a list only exists a few frames
 * after its page does. False when it never came.
 */
suspend fun FocusRequester.takeFocus(): Boolean {
    repeat(FOCUS_FRAMES) {
        withFrameNanos { }
        if (runCatching { requestFocus(FocusDirection.Enter) }.getOrDefault(false)) return true
    }
    return false
}

private const val FOCUS_FRAMES = 20

/**
 * The places on a page that can have the remote's focus, by name. It remembers the last one, so
 * coming Back to the page finds the remote where it was; the first time it goes to [start].
 */
class PageFocus(private val saved: MutableState<String?>) {
    private val requesters = mutableMapOf<String, FocusRequester>()

    fun requester(name: String): FocusRequester = requesters.getOrPut(name) { FocusRequester() }

    /** Goes on the item called [name]. */
    fun item(name: String): Modifier = Modifier.focusRequester(requester(name)).onFocusChanged { if (it.hasFocus) saved.value = name }

    suspend fun restore(start: String) {
        val last = saved.value
        if (last == null || !requester(last).takeFocus()) requester(start).takeFocus()
    }
}

@Composable
fun rememberPageFocus(): PageFocus {
    val saved = rememberSaveable { mutableStateOf<String?>(null) }
    return remember { PageFocus(saved) }
}
