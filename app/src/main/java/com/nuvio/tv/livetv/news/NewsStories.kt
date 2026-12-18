package com.nuvio.tv.livetv.news

import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime

/** A newsroom whose stories fill Top stories. [id] is its YouTube channel. */
internal class NewsPublisher(val id: String, val name: String)

internal val NEWS_PUBLISHERS: List<NewsPublisher> = listOf(
    NewsPublisher("UCBi2mrWuNuyYy4gbM6fU18Q", "ABC News"),
    NewsPublisher("UC16niRr50-MSBwiO3YDb3RA", "BBC News"),
    NewsPublisher("UCeY0bbntWzzVIaj2z3QigXg", "NBC News"),
    NewsPublisher("UCNye-wNBqNL5ZzHSJj3l8Bg", "Al Jazeera"),
    NewsPublisher("UC8p1vwvWtl6T73JiExfWs1g", "CBS News"),
    NewsPublisher("UCoMdktPbSTixAyNGwb-UYkQ", "Sky News"),
    NewsPublisher("UChqUTb7kYRX8-EiaN3XFrSQ", "Reuters"),
    NewsPublisher("UCQfwfsi5VrQ8yKZ-UWmAEFg", "France 24"),
    NewsPublisher("UCknLrEdhRCp1aegoMqRaCZg", "DW News"),
    NewsPublisher("UCSrZ3UV4jOidv8ppoVuvW9Q", "Euronews")
)

/**
 * Top stories: the newest videos from each newsroom's public YouTube feed (an Atom file; no key
 * and no sign-in). A story carries a photo and a headline, and plays through the in-app YouTube
 * resolver (with the TV's YouTube app only as fallback).
 */
internal object NewsStories {

    private val ENTRY = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL)
    private val VIDEO = Regex("<yt:videoId>([\\w-]{6,})</yt:videoId>")
    private val TITLE = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
    private val PUBLISHED = Regex("<published>(.*?)</published>")
    private val DESCRIPTION = Regex("<media:description>(.*?)</media:description>", RegexOption.DOT_MATCHES_ALL)

    /** YouTube's feed server answers 5xx now and then and is fine a moment later: asked three times. */
    suspend fun fetch(publisher: NewsPublisher, topic: NewsTopic = NewsTopic.TOP): List<NewsStory> {
        repeat(2) { again ->
            try {
                return load(publisher, topic)
            } catch (e: java.io.IOException) {
                kotlinx.coroutines.delay(1_500L * (again + 1))
            }
        }
        return load(publisher, topic)
    }

    private fun load(publisher: NewsPublisher, topic: NewsTopic): List<NewsStory> {
        val conn = (URL("https://www.youtube.com/feeds/videos.xml?channel_id=${publisher.id}").openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw java.io.IOException("HTTP $code for ${publisher.name}")
            return parse(publisher, conn.inputStream.use { it.reader(Charsets.UTF_8).readText() }, topic)
        } finally {
            conn.disconnect()
        }
    }

    /** Shorts are left out (their pictures are upright), and so are the round-the-clock live streams. */
    internal fun parse(publisher: NewsPublisher, body: String, topic: NewsTopic = NewsTopic.TOP): List<NewsStory> =
        ENTRY.findAll(body).mapNotNull { m ->
            val entry = m.groupValues[1]
            if ("/shorts/" in entry.substringBefore("<media:description>")) return@mapNotNull null
            val id = VIDEO.find(entry)?.groupValues?.get(1) ?: return@mapNotNull null
            val title = cleanTitle(unescape(TITLE.find(entry)?.groupValues?.get(1).orEmpty()), publisher.name)
            if (title.isEmpty() || title.startsWith("LIVE", ignoreCase = false)) return@mapNotNull null
            val at = PUBLISHED.find(entry)?.groupValues?.get(1)
                ?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: return@mapNotNull null
            NewsStory(
                videoId = id,
                title = title,
                channelId = publisher.id,
                channelName = publisher.name,
                publishedMs = at,
                thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                summary = unescape(DESCRIPTION.find(entry)?.groupValues?.get(1).orEmpty())
                    .lineSequence().map { it.trim() }.firstOrNull { it.length > 30 && "http" !in it }.orEmpty(),
                url = "https://www.youtube.com/watch?v=$id",
                topics = setOf(topic.id),
                isVideo = true
            )
        }.toList()

    /** "Headline | BBC News" and "Headline • FRANCE 24 English" say the channel twice. */
    private fun cleanTitle(raw: String, publisher: String): String {
        var t = raw.trim()
        for (mark in listOf(" | ", " • ", " - ")) {
            val tail = t.substringAfterLast(mark, "")
            if (tail.isNotEmpty() && tail.startsWith(publisher.substringBefore(" News"), ignoreCase = true)) {
                t = t.substringBeforeLast(mark).trim()
            }
        }
        return t
    }

    private fun unescape(s: String): String = s
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")
}

/** The row: newest first, at most [perPublisher] from one newsroom so none of them fills it. */
internal fun topStories(stories: List<NewsStory>, limit: Int = 16, perPublisher: Int = 3): List<NewsStory> {
    val taken = HashMap<String, Int>()
    return stories.filter { it.isVideo && it.inTopic(NewsTopic.TOP) }.sortedByDescending { it.publishedMs }.filter { s ->
        val n = taken.getOrDefault(s.channelId, 0)
        (n < perPublisher).also { if (it) taken[s.channelId] = n + 1 }
    }.take(limit)
}
