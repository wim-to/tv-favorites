package to.wim.tvfavorites.ui.phone

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import to.wim.tvfavorites.R
import to.wim.tvfavorites.app
import to.wim.tvfavorites.data.Connection
import to.wim.tvfavorites.data.DeviceState
import to.wim.tvfavorites.data.Settings
import to.wim.tvfavorites.data.ThemeMode
import to.wim.tvfavorites.data.await
import to.wim.tvfavorites.logic.Household
import to.wim.tvfavorites.logic.JoinQuestion
import to.wim.tvfavorites.logic.Joining
import to.wim.tvfavorites.logic.NuvioAddon
import to.wim.tvfavorites.logic.Pairing
import to.wim.tvfavorites.logic.ServiceSummary
import to.wim.tvfavorites.ui.theme.AppearanceSettings
import to.wim.tvfavorites.ui.theme.ExpandableSetting
import to.wim.tvfavorites.ui.theme.HeroCard
import to.wim.tvfavorites.ui.theme.SettingItem
import to.wim.tvfavorites.ui.theme.SettingsBlock
import to.wim.tvfavorites.ui.theme.SettingsFooter
import to.wim.tvfavorites.ui.theme.SettingsScaffold
import to.wim.tvfavorites.ui.theme.SettingsSection
import to.wim.tvfavorites.ui.theme.SwitchSetting
import to.wim.tvfavorites.ui.theme.pairText
import to.wim.tvfavorites.ui.theme.rememberAppVersion
import to.wim.tvfavorites.ui.theme.syncText

