package to.wim.tvfavorites.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import to.wim.tvfavorites.R
import to.wim.tvfavorites.logic.FavoriteLimits
import to.wim.tvfavorites.logic.TilePosition
import to.wim.tvfavorites.model.Favorite

@Composable
fun TvDialogFrame(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    // OK still held from the long press that opened this dialog must not press its first button:
    // only a press of OK that starts in the dialog counts.
    val okPressedHere = remember { BooleanArray(1) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                // The edge of the screen that some TVs cut off stays free, however long the dialog is.
                .padding(vertical = 27.dp)
                .onPreviewKeyEvent { event ->
                    if (!event.isOk()) return@onPreviewKeyEvent false
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            if (event.nativeKeyEvent.repeatCount == 0) okPressedHere[0] = true
                            !okPressedHere[0]
                        }
                        KeyEventType.KeyUp -> {
                            val swallow = !okPressedHere[0]
                            okPressedHere[0] = false
                            swallow
                        }
                        else -> false
                    }
                }.width(520.dp)
                .clip(TvLook.Card)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                // The padding scrolls along, so a focused button at the end can grow.
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // A favorite's title can be 500 characters; the actions stay on screen.
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            content()
        }
    }
}

/** What can be done with a favorite (a long press on its card). */
@Composable
fun TvActionsDialog(
    title: String,
    onDismiss: () -> Unit,
    actions: List<Pair<String, () -> Unit>>,
) {
    val first = remember { FocusRequester() }
    TvDialogFrame(title = title, onDismiss = onDismiss) {
        TvTileGroup {
            actions.forEachIndexed { index, (label, action) ->
                TvTile(
                    position = TilePosition.of(index, actions.size),
                    title = label,
                    tone = dialogTileTone(),
                    onClick = {
                        onDismiss()
                        action()
                    },
                    modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                )
            }
        }
        TvPillButton(stringResource(R.string.action_cancel), onDismiss, tone = dialogTileTone())
    }
    LaunchedEffect(Unit) { first.takeFocus() }
}

@Composable
fun TvConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val cancel = remember { FocusRequester() }
    TvDialogFrame(title = title, onDismiss = onDismiss) {
        Text(body, style = MaterialTheme.typography.bodyLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Cancel has the focus first: a destructive action is never one click away.
            TvPillButton(stringResource(R.string.action_cancel), onDismiss, Modifier.focusRequester(cancel), tone = dialogTileTone())
            TvPillButton(confirm, onConfirm, tone = dialogTileTone())
        }
    }
    LaunchedEffect(Unit) { cancel.takeFocus() }
}

/** Title and description; the other details are easier to change on the phone. */
@Composable
fun TvEditDialog(
    item: Favorite,
    onDismiss: () -> Unit,
    onSave: (Favorite) -> Unit,
) {
    var title by remember { mutableStateOf(item.title) }
    var description by remember { mutableStateOf(item.description) }
    val titleTooLong = FavoriteLimits.titleTooLong(title)
    TvDialogFrame(title = stringResource(R.string.edit_title), onDismiss = onDismiss) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { androidx.compose.material3.Text(stringResource(R.string.field_title)) },
            isError = titleTooLong,
            supportingText =
                if (titleTooLong) {
                    { androidx.compose.material3.Text(stringResource(R.string.title_too_long)) }
                } else {
                    null
                },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { androidx.compose.material3.Text(stringResource(R.string.field_description)) },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TvPillButton(
                stringResource(R.string.action_save),
                { onSave(item.copy(title = title.trim(), description = description.trim())) },
                enabled = title.isNotBlank() && !titleTooLong,
                tone = dialogTileTone(),
            )
            TvPillButton(stringResource(R.string.action_cancel), onDismiss, tone = dialogTileTone())
        }
    }
}
