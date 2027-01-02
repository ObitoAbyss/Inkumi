package eu.kanade.presentation.more.settings.screen.appearance

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.ElevatedCard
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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

    val liveOrder = remember { orderedTabs.toMutableStateList() }
    var liveDisabled by remember { mutableStateOf(disabledTabs) }
    var liveOverflow by remember { mutableStateOf(overflowTabs) }
    var pendingDrop by remember { mutableStateOf(false) }
    var lastDividerSwapTab by remember { mutableStateOf<NavTabId?>(null) }
    var awaitingLayoutSync by remember { mutableStateOf<Pair<List<NavTabId>, Set<NavTabId>>?>(null) }

    val resetTabsAction: () -> Unit = {
        uiPreferences.resetNavTabsCustomization()
        pendingDrop = false
        lastDividerSwapTab = null
        awaitingLayoutSync = NavTabId.defaultOrder to emptySet()
        liveOrder.clear()
        liveOrder.addAll(NavTabId.defaultOrder)
        liveDisabled = emptySet()
        liveOverflow = emptySet()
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
            val movedTab = liveOrder.firstOrNull { it.storageKey == from.key }
                ?: return@rememberReorderableLazyListState
            val currentlyInOverflow = movedTab in liveOverflow
            val toKey = to.key as? String ?: return@rememberReorderableLazyListState

            if (toKey == NAVBAR_MORE_DIVIDER_KEY) {
                if (movedTab.lockedVisible || lastDividerSwapTab == movedTab) {
                    return@rememberReorderableLazyListState
                }
                if (currentlyInOverflow) {
                    liveOverflow = liveOverflow - movedTab
                    val currentIdx = liveOrder.indexOf(movedTab)
                    if (currentIdx != -1) {
                        liveOrder.removeAt(currentIdx)
                        val lastBarIdx = liveOrder.indexOfLast { it !in liveOverflow }
                        val insertAt = if (lastBarIdx == -1) liveOrder.size else lastBarIdx + 1
                        liveOrder.add(insertAt.coerceIn(0, liveOrder.size), movedTab)
                    }
                } else {
                    liveOverflow = liveOverflow + movedTab
                    val currentIdx = liveOrder.indexOf(movedTab)
                    if (currentIdx != -1) {
                        liveOrder.removeAt(currentIdx)
                        liveOrder.add(0, movedTab)
                    }
                }
                lastDividerSwapTab = movedTab
                pendingDrop = true
                return@rememberReorderableLazyListState
            }

            val targetTab = liveOrder.firstOrNull { it.storageKey == toKey }
                ?: return@rememberReorderableLazyListState
            if (movedTab == targetTab) return@rememberReorderableLazyListState
            lastDividerSwapTab = null
            val targetInOverflow = targetTab in liveOverflow
            if (targetInOverflow && movedTab.lockedVisible) return@rememberReorderableLazyListState
            if (!currentlyInOverflow && targetInOverflow) {
                liveOverflow = liveOverflow + movedTab
            } else if (currentlyInOverflow && !targetInOverflow) {
                liveOverflow = liveOverflow - movedTab
            }
            val fromIndex = liveOrder.indexOf(movedTab)
            val toIndex = liveOrder.indexOf(targetTab)
            if (fromIndex != -1 && toIndex != -1 && fromIndex != toIndex) {
                val moved = liveOrder.removeAt(fromIndex)
                liveOrder.add(toIndex, moved)
                pendingDrop = true
            }
        }

        LaunchedEffect(reorderableState.isAnyItemDragging) {
            if (!reorderableState.isAnyItemDragging) {
                lastDividerSwapTab = null
                if (pendingDrop) {
                    pendingDrop = false
                    val committedOrder = NavTabPolicy.normalizeOrder(liveOrder.toList())
                    val committedOverflow = liveOverflow.filterNotTo(mutableSetOf()) { it.lockedVisible }
                    awaitingLayoutSync = committedOrder to committedOverflow
                    uiPreferences.setNavTabLayout(committedOrder, committedOverflow)
                    val visibleNow = NavTabPolicy.barTabs(committedOrder, liveDisabled, committedOverflow)
                    if (startTab !in visibleNow) {
                        uiPreferences.navBarStartTab().set(NavTabPolicy.resolveStartTab(startTab, visibleNow))
                    }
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
            liveOrder.clear()
            liveOrder.addAll(orderedTabs)
            liveOverflow = overflowTabs
        }

        LaunchedEffect(disabledTabs, reorderableState.isAnyItemDragging) {
            if (!reorderableState.isAnyItemDragging) {
                liveDisabled = disabledTabs
            }
        }

        val liveOrderSnapshot = liveOrder.toList()
        val livePreviewTabs = remember(liveOrderSnapshot, liveDisabled, liveOverflow) {
            NavTabPolicy.barTabs(liveOrderSnapshot, liveDisabled, liveOverflow)
        }
        val barSectionTabs = remember(liveOrderSnapshot, liveOverflow) {
            NavTabPolicy.barSectionTabs(liveOrderSnapshot, liveOverflow)
        }
        val moreSectionTabs = remember(liveOrderSnapshot, liveOverflow) {
            NavTabPolicy.moreSectionTabs(liveOrderSnapshot, liveOverflow)
        }
        val onToggleTabVisible: (NavTabId, Boolean) -> Unit = { tab, nextVisible ->
            if (uiPreferences.setNavTabVisible(tab, nextVisible)) {
                liveDisabled = uiPreferences.getHiddenNavTabs()
                val visibleNow = NavTabPolicy.barTabs(liveOrder.toList(), liveDisabled, liveOverflow)
                if (!nextVisible && startTab !in visibleNow) {
                    uiPreferences.navBarStartTab().set(NavTabPolicy.resolveStartTab(startTab, visibleNow))
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = lazyListState,
            contentPadding = listPadding,
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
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
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = MaterialTheme.padding.extraSmall),
                )
            }

            items(
                items = barSectionTabs,
                key = { it.storageKey },
            ) { tab ->
                val isEnabled = tab.lockedVisible || tab !in liveDisabled
                val toggleEnabled = if (tab.lockedVisible) {
                    false
                } else {
                    NavTabPolicy.canSetVisible(tab, visible = !isEnabled, currentHidden = liveDisabled)
                }

                ReorderableItem(reorderableState, tab.storageKey) {
                    NavbarTabEditorRow(
                        modifier = Modifier.animateItem(),
                        tab = tab,
                        isVisible = isEnabled,
                        toggleEnabled = toggleEnabled,
                        isStartupTab = isEnabled && startTab == tab,
                        onToggleVisible = { nextVisible -> onToggleTabVisible(tab, nextVisible) },
                    )
                }
            }

            item(key = NAVBAR_MORE_DIVIDER_KEY) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = MaterialTheme.padding.small),
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = MaterialTheme.padding.extraSmall),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(KMR.strings.pref_navbar_section_more),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(KMR.strings.pref_navbar_section_more_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            items(
                items = moreSectionTabs,
                key = { it.storageKey },
            ) { tab ->
                val isEnabled = tab !in liveDisabled
                val toggleEnabled = NavTabPolicy.canSetVisible(tab, visible = !isEnabled, currentHidden = liveDisabled)

                ReorderableItem(reorderableState, tab.storageKey) {
                    NavbarTabEditorRow(
                        modifier = Modifier.animateItem(),
                        tab = tab,
                        isVisible = isEnabled,
                        toggleEnabled = toggleEnabled,
                        isStartupTab = false,
                        onToggleVisible = { nextVisible -> onToggleTabVisible(tab, nextVisible) },
                    )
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
            color = MaterialTheme.colorScheme.primary,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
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
    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = MaterialTheme.padding.extraSmall)
                .padding(end = MaterialTheme.padding.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.DragHandle,
                contentDescription = null,
                modifier = Modifier
                    .padding(horizontal = MaterialTheme.padding.small, vertical = MaterialTheme.padding.medium)
                    .draggableHandle(),
            )
            Icon(
                imageVector = tab.icon(),
                contentDescription = null,
                tint = if (isVisible) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(end = MaterialTheme.padding.small),
            )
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
