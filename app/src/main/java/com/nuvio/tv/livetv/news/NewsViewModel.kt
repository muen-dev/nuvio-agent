package com.nuvio.tv.livetv.news

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.streams.YouTubeStreamResolver
import com.nuvio.tv.domain.model.Stream
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The News page's view model: the repository's stories, a clock for the "N min ago" labels, and
 * the auto-refresh check that runs while the page is on screen.
 */
@HiltViewModel
class NewsViewModel @Inject constructor(
    private val repo: NewsRepository,
    private val youTubeStreamResolver: YouTubeStreamResolver,
) : ViewModel() {

    val state: StateFlow<NewsState> = repo.state
    val zip: StateFlow<String> = repo.zip
    val hiddenRows: StateFlow<Set<String>> = repo.hiddenRows

    private val _now = MutableStateFlow(System.currentTimeMillis())

    /** The page's clock, so "12 min ago" and "Updated 12 min ago" move on their own. */
    val now: StateFlow<Long> = _now

    init {
        repo.start()
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                _now.value = System.currentTimeMillis()
                // Most of the time this does nothing: the repository only fetches when the
                // stories are older than fifteen minutes.
                repo.refreshIfStale()
            }
        }
    }

    fun setZip(zip: String) = repo.setZip(zip)
    fun setRowHidden(id: String, hidden: Boolean) = repo.setRowHidden(id, hidden)

    /** The Refresh tile. */
    fun refresh() = repo.refresh()

    /**
     * Resolves a newsroom YouTube story to a playable URL using the same in-app extractor that
     * plays trailer and Stremio YouTube streams. Null means this build cannot resolve it (or
     * extraction failed), so the caller can fall back to opening YouTube.
     */
    suspend fun resolveVideoUrl(story: NewsStory): String? {
        if (!story.isVideo) return null
        val stream = Stream(
            name = story.channelName,
            title = story.title,
            description = null,
            url = null,
            ytId = story.videoId,
            infoHash = null,
            fileIdx = null,
            externalUrl = null,
            behaviorHints = null,
            addonName = "News",
            addonLogo = null,
        )
        return youTubeStreamResolver.resolve(stream)?.url?.takeIf { it.isNotBlank() }
    }
}
