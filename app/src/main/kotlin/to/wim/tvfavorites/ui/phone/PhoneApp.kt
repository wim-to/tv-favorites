package to.wim.tvfavorites.ui.phone

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import to.wim.tvfavorites.app
import to.wim.tvfavorites.data.DeviceState
import to.wim.tvfavorites.data.Settings
import to.wim.tvfavorites.logic.SharedLink
import to.wim.tvfavorites.ui.theme.Motion
import to.wim.tvfavorites.ui.theme.rememberReducedMotion

/** The phone's pages. */
sealed interface Route {
    data object Home : Route

    /** A new favorite from a shared or pasted link. */
    data class Add(val link: SharedLink) : Route

    data class Edit(val id: String) : Route

    data object Settings : Route

    data object Services : Route

    data object GroupOrder : Route

    /** This page as text, to keep the open pages across a restart of the screen. */
    fun encode(): List<String> =
        when (this) {
            Home -> listOf("home")
            is Add -> listOf("add", link.url, link.titleHint)
            is Edit -> listOf("edit", id)
            Settings -> listOf("settings")
            Services -> listOf("services")
            GroupOrder -> listOf("groups")
        }

    companion object {
        fun decode(parts: List<String>): Route? =
            when (parts.firstOrNull()) {
                "home" -> Home
                "add" -> parts.takeIf { it.size == 3 }?.let { Add(SharedLink(it[1], it[2])) }
                "edit" -> parts.getOrNull(1)?.let(::Edit)
                "settings" -> Settings
                "services" -> Services
                "groups" -> GroupOrder
                else -> null
            }

        /** The pages that were open, oldest first; always starting from the list. */
        fun decodeStack(saved: List<List<String>>): List<Route> = listOf(Home) + saved.mapNotNull(::decode).filter { it != Home }
    }
}

private val RouteStackSaver =
    listSaver<SnapshotStateList<Route>, ArrayList<String>>(
        save = { stack -> stack.map { ArrayList(it.encode()) } },
        restore = { saved -> Route.decodeStack(saved).toMutableStateList() },
    )

/**
 * The phone app: the list, adding and editing favorites, and settings. [shared] is a link that
 * came in through Share; [onSharedHandled] is told whether it was saved.
 */
@Composable
fun PhoneApp(
    shared: SharedLink?,
    onSharedHandled: (saved: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val app = context.app
    // Saved: a new text size or language, or Android closing the app in the background, keeps the open page.
    val stack = rememberSaveable(saver = RouteStackSaver) { mutableStateListOf<Route>(Route.Home) }
    val settings by app.settings.settings.collectAsStateWithLifecycle(Settings())
    val device by app.settings.device.collectAsStateWithLifecycle(DeviceState())

    val pages = rememberSaveableStateHolder()

    fun push(route: Route) {
        // A second tap while the page slides in must not open it twice.
        if (stack.last() != route) stack.add(route)
    }

    fun pop() {
        // A closed page starts afresh the next time; the pages under it keep their place and what was typed.
        if (stack.size > 1) pages.removeState(stack.removeAt(stack.lastIndex).encode().toString())
    }

    LaunchedEffect(shared) {
        if (shared != null) {
            stack.filterIsInstance<Route.Add>().forEach { pages.removeState(it.encode().toString()) }
            stack.removeAll { it is Route.Add }
            push(Route.Add(shared))
        }
    }

    BackHandler(enabled = stack.size > 1) {
        val top = stack.last()
        pop()
        if (top is Route.Add) onSharedHandled(false)
    }

    val reduced = rememberReducedMotion()
    val offset = with(LocalDensity.current) { 30.dp.roundToPx() }
    AnimatedContent(
        targetState = stack.last(),
        transitionSpec = { Motion.sharedAxisX(forward = stack.contains(initialState), offsetPx = if (reduced) 0 else offset) },
        label = "screens",
    ) { route ->
        pages.SaveableStateProvider(route.encode().toString()) {
            when (route) {
                Route.Home ->
                    HomeScreen(
                        settings = settings,
                        onAdd = { push(Route.Add(it)) },
                        onEdit = { push(Route.Edit(it.id)) },
                        onSettings = { push(Route.Settings) },
                    )
                is Route.Add ->
                    AddScreen(
                        link = route.link,
                        onBack = {
                            pop()
                            onSharedHandled(false)
                        },
                        onSaved = {
                            pop()
                            onSharedHandled(true)
                        },
                    )
                is Route.Edit -> EditScreen(id = route.id, onBack = ::pop)
                Route.Settings ->
                    SettingsScreen(
                        settings = settings,
                        device = device,
                        onBack = ::pop,
                        onServices = { push(Route.Services) },
                        onGroupOrder = { push(Route.GroupOrder) },
                    )
                Route.Services -> ServicesScreen(onBack = ::pop)
                Route.GroupOrder -> GroupOrderScreen(onBack = ::pop)
            }
        }
    }
}
