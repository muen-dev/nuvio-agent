package com.nuvio.tv.livetv.news

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The News page's data: fetches every curated YouTube feed in parallel, keeps the result on disk
 * and in memory, and refreshes at most every fifteen minutes.
 *
 * Offline, the cached stories stay on the page: a failed channel keeps the stories the page
 * already had for it, so the page only ever gets thinner when there was nothing cached at all.
 */
@Singleton
class NewsRepository @Inject constructor(
    @ApplicationContext context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = NewsCache(File(context.cacheDir, "news"))
    private val _state = MutableStateFlow(NewsState())
    val state: StateFlow<NewsState> = _state.asStateFlow()

    private val refreshing = AtomicBoolean(false)
    private val lastAttempt = AtomicLong(0L)
    @Volatile private var started = false

    /** Reads the cache once, then refreshes if it is old. Called when the page first opens. */
    fun start() {
        synchronized(this) {
            if (started) return
            started = true
        }
        scope.launch {
            hydrate()
            refreshIfStale()
        }
    }

    private suspend fun hydrate() {
        val cached = cache.read(System.currentTimeMillis()) ?: return
        _state.update { s ->
            if (s.stories.isEmpty()) {
                s.copy(stories = cached.stories, updatedAt = cached.updatedAt)
            } else s
        }
    }

    /** Auto-refresh: only when the stories are older than fifteen minutes (and not retrying sooner). */
    fun refreshIfStale() {
        val now = System.currentTimeMillis()
        val s = _state.value
        if (s.stories.isNotEmpty() && now - s.updatedAt < REFRESH_MS) return
        if (now - lastAttempt.get() < RETRY_MS) return
        refresh()
    }

    /** The Refresh tile: fetch now, whatever the age (a person asked for it). */
    fun refresh() {
        if (!refreshing.compareAndSet(false, true)) return
        lastAttempt.set(System.currentTimeMillis())
        val wasEmpty = _state.value.stories.isEmpty()
        _state.update { it.copy(loading = it.stories.isEmpty(), refreshing = true, error = null) }
        scope.launch {
            try {
                finish(fetchAll())
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                finish(Fetch(emptyList(), NEWS_PLAYLISTS.map { it.id }.toSet(), 0))
            } finally {
                // finish() clears it too; this covers the cancelled path.
                refreshing.set(false)
                if (wasEmpty && _state.value.loading) _state.update { it.copy(loading = false) }
            }
        }
    }

    private suspend fun fetchAll(): Fetch = supervisorScope {
        val jobs = NEWS_PLAYLISTS.map { playlist ->
            playlist.id to async(Dispatchers.IO) {
                try {
                    Result.success(NewsFeed.fetch(playlist.id, playlist.url))
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
        }
        val stories = ArrayList<NewsStory>(1024)
        val failed = HashSet<String>()
        var ok = 0
        jobs.forEach { (id, job) ->
            val result = job.await()
            val list = result.getOrNull()
            if (list == null) {
                failed += id
            } else {
                ok++
                stories += list
            }
        }
        Fetch(stories, failed, ok)
    }

    private suspend fun finish(fetch: Fetch) {
        val previous = _state.value
        val now = System.currentTimeMillis()
        if (fetch.ok == 0) {
            // Nothing answered: keep exactly the cache, and say so. The age line keeps counting
            // from the last successful refresh.
            _state.update {
                it.copy(
                    loading = false,
                    refreshing = false,
                    error = if (it.stories.isEmpty()) OFFLINE_EMPTY else OFFLINE_CACHED
                )
            }
            return
        }
        val merged = LinkedHashMap<String, NewsStory>(fetch.stories.size + 64)
        fetch.stories.forEach { merged[it.videoId] = it }
        // A channel that didn't answer keeps the stories the page already had for it.
        // A playlist that didn't answer keeps the channels the page already had from it.
        previous.stories.forEach { s ->
            val fromFailed = fetch.failedIds.any { id ->
                when (id) {
                    "business" -> s.inTopic(NewsTopic.GLOBAL_BUSINESS)
                    "science" -> s.inTopic(NewsTopic.TECH)
                    "sports", "entertainment" -> s.inTopic(NewsTopic.SPORTS_ENT)
                    "us" -> s.inTopic(NewsTopic.LOCAL)
                    else -> s.inTopic(NewsTopic.GLOBAL_BUSINESS) || s.inTopic(NewsTopic.NATIONAL)
                }
            }
            if (fromFailed) merged.putIfAbsent(s.videoId, s)
        }
        val stories = merged.values.sortedByDescending { it.publishedMs }
        cache.write(now, stories)
        val trouble = fetch.failedIds.size
        _state.update {
            it.copy(
                stories = stories,
                updatedAt = now,
                loading = false,
                refreshing = false,
                error = if (trouble == 0) null else if (trouble == 1) {
                    "1 playlist didn't answer"
                } else {
                    "$trouble playlists didn't answer"
                }
            )
        }
    }

    private class Fetch(val stories: List<NewsStory>, val failedIds: Set<String>, val ok: Int)

    private companion object {
        /** Feeds are refreshed at most this often on their own. */
        const val REFRESH_MS = 15 * 60 * 1000L

        /** After a failed round, wait a minute before trying again (an auto tick may ask). */
        const val RETRY_MS = 60 * 1000L

        const val OFFLINE_EMPTY = "Offline: YouTube couldn't be reached. Check the connection, then Refresh."
        const val OFFLINE_CACHED = "Offline: showing the last stories it fetched."
    }
}
