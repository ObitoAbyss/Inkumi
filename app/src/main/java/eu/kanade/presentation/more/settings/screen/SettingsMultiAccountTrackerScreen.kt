package eu.kanade.presentation.more.settings.screen

import android.content.Context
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.track.MultiAccountTracker
import eu.kanade.tachiyomi.data.track.TrackerAccountSummary
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.bangumi.BangumiApi
import eu.kanade.tachiyomi.data.track.comick.ComicKApi
import eu.kanade.tachiyomi.data.track.hikka.HikkaApi
import eu.kanade.tachiyomi.data.track.mangabaka.MangaBakaApi
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListApi
import eu.kanade.tachiyomi.data.track.shikimori.ShikimoriApi
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
data class SettingsMultiAccountTrackerScreen(val trackerId: Long) : Screen() {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val trackerManager = remember { Injekt.get<TrackerManager>() }
        val trackPreferences = remember { Injekt.get<TrackPreferences>() }
        val tracker = remember(trackerId) { trackerManager.get(trackerId) as? MultiAccountTracker }

        if (tracker == null) {
            navigator.pop()
            return
        }

        val accounts by tracker.accountSummariesFlow.collectAsState(initial = tracker.getAccountSummaries())
        var pendingRemove by remember { mutableStateOf<TrackerAccountSummary?>(null) }
        var showCredentialsDialog by remember { mutableStateOf(false) }

        val isCredentialsTracker = tracker.id == trackerManager.kitsu.id || tracker.id == trackerManager.mangaUpdates.id

        val launchAuth: () -> Unit = {
            if (isCredentialsTracker) {
                showCredentialsDialog = true
            } else {
                openOAuthBrowser(context, trackerManager, trackPreferences, tracker)
            }
        }

        if (showCredentialsDialog) {
            CredentialsLoginDialog(
                trackerName = tracker.name,
                usernameLabel = if (tracker.id == TrackerManager.KITSU) {
                    stringResource(MR.strings.email)
                } else {
                    stringResource(MR.strings.username)
                },
                onDismiss = { showCredentialsDialog = false },
                onSubmit = { username, password ->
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
                        }
                    }
                },
            )
        }

        pendingRemove?.let { account ->
            AlertDialog(
                onDismissRequest = { pendingRemove = null },
                title = { Text(text = "${tracker.name} (${account.displayName})") },
                text = { Text(text = "Log out of ${account.displayName}? Saved track rows for this account will be removed.") },
                dismissButton = {
                    TextButton(onClick = { pendingRemove = null }) {
                        Text(text = stringResource(MR.strings.action_cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            tracker.logoutAccount(account.id)
                            pendingRemove = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(text = stringResource(MR.strings.logout))
                    }
                },
            )
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = "${tracker.name} accounts",
                    navigateUp = navigator::pop,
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
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        items(accounts, key = { it.id }) { account ->
                            TrackerAccountCard(
                                account = account,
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
}

private fun openOAuthBrowser(
    context: Context,
    trackerManager: TrackerManager,
    trackPreferences: TrackPreferences,
    tracker: MultiAccountTracker,
) {
    val authUri = when (tracker.id) {
        trackerManager.myAnimeList.id -> MyAnimeListApi.authUrl(trackPreferences, trackerManager.myAnimeList)
        trackerManager.shikimori.id -> ShikimoriApi.authUrl()
        trackerManager.bangumi.id -> BangumiApi.authUrl()
        trackerManager.hikka.id -> HikkaApi.authUrl()
        trackerManager.mangaBaka.id -> MangaBakaApi.authUrl()
        trackerManager.comicK.id -> ComicKApi.authUrl()
        else -> null
    } ?: return
    context.openInBrowser(authUri, forceDefaultBrowser = true)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackerAccountCard(
    account: TrackerAccountSummary,
    onSetDefault: () -> Unit,
    onRelogin: () -> Unit,
    onRemove: () -> Unit,
) {
    val border = if (account.isDefault) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Card(
        onClick = onSetDefault,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = border,
        colors = CardDefaults.cardColors(
            containerColor = if (account.isExpired) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = account.displayName.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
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

                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(MR.strings.logout),
                        tint = MaterialTheme.colorScheme.error,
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
    onDismiss: () -> Unit,
    onSubmit: (String, String) -> Unit,
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }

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
                onClick = {
                    submitting = true
                    onSubmit(username, password)
                },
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
// KMK <--
