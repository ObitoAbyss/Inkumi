package eu.kanade.domain.manga.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.domain.manga.model.PagePreview
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.tachiyomi.data.cache.PagePreviewCache
import eu.kanade.tachiyomi.source.PagePreviewInfo
import eu.kanade.tachiyomi.source.PagePreviewPage
import eu.kanade.tachiyomi.source.PagePreviewSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.online.HttpSource
import exh.log.xLogE
import exh.source.NHENTAI_SOURCE_ID
import exh.source.getMainSource
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.service.isChapterBlacklisted
import tachiyomi.domain.manga.model.Manga

@Inject
class GetPagePreviews(
    private val pagePreviewCache: PagePreviewCache,
    private val getChaptersByMangaId: GetChaptersByMangaId,
) {

    suspend fun await(manga: Manga, source: Source, page: Int): Result {
        // KMK --> Previews are a place the user browses, so a blacklisted chapter must not be
        // offered there either.
        // KMK <--
        val chapters = getChaptersByMangaId.await(manga.id)
            .filterNot { isChapterBlacklisted(it, manga.blacklistedChapters) }
            .sortedByDescending { it.sourceOrder }
        val chapterIds = chapters.map { it.id }

        val previewSource = source.getMainSource<PagePreviewSource>()
        if (previewSource != null) {
            return try {
                val pagePreviews = try {
                    pagePreviewCache.getPageListFromCache(manga, chapterIds, page)
                } catch (_: Exception) {
                    previewSource.getPagePreviewList(manga.toSManga(), chapters.map { it.toSChapter() }, page).also {
                        pagePreviewCache.putPageListToCache(manga, chapterIds, it)
                    }
                }
                Result.Success(
                    pagePreviews.pagePreviews.map {
                        PagePreview(it.index, it.imageUrl, previewSource.id)
                    },
                    pagePreviews.hasNextPage,
                    pagePreviews.pagePreviewPages,
                )
                // KMK -->
                // Throwable, not Exception: an Error from the source (TODO(), a class missing from the app) would crash
                // the app. Only its message is shown, so log its stack trace.
            } catch (e: Throwable) {
                if (e is Error) {
                    xLogE("Page previews failed in ${previewSource.name} (${previewSource.lang}, ${previewSource.id})", e)
                }
                // KMK <--
                Result.Error(e)
            }
        }

        if (!isNhentaiSource(source)) return Result.Unused
        val httpSource = source.getMainSource<HttpSource>() ?: return Result.Unused
        val firstChapter = chapters.minByOrNull { it.sourceOrder } ?: return Result.Unused

        return try {
            val pagePreviews = try {
                pagePreviewCache.getPageListFromCache(manga, chapterIds, page)
            } catch (_: Exception) {
                if (page > 1) {
                    PagePreviewPage(
                        page = page,
                        pagePreviews = emptyList(),
                        hasNextPage = false,
                        pagePreviewPages = 1,
                    )
                } else {
                    val pages = httpSource.getPageList(firstChapter.toSChapter())
                    val previews = pages.mapNotNull { p ->
                        val url = p.imageUrl?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        PagePreviewInfo(index = p.index + 1, imageUrl = url)
                    }
                    PagePreviewPage(
                        page = 1,
                        pagePreviews = previews,
                        hasNextPage = false,
                        pagePreviewPages = 1,
                    )
                }.also {
                    pagePreviewCache.putPageListToCache(manga, chapterIds, it)
                }
            }
            Result.Success(
                pagePreviews.pagePreviews.map {
                    PagePreview(it.index, it.imageUrl, source.id)
                },
                pagePreviews.hasNextPage,
                pagePreviews.pagePreviewPages,
            )
            // KMK -->
            // Throwable, not Exception: an Error from the source (TODO(), a class missing from the app) would crash
            // the app. Only its message is shown, so log its stack trace.
        } catch (e: Throwable) {
            if (e is Error) {
                xLogE("Page previews failed in ${source.name} (${source.lang}, ${source.id})", e)
            }
            // KMK <--
            Result.Error(e)
        }
    }

    sealed class Result {
        data object Unused : Result()
        data class Success(
            val pagePreviews: List<PagePreview>,
            val hasNextPage: Boolean,
            val pageCount: Int?,
        ) : Result()
        data class Error(val error: Throwable) : Result()
    }

    companion object {
        fun isNhentaiSource(source: Source): Boolean {
            return source.id == NHENTAI_SOURCE_ID ||
                source.getMainSource<HttpSource>()?.id == NHENTAI_SOURCE_ID ||
                source.name.equals("nhentai", ignoreCase = true)
        }

        fun supportsPagePreviews(source: Source): Boolean {
            return source.getMainSource<PagePreviewSource>() != null || isNhentaiSource(source)
        }
    }
}
