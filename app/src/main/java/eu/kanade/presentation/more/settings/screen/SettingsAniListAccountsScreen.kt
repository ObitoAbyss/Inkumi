package eu.kanade.presentation.more.settings.screen

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import coil3.compose.AsyncImage
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.AniListAccount
import eu.kanade.tachiyomi.data.track.anilist.AnilistApi
import eu.kanade.tachiyomi.data.track.core.TrackerId
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import mihon.core.navigation.util.LocalBackStack
import mihon.core.viewmodel.StateViewModel
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.domain.track.repository.TrackRepository
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

// INKUMI -->
@Serializable
data object AniListAccountsRoute : NavKey

@Composable
fun AniListAccountsScreen() {
    AniListAccountsScreenContent()
}

data class AniListAccountsScreenState(
    val accounts: List<AniListAccount> = emptyList(),
    val isLoading: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AniListAccountsScreenContent() {
    val backStack = LocalBackStack.current
    val context = LocalContext.current
    val screenModel = metroViewModel<AniListAccountsViewModel>()
    val state by screenModel.state.collectAsState()

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(KMR.strings.anilist_accounts),
                navigateUp = backStack::removeLastOrNull,
                actions = {
                    IconButton(
                        onClick = {
                            context.openInBrowser(
                                AnilistApi.authUrl().toString().toUri(),
                                forceDefaultBrowser = true,
                            )
                        },
                    ) {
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
            when {
                state.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                state.accounts.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(text = stringResource(KMR.strings.no_accounts_found))
                        Button(
                            onClick = {
                                context.openInBrowser(
                                    AnilistApi.authUrl().toString().toUri(),
                                    forceDefaultBrowser = true,
                                )
                            },
                        ) {
                            Text(text = stringResource(MR.strings.login))
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        item {
                            Text(
                                text = stringResource(KMR.strings.anilist_accounts_info),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }
                        items(state.accounts, key = { it.id }) { account ->
                            AniListAccountItem(
                                account = account,
                                onRemove = { screenModel.removeAccount(account.id, context) },
                                onSetDefault = { screenModel.setDefaultAccount(account.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        screenModel.refreshProfiles()
    }
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class AniListAccountsViewModel(
    private val trackerManager: TrackerManager,
    private val trackPreferences: TrackPreferences,
    private val trackRepository: TrackRepository,
) : StateViewModel<AniListAccountsScreenState>(AniListAccountsScreenState()) {

    private val aniList = trackerManager.aniList

    init {
        viewModelScope.launch {
            aniList.accountsFlow.collect { accounts ->
                mutableState.update { it.copy(accounts = accounts, isLoading = false) }
            }
        }
        mutableState.update { it.copy(accounts = aniList.getAccounts(), isLoading = false) }
    }

    fun refreshProfiles() {
        viewModelScope.launchIO {
            aniList.adoptLegacyTracksIfNeeded()
            aniList.getAccounts()
                .filter { it.username == it.id }
                .forEach { aniList.refreshAccountProfile(it.id) }
        }
    }

    fun setDefaultAccount(accountId: String) {
        aniList.setDefaultAccount(accountId)
    }

    fun removeAccount(accountId: String, context: Context) {
        viewModelScope.launchIO {
            aniList.logoutAccount(accountId)
            if (trackPreferences.deleteTrackRecordsOnLogout().get()) {
                try {
                    trackRepository.deleteAllByTrackerIdAndAccountId(TrackerId.ANILIST, accountId)
                } catch (e: Exception) {
                    withUIContext { context.toast(e.message.toString()) }
                }
            }
            withUIContext { context.toast(MR.strings.logout_success) }
        }
    }
}

@Composable
private fun AniListAccountItem(
    account: AniListAccount,
    onRemove: () -> Unit,
    onSetDefault: () -> Unit,
) {
    Card(
        onClick = onSetDefault,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = account.avatarUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = account.displayName,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "ID: ${account.id} · ${account.scoreType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (account.isDefault) {
                    Text(
                        text = stringResource(KMR.strings.anilist_default_account),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(MR.strings.action_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
// INKUMI <--
