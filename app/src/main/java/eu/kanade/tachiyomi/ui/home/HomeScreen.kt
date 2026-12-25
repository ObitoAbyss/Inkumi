package eu.kanade.tachiyomi.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabNavigator
import eu.kanade.core.preference.asState
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.NavBarStyle
import eu.kanade.domain.ui.model.NavLabelMode
import eu.kanade.domain.ui.model.NavTabId
import eu.kanade.domain.ui.model.NavTabPolicy
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import eu.kanade.tachiyomi.ui.download.DownloadQueueScreen
import eu.kanade.tachiyomi.ui.history.HistoryTab
import eu.kanade.tachiyomi.ui.library.LibraryTab
import eu.kanade.tachiyomi.ui.libraryUpdateError.LibraryUpdateErrorScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.more.MoreTab
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.ui.updates.UpdatesTab
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import soup.compose.material.motion.animation.materialFadeThroughIn
import soup.compose.material.motion.animation.materialFadeThroughOut
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.FloatingNavigationBar
import tachiyomi.presentation.core.components.material.FloatingNavigationBarItem
import tachiyomi.presentation.core.components.material.LocalFloatingNavBottomPadding
import tachiyomi.presentation.core.components.material.NavigationBar
import tachiyomi.presentation.core.components.material.NavigationRail
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.rememberPinnedTopBarScrollBehavior
import tachiyomi.presentation.core.i18n.pluralStringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object HomeScreen : Screen() {
    @Suppress("unused")
    private fun readResolve(): Any = HomeScreen

    private val librarySearchEvent = Channel<String>()
    private val openTabEvent = Channel<Tab>()
    private val showBottomNavEvent = Channel<Boolean>()

    @Suppress("ConstPropertyName")
    private const val TabFadeDuration = 200

    @Suppress("ConstPropertyName")
    private const val NavBarAnimDuration = 220

    @Suppress("ConstPropertyName")
    private const val TabNavigatorKey = "HomeTabs"

    // KMK -->
    private fun NavTabId.toVoyagerTab(): eu.kanade.presentation.util.Tab = when (this) {
        NavTabId.LIBRARY -> LibraryTab
        NavTabId.UPDATES -> UpdatesTab
        NavTabId.HISTORY -> HistoryTab
        NavTabId.BROWSE -> BrowseTab
        NavTabId.MORE -> MoreTab
    }
    // KMK <--

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow

        // SY -->
        val scope = rememberCoroutineScope()
        val uiPreferences = remember { Injekt.get<UiPreferences>() }
        // KMK -->
        remember(uiPreferences) {
            uiPreferences.ensureNavBarMigrated()
        }
        val navBarStyle by remember {
            uiPreferences.navBarStyle.asState(scope)
        }
        val labelMode by remember {
            uiPreferences.navBarLabelMode.asState(scope)
        }
        val autoHideOnScroll by remember {
            uiPreferences.navBarAutoHideOnScroll.asState(scope)
        }
        val orderedTabs by uiPreferences.navTabOrderFlow().collectAsState(initial = uiPreferences.getOrderedNavTabs())
        val hiddenTabs by uiPreferences.hiddenNavTabsFlow().collectAsState(initial = uiPreferences.getHiddenNavTabs())
        val visibleTabs = remember(orderedTabs, hiddenTabs) {
            NavTabPolicy.visibleTabs(orderedTabs, hiddenTabs).map { it.toVoyagerTab() }
        }
        val initialTab = remember {
            uiPreferences.resolveStartNavTab().toVoyagerTab()
        }
        val tabletUi = isTabletUi()
        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current
        val isFloatingPhoneNav = navBarStyle == NavBarStyle.FLOATING && !tabletUi
        // KMK <--
        // SY <--

        TabNavigator(
            tab = initialTab,
            key = TabNavigatorKey,
        ) { tabNavigator ->
            val bottomNavVisible by produceState(initialValue = true) {
                showBottomNavEvent.receiveAsFlow().collectLatest { value = it }
            }
            // KMK -->
            var hiddenByScroll by remember { mutableStateOf(false) }
            LaunchedEffect(tabNavigator.current.key, isFloatingPhoneNav, autoHideOnScroll, bottomNavVisible) {
                hiddenByScroll = false
            }
            val effectiveBottomNavVisible =
                bottomNavVisible && !(isFloatingPhoneNav && autoHideOnScroll && hiddenByScroll)

            var floatingBarHeightPx by remember { mutableIntStateOf(0) }
            val floatingBottomInset = if (isFloatingPhoneNav && bottomNavVisible) {
                with(density) { floatingBarHeightPx.toDp() }
            } else {
                0.dp
            }

            val autoHideConnection = remember(isFloatingPhoneNav, autoHideOnScroll) {
                object : NestedScrollConnection {
                    private var accumulatedDy = 0f

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (!isFloatingPhoneNav || !autoHideOnScroll) return Offset.Zero
                        val dy = consumed.y
                        if (dy == 0f) {
                            if (available.y > 16f) {
                                accumulatedDy = 0f
                                hiddenByScroll = false
                            }
                            return Offset.Zero
                        }
                        if ((accumulatedDy > 0f && dy < 0f) || (accumulatedDy < 0f && dy > 0f)) {
                            accumulatedDy = 0f
                        }
                        accumulatedDy += dy
                        if (accumulatedDy < -36f) {
                            hiddenByScroll = true
                            accumulatedDy = 0f
                        } else if (accumulatedDy > 24f) {
                            hiddenByScroll = false
                            accumulatedDy = 0f
                        }
                        return Offset.Zero
                    }
                }
            }
            // KMK <--

            // Provide usable navigator to content screen
            CompositionLocalProvider(LocalNavigator provides navigator) {
                Scaffold(
                    // KMK -->
                    topBarScrollBehavior = rememberPinnedTopBarScrollBehavior(),
                    // KMK <--
                    startBar = {
                        if (tabletUi) {
                            NavigationRail {
                                visibleTabs.fastForEach {
                                    NavigationRailItem(it, labelMode)
                                }
                            }
                        }
                    },
                    bottomBar = {
                        if (!tabletUi) {
                            // KMK -->
                            if (isFloatingPhoneNav) {
                                AnimatedVisibility(
                                    visible = effectiveBottomNavVisible,
                                    enter = slideInVertically(tween(NavBarAnimDuration)) { it } +
                                        fadeIn(tween(NavBarAnimDuration)),
                                    exit = slideOutVertically(tween(NavBarAnimDuration)) { it } +
                                        fadeOut(tween(NavBarAnimDuration)),
                                ) {
                                    FloatingNavigationBar(
                                        outerModifier = Modifier.onSizeChanged {
                                            if (it.height > 0) floatingBarHeightPx = it.height
                                        },
                                        hasLabels = labelMode != NavLabelMode.NEVER,
                                    ) {
                                        visibleTabs.fastForEach {
                                            HomeFloatingNavigationBarItem(it, labelMode)
                                        }
                                    }
                                }
                            } else {
                                AnimatedVisibility(
                                    visible = bottomNavVisible,
                                    enter = expandVertically(tween(NavBarAnimDuration)),
                                    exit = shrinkVertically(tween(NavBarAnimDuration)),
                                ) {
                                    NavigationBar {
                                        visibleTabs.fastForEach {
                                            NavigationBarItem(it, labelMode)
                                        }
                                    }
                                }
                            }
                            // KMK <--
                        }
                    },
                    contentWindowInsets = WindowInsets(0),
                ) { contentPadding ->
                    // KMK -->
                    val boxPadding = if (isFloatingPhoneNav) {
                        PaddingValues(
                            start = contentPadding.calculateStartPadding(layoutDirection),
                            top = contentPadding.calculateTopPadding(),
                            end = contentPadding.calculateEndPadding(layoutDirection),
                        )
                    } else {
                        contentPadding
                    }
                    CompositionLocalProvider(
                        LocalFloatingNavBottomPadding provides floatingBottomInset,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(boxPadding)
                                .consumeWindowInsets(boxPadding)
                                .nestedScroll(autoHideConnection),
                        ) {
                            AnimatedContent(
                                targetState = tabNavigator.current,
                                transitionSpec = {
                                    materialFadeThroughIn(initialScale = 1f, durationMillis = TabFadeDuration) togetherWith
                                        materialFadeThroughOut(durationMillis = TabFadeDuration)
                                },
                                label = "tabContent",
                                contentKey = { it.key },
                            ) {
                                tabNavigator.saveableState(key = "currentTab", it) {
                                    it.Content()
                                }
                            }
                        }
                    }
                    // KMK <--
                }
            }

            // KMK -->
            val fallbackHomeTab = if (LibraryTab in visibleTabs) LibraryTab else visibleTabs.firstOrNull() ?: LibraryTab
            val goToHomeTab = { tabNavigator.current = fallbackHomeTab }

            BackHandler(enabled = tabNavigator.current != fallbackHomeTab, onBack = goToHomeTab)
            // KMK <--

            LaunchedEffect(Unit) {
                launch {
                    librarySearchEvent.receiveAsFlow().collectLatest {
                        tabNavigator.current = LibraryTab
                        LibraryTab.search(it)
                    }
                }
                launch {
                    openTabEvent.receiveAsFlow().collectLatest {
                        tabNavigator.current = when (it) {
                            is Tab.Library -> LibraryTab
                            Tab.Updates -> UpdatesTab
                            Tab.History -> HistoryTab
                            is Tab.Browse -> {
                                if (it.toExtensions) {
                                    BrowseTab.showExtension()
                                }
                                BrowseTab
                            }
                            is Tab.More -> MoreTab
                        }

                        if (it is Tab.Library && it.mangaIdToOpen != null) {
                            navigator.push(MangaScreen(it.mangaIdToOpen))
                        }
                        if (it is Tab.More) {
                            if (it.toDownloads) {
                                navigator.push(DownloadQueueScreen)
                                // KMK -->
                            } else if (it.toLibraryUpdateErrors) {
                                navigator.push(LibraryUpdateErrorScreen())
                            } else if (it.toMangadexSettings) {
                                navigator.push(SettingsScreen(SettingsScreen.Destination.Mangadex))
                                // KMK <--
                            }
                        }
                    }
                }
            }
        }
    }

    // KMK -->
    @Composable
    private fun RowScope.HomeFloatingNavigationBarItem(
        tab: eu.kanade.presentation.util.Tab,
        labelMode: NavLabelMode,
    ) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selected = tabNavigator.current::class == tab::class
        val showLabel = when (labelMode) {
            NavLabelMode.ALWAYS -> true
            NavLabelMode.SELECTED_ONLY -> selected
            NavLabelMode.NEVER -> false
        }
        FloatingNavigationBarItem(
            selected = selected,
            onClick = {
                if (!selected) {
                    tabNavigator.current = tab
                } else {
                    scope.launch { tab.onReselect(navigator) }
                }
            },
            icon = { NavigationIconItem(tab) },
            label = if (labelMode == NavLabelMode.NEVER) {
                null
            } else {
                {
                    Text(
                        text = tab.options.title,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            showLabel = showLabel,
        )
    }
    // KMK <--

    @Composable
    private fun RowScope.NavigationBarItem(
        tab: eu.kanade.presentation.util.Tab,
        // SY -->
        labelMode: NavLabelMode,
        // SY <--
    ) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selected = tabNavigator.current::class == tab::class
        NavigationBarItem(
            selected = selected,
            onClick = {
                if (!selected) {
                    tabNavigator.current = tab
                } else {
                    scope.launch { tab.onReselect(navigator) }
                }
            },
            icon = { NavigationIconItem(tab) },
            label = if (labelMode == NavLabelMode.NEVER) {
                null
            } else {
                {
                    Text(
                        text = tab.options.title,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            alwaysShowLabel = /* SY --> */labelMode == NavLabelMode.ALWAYS, /* SY <-- */
        )
    }

    @Composable
    fun NavigationRailItem(
        tab: eu.kanade.presentation.util.Tab,
        // SY -->
        labelMode: NavLabelMode,
        // SY <--
    ) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selected = tabNavigator.current::class == tab::class
        NavigationRailItem(
            selected = selected,
            onClick = {
                if (!selected) {
                    tabNavigator.current = tab
                } else {
                    scope.launch { tab.onReselect(navigator) }
                }
            },
            icon = { NavigationIconItem(tab) },
            label = if (labelMode == NavLabelMode.NEVER) {
                null
            } else {
                {
                    Text(
                        text = tab.options.title,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            alwaysShowLabel = /* SY --> */labelMode == NavLabelMode.ALWAYS, /* SY <-- */
        )
    }

    @Composable
    private fun NavigationIconItem(tab: eu.kanade.presentation.util.Tab) {
        BadgedBox(
            badge = {
                when {
                    tab is UpdatesTab -> {
                        val count by produceState(initialValue = 0) {
                            val pref = Injekt.get<LibraryPreferences>()
                            combine(
                                pref.newShowUpdatesCount.changes(),
                                pref.newUpdatesCount.changes(),
                            ) { show, count -> if (show) count else 0 }
                                .collectLatest { value = it }
                        }
                        if (count > 0) {
                            Badge {
                                val desc = pluralStringResource(
                                    MR.plurals.notification_chapters_generic,
                                    count = count,
                                    count,
                                )
                                Text(
                                    text = count.toString(),
                                    modifier = Modifier.semantics { contentDescription = desc },
                                )
                            }
                        }
                    }
                    BrowseTab::class.isInstance(tab) -> {
                        val count by produceState(initialValue = 0) {
                            Injekt.get<SourcePreferences>().extensionUpdatesCount.changes()
                                .collectLatest { value = it }
                        }
                        if (count > 0) {
                            Badge {
                                val desc = pluralStringResource(
                                    MR.plurals.update_check_notification_ext_updates,
                                    count = count,
                                    count,
                                )
                                Text(
                                    text = count.toString(),
                                    modifier = Modifier.semantics { contentDescription = desc },
                                )
                            }
                        }
                    }
                }
            },
        ) {
            Icon(
                painter = tab.options.icon!!,
                contentDescription = tab.options.title,
            )
        }
    }

    suspend fun search(query: String) {
        librarySearchEvent.send(query)
    }

    suspend fun openTab(tab: Tab) {
        openTabEvent.send(tab)
    }

    suspend fun showBottomNav(show: Boolean) {
        showBottomNavEvent.send(show)
    }

    sealed interface Tab {
        data class Library(val mangaIdToOpen: Long? = null) : Tab
        data object Updates : Tab
        data object History : Tab
        data class Browse(val toExtensions: Boolean = false) : Tab
        data class More(
            val toDownloads: Boolean,
            // KMK -->
            val toLibraryUpdateErrors: Boolean = false,
            val toMangadexSettings: Boolean = false,
            // KMK <--
        ) : Tab
    }
}
