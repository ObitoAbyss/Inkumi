package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.navigation3.runtime.NavKey
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.PreferenceItemPosition
import eu.kanade.presentation.more.settings.toCardShape
import eu.kanade.tachiyomi.data.track.MultiAccountTracker
import eu.kanade.tachiyomi.data.track.TrackerAccountSummary
import eu.kanade.tachiyomi.data.track.core.TrackerLoginMode
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import mihon.app.di.globalAppGraph
import mihon.core.navigation.util.LocalBackStack
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

// INKUMI -->
@Serializable
data class MultiAccountTrackerRoute(val trackerId: Long) : NavKey

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiAccountTrackerScreen(trackerId: Long) {
    val backStack = LocalBackStack.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trackerManager = remember { globalAppGraph.trackerManager }
    val tracker = remember(trackerId) { trackerManager.get(trackerId) as? MultiAccountTracker }

    if (tracker == null) {
        backStack.removeLastOrNull()
        return
    }

    val accounts by tracker.accountSummariesFlow.collectAsState(initial = tracker.getAccountSummaries())
    var pendingRemove by remember { mutableStateOf<TrackerAccountSummary?>(null) }
    var showCredentialsDialog by remember { mutableStateOf(false) }
    var submittingCredentials by remember { mutableStateOf(false) }

    val launchAuth: () -> Unit = {
        when (tracker.getLoginMode()) {
            TrackerLoginMode.CREDENTIALS -> showCredentialsDialog = true
            TrackerLoginMode.OAUTH -> {
                tracker.getAuthUrl()?.toUri()?.let { authUri ->
                    context.openInBrowser(authUri, forceDefaultBrowser = true)
                }
            }
            TrackerLoginMode.WEBVIEW_COOKIE -> {
                tracker.createCookieLoginIntent(context)?.let { intent ->
                    context.startActivity(intent)
                }
            }
            TrackerLoginMode.ENHANCED_NOOP -> Unit
        }
    }

    if (showCredentialsDialog) {
        CredentialsLoginDialog(
            trackerName = tracker.name,
            usernameLabel = stringResource(tracker.getUsernameLabel()),
            submitting = submittingCredentials,
            onDismiss = { showCredentialsDialog = false },
            onSubmit = { username, password ->
                if (submittingCredentials) return@CredentialsLoginDialog
                submittingCredentials = true
                scope.launch {
                    try {
                        withIOContext {
                            tracker.login(username.trim(), password)
                        }
                        withUIContext {
                            showCredentialsDialog = false
                            context.toast(MR.strings.login_success)
                        }
                    } catch (e: Throwable) {
                        withUIContext {
                            context.toast(e.message ?: "Login failed")
                        }
                    } finally {
                        withUIContext {
                            submittingCredentials = false
                        }
                    }
                }
            },
        )
    }

    pendingRemove?.let { account ->
        val deleteByDefault = remember(account) {
            globalAppGraph.trackPreferences.deleteTrackRecordsOnLogout().get()
        }
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = { Text(text = "${tracker.name} (${account.displayName})") },
            text = {
                Text(
                    text = stringResource(KMR.strings.tracker_account_logout_message, account.displayName),
                )
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { pendingRemove = null }) {
                        Text(text = stringResource(MR.strings.action_cancel))
                    }
                    if (deleteByDefault) {
                        TextButton(
                            onClick = {
                                tracker.logoutAccount(account.id, deleteTracks = false)
                                pendingRemove = null
                            },
                        ) {
                            Text(text = stringResource(KMR.strings.tracker_account_logout_keep_rows))
                        }
                    } else {
                        TextButton(
                            onClick = {
                                tracker.logoutAccount(account.id, deleteTracks = true)
                                pendingRemove = null
                            },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Text(text = stringResource(KMR.strings.tracker_account_logout_delete_rows))
                        }
                    }
                }
            },
            confirmButton = {
                if (deleteByDefault) {
                    Button(
                        onClick = {
                            tracker.logoutAccount(account.id, deleteTracks = true)
                            pendingRemove = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(text = stringResource(KMR.strings.tracker_account_logout_delete_rows))
                    }
                } else {
                    Button(
                        onClick = {
                            tracker.logoutAccount(account.id, deleteTracks = false)
                            pendingRemove = null
                        },
                    ) {
                        Text(text = stringResource(KMR.strings.tracker_account_logout_keep_rows))
                    }
                }
            },
        )
    }

    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                title = "${tracker.name} accounts",
                navigateUp = { backStack.removeLastOrNull() },
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = launchAuth) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(MR.strings.action_add),
                        )
                    }
                },
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            if (accounts.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(text = stringResource(KMR.strings.no_accounts_found))
                    Button(onClick = launchAuth) {
                        Text(text = stringResource(MR.strings.login))
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    itemsIndexed(accounts, key = { _, it -> it.id }) { index, account ->
                        val position = when {
                            accounts.size == 1 -> PreferenceItemPosition.Single
                            index == 0 -> PreferenceItemPosition.First
                            index == accounts.lastIndex -> PreferenceItemPosition.Last
                            else -> PreferenceItemPosition.Middle
                        }
                        TrackerAccountCard(
                            account = account,
                            position = position,
                            onSetDefault = {
                                if (!account.isDefault) {
                                    tracker.setDefaultAccount(account.id)
                                    context.toast("${account.displayName} set as default")
                                }
                            },
                            onRelogin = launchAuth,
                            onRemove = { pendingRemove = account },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackerAccountCard(
    account: TrackerAccountSummary,
    position: PreferenceItemPosition,
    onSetDefault: () -> Unit,
    onRelogin: () -> Unit,
    onRemove: () -> Unit,
) {
    val border = when {
        account.isExpired -> BorderStroke(1.dp, MaterialTheme.colorScheme.error)
        account.isDefault -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        else -> null
    }

    Card(
        onClick = onSetDefault,
        modifier = Modifier.fillMaxWidth(),
        shape = position.toCardShape(),
        border = border,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (account.isExpired) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = account.displayName.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (account.isExpired) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = account.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (account.isDefault) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ) {
                                Text(
                                    text = stringResource(KMR.strings.anilist_default_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (account.isExpired) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ) {
                                Text(
                                    text = stringResource(KMR.strings.anilist_account_expired),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = if (account.isDefault) "ID: ${account.id}" else "ID: ${account.id} · Tap to set as default",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FilledTonalIconButton(
                    onClick = onRemove,
                    shape = RoundedCornerShape(14.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(MR.strings.logout),
                    )
                }
            }

            if (account.isExpired) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(KMR.strings.anilist_account_expired_message),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    Button(
                        onClick = onRelogin,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(KMR.strings.anilist_relogin),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CredentialsLoginDialog(
    trackerName: String,
    usernameLabel: String,
    submitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, String) -> Unit,
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text(text = trackerName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(usernameLabel) },
                    singleLine = true,
                    enabled = !submitting,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(MR.strings.password)) },
                    singleLine = true,
                    enabled = !submitting,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !submitting, onClick = onDismiss) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        confirmButton = {
            Button(
                enabled = !submitting && username.isNotBlank() && password.isNotBlank(),
                onClick = { onSubmit(username, password) },
            ) {
                if (submitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(text = stringResource(MR.strings.login))
                }
            }
        },
    )
}
// INKUMI <--
