package com.nuvio.tv.livetv.news

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The stories on disk, so the page opens with today's news before the feeds answer and keeps
 * working with no network at all. It lives in the app's cache (Sports' pattern): Android's
 * "Clear cache" empties it and the system can reclaim the space; a refresh rebuilds it.
 */
internal class NewsCache(private val dir: File) {

    private val file: File get() = File(dir, "feed.json")

    /** The cache, or null when there is none (or it is from an older, unreadable format). */
    fun read(nowMs: Long): CachedNews? = runCatching {
        val f = file
        if (!f.isFile || f.length() == 0L) return null
        val root = JSONObject(f.readText())
        if (root.optInt("v", 0) != VERSION) return null
        // v2 stores live channels (stream URLs + topics) rather than YouTube videos.
        val updatedAt = root.optLong("updatedAt", 0L)
        val arr = root.optJSONArray("stories") ?: return null
        val stories = ArrayList<NewsStory>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("videoId").trim()
            val title = o.optString("title").trim()
            val channelId = o.optString("channelId").trim()
            if (id.isEmpty() || title.isEmpty() || channelId.isEmpty()) continue
            stories += NewsStory(
                videoId = id,
                title = title,
                channelId = channelId,
                channelName = o.optString("channelName").ifBlank { newsCountryOrNull(channelId)?.name ?: channelId.uppercase() },
                publishedMs = o.optLong("publishedMs", 0L),
                thumbnailUrl = o.optString("thumbnailUrl"),
                summary = o.optString("summary"),
                url = o.optString("url"),
                topics = o.optJSONArray("topics")?.let { a ->
                    (0 until a.length()).mapNotNull { i -> a.optString(i).takeIf { it.isNotBlank() } }.toSet()
                }.orEmpty()
            )
        }
        if (stories.isEmpty() || updatedAt <= 0L || updatedAt > nowMs + DAY_MS) return null
        CachedNews(updatedAt = updatedAt, stories = stories.sortedByDescending { it.publishedMs })
    }.getOrNull()

    /** Writes the cache atomically (a temporary file, then a rename), so a kill mid-write can't corrupt it. */
    fun write(updatedAt: Long, stories: List<NewsStory>) {
        runCatching {
            if (!dir.isDirectory && !dir.mkdirs()) return
            val arr = JSONArray()
            stories.forEach { s ->
                arr.put(
                    JSONObject()
                        .put("videoId", s.videoId)
                        .put("title", s.title)
                        .put("channelId", s.channelId)
                        .put("channelName", s.channelName)
                        .put("publishedMs", s.publishedMs)
                        .put("thumbnailUrl", s.thumbnailUrl)
                        .put("summary", s.summary)
                        .put("url", s.url)
                        .put("topics", JSONArray().also { a -> s.topics.forEach { a.put(it) } })
                )
            }
            val root = JSONObject().put("v", VERSION).put("updatedAt", updatedAt).put("stories", arr)
            val tmp = File(dir, "feed.json.tmp")
            tmp.writeText(root.toString())
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString())
                tmp.delete()
            }
        }
    }

    internal class CachedNews(val updatedAt: Long, val stories: List<NewsStory>)

    private companion object {
        /** 2: live channels from IPTV playlists (stream URLs + topics), not YouTube videos. */
        const val VERSION = 2
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
