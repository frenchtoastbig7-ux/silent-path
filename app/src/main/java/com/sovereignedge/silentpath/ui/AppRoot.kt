package com.sovereignedge.silentpath.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sovereignedge.silentpath.GuideApp
import com.sovereignedge.silentpath.R
import com.sovereignedge.silentpath.data.Kind
import com.sovereignedge.silentpath.ui.ai.AiSheet
import com.sovereignedge.silentpath.ui.ask.AskScreen
import com.sovereignedge.silentpath.ui.entries.EntryDetailScreen
import com.sovereignedge.silentpath.ui.entries.EntryListScreen
import com.sovereignedge.silentpath.ui.home.HomeScreen
import com.sovereignedge.silentpath.ui.home.SetupScreen
import com.sovereignedge.silentpath.ui.home.PlaythroughSheet
import com.sovereignedge.silentpath.ui.now.JournalScreen
import com.sovereignedge.silentpath.ui.now.NowScreen
import com.sovereignedge.silentpath.ui.now.PlayScreen
import com.sovereignedge.silentpath.ui.settings.SettingsScreen

/** Called when something needs a playthrough (ticking a mission off) and none exists yet: opens the setup dialog. */
val LocalNeedPlaythrough = compositionLocalOf<() -> Unit> { {} }

enum class Tab(val label: String, val icon: Int) {
    Map("Network", R.drawable.ic_map),
    Now("Now", R.drawable.ic_pin),
    Story("Walkthrough", R.drawable.ic_flag),
    Explore("Explore", R.drawable.ic_explore),
    Reference("Reference", R.drawable.ic_book),
}

/** Screens that open on top of the tabs. [key] identifies one for saved state and encodes it for the saved stack. */
private sealed interface Route {
    val key: String

    data object Settings : Route { override val key = "settings" }
    data class Page(val entryId: Long) : Route { override val key = "page:$entryId" }
    data class RegionList(val kind: Kind, val region: String) : Route { override val key = "list:${kind.name}:$region" }

    /** Step-by-step play mode for one page. */
    data class Play(val entryId: Long, val step: Int = 0) : Route { override val key = "play:$entryId" }
    data object Journal : Route { override val key = "journal" }
    data object SteamSync : Route { override val key = "steam" }

    /** The guided setup for a new playthrough (0) or an existing one. */
    data class Setup(val playthroughId: Long) : Route { override val key = "setup:$playthroughId" }

    /** The built-in chat, which only exists for players who added an API key. */
    data object Chat : Route { override val key = "chat" }


    companion object {
        fun parse(key: String): Route? {
            val parts = key.split(':', limit = 3)
            return when (parts[0]) {
                "settings" -> Settings
                "journal" -> Journal
                "steam" -> SteamSync
                "setup" -> parts.getOrNull(1)?.toLongOrNull()?.let(::Setup)
                "chat" -> Chat
                "play" -> parts.getOrNull(1)?.toLongOrNull()?.let { Play(it) }
                "page" -> parts.getOrNull(1)?.toLongOrNull()?.let(::Page)
                "list" -> Kind.entries.firstOrNull { it.name == parts.getOrNull(1) }?.let { RegionList(it, parts.getOrElse(2) { "" }) }
                else -> null
            }
        }
    }
}

/** Saves the open screens as their keys, so the stack comes back after Android recreates the activity. */
private val RouteStackSaver = listSaver<SnapshotStateList<Route>, String>(
    save = { stack -> stack.map { it.key } },
    restore = { keys -> keys.mapNotNull(Route::parse).toMutableStateList() },
)

