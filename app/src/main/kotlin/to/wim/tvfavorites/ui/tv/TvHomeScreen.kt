package to.wim.tvfavorites.ui.tv

import android.view.ViewConfiguration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import to.wim.tvfavorites.R
import to.wim.tvfavorites.app
import to.wim.tvfavorites.data.Connection
import to.wim.tvfavorites.launch.Launcher
import to.wim.tvfavorites.launch.OpenFavoriteActivity
import to.wim.tvfavorites.logic.CardRow
import to.wim.tvfavorites.logic.ChannelPlan
import to.wim.tvfavorites.logic.LongPressDetector
import to.wim.tvfavorites.logic.Ordering
import to.wim.tvfavorites.logic.Press
import to.wim.tvfavorites.logic.ScreenLayout
import to.wim.tvfavorites.logic.ServiceCatalog
import to.wim.tvfavorites.logic.ServiceGroup
import to.wim.tvfavorites.logic.TvFocus
import to.wim.tvfavorites.model.Favorite
import to.wim.tvfavorites.ui.theme.syncText

/** A favorite being moved with the remote, within the row [rowKey] ("all" or a service id). */
private data class Moving(val id: String, val rowKey: String)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TvHomeScreen(
    onPair: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.app
    val library by app.library.library.collectAsStateWithLifecycle()
    val connection by app.library.connection.collectAsStateWithLifecycle()
    val problem by app.library.problem.collectAsStateWithLifecycle()
    var actionsFor by remember { mutableStateOf<Pair<Favorite, String>?>(null) }
    var editing by remember { mutableStateOf<Favorite?>(null) }
    var deleting by remember { mutableStateOf<Favorite?>(null) }
    var moving by remember { mutableStateOf<Moving?>(null) }
    val focus = remember { mutableMapOf<String, FocusRequester>() }

    fun requester(key: String) = focus.getOrPut(key) { FocusRequester() }

    // The card or button the remote is on, kept while another page is open.
    var last by rememberSaveable { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val rowPadding = with(LocalDensity.current) { RowPadding.roundToPx() }

    var opening by remember { mutableStateOf<Job?>(null) }

    fun open(item: Favorite) {
        // A second press of OK while the app is looked up must not open it twice.
        if (opening?.isActive == true) return
        opening = scope.launch {
            val result = Launcher(context).open(item.url, item.serviceId, library?.overrides?.get(item.serviceId))
            OpenFavoriteActivity.showResult(context, result, ServiceCatalog.nameOf(item.serviceId))
        }
    }

    val items = library?.favorites
    val canPair = connection !is Connection.Unavailable
    val allName = stringResource(R.string.tv_row_all)
    val rows =
        remember(items, library?.groupOrder, allName) {
            if (items.isNullOrEmpty()) {
                emptyList()
            } else {
                listOf(ServiceGroup(ChannelPlan.ALL, allName, Ordering.sorted(items))) + Ordering.groups(items, order = library?.groupOrder.orEmpty())
            }
        }
    // Deleted on another device while it was being moved: Back must not go to the finished move.
    LaunchedEffect(rows, moving) {
        moving?.let { m -> if (rows.none { it.serviceId == m.rowKey && it.items.any { item -> item.id == m.id } }) moving = null }
    }
    // Puts the remote on a card once the list is there, back where it was after another page, and
    // on the card that took the place of a deleted one.
    val places = rows.map { row -> CardRow(row.serviceId, row.items.map { it.id }) }
    var shown by remember { mutableStateOf(emptyList<CardRow>()) }
    val window = LocalWindowInfo.current
    LaunchedEffect(places, items == null) {
        if (items == null) return@LaunchedEffect
        val target = TvFocus.target(before = shown, now = places, last = last) ?: if (canPair) EMPTY_CONNECT else TvFocus.SETTINGS
        if (shown.isEmpty() || target != last) {
            // A dialog that is closing (Delete) still has the remote.
            snapshotFlow { window.isWindowFocused }.first { it }
            requester(target).takeFocus()
            last = target
        }
        shown = places
    }

    // Android gives the focus to the first button when the screen opens, and to another card when
    // the one with the focus is deleted. That is no choice, so nothing is remembered until the
    // remote was put in its place for this list.
    val settled by rememberUpdatedState(items != null && shown == places)

    fun place(name: String) = Modifier.focusRequester(requester(name)).onFocusChanged { if (it.hasFocus && settled) last = name }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 27.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_favorite),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (canPair) {
                TvPillButton(stringResource(R.string.tv_connect_phone), onPair, place(TvFocus.CONNECT), icon = R.drawable.ic_qr_code)
                Spacer(Modifier.width(12.dp))
            }
            TvPillButton(stringResource(R.string.settings_title), onSettings, place(TvFocus.SETTINGS), icon = R.drawable.ic_settings)
        }
        problem?.takeIf { items != null }?.let {
            Text(
                stringResource(syncText(it, onTv = true)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 48.dp, end = 48.dp, bottom = 12.dp),
            )
        }
        when {
            items == null -> {
                val waiting = stringResource(problem?.let { syncText(it, onTv = true) } ?: R.string.loading)
                Column(
                    Modifier.fillMaxSize().padding(48.dp).semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                ) {
                    LoadingIndicator(Modifier.size(64.dp))
                    Text(waiting, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
            items.isEmpty() -> TvEmpty(onPair = onPair, canPair = canPair, connect = Modifier.focusRequester(requester(EMPTY_CONNECT)))
            else -> {
                // The row with the focus stands at the top with its name, never half cut off under the buttons.
                val usual = LocalBringIntoViewSpec.current
                var nameHeight by remember { mutableIntStateOf(0) }
                val rowOnTop =
                    remember {
                        object : BringIntoViewSpec {
                            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = offset - nameHeight
                        }
                    }
                CompositionLocalProvider(LocalBringIntoViewSpec provides rowOnTop) {
                    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(rows, key = { it.serviceId }) { (rowKey, name, list) ->
                            val rowState = rememberLazyListState()
                            val movingIndex = moving?.takeIf { it.rowKey == rowKey }?.let { m -> list.indexOfFirst { it.id == m.id } } ?: -1
                            // Keeps the remote on the moving card: a card past the edge of the screen
                            // doesn't exist until the row has scrolled to it, and can't take the focus.
                            LaunchedEffect(movingIndex) {
                                if (movingIndex < 0) return@LaunchedEffect
                                withFrameNanos { }
                                val layout = rowState.layoutInfo
                                val card = layout.visibleItemsInfo.firstOrNull { it.index == movingIndex }
                                if (card == null || card.offset < 0 || card.offset + card.size > layout.viewportEndOffset) {
                                    val before = layout.visibleItemsInfo.firstOrNull()?.size ?: 0
                                    rowState.scrollToItem(movingIndex, -before)
                                    withFrameNanos { }
                                }
                                runCatching { requester(TvFocus.card(rowKey, list[movingIndex].id)).requestFocus() }
                            }
                            CompositionLocalProvider(LocalBringIntoViewSpec provides usual) {
                                Column(Modifier.animateItem()) {
                                    Row(
                                        Modifier.onSizeChanged { nameHeight = it.height + rowPadding }.padding(start = 48.dp, end = 48.dp, bottom = 4.dp).semantics(mergeDescendants = true) { heading() },
                                        verticalAlignment = Alignment.Bottom,
                                    ) {
                                        Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            pluralStringResource(R.plurals.favorites_count, list.size, list.size),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 2.dp),
                                        )
                                    }
                                    LazyRow(
                                        state = rowState,
                                        contentPadding = PaddingValues(horizontal = 48.dp, vertical = RowPadding),
                                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                                    ) {
                                        items(list, key = { it.id }) { item ->
                                            val isMoving = moving?.id == item.id && moving?.rowKey == rowKey
                                            TvFavoriteCard(
                                                outer = Modifier.zIndex(if (isMoving) 1f else 0f).animateItem(),
                                                item = item,
                                                moving = isMoving,
                                                modifier =
                                                    place(TvFocus.card(rowKey, item.id))
                                                        .onPreviewKeyEvent { event ->
                                                            if (!isMoving || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                            val index = list.indexOfFirst { it.id == item.id }
                                                            val step =
                                                                when (event.key) {
                                                                    Key.DirectionLeft -> -1
                                                                    Key.DirectionRight -> 1
                                                                    Key.DirectionCenter, Key.Enter, Key.Back, Key.Escape -> {
                                                                        moving = null
                                                                        return@onPreviewKeyEvent true
                                                                    }
                                                                    // Up and down would leave the row; the volume keys are not ours.
                                                                    Key.DirectionUp, Key.DirectionDown -> return@onPreviewKeyEvent true
                                                                    else -> return@onPreviewKeyEvent false
                                                                }
                                                            val to = (index + step).coerceIn(0, list.lastIndex)
                                                            if (to != index) {
                                                                if (rowKey == ChannelPlan.ALL) app.library.move(index, to) else app.library.moveWithin(rowKey, index, to)
                                                            }
                                                            true
                                                        },
                                                onClick = { if (isMoving) moving = null else open(item) },
                                                onLongClick = { actionsFor = item to rowKey },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Back puts the card down. As a BackHandler too: newer Android no longer sends Back as a key.
    BackHandler(enabled = moving != null) { moving = null }

    actionsFor?.let { (item, rowKey) ->
        TvActionsDialog(
            title = item.title,
            onDismiss = { actionsFor = null },
            actions =
                listOf(
                    stringResource(R.string.action_open) to { open(item) },
                    stringResource(R.string.action_move) to { moving = Moving(item.id, rowKey) },
                    stringResource(R.string.action_edit) to { editing = item },
                    stringResource(R.string.action_delete) to { deleting = item },
                ),
        )
    }
    editing?.let { item ->
        TvEditDialog(item = item, onDismiss = { editing = null }, onSave = { edited ->
            // Onto the favorite as it is now: its link or picture may have changed on the phone meanwhile.
            Ordering.withText(library?.favorites.orEmpty(), edited)?.let(app.library::update)
            editing = null
        })
    }
    deleting?.let { item ->
        TvConfirmDialog(
            title = stringResource(R.string.delete_title),
            body = stringResource(R.string.delete_body, item.title),
            confirm = stringResource(R.string.action_delete),
            onDismiss = { deleting = null },
            onConfirm = {
                app.library.delete(item.id)
                deleting = null
            },
        )
    }
}

@Composable
private fun TvFavoriteCard(
    item: Favorite,
    moving: Boolean,
    outer: Modifier,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    // OK on the remote is handled here, not by the card: a long press opens the actions once,
    // and letting go of OK afterwards neither opens the favorite nor presses a button in them.
    val press = remember { LongPressDetector(ViewConfiguration.getLongPressTimeout().toLong()) }
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val scheme = MaterialTheme.colorScheme
    Column(outer.width(CardWidth)) {
        Card(
            onClick = onClick,
            onLongClick = onLongClick,
            interactionSource = interactions,
            shape = CardDefaults.shape(CardShape),
            scale = CardDefaults.scale(focusedScale = 1.08f),
            glow = CardDefaults.glow(focusedGlow = Glow(elevationColor = scheme.primary.copy(alpha = 0.5f), elevation = 12.dp)),
            border = CardDefaults.border(focusedBorder = Border(BorderStroke(3.dp, scheme.primary), shape = CardShape)),
            modifier =
                modifier
                    .onPreviewKeyEvent { event ->
                        if (!event.isOk()) return@onPreviewKeyEvent false
                        val result =
                            when (event.type) {
                                KeyEventType.KeyDown -> press.down(event.nativeKeyEvent.repeatCount, event.nativeKeyEvent.eventTime)
                                KeyEventType.KeyUp -> press.up(event.nativeKeyEvent.eventTime)
                                else -> Press.None
                            }
                        when (result) {
                            Press.Click -> onClick()
                            Press.LongPress -> onLongClick()
                            Press.None -> Unit
                        }
                        true
                    }.onFocusChanged { if (!it.isFocused) press.reset() }
                    // A card with a picture shows no text of its own.
                    .semantics { contentDescription = item.title }
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
        ) {
            Box(Modifier.fillMaxSize().background(tileTone()), contentAlignment = Alignment.Center) {
                val picture = item.imageUrl
                var failed by remember(picture) { mutableStateOf(picture.isBlank()) }
                if (!failed) {
                    AsyncImage(
                        model = picture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onError = { failed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                if (moving) {
                    // The card is picked up: it moves left and right with the remote.
                    Box(
                        Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(48.dp).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(R.drawable.ic_swap_vert),
                                contentDescription = null,
                                tint = scheme.onPrimary,
                                modifier = Modifier.size(28.dp).rotate(90f),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // One height for every card, so the row stays still while it scrolls; the hint follows the title.
        val titleStyle = MaterialTheme.typography.titleSmall
        val hintStyle = MaterialTheme.typography.bodySmall
        val density = LocalDensity.current
        // Larger text needs a second line for the hint; the arrows in it make a line a little taller.
        val hintLines = if (density.fontScale > 1.15f) 2 else 1
        Column(Modifier.height(with(density) { titleStyle.lineHeight.toDp() * 2 + hintStyle.lineHeight.toDp() * hintLines } + 2.dp + 4.dp * (hintLines - 1))) {
            Text(
                item.title,
                style = titleStyle,
                color = if (focused) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    moving -> stringResource(R.string.tv_moving)
                    focused -> stringResource(R.string.tv_card_hint)
                    else -> ""
                },
                style = hintStyle,
                color = if (moving) scheme.primary else scheme.onSurfaceVariant,
                maxLines = hintLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TvEmpty(
    onPair: () -> Unit,
    canPair: Boolean,
    connect: Modifier,
) {
    // Much larger text needs the room of the drawing; what still doesn't fit scrolls to the button.
    val drawing = ScreenLayout.twoColumns(LocalDensity.current.fontScale)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 48.dp, vertical = if (drawing) 48.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (drawing) Box(
            Modifier.size(width = 280.dp, height = 150.dp).background(tileTone(), TvLook.Card),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ill_connect),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(width = 180.dp, height = 110.dp),
            )
        }
        if (drawing) Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.empty_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.tv_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 520.dp),
        )
        if (canPair) {
            Spacer(Modifier.height(24.dp))
            TvPillButton(stringResource(R.string.tv_connect_phone), onPair, connect, icon = R.drawable.ic_qr_code)
        }
    }
}

private val CardWidth = 208.dp

/** Room above and below the cards for the one that grows with the focus. */
private val RowPadding = 12.dp

/** The button in the middle of an empty list. */
private const val EMPTY_CONNECT = "empty-connect"
private val CardShape = RoundedCornerShape(16.dp)

/** The remote's OK button (or Enter on a keyboard). */
internal fun KeyEvent.isOk(): Boolean = key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter
