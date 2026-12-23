package to.wim.tvfavorites.ui.tv

import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.tv.material3.Border
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Icon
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.view.ViewConfiguration
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Card
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.semantics.contentDescription
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import to.wim.tvfavorites.R
import to.wim.tvfavorites.app
import to.wim.tvfavorites.data.Connection
import to.wim.tvfavorites.launch.OpenFavoriteActivity
import to.wim.tvfavorites.launch.Launcher
import to.wim.tvfavorites.logic.ChannelPlan
import to.wim.tvfavorites.logic.LongPressDetector
import to.wim.tvfavorites.logic.Press
import to.wim.tvfavorites.logic.Ordering
import to.wim.tvfavorites.logic.ServiceCatalog
import to.wim.tvfavorites.model.Favorite
import to.wim.tvfavorites.ui.theme.syncText

/** A favorite being moved with the remote, within the row [rowKey] ("all" or a service id). */
private data class Moving(val id: String, val rowKey: String)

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
    val focus = remember { mutableStateMapOf<String, FocusRequester>() }

    fun requester(key: String) = focus.getOrPut(key) { FocusRequester() }

    val scope = rememberCoroutineScope()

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
                TvPillButton(stringResource(R.string.tv_connect_phone), onPair, icon = R.drawable.ic_qr_code)
                Spacer(Modifier.width(12.dp))
            }
            TvPillButton(stringResource(R.string.settings_title), onSettings, icon = R.drawable.ic_settings)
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
            items == null ->
                Text(
                    stringResource(problem?.let { syncText(it, onTv = true) } ?: R.string.loading),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(48.dp),
                )
            items.isEmpty() -> TvEmpty(onPair = onPair, canPair = canPair)
            else -> {
                val rows = listOf(ChannelPlan.ALL to (stringResource(R.string.tv_row_all) to Ordering.sorted(items))) +
                    Ordering.groups(items, order = library?.groupOrder.orEmpty()).map { it.serviceId to (it.name to it.items) }
                LazyColumn(contentPadding = PaddingValues(bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(rows, key = { it.first }) { (rowKey, row) ->
                        val (name, list) = row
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
                            runCatching { requester("$rowKey/${list[movingIndex].id}").requestFocus() }
                        }
                        Column {
                            Row(
                                Modifier.padding(start = 48.dp, end = 48.dp, bottom = 4.dp).semantics(mergeDescendants = true) { heading() },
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
                                contentPadding = PaddingValues(horizontal = 48.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                items(list, key = { it.id }) { item ->
                                    val isMoving = moving?.id == item.id && moving?.rowKey == rowKey
                                    TvFavoriteCard(
                                        item = item,
                                        moving = isMoving,
                                        modifier =
                                            Modifier
                                                .focusRequester(requester("$rowKey/${item.id}"))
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
                                                            else -> return@onPreviewKeyEvent true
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
    Column(Modifier.width(CardWidth)) {
        Card(
            onClick = onClick,
            onLongClick = onLongClick,
            interactionSource = interactions,
            shape = CardDefaults.shape(CardShape),
            scale = CardDefaults.scale(focusedScale = 1.08f),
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
                if (picture.isNotBlank()) {
                    AsyncImage(model = picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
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
        // Fixed lines, so the row keeps one height while it scrolls.
        Text(
            item.title,
            style = MaterialTheme.typography.titleSmall,
            color = if (focused) scheme.onSurface else scheme.onSurfaceVariant,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            when {
                moving -> stringResource(R.string.tv_moving)
                focused -> stringResource(R.string.tv_card_hint)
                else -> ""
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (moving) scheme.primary else scheme.onSurfaceVariant,
            maxLines = 1,
            minLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TvEmpty(
    onPair: () -> Unit,
    canPair: Boolean,
) {
    Column(Modifier.fillMaxSize().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(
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
        Spacer(Modifier.height(24.dp))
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
            TvPillButton(stringResource(R.string.tv_connect_phone), onPair, icon = R.drawable.ic_qr_code)
        }
    }
}

private val CardWidth = 208.dp
private val CardShape = RoundedCornerShape(16.dp)

/** The remote's OK button (or Enter on a keyboard). */
internal fun KeyEvent.isOk(): Boolean = key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter
