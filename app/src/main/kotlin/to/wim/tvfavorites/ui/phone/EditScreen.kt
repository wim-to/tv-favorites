package to.wim.tvfavorites.ui.phone

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import to.wim.tvfavorites.R
import to.wim.tvfavorites.app
import to.wim.tvfavorites.launch.Launcher
import to.wim.tvfavorites.launch.OpenFavoriteActivity
import to.wim.tvfavorites.logic.DeepLinks
import to.wim.tvfavorites.logic.Draft
import to.wim.tvfavorites.logic.FavoriteLimits
import to.wim.tvfavorites.logic.Ordering
import to.wim.tvfavorites.logic.ServiceCatalog
import to.wim.tvfavorites.logic.SharedLink
import to.wim.tvfavorites.ui.theme.AppShapes
import to.wim.tvfavorites.ui.theme.IconTooltip
import to.wim.tvfavorites.ui.theme.SkeletonBlock
import to.wim.tvfavorites.ui.theme.SkeletonLine
import to.wim.tvfavorites.ui.theme.readableWidth

/** A new favorite: looks up the shared link, then shows the details to check and save. */
@Composable
fun AddScreen(
    link: SharedLink,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.app
    val scope = rememberCoroutineScope()
    var draft by remember(link) { mutableStateOf<Draft?>(null) }
    LaunchedEffect(link) {
        draft =
            try {
                app.details.fetch(link)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline or a page that can't be read: the link alone, to fill in by hand.
                to.wim.tvfavorites.logic.DraftBuilder.build(link, link.url, null)
            }
    }
    DetailsForm(
        title = stringResource(R.string.add_title),
        draft = draft,
        onBack = onBack,
        onSave = { saved ->
            scope.launch {
                val added = app.library.add(saved)
                Toast.makeText(context, resources.getString(if (added) R.string.added else R.string.already_added, saved.title), Toast.LENGTH_SHORT).show()
                onSaved()
            }
        },
    )
}

/** An existing favorite: change its details, open it or delete it. */
@Composable
fun EditScreen(
    id: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.app
    val library by app.library.library.collectAsStateWithLifecycle()
    val item = library?.favorites?.firstOrNull { it.id == id }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    if (library != null && item == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val draft =
        item?.let {
            Draft(it.url, it.serviceId, it.title, it.description, it.imageUrl)
        }
    // As the form was filled, to tell later what was changed in it.
    var opened by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf(draft) }
    if (opened == null && draft != null) opened = draft
    DetailsForm(
        title = stringResource(R.string.edit_title),
        draft = draft,
        canSave = item != null,
        onBack = onBack,
        actions = {
            if (item != null) {
                IconTooltip(stringResource(R.string.action_open)) {
                    IconButton(
                        onClick = {
                            val result = Launcher(context).openOnPhone(item.url)
                            OpenFavoriteActivity.showResult(context, result, ServiceCatalog.nameOf(item.serviceId))
                        },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = stringResource(R.string.action_open))
                    }
                }
                IconTooltip(stringResource(R.string.action_delete)) {
                    IconButton(onClick = { confirmDelete = true }, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.action_delete))
                    }
                }
            }
        },
        onSave = { saved ->
            if (item != null) {
                app.library.update(Ordering.withChanges(current = item, opened = opened ?: saved, saved = saved))
            }
            onBack()
        },
    )
    if (confirmDelete && item != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_body, item.title)) },
            confirmButton = {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = {
                    confirmDelete = false
                    app.library.delete(item.id)
                    onBack()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DetailsForm(
    title: String,
    draft: Draft?,
    onBack: () -> Unit,
    onSave: (Draft) -> Unit,
    canSave: Boolean = true,
    actions: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    // The form's own copy, filled once the details are known.
    // Not rebuilt when the details arrive again after the screen restarted: what was typed stays.
    var form by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf(draft) }
    if (form == null && draft != null) form = draft
    var refreshing by remember { mutableStateOf(false) }
    // A second tap while the screen closes must not save again.
    var saving by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconTooltip(stringResource(R.string.action_back)) {
                        IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                        }
                    }
                },
                actions = { actions() },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        val current = form
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding), contentAlignment = Alignment.TopCenter) {
            if (current == null) {
                val loading = stringResource(R.string.loading)
                Column(
                    Modifier.readableWidth().padding(16.dp).semantics(mergeDescendants = true) { contentDescription = loading },
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SkeletonBlock(height = 180.dp)
                    SkeletonLine(Modifier.fillMaxWidth(0.6f), height = 24.dp)
                    SkeletonBlock(height = 56.dp)
                    SkeletonBlock(height = 120.dp)
                }
                return@Box
            }
            Column(
                Modifier
                    .readableWidth()
                    // Before the scrolling: the list ends above the keyboard, so a field at the bottom scrolls into view.
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val picture = current.imageUrl
                if (picture.isNotBlank()) {
                    AsyncImage(
                        model = picture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(AppShapes.Item)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    )
                }
                val titleTooLong = FavoriteLimits.titleTooLong(current.title)
                val linkTooLong = FavoriteLimits.linkTooLong(current.url)
                val webLink = DeepLinks.isWebLink(current.url.trim())
                val linkError = if (linkTooLong) R.string.link_too_long else if (!webLink) R.string.link_invalid else null
                OutlinedTextField(
                    value = current.title,
                    onValueChange = { form = current.copy(title = it) },
                    label = { Text(stringResource(R.string.field_title)) },
                    isError = titleTooLong,
                    supportingText = if (titleTooLong) ({ Text(stringResource(R.string.title_too_long)) }) else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                ServiceField(
                    selected = current.serviceId,
                    linkServiceId = ServiceCatalog.serviceIdFor(current.url),
                    onChoose = { form = current.copy(serviceId = it) },
                )
                OutlinedTextField(
                    value = current.description,
                    onValueChange = { form = current.copy(description = it) },
                    label = { Text(stringResource(R.string.field_description)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = current.url,
                    onValueChange = { form = current.copy(url = it) },
                    label = { Text(stringResource(R.string.field_link)) },
                    isError = linkError != null,
                    supportingText = linkError?.let { { Text(stringResource(it)) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = current.imageUrl,
                    onValueChange = { form = current.copy(imageUrl = it) },
                    label = { Text(stringResource(R.string.field_picture)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                // Wraps: in French or with large text the two buttons don't fit beside each other.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            if (!saving) {
                                saving = true
                                onSave(current)
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                        enabled = canSave && current.title.isNotBlank() && webLink && !titleTooLong && !linkTooLong,
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                    OutlinedButton(
                        shapes = ButtonDefaults.shapes(),
                        enabled = !refreshing,
                        onClick = {
                            refreshing = true
                            scope.launch {
                                val link = SharedLink(current.url, current.title)
                                val fresh =
                                    try {
                                        app.details.refresh(link)
                                    } catch (e: CancellationException) {
                                        // The screen closed: no message about a lookup that didn't fail.
                                        throw e
                                    } catch (_: Exception) {
                                        null
                                    }
                                // Onto the form as it is now: what was typed during the lookup stays.
                                val now = form
                                if (fresh != null && now != null) {
                                    form =
                                        now.copy(
                                            title = fresh.title.ifBlank { now.title },
                                            description = fresh.description.ifBlank { now.description },
                                            imageUrl = fresh.imageUrl.ifBlank { now.imageUrl },
                                        )
                                } else if (fresh == null) {
                                    Toast.makeText(context, R.string.refresh_failed, Toast.LENGTH_SHORT).show()
                                }
                                refreshing = false
                            }
                        },
                    ) {
                        if (refreshing) {
                            LoadingIndicator(Modifier.padding(end = 8.dp).size(24.dp))
                        }
                        Text(stringResource(R.string.action_refresh_details))
                    }
                }
            }
        }
    }
}

/** The streaming service, picked from a menu: the link's own site first (also when the app doesn't know it), then every known one. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ServiceField(
    selected: String,
    linkServiceId: String,
    onChoose: (String) -> Unit,
) {
    val ids = (listOf(selected, linkServiceId) + ServiceCatalog.distinct.map { it.id }).distinct()
    var open by rememberSaveable { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = ServiceCatalog.nameOf(selected),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(R.string.field_service)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            ids.forEachIndexed { index, id ->
                SelectableDropdownMenuItem(
                    selected = id == selected,
                    text = { Text(ServiceCatalog.nameOf(id)) },
                    shapes = MenuDefaults.itemShape(index, ids.size),
                    selectedLeadingIcon = { Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(MenuDefaults.LeadingIconSize)) },
                    onClick = {
                        open = false
                        onChoose(id)
                    },
                )
            }
        }
    }
}

/** Keeps the form across rotation. */
private val DraftSaver =
    androidx.compose.runtime.saveable.Saver<Draft?, List<String>>(
        save = { d -> d?.let { listOf(it.url, it.serviceId, it.title, it.description, it.imageUrl) } ?: emptyList() },
        restore = { l -> if (l.size < 5) null else Draft(l[0], l[1], l[2], l[3], l[4]) },
    )