@Composable
fun AppRoot(app: GuideApp) {
    val settings by app.settings.state.collectAsStateWithLifecycle()
    SilentPathTheme(themeMode = settings.themeMode) {
        var tabIndex by rememberSaveable { mutableIntStateOf(0) }
        val routes = rememberSaveable(saver = RouteStackSaver) { mutableStateListOf() }
        // Keeps each screen's own saved state (a typed question, a search, the chosen section) while another is on top.
        val screens = rememberSaveableStateHolder()
        var showPlaythroughs by remember { mutableStateOf(false) }
        // The "AI" sheet: null when closed, otherwise the page it was opened from (0 for none).
        var aiFor by remember { mutableStateOf<Long?>(null) }
        val snackbar = remember { SnackbarHostState() }
        // Collected in one long-lived effect: keying the effect on the message would cancel the snackbar the moment
        // the message is cleared.
        LaunchedEffect(Unit) {
            app.generator.message.collect { text ->
                if (text != null) {
                    app.generator.message.value = null
                    snackbar.showSnackbar(text)
                }
            }
        }
        val newPlaythrough = { showPlaythroughs = false; routes.add(Route.Setup(0)); Unit }
        val openSettings = { routes.add(Route.Settings); Unit }
        val openPage = { id: Long -> routes.add(Route.Page(id)); Unit }
        val back = {
            // The closed screen's saved state goes with it; a page opened again later starts fresh.
            // Guarded: a screen can ask to close twice (a double tap on a button that finishes from a coroutine).
            if (routes.isNotEmpty()) screens.removeState(routes.removeAt(routes.lastIndex).key)
        }

        CompositionLocalProvider(LocalNeedPlaythrough provides newPlaythrough) {
            // Edge-to-edge ignores adjustResize, so the keyboard inset is applied by hand.
            Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))) {
                Box {
                    val route = routes.lastOrNull()
                    screens.SaveableStateProvider(route?.key ?: "tabs") { when (route) {
                        null -> Scaffold(
                            snackbarHost = { SnackbarHost(snackbar) },
                            bottomBar = {
                                val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                                // The taskbar: black, with the open section lit.
                                NavigationBar(containerColor = if (dark) Desktop.Taskbar else NavigationBarDefaults.containerColor, tonalElevation = 0.dp) {
                                    Tab.entries.forEachIndexed { index, tab ->
                                        NavigationBarItem(
                                            selected = tabIndex == index,
                                            onClick = { tabIndex = index },
                                            icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                                            // One line on every phone: a long label ("Walkthrough") shrinks a little on narrow screens instead of wrapping.
                                            colors = if (dark) NavigationBarItemDefaults.colors(
                                                selectedIconColor = Color.White, selectedTextColor = Color.White, indicatorColor = Color.White.copy(alpha = 0.14f),
                                                unselectedIconColor = Color(0xFF8E9BAE), unselectedTextColor = Color(0xFF8E9BAE),
                                            ) else NavigationBarItemDefaults.colors(),
                                            label = { Text(tab.label, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp)) },
                                        )
                                    }
                                }
                            },
                        ) { padding ->
                            val modifier = Modifier.padding(bottom = padding.calculateBottomPadding())
                            val tab = Tab.entries[tabIndex]
                            screens.SaveableStateProvider("tab:${tab.name}") { when (tab) {
                                Tab.Map -> HomeScreen(
                                    app, modifier,
                                    onOpenList = { kind, region -> routes.add(Route.RegionList(kind, region)) },
                                    onOpenEntry = openPage,
                                    onOpenSettings = openSettings,
                                    onOpenNow = { tabIndex = Tab.Now.ordinal },
                                    onNewPlaythrough = newPlaythrough,
                                    onOpenAi = { aiFor = 0L },
                                )
                                Tab.Now -> NowScreen(
                                    app, modifier,
                                    onOpenEntry = openPage,
                                    onPlay = { routes.add(Route.Play(it)) },
                                    onOpenJournal = { routes.add(Route.Journal) },
                                    onOpenAi = { aiFor = 0L },
                                    onOpenSettings = openSettings,
                                    onManagePlaythroughs = { showPlaythroughs = true },
                                    onNewPlaythrough = newPlaythrough,
                                    onEditPlaythrough = { routes.add(Route.Setup(settings.activePlaythrough)) },
                                )
                                Tab.Story -> EntryListScreen(app, listOf(Kind.STORY), null, "Walkthrough", modifier, openPage, openSettings)
                                Tab.Explore -> EntryListScreen(app, Kind.NETWORK + Kind.PUZZLE, null, "Explore", modifier, openPage, openSettings)
                                Tab.Reference -> EntryListScreen(app, listOf(Kind.PROGRAM, Kind.REFERENCE), null, "Reference", modifier, openPage, openSettings)
                            } }
                        }
                        Route.Settings -> SettingsScreen(app, onBack = back, onSteamSync = { routes.add(Route.SteamSync) })
                        is Route.Page -> EntryDetailScreen(
                            app, route.entryId,
                            onBack = back, onOpenSettings = openSettings, onOpenAi = { aiFor = route.entryId },
                            onPlay = { step -> routes.add(Route.Play(route.entryId, step)) },
                        )
                        is Route.Play -> PlayScreen(app, route.entryId, route.step, onBack = back, onOpenPage = {
                            // Swap play mode for the full page instead of stacking them.
                            back()
                            if (routes.lastOrNull() != Route.Page(route.entryId)) routes.add(Route.Page(route.entryId))
                        })
                        is Route.Setup -> SetupScreen(app, route.playthroughId, onDone = back)
                        Route.Journal -> JournalScreen(app, onBack = back, onOpenEntry = openPage)
                        Route.SteamSync -> com.sovereignedge.silentpath.ui.sync.SteamSyncScreen(app, onBack = back)
                        Route.Chat -> AskScreen(app, Modifier.navigationBarsPadding(), onOpenSettings = openSettings, onOpenAi = { aiFor = 0L }, onBack = back)
                        is Route.RegionList -> com.sovereignedge.silentpath.ui.entries.RegionListScreen(app, route.region, route.kind, openPage, openSettings, onBack = back)
                    } }
                    if (routes.isNotEmpty()) {
                        // The assistant panel handles Back itself: it steps through the site's history first.
                        if (route !is Route.Play && route !is Route.Setup) BackHandler(onBack = back)
                        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }

            aiFor?.let { entryId -> AiSheet(app, entryId.takeIf { it != 0L }, onDismiss = { aiFor = null }, onOpenChat = { routes.add(Route.Chat) }, onOpenSettings = openSettings) }
            if (showPlaythroughs) PlaythroughSheet(
                app,
                onDismiss = { showPlaythroughs = false },
                onEdit = { showPlaythroughs = false; routes.add(Route.Setup(it.id)) },
                onNew = newPlaythrough,
            )
        }
    }
}
