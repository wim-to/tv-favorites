package to.wim.tvfavorites.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import to.wim.tvfavorites.R
import to.wim.tvfavorites.app
import to.wim.tvfavorites.data.Settings
import to.wim.tvfavorites.logic.Ordering
import to.wim.tvfavorites.logic.ServiceCatalog
import to.wim.tvfavorites.logic.SharedLink
import to.wim.tvfavorites.logic.SharedText
import to.wim.tvfavorites.model.Favorite
import to.wim.tvfavorites.ui.theme.DragHandle
import to.wim.tvfavorites.ui.theme.EmptyState
import to.wim.tvfavorites.ui.theme.IconTooltip
import to.wim.tvfavorites.ui.theme.ReorderViewport
import to.wim.tvfavorites.ui.theme.ReorderableColumn
import to.wim.tvfavorites.ui.theme.SkeletonBlock
import to.wim.tvfavorites.ui.theme.readableWidth
import to.wim.tvfavorites.ui.theme.reorderViewport
import to.wim.tvfavorites.ui.theme.syncText

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    settings: Settings,
    onAdd: (SharedLink) -> Unit,
    onEdit: (Favorite) -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.app
    val library by app.library.library.collectAsStateWithLifecycle()
    val problem by app.library.problem.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pasting by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(problem) {
        // Without a list the screen itself says it.
        problem?.takeIf { library != null }?.let { snackbar.showSnackbar(resources.getString(syncText(it, onTv = false))) }
    }

    val scroll = rememberScrollState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val viewport = remember(scrollBehavior) { ReorderViewport(scroll) { scrollBehavior.state.contentOffset -= it } }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconTooltip(stringResource(R.string.settings_title)) {
                        IconButton(onClick = onSettings, shapes = IconButtonDefaults.shapes()) {
                            Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings_title))
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            // The empty list has its own button for this.
            FloatingActionButton(
                onClick = { pasting = true },
                modifier = Modifier.animateFloatingActionButton(visible = library?.favorites?.isEmpty() != true, alignment = Alignment.BottomEnd),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.action_add_link))
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val items = library?.favorites
        // The list runs on behind the navigation bar; its end still scrolls clear of the button.
        val bottom = padding.calculateBottomPadding()
        Box(Modifier.fillMaxSize().padding(start = padding.calculateStartPadding(LocalLayoutDirection.current), top = padding.calculateTopPadding(), end = padding.calculateEndPadding(LocalLayoutDirection.current)).consumeWindowInsets(padding), contentAlignment = Alignment.TopCenter) {
            when {
                items == null ->
                    problem?.let {
                        EmptyState(
                            icon = painterResource(R.drawable.ic_favorite),
                            title = stringResource(R.string.list_unavailable),
                            body = stringResource(syncText(it, onTv = false)),
                        )
                    } ?: LoadingRows()
                items.isEmpty() ->
                    EmptyState(
                        icon = painterResource(R.drawable.ic_favorite),
                        title = stringResource(R.string.empty_title),
                        body = stringResource(R.string.empty_body),
                    ) {
                        Button(onClick = { pasting = true }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.action_add_link)) }
                    }
                else ->
                    Column(
                        Modifier
                            .reorderViewport(viewport)
                            .verticalScroll(scroll)
                            .readableWidth()
                            .padding(bottom = 96.dp + bottom),
                    ) {
                        if (settings.groupByService) {
                            Ordering.groups(items, order = library?.groupOrder.orEmpty()).forEach { group ->
                                Text(
                                    group.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
                                )
                                FavoriteRows(group.items, showService = false, viewport = viewport, onEdit = onEdit) { from, to ->
                                    app.library.moveWithin(group.serviceId, from, to)
                                }
                            }
                        } else {
                            Spacer(Modifier.height(8.dp))
                            FavoriteRows(Ordering.sorted(items), showService = true, viewport = viewport, onEdit = onEdit) { from, to -> app.library.move(from, to) }
                        }
                    }
            }
        }
    }

    if (pasting) {
        PasteLinkDialog(
            onDismiss = { pasting = false },
            onAdd = {
                pasting = false
                onAdd(it)
            },
        )
    }
}

@Composable
private fun FavoriteRows(
    items: List<Favorite>,
    showService: Boolean,
    viewport: ReorderViewport,
    onEdit: (Favorite) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    ReorderableColumn(items = items, key = { it.id }, onMove = onMove, modifier = Modifier.padding(horizontal = 16.dp), viewport = viewport) { item ->
        val supporting = if (showService) ServiceCatalog.nameOf(item.serviceId) else ""
        SegmentedListItem(
            onClick = { onEdit(item) },
            shapes = ListItemDefaults.shapes(shape = shape),
            supportingContent = supporting.takeIf { it.isNotEmpty() }?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
            leadingContent = { Thumbnail(item) },
            trailingContent = { DragHandle(handleModifier) },
            verticalAlignment = Alignment.CenterVertically,
            colors = ListItemDefaults.segmentedColors(containerColor = tone(isDragging)),
            modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
        ) {
            Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The service's own picture, 16:9 like the TV's cards. */
@Composable
fun Thumbnail(item: Favorite, modifier: Modifier = Modifier) {
    // With very large text the title needs the room more than the picture does.
    val width = if (LocalDensity.current.fontScale > 1.5f) 64.dp else 96.dp
    Box(
        modifier
            .width(width)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        // Under the picture: what shows when there is none, or when it can't be loaded.
        Icon(
            painterResource(R.drawable.ic_favorite),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(20.dp),
        )
        AsyncImage(
            model = item.imageUrl.ifBlank { null },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun LoadingRows() {
    Column(Modifier.readableWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val loading = stringResource(R.string.loading)
        Box(Modifier.semantics(mergeDescendants = true) { contentDescription = loading }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(6) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SkeletonBlock(height = 54.dp, modifier = Modifier.width(96.dp))
                        Spacer(Modifier.width(16.dp))
                        SkeletonBlock(height = 20.dp, modifier = Modifier.fillMaxWidth(0.7f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PasteLinkDialog(
    onDismiss: () -> Unit,
    onAdd: (SharedLink) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    val link = SharedText.parse(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_add_link)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.paste_body), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.field_link)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
            }
        },
        confirmButton = { TextButton(onClick = { link?.let(onAdd) }, shapes = ButtonDefaults.shapes(), enabled = link != null) { Text(stringResource(R.string.action_add)) } },
        dismissButton = { TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.action_cancel)) } },
    )
}
