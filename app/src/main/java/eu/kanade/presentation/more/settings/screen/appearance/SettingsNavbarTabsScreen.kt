package eu.kanade.presentation.more.settings.screen.appearance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.NavBarStyle
import eu.kanade.domain.ui.model.NavLabelMode
import eu.kanade.domain.ui.model.NavLabelPosition
import eu.kanade.domain.ui.model.NavTabId
import eu.kanade.domain.ui.model.NavTabPolicy
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.icon
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.serialization.Serializable
import mihon.app.di.globalAppGraph
import mihon.core.navigation.util.LocalBackStack
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.ExpandingFloatingNavigationBar
import tachiyomi.presentation.core.components.material.ExpandingFloatingNavigationBarItem
import tachiyomi.presentation.core.components.material.FloatingNavigationBar
import tachiyomi.presentation.core.components.material.FloatingNavigationBarItem
import tachiyomi.presentation.core.components.material.NavigationBar
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.plus

@Serializable
data object SettingsNavbarTabsRoute : NavKey

private const val NAVBAR_MORE_DIVIDER_KEY = "navbar-more-divider"

private sealed interface NavListEntry {
    val key: String
}

private data class TabEntry(val tab: NavTabId) : NavListEntry {
    override val key: String get() = tab.storageKey
}

private data object MoreDividerEntry : NavListEntry {
    override val key: String = NAVBAR_MORE_DIVIDER_KEY
}

private fun buildNavListEntries(
    order: List<NavTabId>,
    overflow: Set<NavTabId>,
): List<NavListEntry> = buildList {
    NavTabPolicy.barSectionTabs(order, overflow).forEach { add(TabEntry(it)) }
    add(MoreDividerEntry)
    NavTabPolicy.moreSectionTabs(order, overflow).forEach { add(TabEntry(it)) }
}

private fun List<NavListEntry>.partitionOrderAndOverflow(): Pair<List<NavTabId>, Set<NavTabId>> {
    val dividerIdx = indexOfFirst { it is MoreDividerEntry }
    val order = NavTabPolicy.normalizeOrder(filterIsInstance<TabEntry>().map { it.tab })
    val overflow = if (dividerIdx == -1) {
        emptySet()
    } else {
        drop(dividerIdx + 1)
            .filterIsInstance<TabEntry>()
            .map { it.tab }
            .filterNot { it.lockedVisible }
            .toSet()
    }
    return order to overflow
}