@Composable
fun SettingsScreen(
    settings: Settings,
    device: DeviceState,
    onBack: () -> Unit,
    onServices: () -> Unit,
    onGroupOrder: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.app
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val connection by app.library.connection.collectAsStateWithLifecycle()
    val library by app.library.library.collectAsStateWithLifecycle()
    val problem by app.library.problem.collectAsStateWithLifecycle()
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var confirmDeleteAll by rememberSaveable { mutableStateOf(false) }
    // The scanned code, kept while the phone asks whether its own favorites may go to that TV.
    var scanned by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val groupCount = library?.favorites.orEmpty().map { it.serviceId }.distinct().size
    val customServices = ServiceSummary.customCount(library?.overrides.orEmpty())
    val version = rememberAppVersion()

    suspend fun connect(household: Household, takeListAlong: Boolean = false) {
        busy = true
        val error = runCatching { app.library.join(household, takeListAlong) }.exceptionOrNull()
        busy = false
        snackbar.showSnackbar(
            resources.getString(if (error == null) R.string.pair_done else pairText(error)),
        )
    }

    fun scan() {
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        scope.launch {
            // Closing the scanner cancels this; anything else (the scanner still downloading, no camera) is a failure to tell.
            val raw =
                try {
                    GmsBarcodeScanning.getClient(context, options).startScan().await().rawValue
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    snackbar.showSnackbar(resources.getString(R.string.pair_failed))
                    return@launch
                }
            val household = raw?.let(Pairing::parse)
            if (household == null) {
                snackbar.showSnackbar(resources.getString(R.string.pair_wrong_code))
                return@launch
            }
            val question = Joining.question((connection as? Connection.Shared)?.household, household, library?.favorites?.size)
            if (question == JoinQuestion.None) connect(household) else scanned = raw
        }
    }

    SettingsScaffold(
        title = stringResource(R.string.settings_title),
        backLabel = stringResource(R.string.action_back),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
    ) {
        when (connection) {
            Connection.Unavailable -> Unit
            Connection.Local ->
                item {
                    HeroCard(
                        illustration = painterResource(R.drawable.ill_connect),
                        title = stringResource(R.string.pair_title),
                        summary = stringResource(if (busy) R.string.pair_busy else R.string.pair_summary),
                        enabled = !busy,
                        busy = busy,
                        onClick = ::scan,
                    )
                }
            is Connection.Shared ->
                item {
                    HeroCard(
                        illustration = painterResource(R.drawable.ill_connect),
                        title = stringResource(R.string.paired_title),
                        summary = stringResource(if (leaving) R.string.unpair_busy else if (busy) R.string.pair_busy else problem?.let { syncText(it, onTv = false) } ?: R.string.paired_summary),
                        enabled = !busy,
                        busy = busy,
                        onClick = ::scan,
                    )
                }
        }
        if (connection != Connection.Local) item {
            SettingsSection(stringResource(R.string.section_connection)) {
                when (val current = connection) {
                    Connection.Unavailable -> SettingsBlock { Text(stringResource(R.string.sync_unavailable), style = MaterialTheme.typography.bodyMedium) }
                    Connection.Local -> Unit
                    is Connection.Shared -> {
                        val nuvioTitle = stringResource(R.string.nuvio_title)
                        val nuvioAddress = NuvioAddon.address(current.household)
                        ExpandableSetting(
                            key = "nuvio",
                            title = nuvioTitle,
                        ) {
                            Text(stringResource(R.string.nuvio_body_phone), style = MaterialTheme.typography.bodyMedium)
                            SelectionContainer {
                                Text(nuvioAddress, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(
                                stringResource(R.string.nuvio_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = {
                                    // The address gives access to the list: Android 13 and later then hide it in the copy preview.
                                    val clip = ClipData.newPlainText(nuvioTitle, nuvioAddress)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                                    }
                                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
                                    // Android 13 and later confirm a copy themselves.
                                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                        scope.launch { snackbar.showSnackbar(resources.getString(R.string.nuvio_copied)) }
                                    }
                                }) { Text(stringResource(R.string.action_copy)) }
                                OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = {
                                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, nuvioAddress)
                                    runCatching { context.startActivity(Intent.createChooser(send, nuvioTitle)) }
                                }) { Text(stringResource(R.string.action_share)) }
                            }
                        }
                        SettingItem(
                            title = stringResource(R.string.pair_other_title),
                            summary = null,
                            onClick = ::scan,
                            enabled = !busy,
                        )
                        SettingItem(
                            title = stringResource(R.string.unpair_title),
                            summary = null,
                            onClick = { confirmLeave = true },
                            enabled = !busy,
                        )
                    }
                }
            }
        }
        item {
            SettingsSection(stringResource(R.string.section_favorites)) {
                SwitchSetting(
                    title = stringResource(R.string.action_group_by_service),
                    summary = null,
                    icon = painterResource(R.drawable.ic_view_agenda),
                    checked = settings.groupByService,
                    onCheckedChange = { scope.launch { app.settings.setGroupByService(it) } },
                )
                SettingItem(
                    title = stringResource(R.string.group_order_title),
                    summary = null,
                    onClick = onGroupOrder,
                    icon = painterResource(R.drawable.ic_swap_vert),
                    enabled = groupCount > 1,
                    trailing = { Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null) },
                )
                SettingItem(
                    title = stringResource(R.string.services_title),
                    summary = customServices.let { if (it == 0) stringResource(R.string.service_automatic) else pluralStringResource(R.plurals.services_custom_count, it, it) },
                    onClick = onServices,
                    icon = painterResource(R.drawable.ic_apps),
                    trailing = { Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null) },
                )
                SettingItem(
                    title = stringResource(R.string.delete_all_title),
                    summary = null,
                    onClick = { confirmDeleteAll = true },
                    icon = painterResource(R.drawable.ic_delete),
                    enabled = !busy && library?.favorites.orEmpty().isNotEmpty(),
                )
            }
        }
        item {
            SettingsSection(stringResource(R.string.section_appearance)) {
                AppearanceSettings(
                    themeLabel = stringResource(R.string.theme),
                    themeOptions = listOf(stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)),
                    selectedTheme = settings.theme.ordinal,
                    onThemeSelect = { scope.launch { app.settings.setTheme(ThemeMode.entries[it]) } },
                    dynamicColorTitle = stringResource(R.string.dynamic_color),
                    dynamicColorSummary = stringResource(R.string.dynamic_color_summary),
                    dynamicColor = settings.dynamicColor,
                    onDynamicColorChange = { scope.launch { app.settings.setDynamicColor(it) } },
                    dynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                )
            }
        }
        item {
            SettingsFooter(stringResource(R.string.footer, stringResource(R.string.app_name), version))
        }
    }

    scanned?.takeIf { connection is Connection.Shared }?.let { code ->
        fun answer(takeListAlong: Boolean) {
            scanned = null
            Pairing.parse(code)?.let { scope.launch { connect(it, takeListAlong) } }
        }
        AlertDialog(
            onDismissRequest = { scanned = null },
            title = { Text(stringResource(R.string.switch_confirm_title)) },
            text = { Text(stringResource(R.string.switch_confirm_body), Modifier.verticalScroll(rememberScrollState())) },
            // Below each other: side by side the three would break in an order that makes no sense.
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { answer(takeListAlong = true) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.switch_with_list)) }
                    TextButton(onClick = { answer(takeListAlong = false) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.switch_without_list)) }
                    TextButton(onClick = { scanned = null }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        )
    }

    scanned?.takeIf { connection is Connection.Local }?.let { code ->
        AlertDialog(
            onDismissRequest = { scanned = null },
            title = { Text(stringResource(R.string.join_confirm_title)) },
            text = { Text(stringResource(R.string.join_confirm_body), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = {
                    scanned = null
                    Pairing.parse(code)?.let { scope.launch { connect(it) } }
                }) { Text(stringResource(R.string.join_confirm_action)) }
            },
            dismissButton = { TextButton(onClick = { scanned = null }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text(stringResource(R.string.delete_all_confirm_title)) },
            text = { Text(stringResource(if (connection is Connection.Shared) R.string.delete_all_body_shared else R.string.delete_all_body_local), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = {
                    confirmDeleteAll = false
                    app.library.deleteAll()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAll = false }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.unpair_title)) },
            text = { Text(stringResource(R.string.unpair_body), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = {
                    confirmLeave = false
                    busy = true
                    leaving = true
                    scope.launch {
                        val error = runCatching { app.library.leave() }.exceptionOrNull()
                        busy = false
                        leaving = false
                        if (error != null) snackbar.showSnackbar(resources.getString(R.string.unpair_failed))
                    }
                }) { Text(stringResource(R.string.unpair_action)) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
