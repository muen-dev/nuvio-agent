package com.nuvio.tv.livetv.news

/**
 * The News page: newsrooms' newest stories (see NewsStories) above free, public live channels from
 * the iptv-org playlists (https://github.com/iptv-org/iptv). No API key, no sign-in.
 *
 * A live channel plays in the app's own player from [url]; a story ([isVideo]) plays in the app
 * after the existing YouTube resolver extracts its [videoId] (external YouTube is the fallback).
 */
data class NewsStory(
    /** Stable key for the channel (its tvg-id, or the stream URL when the playlist had none). */
    val videoId: String,
    /** The channel's name ("Al Jazeera English"). */
    val title: String,
    /** The country code the channel broadcasts from ("qa"): the row's identity for failures. */
    val channelId: String,
    /** The country's name ("Qatar"), shown under the hero. */
    val channelName: String,
    /** When this fetch produced the story (keeps the list stable between refreshes). */
    val publishedMs: Long,
    /** The channel's logo. */
    val thumbnailUrl: String,
    /** "Qatar · News · 1080p". */
    val summary: String,
    /** The channel's HLS stream. */
    val url: String,
    /** The topics this channel belongs to (see NewsTopic). */
    val topics: Set<String> = emptySet(),
    /** A newsroom's story with a photo, not a live channel. */
    val isVideo: Boolean = false
) {
    val isLive: Boolean get() = !isVideo

    internal fun inTopic(topic: NewsTopic): Boolean = topic.id in topics
}

/** What the page draws: the stories in the cache and how the last refresh went. */
data class NewsState(
    val stories: List<NewsStory> = emptyList(),
    /** When the stories were last fetched (0: nothing yet). */
    val updatedAt: Long = 0L,
    /** The first load is still running (no stories to draw yet). */
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    /** The last refresh's trouble, if any ("Offline…", "The playlists didn't answer"). */
    val error: String? = null
) {
    val channelCount: Int get() = stories.count { it.isLive }
}

/** One horizontal row of the page: a topic's stories. */
internal class NewsRow(
    /** The row's identity (its topic id): its cards' focus requesters. */
    val key: String,
    val title: String,
    val stories: List<NewsStory>,
    /** "24 channels" on the right of the heading. */
    val note: String
)
