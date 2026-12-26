package eu.kanade.domain.track.interactor

import android.app.Application
import eu.kanade.domain.track.model.toDbTrack
import eu.kanade.domain.track.model.toDomainTrack
import eu.kanade.tachiyomi.data.track.EnhancedTracker
import eu.kanade.tachiyomi.data.track.TrackStatus
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.domain.category.interactor.SyncCategoriesWithTrackStatus
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.domain.track.interactor.InsertTrack
import tachiyomi.domain.track.model.Track
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class RefreshTracks(
    private val getTracks: GetTracks,
    private val trackerManager: TrackerManager,
    private val insertTrack: InsertTrack,
    private val syncChapterProgressWithTrack: SyncChapterProgressWithTrack,
    // KMK -->
    private val syncCategoriesWithTrackStatus: SyncCategoriesWithTrackStatus = Injekt.get(),
    // KMK <--
) {

    // KMK -->
    data class RefreshFailure(
        val tracker: Tracker?,
        val accountId: String,
        val error: Throwable,
    )

    private suspend fun syncCategories(previous: Track, updated: Track) {
        if (previous.status == updated.status) return
        val status = TrackStatus.parseTrackerStatus(trackerManager, updated.trackerId, updated.status)
        syncCategoriesWithTrackStatus.await(updated.mangaId, status?.int)
    }
    // KMK <--

    /**
     * Fetches updated tracking data from all logged in trackers.
     * Also sync chapter progress with the [EnhancedTracker] or all trackers based on [enhancedTrackersOnly].
     *
     * @return Failed updates.
     */
    suspend fun await(
        mangaId: Long,
        // KMK -->
        enhancedTrackersOnly: Boolean = true,
        // KMK <--
    ): List<Pair<Tracker?, Throwable>> {
        return awaitDetailed(mangaId, enhancedTrackersOnly).map { it.tracker to it.error }
    }

    // KMK --> Preserves accountId on each failure so multi-account trackers badge only the failed account.
    suspend fun awaitDetailed(
        mangaId: Long,
        enhancedTrackersOnly: Boolean = true,
    ): List<RefreshFailure> {
        trackerManager.aniList.adoptLegacyTracksIfNeeded()
        return supervisorScope {
            return@supervisorScope getTracks.await(mangaId)
                .map { it to trackerManager.get(it.trackerId) }
                .filter { (track, service) -> service?.isAccountLoggedIn(track.accountId) == true }
                .map { (track, service) ->
                    async {
                        return@async try {
                            val updatedTrack = service!!.refresh(track.toDbTrack()).toDomainTrack()
                                ?: return@async RefreshFailure(
                                    service,
                                    track.accountId,
                                    IllegalStateException("Failed to convert track data"),
                                )
                            insertTrack.await(updatedTrack)
                            syncCategories(track, updatedTrack)
                            if (!enhancedTrackersOnly) {
                                syncChapterProgressWithTrack.sync(mangaId, updatedTrack, service)
                            } else {
                                syncChapterProgressWithTrack.await(mangaId, updatedTrack, service)
                            }
                                ?.let {
                                    val context = Injekt.get<Application>()
                                    withUIContext {
                                        context.toast(context.stringResource(KMR.strings.sync_progress_from_trackers_up_to_chapter, it))
                                    }
                                }
                            null
                        } catch (e: Throwable) {
                            RefreshFailure(service, track.accountId, e)
                        }
                    }
                }
                .awaitAll()
                .filterNotNull()
        }
    }
    // KMK <--
}
