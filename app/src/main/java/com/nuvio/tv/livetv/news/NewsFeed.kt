package com.nuvio.tv.livetv.news

import java.net.HttpURLConnection
import java.net.URL

/**
 * Reads one iptv-org playlist (a plain M3U of #EXTINF lines and URLs) into stories.
 *
 * No key and no library: HttpURLConnection, and a line reader over the body. A playlist that
 * can't be read throws, and the repository keeps the channels the page already had for it (the
 * page still works offline).
 */
internal object NewsFeed {

    private const val AGENT =
        "Mozilla/5.0 (Linux; Android 14; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"

    private val ATTRIBUTE = Regex("([a-zA-Z-]+)=\"([^\"]*)\"")
    private val QUALITY = Regex("\\((\\d{3,4}p)\\)")
    private val TRAILING_TAGS = Regex("\\s*\\[[^\\]]*]\\s*")

    fun fetch(playlistId: String, playlistUrl: String): List<NewsStory> {
        val conn = (URL(playlistUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", AGENT)
            setRequestProperty("Accept", "audio/mpegurl, application/vnd.apple.mpegurl, text/plain;q=0.9, */*;q=0.8")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw java.io.IOException("HTTP $code for $playlistUrl")
            val body = conn.inputStream.buffered().use { it.reader(Charsets.UTF_8).readText() }
            return parse(playlistId, body, System.currentTimeMillis())
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Parses a playlist body. Channels that are geo-blocked, that aren't HTTPS, or that aren't
     * HLS are skipped: they are the ones that fail on a TV in another country. Junk lines are
     * tolerated. A channel that lands on no shelf (see topicsFor) is skipped too, which is what
     * keeps the page to the brands and the regions instead of all ~3000 entries.
     */
    internal fun parse(playlistId: String, body: String, nowMs: Long): List<NewsStory> {
        val out = ArrayList<NewsStory>(256)
        val seen = HashSet<String>()
        var pending: Triple<String, String, String>? = null // name, logo, tvg-id

        body.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.startsWith("#EXTINF") -> {
                    if (line.contains("Geo-blocked", ignoreCase = true)) {
                        pending = null
                        return@forEach
                    }
                    val attrs = ATTRIBUTE.findAll(line).associate { it.groupValues[1] to it.groupValues[2] }
                    val name = line.substringAfter(',', "").trim()
                    if (name.isEmpty()) {
                        pending = null
                        return@forEach
                    }
                    pending = Triple(name, attrs["tvg-logo"].orEmpty(), attrs["tvg-id"].orEmpty())
                }

                line.startsWith("#") || line.isEmpty() -> Unit

                else -> {
                    val entry = pending ?: return@forEach
                    pending = null
                    val url = line
                    if (!url.startsWith("https://") || !url.substringBefore('?').endsWith(".m3u8")) return@forEach
                    val key = entry.third.trim().ifEmpty { url }
                    if (!seen.add(key)) return@forEach

                    val countryCode = countryOf(entry.third, url)
                    val country = newsCountry(countryCode) ?: return@forEach
                    val title = cleanName(entry.first)
                    if (title.isEmpty()) return@forEach
                    val quality = QUALITY.find(entry.first)?.groupValues?.get(1).orEmpty()

                    // A channel with no shelf at all is not popular enough to show.
                    val topics = topicsFor(title, country.code, entry.third, playlistId)
                    if (topics.isEmpty()) return@forEach
                    out += NewsStory(
                        videoId = key,
                        title = title,
                        channelId = country.code,
                        channelName = country.name,
                        publishedMs = nowMs,
                        thumbnailUrl = entry.second.trim(),
                        summary = listOf(country.name, "Live news")
                            .plus(quality.takeIf { it.isNotEmpty() } ?: "HLS")
                            .joinToString(" · "),
                        url = url,
                        topics = topics
                    )
                }
            }
        }
        return out
    }

    /** `AJE.qa@SD` -> `qa`; otherwise the URL's country segment, or nothing. */
    private fun countryOf(tvgId: String, url: String): String {
        val id = tvgId.substringBefore('@')
        val fromId = id.substringAfterLast('.', "")
        if (fromId.length == 2) return fromId.lowercase()
        val host = url.substringAfter("://").substringBefore('/').split('.')
        return host.firstOrNull { it.length == 2 && it != "tv" && it != "co" }?.lowercase().orEmpty()
    }

    /** The channel name without the trailing quality and bracketed tags. */
    private fun cleanName(raw: String): String =
        TRAILING_TAGS.replace(QUALITY.replace(raw, ""), " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
            .trimEnd('-', '–', '|')
            .trim()
}