@Composable
fun SettingsNavbarTabsScreen() {
    val backStack = LocalBackStack.current
    val context = LocalContext.current
    val uiPreferences: UiPreferences = remember { globalAppGraph.uiPreferences }

    remember(uiPreferences) {
        uiPreferences.ensureNavBarMigrated()
    }

    val orderedTabs by uiPreferences.navTabOrderFlow().collectAsState(initial = uiPreferences.getOrderedNavTabs())
    val disabledTabs by uiPreferences.hiddenNavTabsFlow().collectAsState(initial = uiPreferences.getHiddenNavTabs())
    val overflowTabs by uiPreferences.overflowNavTabsFlow().collectAsState(initial = uiPreferences.getOverflowNavTabs())
    val navBarStyle by uiPreferences.navBarStyle().collectAsState()
    val labelPosition by uiPreferences.navLabelPosition().collectAsState()
    val labelMode by uiPreferences.navBarLabelMode().collectAsState()
    val startTab by uiPreferences.navBarStartTab().collectAsState()

    val liveEntries = remember {
        mutableStateListOf<NavListEntry>().apply {
            addAll(buildNavListEntries(orderedTabs, overflowTabs))
        }
    }
    var liveDisabled by remember { mutableStateOf(disabledTabs) }
    var pendingDrop by remember { mutableStateOf(false) }
    var awaitingLayoutSync by remember { mutableStateOf<Pair<List<NavTabId>, Set<NavTabId>>?>(null) }

    val resetTabsAction: () -> Unit = {
        uiPreferences.resetNavTabsCustomization()
        pendingDrop = false
        awaitingLayoutSync = NavTabId.defaultOrder to emptySet()
        liveEntries.clear()
        liveEntries.addAll(buildNavListEntries(NavTabId.defaultOrder, emptySet()))
        liveDisabled = emptySet()
        context.toast(KMR.strings.pref_navbar_reset_done)
    }

    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                title = stringResource(KMR.strings.pref_navbar_customize_tabs),
                navigateUp = { backStack.removeLastOrNull() },
                actions = {
                    IconButton(onClick = resetTabsAction) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(KMR.strings.pref_navbar_reset_tabs),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { contentPadding ->
        val lazyListState = rememberLazyListState()
        val listPadding = contentPadding + PaddingValues(horizontal = MaterialTheme.padding.medium)
        val reorderableState = rememberReorderableLazyListState(lazyListState, listPadding) { from, to ->
            val fromIdx = liveEntries.indexOfFirst { it.key == from.key }
            val toIdx = liveEntries.indexOfFirst { it.key == to.key }
            if (fromIdx == -1 || toIdx == -1 || fromIdx == toIdx) return@rememberReorderableLazyListState
            val moved = liveEntries[fromIdx] as? TabEntry ?: return@rememberReorderableLazyListState
            val dividerIdx = liveEntries.indexOfFirst { it is MoreDividerEntry }
            if (moved.tab.lockedVisible && dividerIdx != -1 && toIdx >= dividerIdx) {
                return@rememberReorderableLazyListState
            }
            liveEntries.add(toIdx, liveEntries.removeAt(fromIdx))
            pendingDrop = true
        }

        LaunchedEffect(reorderableState.isAnyItemDragging) {
            if (!reorderableState.isAnyItemDragging && pendingDrop) {
                pendingDrop = false
                val (committedOrder, committedOverflow) = liveEntries.toList().partitionOrderAndOverflow()
                awaitingLayoutSync = committedOrder to committedOverflow
                uiPreferences.setNavTabLayout(committedOrder, committedOverflow)
                val visibleNow = NavTabPolicy.barTabs(committedOrder, liveDisabled, committedOverflow)
                if (startTab !in visibleNow) {
                    uiPreferences.navBarStartTab().set(NavTabPolicy.resolveStartTab(startTab, visibleNow))
                }
            }
        }

        LaunchedEffect(orderedTabs, overflowTabs, reorderableState.isAnyItemDragging) {
            if (reorderableState.isAnyItemDragging) return@LaunchedEffect
            val expected = awaitingLayoutSync
            if (expected != null) {
                if (orderedTabs == expected.first && overflowTabs == expected.second) {
                    awaitingLayoutSync = null
                }
                return@LaunchedEffect
            }
            liveEntries.clear()
            liveEntries.addAll(buildNavListEntries(orderedTabs, overflowTabs))
        }

        LaunchedEffect(disabledTabs, reorderableState.isAnyItemDragging) {
            if (!reorderableState.isAnyItemDragging) {
                liveDisabled = disabledTabs
            }
        }

        val liveEntriesSnapshot = liveEntries.toList()
        val (liveOrderSnapshot, liveOverflowSnapshot) = remember(liveEntriesSnapshot) {
            liveEntriesSnapshot.partitionOrderAndOverflow()
        }
        val livePreviewTabs = remember(liveOrderSnapshot, liveDisabled, liveOverflowSnapshot) {
            NavTabPolicy.barTabs(liveOrderSnapshot, liveDisabled, liveOverflowSnapshot)
        }
        val onToggleTabVisible: (NavTabId, Boolean) -> Unit = { tab, nextVisible ->
            if (uiPreferences.setNavTabVisible(tab, nextVisible)) {
                liveDisabled = uiPreferences.getHiddenNavTabs()
                val (currentOrder, currentOverflow) = liveEntries.toList().partitionOrderAndOverflow()
                val visibleNow = NavTabPolicy.barTabs(currentOrder, liveDisabled, currentOverflow)
                if (!nextVisible && startTab !in visibleNow) {
                    uiPreferences.navBarStartTab().set(NavTabPolicy.resolveStartTab(startTab, visibleNow))
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = lazyListState,
            contentPadding = listPadding,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "navbar-preview") {
                NavbarLivePreviewCard(
                    visibleTabs = livePreviewTabs,
                    navBarStyle = navBarStyle,
                    labelPosition = labelPosition,
                    labelMode = labelMode,
                    startTab = startTab,
                )
            }

            item(key = "navbar-hint") {
                Text(
                    text = stringResource(KMR.strings.pref_navbar_customize_tabs_divider_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(
                        top = MaterialTheme.padding.extraSmall,
                        bottom = MaterialTheme.padding.extraSmall,
                    ),
                )
            }

            item(key = "navbar-visible-header") {
                Text(
                    text = stringResource(KMR.strings.pref_navbar_section_bar),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            items(
                items = liveEntries,
                key = { it.key },
            ) { entry ->
                val dividerIndex = liveEntries.indexOfFirst { it is MoreDividerEntry }
                when (entry) {
                    is TabEntry -> {
                        val tab = entry.tab
                        val entryIndex = liveEntries.indexOf(entry)
                        val inBarSection = dividerIndex == -1 || entryIndex < dividerIndex
                        val isEnabled = tab.lockedVisible || tab !in liveDisabled
                        val toggleEnabled = if (tab.lockedVisible) {
                            false
                        } else {
                            NavTabPolicy.canSetVisible(tab, visible = !isEnabled, currentHidden = liveDisabled)
                        }

                        ReorderableItem(reorderableState, key = entry.key) {
                            NavbarTabEditorRow(
                                modifier = Modifier.animateItem(),
                                tab = tab,
                                isVisible = isEnabled,
                                toggleEnabled = toggleEnabled,
                                isStartupTab = inBarSection && isEnabled && startTab == tab,
                                onToggleVisible = { nextVisible -> onToggleTabVisible(tab, nextVisible) },
                            )
                        }
                    }
                    MoreDividerEntry -> {
                        ReorderableItem(reorderableState, key = entry.key, enabled = true) {
                            Column(
                                modifier = Modifier
                                    .animateItem()
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = stringResource(KMR.strings.pref_navbar_section_more),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = stringResource(KMR.strings.pref_navbar_section_more_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "navbar-bottom-spacer") {
                Spacer(modifier = Modifier.height(MaterialTheme.padding.medium))
            }
        }
    }
}

@Composable
private fun NavbarLivePreviewCard(
    visibleTabs: List<NavTabId>,
    navBarStyle: NavBarStyle,
    labelPosition: NavLabelPosition,
    labelMode: NavLabelMode,
    startTab: NavTabId,
) {
    var selectedTab by remember(startTab) { mutableStateOf(startTab) }
    val resolvedSelected = if (selectedTab in visibleTabs) selectedTab else visibleTabs.first()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = MaterialTheme.padding.small),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
    ) {
        Text(
            text = stringResource(KMR.strings.pref_navbar_preview),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                when {
                    navBarStyle == NavBarStyle.FLOATING && labelPosition == NavLabelPosition.BESIDE_ICON -> {
                        ExpandingFloatingNavigationBar(
                            windowInsets = WindowInsets(0),
                        ) {
                            visibleTabs.forEach { tab ->
                                val isSelected = tab == resolvedSelected
                                ExpandingFloatingNavigationBarItem(
                                    selected = isSelected,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon(),
                                            contentDescription = stringResource(tab.titleRes),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    },
                                    label = if (labelMode == NavLabelMode.NEVER) {
                                        null
                                    } else {
                                        {
                                            Text(
                                                text = stringResource(tab.titleRes),
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    },
                                    showLabel = labelMode != NavLabelMode.NEVER,
                                )
                            }
                        }
                    }
                    navBarStyle == NavBarStyle.FLOATING -> {
                        FloatingNavigationBar(
                            windowInsets = WindowInsets(0),
                            hasLabels = labelMode != NavLabelMode.NEVER,
                        ) {
                            visibleTabs.forEach { tab ->
                                val isSelected = tab == resolvedSelected
                                val showLabel = when (labelMode) {
                                    NavLabelMode.ALWAYS -> true
                                    NavLabelMode.SELECTED_ONLY -> isSelected
                                    NavLabelMode.NEVER -> false
                                }
                                FloatingNavigationBarItem(
                                    selected = isSelected,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon(),
                                            contentDescription = stringResource(tab.titleRes),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    },
                                    label = if (labelMode == NavLabelMode.NEVER) {
                                        null
                                    } else {
                                        {
                                            Text(
                                                text = stringResource(tab.titleRes),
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
                        }
                    }
                    labelPosition == NavLabelPosition.BESIDE_ICON -> {
                        NavigationBar(windowInsets = WindowInsets(0)) {
                            visibleTabs.forEach { tab ->
                                val isSelected = tab == resolvedSelected
                                ExpandingFloatingNavigationBarItem(
                                    selected = isSelected,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon(),
                                            contentDescription = stringResource(tab.titleRes),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    },
                                    label = if (labelMode == NavLabelMode.NEVER) {
                                        null
                                    } else {
                                        {
                                            Text(
                                                text = stringResource(tab.titleRes),
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    },
                                    showLabel = labelMode != NavLabelMode.NEVER,
                                    verticalPadding = 14.dp,
                                )
                            }
                        }
                    }
                    else -> {
                        NavigationBar(windowInsets = WindowInsets(0)) {
                            visibleTabs.forEach { tab ->
                                val isSelected = tab == resolvedSelected
                                NavigationBarItem(
                                    selected = isSelected,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon(),
                                            contentDescription = stringResource(tab.titleRes),
                                        )
                                    },
                                    label = if (labelMode == NavLabelMode.NEVER) {
                                        null
                                    } else {
                                        {
                                            Text(
                                                text = stringResource(tab.titleRes),
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    },
                                    alwaysShowLabel = labelMode == NavLabelMode.ALWAYS,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReorderableCollectionItemScope.NavbarTabEditorRow(
    tab: NavTabId,
    isVisible: Boolean,
    toggleEnabled: Boolean,
    isStartupTab: Boolean,
    onToggleVisible: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .padding(end = MaterialTheme.padding.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.DragHandle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 12.dp)
                    .draggableHandle(),
            )
            Box(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (isVisible) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = tab.icon(),
                    contentDescription = null,
                    tint = if (isVisible) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = MaterialTheme.padding.small),
            ) {
                Text(
                    text = stringResource(tab.titleRes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isVisible) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = when {
                    tab.lockedVisible -> stringResource(KMR.strings.pref_navbar_tab_required)
                    !isVisible -> stringResource(KMR.strings.pref_navbar_tab_disabled)
                    isStartupTab -> stringResource(KMR.strings.pref_navbar_tab_startup_badge)
                    !toggleEnabled -> stringResource(KMR.strings.pref_navbar_tab_min_required, NavTabPolicy.MIN_VISIBLE_TABS)
                    else -> null
                }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Switch(
                checked = isVisible,
                onCheckedChange = onToggleVisible,
                enabled = toggleEnabled,
            )
        }
    }
}
