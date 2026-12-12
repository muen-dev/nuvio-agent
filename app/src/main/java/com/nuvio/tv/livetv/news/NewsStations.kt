package com.nuvio.tv.livetv.news

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.net.HttpURLConnection
import java.net.URL

/**
 * Your area has only a station or two, so a dead link there is an empty Local. Each one is checked,
 * and swapped for a spare from iptv-org's own list when its main link has stopped working. A
 * station with nothing that works is left out until a later refresh.
 */
internal object NewsStations {

    private const val SPARES = "https://raw.githubusercontent.com/iptv-org/iptv/master/streams/us_pluto.m3u"

    /** [stories] with [market]'s stations checked; every other channel is left as it was. */
    suspend fun check(stories: List<NewsStory>, market: String): List<NewsStory> = coroutineScope {
        val mine = localStations(stories, market)
        val working = mine.map { station -> async(Dispatchers.IO) { station.videoId to plays(station.url) } }.awaitAll().toMap()
        if (working.values.all { it }) return@coroutineScope stories
        val spares = async(Dispatchers.IO) {
            try {
                parseSpares(read(SPARES)?.second.orEmpty())
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                emptyMap()
            }
        }.await()
        // No list to choose from (offline?): leave things alone rather than empty the row.
        if (spares.isEmpty()) return@coroutineScope stories
        val fixed = mine.filter { working[it.videoId] == false }.associate { station ->
            station.videoId to async(Dispatchers.IO) { spares[stationKey(station.title)].orEmpty().firstOrNull { plays(it) } }.await()
        }
        stories.mapNotNull { s -> if (s.videoId !in fixed) s else fixed[s.videoId]?.let { s.copy(url = it) } }
    }

    /** "News12 New York" and "News 12 New York (720p)" are one station. */
    internal fun stationKey(name: String): String =
        name.substringBefore('(').lowercase().replace("philadelphia", "philly").filter { it.isLetterOrDigit() }

    internal fun parseSpares(body: String): Map<String, List<String>> {
        val out = HashMap<String, MutableList<String>>()
        var name = ""
        body.lineSequence().map { it.trim() }.forEach { line ->
            when {
                line.startsWith("#EXTINF") -> name = if (line.contains("Geo-blocked", ignoreCase = true)) "" else stationKey(line.substringAfterLast("\","))
                line.startsWith("https://") && name.isNotEmpty() -> { out.getOrPut(name) { ArrayList() } += line; name = "" }
            }
        }
        return out
    }

    /** True when the playlist answers and so does the first picture quality it points to. */
    private fun plays(url: String): Boolean = try {
        val (at, body) = read(url) ?: return false
        val next = body.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return false
        if ("#EXT-X-STREAM-INF" in body) read(URL(URL(at), next).toString())?.second?.contains("#EXTINF") == true else true
    } catch (t: Throwable) {
        false
    }

    /** The address it ended up at (after redirects) and its text, or null when it isn't a 200. */
    private fun read(url: String): Pair<String, String>? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
        }
        return try {
            if (conn.responseCode != 200) null
            else conn.inputStream.use { it.reader(Charsets.UTF_8).readText() }.let { conn.url.toString() to it }
        } finally {
            conn.disconnect()
        }
    }
}
