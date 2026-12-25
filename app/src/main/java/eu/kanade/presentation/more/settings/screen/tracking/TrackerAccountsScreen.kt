package eu.kanade.presentation.more.settings.screen.tracking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.account.TrackerAccount
import eu.kanade.tachiyomi.data.track.account.TrackerAccountStore
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.util.plus
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.UUID

// KMK -->
/**
 * Unified multi-account manager for any tracker in [TrackerManager].
 */
class TrackerAccountsScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val trackerManager = remember { Injekt.get<TrackerManager>() }
        val accountStore = remember { Injekt.get<TrackerAccountStore>() }
        var addingForTrackerId by remember { mutableStateOf<Long?>(null) }

        val supportedTrackers = remember(trackerManager) {
            trackerManager.trackers
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.pref_tracker_accounts),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
            floatingActionButton = {
                FloatingActionButton(onClick = { addingForTrackerId = supportedTrackers.firstOrNull()?.id }) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = stringResource(KMR.strings.action_add_tracker_account),
                    )
                }
            },
        ) { contentPadding ->
            val allAccounts = supportedTrackers.mapNotNull { tracker ->
                val list by accountStore.accountsFlow(tracker.id)
                    .collectAsState(initial = accountStore.accounts(tracker.id))
                if (list.isEmpty()) null else tracker to list
            }

            if (allAccounts.isEmpty()) {
                EmptyScreen(
                    stringRes = KMR.strings.tracker_accounts_empty,
                    modifier = Modifier.padding(contentPadding),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = contentPadding + PaddingValues(
                        horizontal = MaterialTheme.padding.medium,
                        vertical = MaterialTheme.padding.small,
                    ),
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    allAccounts.forEach { (tracker, accounts) ->
                        item(key = "header_${tracker.id}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = MaterialTheme.padding.small),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tracker.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                TextButton(onClick = { addingForTrackerId = tracker.id }) {
                                    Text(text = stringResource(KMR.strings.action_add_tracker_account))
                                }
                            }
                        }
                        items(accounts, key = { "${tracker.id}_${it.id}" }) { account ->
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = account.label.ifBlank { account.username },
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = buildString {
                                                append(account.username)
                                                if (account.isDefault) append(" • Default")
                                                if (account.isExpired) append(" • Expired")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (account.isExpired) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                    if (!account.isDefault) {
                                        IconButton(
                                            onClick = { accountStore.setDefaultAccount(tracker.id, account.id) },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = stringResource(KMR.strings.action_set_default_account),
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { accountStore.removeAccount(tracker.id, account.id) },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = stringResource(MR.strings.action_remove),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val targetTrackerId = addingForTrackerId
        if (targetTrackerId != null) {
            var label by remember { mutableStateOf("") }
            var username by remember { mutableStateOf("") }
            var selectedTrackerId by remember(targetTrackerId) { mutableStateOf(targetTrackerId) }

            AlertDialog(
                onDismissRequest = { addingForTrackerId = null },
                title = { Text(text = stringResource(KMR.strings.action_add_tracker_account)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = supportedTrackers.firstOrNull { it.id == selectedTrackerId }?.name.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = { Text(text = stringResource(KMR.strings.tracker_account_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text(text = stringResource(MR.strings.username)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { addingForTrackerId = null }) {
                        Text(text = stringResource(MR.strings.action_cancel))
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = username.isNotBlank(),
                        onClick = {
                            accountStore.upsertAccount(
                                trackerId = selectedTrackerId,
                                account = TrackerAccount(
                                    id = UUID.randomUUID().toString(),
                                    label = label.trim().ifBlank { username.trim() },
                                    username = username.trim(),
                                ),
                            )
                            addingForTrackerId = null
                        },
                    ) {
                        Text(text = stringResource(MR.strings.action_ok))
                    }
                },
            )
        }
    }
}
// KMK <--
