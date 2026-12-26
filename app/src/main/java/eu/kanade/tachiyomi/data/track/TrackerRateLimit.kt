package eu.kanade.tachiyomi.data.track

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.random.Random

// INKUMI -->
class TrackerRateLimitedException(
    val trackerId: Long,
    val trackerName: String,
    val retryAfterSeconds: Long,
) : IOException(
    if (retryAfterSeconds > 0L) {
        "$trackerName rate limited — try again in ${retryAfterSeconds}s"
    } else {
        "$trackerName rate limited — try again shortly"
    },
)

/**
 * Shared in-memory cooldown state across all tracker sessions and ViewModels.
 * Prevents repeated 429 bursts from hammering APIs or spamming users on sheet reopen.
 */
object TrackerRateLimitState {
    const val DEFAULT_MANGA_REFRESH_COOLDOWN_MS = 60_000L
    private const val MAX_COOLDOWN_MS = 5 * 60_000L

    private val _cooldownsFlow = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val cooldownsFlow: StateFlow<Map<Long, Long>> = _cooldownsFlow.asStateFlow()

    private val lastMangaRefreshMs = ConcurrentHashMap<Long, Long>()

    fun cooldownUntilMs(trackerId: Long): Long = _cooldownsFlow.value[trackerId] ?: 0L

    fun remainingCooldownSeconds(
        trackerId: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        val remainingMs = cooldownUntilMs(trackerId) - nowMs
        return if (remainingMs <= 0L) 0L else ((remainingMs + 999L) / 1000L)
    }

    fun recordCooldown(
        trackerId: Long,
        retryAfterMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val clamped = retryAfterMs.coerceIn(1_000L, MAX_COOLDOWN_MS)
        val until = nowMs + clamped
        _cooldownsFlow.update { current ->
            val pruned = current.filterValues { it > nowMs }
            val existing = pruned[trackerId] ?: 0L
            pruned + (trackerId to maxOf(existing, until))
        }
    }

    fun clearExpired(nowMs: Long = System.currentTimeMillis()) {
        _cooldownsFlow.update { current ->
            if (current.values.all { it > nowMs }) current else current.filterValues { it > nowMs }
        }
    }

    fun shouldAutoRefresh(
        mangaId: Long,
        cooldownMs: Long = DEFAULT_MANGA_REFRESH_COOLDOWN_MS,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val last = lastMangaRefreshMs[mangaId] ?: return true
        return nowMs - last >= cooldownMs
    }

    fun markRefreshed(mangaId: Long, nowMs: Long = System.currentTimeMillis()) {
        lastMangaRefreshMs[mangaId] = nowMs
    }
}

/**
 * Shared per-service OkHttp interceptor handling HTTP 429 with Retry-After parsing,
 * bounded exponential backoff + jitter for idempotent requests, and fail-fast cooldowns.
 */
class TrackerRateLimitInterceptor(
    private val trackerId: Long,
    private val trackerName: String,
    private val maxRetries: Int = 2,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val remaining = TrackerRateLimitState.remainingCooldownSeconds(trackerId)
        if (remaining > 0L) {
            throw TrackerRateLimitedException(trackerId, trackerName, remaining)
        }

        val isIdempotent = request.method.equals("GET", ignoreCase = true) ||
            request.method.equals("HEAD", ignoreCase = true)

        var attempt = 0
        while (true) {
            val response = chain.proceed(request)
            if (response.code != 429) {
                return response
            }

            val retryAfterMs = parseRetryAfterMs(response.header("Retry-After"))
                ?: (BASE_BACKOFF_MS * (1L shl attempt) + Random.nextLong(100L, 400L))
            response.close()

            if (!isIdempotent || attempt >= maxRetries || retryAfterMs > MAX_INLINE_SLEEP_MS) {
                TrackerRateLimitState.recordCooldown(trackerId, retryAfterMs)
                val waitSeconds = ((retryAfterMs + 999L) / 1000L).coerceAtLeast(1L)
                throw TrackerRateLimitedException(trackerId, trackerName, waitSeconds)
            }

            val sleepMs = min(retryAfterMs, MAX_INLINE_SLEEP_MS)
            try {
                Thread.sleep(sleepMs)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("$trackerName request interrupted while waiting for rate limit", e)
            }
            attempt++
        }
    }

    private fun parseRetryAfterMs(header: String?): Long? {
        val raw = header?.trim().orEmpty()
        if (raw.isEmpty()) return null
        raw.toLongOrNull()?.let { seconds ->
            return (seconds * 1000L).coerceAtLeast(1_000L)
        }
        return runCatching {
            val date = ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME)
            (date.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(1_000L)
        }.getOrNull()
    }

    companion object {
        private const val BASE_BACKOFF_MS = 1_000L
        private const val MAX_INLINE_SLEEP_MS = 8_000L
    }
}
// INKUMI <--
