package to.wim.tvfavorites.ui.tv

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import to.wim.tvfavorites.R
import to.wim.tvfavorites.app
import to.wim.tvfavorites.data.Connection
import to.wim.tvfavorites.launch.Launcher
import to.wim.tvfavorites.logic.ChannelPlan
import to.wim.tvfavorites.logic.DeepLinks
import to.wim.tvfavorites.logic.InstalledApp
import to.wim.tvfavorites.logic.NuvioAddon
import to.wim.tvfavorites.logic.Ordering
import to.wim.tvfavorites.logic.Pairing
import to.wim.tvfavorites.logic.ServiceCatalog
import to.wim.tvfavorites.logic.ServiceSummary
import to.wim.tvfavorites.logic.TilePosition
import to.wim.tvfavorites.model.ServiceOverride
import to.wim.tvfavorites.tv.HomeChannels
import to.wim.tvfavorites.ui.theme.animatePlacement

/** A QR code on white, in a card: a camera needs the contrast. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QrCard(
    content: String?,
    description: String,
) {
    Box(
        Modifier.size(300.dp).background(Color.White, TvLook.Card).padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (content != null) {
            val bitmap = remember(content) { qrBitmap(content, 512) }
            Image(bitmap.asImageBitmap(), contentDescription = description, modifier = Modifier.fillMaxSize())
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LoadingIndicator(color = Color.Black)
                Text(stringResource(R.string.tv_qr_waiting), color = Color.Black, textAlign = TextAlign.Center)
            }
        }
    }
}

/** The QR code a phone scans to share this TV's list. */
@Composable
fun TvPairScreen(onDone: () -> Unit) {
    val app = LocalContext.current.app
    val connection by app.library.connection.collectAsStateWithLifecycle()
    val household = (connection as? Connection.Shared)?.household
    val done = remember { FocusRequester() }
    TvPage(
        title = stringResource(R.string.tv_connect_phone),
        reading = true,
        side = {
            Text(stringResource(R.string.tv_pair_steps), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.tv_pair_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            TvPillButton(stringResource(R.string.action_done), onDone, Modifier.focusRequester(done))
        },
    ) {
        QrCard(household?.let { Pairing.qrContent(it) }, stringResource(R.string.tv_qr_description))
    }
    LaunchedEffect(Unit) { done.takeFocus() }
}

fun qrBitmap(content: String, size: Int): Bitmap {
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val pixels = IntArray(size * size) { i -> if (matrix.get(i % size, i / size)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

/** The illustrated card that opens the code to connect a phone; primary while it has the focus. */
@Composable
private fun ConnectCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        interactionSource = interactions,
        shape = ClickableSurfaceDefaults.shape(shape = TvLook.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = tileTone(),
                contentColor = scheme.onSurface,
                focusedContainerColor = scheme.primary,
                focusedContentColor = scheme.onPrimary,
                pressedContainerColor = scheme.primary,
                pressedContentColor = scheme.onPrimary,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = TvLook.FOCUS_SCALE),
    ) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(
                painterResource(R.drawable.ill_connect),
                contentDescription = null,
                tint = if (focused) scheme.onPrimary else scheme.primary,
                modifier = Modifier.padding(bottom = 14.dp).size(width = 150.dp, height = 92.dp),
            )
            Text(stringResource(R.string.tv_connect_phone), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun TvSettingsScreen(
    onPair: () -> Unit,
    onServices: () -> Unit,
    onRows: () -> Unit,
    onRowOrder: () -> Unit,
    onNuvio: () -> Unit,
) {
    val app = LocalContext.current.app
    val connection by app.library.connection.collectAsStateWithLifecycle()
    val library by app.library.library.collectAsStateWithLifecycle()
    val focus = rememberPageFocus()
    val groupCount = library?.favorites.orEmpty().map { it.serviceId }.distinct().size
    val canPair = connection !is Connection.Unavailable
    val canOrder = groupCount > 1
    val customServices = ServiceSummary.customCount(library?.overrides.orEmpty())
    var confirmDeleteAll by remember { mutableStateOf(false) }
    if (confirmDeleteAll) {
        TvConfirmDialog(
            title = stringResource(R.string.delete_all_confirm_title),
            body = stringResource(R.string.delete_all_body_shared),
            confirm = stringResource(R.string.action_delete),
            onDismiss = { confirmDeleteAll = false },
            onConfirm = {
                confirmDeleteAll = false
                app.library.deleteAll()
            },
        )
    }
    TvPage(
        title = stringResource(R.string.settings_title),
        footer = true,
        side = {
            if (canPair) {
                ConnectCard(onPair, focus.item("connect"))
            } else {
                Text(
                    stringResource(R.string.sync_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().background(tileTone(), TvLook.Card).padding(22.dp),
                )
            }
        },
    ) {
        TvSectionHeader(stringResource(R.string.section_favorites))
        TvTileGroup {
            TvTile(
                position = TilePosition.First,
                title = stringResource(R.string.tv_row_order_title),
                icon = R.drawable.ic_swap_vert,
                end = TileEnd.Chevron,
                enabled = canOrder,
                onClick = onRowOrder,
                modifier = focus.item("order"),
            )
            TvTile(
                position = TilePosition.Middle,
                title = stringResource(R.string.services_title),
                summary = customServices.let { if (it == 0) stringResource(R.string.service_automatic) else pluralStringResource(R.plurals.services_custom_count, it, it) },
                icon = R.drawable.ic_apps,
                end = TileEnd.Chevron,
                onClick = onServices,
                modifier = focus.item("services"),
            )
            TvTile(
                position = TilePosition.Middle,
                title = stringResource(R.string.tv_rows_title),
                icon = R.drawable.ic_view_agenda,
                end = TileEnd.Chevron,
                onClick = onRows,
                modifier = focus.item("rows"),
            )
            TvTile(
                position = TilePosition.Last,
                title = stringResource(R.string.delete_all_title),
                icon = R.drawable.ic_delete,
                enabled = library?.favorites.orEmpty().isNotEmpty(),
                onClick = { confirmDeleteAll = true },
                modifier = focus.item("delete"),
            )
        }
        if (connection is Connection.Shared) {
            Spacer(Modifier.height(24.dp))
            TvSectionHeader(stringResource(R.string.section_connection))
            TvTile(
                position = TilePosition.Only,
                title = stringResource(R.string.nuvio_title),
                icon = R.drawable.ic_extension,
                end = TileEnd.Chevron,
                onClick = onNuvio,
                modifier = focus.item("nuvio"),
            )
        }
    }
    // Without a phone to connect, the remote starts on the first tile that can be opened.
    LaunchedEffect(Unit) { focus.restore(start = if (canPair) "connect" else if (canOrder) "order" else "services") }
}

/** The address of the Nuvio add-on, as text and as a QR code to copy it with a phone. */
@Composable
fun TvNuvioScreen(onDone: () -> Unit) {
    val app = LocalContext.current.app
    val connection by app.library.connection.collectAsStateWithLifecycle()
    val household = (connection as? Connection.Shared)?.household
    val done = remember { FocusRequester() }
    TvPage(
        title = stringResource(R.string.nuvio_title),
        reading = true,
        side = {
            Text(stringResource(R.string.nuvio_body), style = MaterialTheme.typography.bodyLarge)
            if (household != null) {
                Spacer(Modifier.height(12.dp))
                Text(NuvioAddon.address(household), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.nuvio_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            TvPillButton(stringResource(R.string.action_done), onDone, Modifier.focusRequester(done))
        },
    ) {
        QrCard(household?.let { NuvioAddon.address(it) }, stringResource(R.string.nuvio_title))
    }
    LaunchedEffect(Unit) { done.takeFocus() }
}

/** Per service: the installed TV app it opens in (picked from a list) and an optional link pattern. */
@Composable
fun TvServicesScreen() {
    val context = LocalContext.current
    val app = context.app
    val library by app.library.library.collectAsStateWithLifecycle()
    val installed by produceState(emptyList<InstalledApp>()) { value = withContext(Dispatchers.Default) { Launcher(context).installedApps() } }
    var editing by remember { mutableStateOf<String?>(null) }
    val inList = library?.favorites.orEmpty().map { it.serviceId }.distinct()
    val ids = (inList + ServiceCatalog.distinct.map { it.id }).distinct()
    val overrides = library?.overrides.orEmpty()
    val first = remember { FocusRequester() }
    TvPage(
        title = stringResource(R.string.services_title),
        side = { TvPageBody(stringResource(R.string.services_body)) },
    ) {
        TvTileGroup {
            ids.forEachIndexed { index, id ->
                key(id) {
                    val found = DeepLinks.findApp(id, overrides[id], installed)
                    TvTile(
                        position = TilePosition.of(index, ids.size),
                        title = ServiceCatalog.nameOf(id),
                        summary = found?.label ?: stringResource(R.string.tv_app_not_found),
                        onClick = { editing = id },
                        modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                    )
                }
            }
        }
    }
    LaunchedEffect(ids.isNotEmpty()) { first.takeFocus() }
    editing?.let { id ->
        TvOverrideDialog(
            serviceId = id,
            initial = overrides[id] ?: ServiceOverride(),
            installed = installed,
            onDismiss = { editing = null },
            onSave = {
                app.library.setOverride(id, it)
                editing = null
            },
        )
    }
}

@Composable
private fun TvOverrideDialog(
    serviceId: String,
    initial: ServiceOverride,
    installed: List<InstalledApp>,
    onDismiss: () -> Unit,
    onSave: (ServiceOverride) -> Unit,
) {
    var pkg by remember { mutableStateOf(initial.packageName) }
    // The remote starts on the app that is chosen now.
    val chosen = remember { FocusRequester() }
    val start = remember { initial.packageName.takeIf { pkg -> installed.any { it.packageName == pkg } }.orEmpty() }
    var template by remember { mutableStateOf(initial.linkTemplate) }
    TvDialogFrame(title = ServiceCatalog.nameOf(serviceId), onDismiss = onDismiss) {
        Text(stringResource(R.string.tv_pick_app), style = MaterialTheme.typography.titleMedium)
        TvTileGroup {
            TvTile(
                position = TilePosition.of(0, installed.size + 1),
                title = stringResource(R.string.service_automatic),
                selected = pkg.isBlank(),
                end = TileEnd.Radio,
                tone = dialogTileTone(),
                onClick = { pkg = "" },
                modifier = if (start.isEmpty()) Modifier.focusRequester(chosen) else Modifier,
            )
            installed.forEachIndexed { index, a ->
                TvTile(
                    position = TilePosition.of(index + 1, installed.size + 1),
                    title = a.label,
                    summary = a.packageName,
                    selected = pkg == a.packageName,
                    end = TileEnd.Radio,
                    tone = dialogTileTone(),
                    onClick = { pkg = a.packageName },
                    modifier = if (start == a.packageName) Modifier.focusRequester(chosen) else Modifier,
                )
            }
        }
        OutlinedTextField(
            value = template,
            onValueChange = { template = it.trim() },
            label = { androidx.compose.material3.Text(stringResource(R.string.override_template)) },
            supportingText = { androidx.compose.material3.Text(stringResource(R.string.override_template_help)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TvPillButton(stringResource(R.string.action_save), { onSave(ServiceOverride(pkg, template)) }, tone = dialogTileTone())
            TvPillButton(stringResource(R.string.action_reset), { onSave(ServiceOverride()) }, tone = dialogTileTone())
            TvPillButton(stringResource(R.string.action_cancel), onDismiss, tone = dialogTileTone())
        }
    }
    LaunchedEffect(Unit) { chosen.takeFocus() }
}

/** The service rows on the home screen: Android asks once per row whether to show it. */
@Composable
fun TvRowsScreen() {
    val context = LocalContext.current
    val channels by produceState(emptyMap<String, Long>()) { value = HomeChannels(context).channels() }
    val first = remember { FocusRequester() }
    val entries = channels.entries.toList()
    TvPage(
        title = stringResource(R.string.tv_rows_title),
        side = { TvPageBody(stringResource(R.string.tv_rows_body)) },
    ) {
        if (entries.isEmpty()) {
            Text(
                stringResource(R.string.tv_rows_none),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().background(tileTone(), TvLook.Card).padding(22.dp),
            )
        }
        TvTileGroup {
            entries.forEachIndexed { index, (rowKey, id) ->
                key(rowKey) {
                    TvTile(
                        position = TilePosition.of(index, entries.size),
                        title = if (rowKey == ChannelPlan.ALL) stringResource(R.string.tv_row_all) else ServiceCatalog.nameOf(rowKey),
                        onClick = { runCatching { context.startActivity(HomeChannels(context).browsableRequest(id)) } },
                        modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                    )
                }
            }
        }
    }
    LaunchedEffect(channels.isNotEmpty()) { first.takeFocus() }
}

/** The order of the rows after "All" (and of the groups on the phone): select one, then ▲ ▼ and OK. */
@Composable
fun TvRowOrderScreen() {
    val app = LocalContext.current.app
    val library by app.library.library.collectAsStateWithLifecycle()
    val groups = Ordering.groups(library?.favorites.orEmpty(), order = library?.groupOrder.orEmpty())
    var moving by remember { mutableStateOf<String?>(null) }
    // One focus handle per row, made outside the list, and one to scroll to it.
    val inView = groups.associate { it.serviceId to remember(it.serviceId) { BringIntoViewRequester() } }
    val focus = groups.associate { it.serviceId to remember(it.serviceId) { FocusRequester() } }
    TvPage(
        title = stringResource(R.string.tv_row_order_title),
        side = { TvPageBody(stringResource(R.string.tv_row_order_body)) },
    ) {
        TvTileGroup {
            groups.forEachIndexed { index, group ->
                key(group.serviceId) {
                    val isMoving = moving == group.serviceId
                    TvTile(
                        position = TilePosition.of(index, groups.size),
                        title = group.name,
                        summary =
                            if (isMoving) {
                                stringResource(R.string.tv_row_moving)
                            } else {
                                pluralStringResource(R.plurals.favorites_count, group.items.size, group.items.size)
                            },
                        end = if (isMoving) TileEnd.Moving else TileEnd.None,
                        selected = isMoving,
                        onClick = { moving = if (isMoving) null else group.serviceId },
                        modifier =
                            Modifier
                                .bringIntoViewRequester(inView.getValue(group.serviceId))
                                .focusRequester(focus.getValue(group.serviceId))
                                .animatePlacement()
                                .zIndex(if (isMoving) 1f else 0f)
                                .onPreviewKeyEvent { event ->
                                    if (!isMoving || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (event.key) {
                                        Key.DirectionUp -> app.library.moveGroup(index, (index - 1).coerceAtLeast(0))
                                        Key.DirectionDown -> app.library.moveGroup(index, (index + 1).coerceAtMost(groups.lastIndex))
                                        Key.Back, Key.Escape -> moving = null
                                        else -> return@onPreviewKeyEvent false
                                    }
                                    true
                                },
                    )
                }
            }
        }
    }
    // Back puts the row down. As a BackHandler too: newer Android no longer sends Back as a key.
    BackHandler(enabled = moving != null) { moving = null }
    // Keeps the remote on the row being moved while the list reorders around it, and on that
    // row once it is put down.
    var lastMoved by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(moving, groups.map { it.serviceId }) {
        moving?.let { lastMoved = it }
        val id = moving ?: lastMoved?.takeIf { it in focus } ?: groups.firstOrNull()?.serviceId ?: return@LaunchedEffect
        withFrameNanos { }
        runCatching { focus[id]?.requestFocus() }
        // The row had the focus already, so asking for it again scrolls nothing.
        inView[id]?.bringIntoView()
    }
}
