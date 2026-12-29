package to.wim.tvfavorites.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import kotlinx.coroutines.delay
import to.wim.tvfavorites.app
import to.wim.tvfavorites.data.Connection
import to.wim.tvfavorites.logic.TvNavigation
import to.wim.tvfavorites.logic.TvRoute
import to.wim.tvfavorites.tv.HomeChannels
import to.wim.tvfavorites.ui.theme.AppTheme
import to.wim.tvfavorites.data.ThemeMode
import to.wim.tvfavorites.logic.ChannelPlan
import to.wim.tvfavorites.ui.theme.Motion

/**
 * The TV app: works on its own once set up. It keeps the shared list and the home screen rows
 * up to date itself; the phone is only needed to add favorites.
 */
@Composable
fun TvApp() {
    val app = LocalContext.current.app
    val context = LocalContext.current
    var route by rememberSaveable { mutableStateOf(TvRoute.Home) }
    // The page the code to connect a phone was opened from: Done and Back return there.
    var pairFrom by rememberSaveable { mutableStateOf(TvRoute.Home) }
    // Where the remote and the scrolling were on the pages below the open one.
    val pages = rememberSaveableStateHolder()

    fun goBack() {
        val closed = route
        route = TvNavigation.back(route, pairFrom)
        // A closed page starts at its top the next time.
        if (closed != TvRoute.Home) pages.removeState(closed.name)
    }

    val connection by app.library.connection.collectAsStateWithLifecycle()
    val library by app.library.library.collectAsStateWithLifecycle()

    // A household to show in the QR code, from the first start on (needs the network once).
    LaunchedEffect(connection) {
        if (connection == Connection.Local) {
            while (runCatching { app.library.ensureHousehold() }.getOrNull() == null) delay(30_000)
        }
    }
    // Home screen rows follow every change of the list.
    val problem by app.library.problem.collectAsStateWithLifecycle()
    LaunchedEffect(library, problem) {
        // Not while the list can't be read: what is shown then may be empty or old, and syncing
        // it would remove rows the user approved. Once it can be read again, the rows catch up.
        val lib = ChannelPlan.listForHome(library, problem) ?: return@LaunchedEffect
        HomeChannels(context).sync(lib.favorites, lib.groupOrder)
    }

    BackHandler(enabled = route != TvRoute.Home) {
        goBack()
    }

    // Material 3 for dialogs and text fields, TV Material for focusable cards and buttons; TVs are dark.
    AppTheme(mode = ThemeMode.Dark) {
        val m3 = androidx.compose.material3.MaterialTheme.colorScheme
        MaterialTheme(
            colorScheme =
                darkColorScheme(
                    primary = m3.primary,
                    onPrimary = m3.onPrimary,
                    primaryContainer = m3.primaryContainer,
                    onPrimaryContainer = m3.onPrimaryContainer,
                    secondary = m3.secondary,
                    onSecondary = m3.onSecondary,
                    secondaryContainer = m3.secondaryContainer,
                    onSecondaryContainer = m3.onSecondaryContainer,
                    tertiary = m3.tertiary,
                    onTertiary = m3.onTertiary,
                    background = m3.background,
                    onBackground = m3.onBackground,
                    surface = m3.surface,
                    onSurface = m3.onSurface,
                    surfaceVariant = m3.surfaceContainerHigh,
                    onSurfaceVariant = m3.onSurfaceVariant,
                    inverseSurface = m3.inverseSurface,
                    inverseOnSurface = m3.inverseOnSurface,
                    error = m3.error,
                    onError = m3.onError,
                    border = m3.outline,
                    borderVariant = m3.outlineVariant,
                    scrim = Color.Black,
                ),
        ) {
            // TV Material's text is black unless something sets the colour: every TV screen and
            // dialog gets the light text of the dark theme (both libraries' Text).
            CompositionLocalProvider(
                androidx.tv.material3.LocalContentColor provides m3.onBackground,
                androidx.compose.material3.LocalContentColor provides m3.onBackground,
            ) {
                AnimatedContent(
                    targetState = route,
                    transitionSpec = {
                        // Fade through, as Android TV's own settings do: the page fades out, then the next one in.
                        fadeIn(tween(Motion.SHORT_4, delayMillis = 90, easing = Motion.EmphasizedDecelerate)) togetherWith
                            fadeOut(tween(90, easing = Motion.EmphasizedAccelerate))
                    },
                    modifier = Modifier.fillMaxSize().background(m3.background),
                    label = "pages",
                ) { page ->
                    val leaving = page != route
                    pages.SaveableStateProvider(page.name) {
                        // The remote can't go back into a page that is fading out.
                        Box(Modifier.focusProperties { onEnter = { if (leaving) cancelFocusChange() } }.focusGroup()) {
                            when (page) {
                                TvRoute.Home ->
                                    TvHomeScreen(
                                        onPair = { pairFrom = TvRoute.Home; route = TvRoute.Pair },
                                        onSettings = { route = TvRoute.Settings },
                                    )
                                TvRoute.Pair -> TvPairScreen(onDone = ::goBack)
                                TvRoute.Settings ->
                                    TvSettingsScreen(
                                        onPair = { pairFrom = TvRoute.Settings; route = TvRoute.Pair },
                                        onServices = { route = TvRoute.Services },
                                        onRows = { route = TvRoute.Rows },
                                        onRowOrder = { route = TvRoute.RowOrder },
                                        onNuvio = { route = TvRoute.Nuvio },
                                    )
                                TvRoute.Services -> TvServicesScreen()
                                TvRoute.Rows -> TvRowsScreen()
                                TvRoute.RowOrder -> TvRowOrderScreen()
                                TvRoute.Nuvio -> TvNuvioScreen(onDone = ::goBack)
                            }
                        }
                    }
                }
            }
        }
    }
}
