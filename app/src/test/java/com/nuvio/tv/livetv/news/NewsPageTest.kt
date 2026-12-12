package com.nuvio.tv.livetv.news

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsPageTest {

    private fun channel(name: String, vararg topics: NewsTopic) = NewsStory(
        videoId = name, title = name, channelId = "us", channelName = "United States", publishedMs = 1L,
        thumbnailUrl = "https://example.test/logo.png", summary = "", url = "https://example.test/a.m3u8",
        topics = topics.map { it.id }.toSet()
    )

    private fun entry(id: String, title: String, at: String, link: String = "https://www.youtube.com/watch?v=$id") =
        "<entry><yt:videoId>$id</yt:videoId><title>$title</title><link href=\"$link\"/>" +
            "<published>$at</published><media:description>A sentence that is long enough to be a summary.</media:description></entry>"

    private val newYork = NewsLocal.newsroomOf("New York")!!

    private val stories = listOf(
        channel("CBS News Chicago", NewsTopic.LOCAL),
        channel("News12 New York", NewsTopic.LOCAL),
        channel("CBS News New York", NewsTopic.LOCAL),
        channel("CBS News 24/7", NewsTopic.NATIONAL)
    ) + NewsStories.parse(newYork, entry("aaaaaaaaaaa", "Rain on Monday", "2026-12-12T04:33:00+00:00"), NewsTopic.LOCAL) +
        NewsStories.parse(NEWS_PUBLISHERS[0], entry("bbbbbbbbbbb", "A top story", "2026-12-12T03:00:00+00:00"))

    @Test
    fun `a ZIP finds its market`() {
        assertEquals("New York", NewsLocal.marketOf("10001"))
        assertEquals("New York, NY", NewsLocal.placeOf("New York"))
        assertEquals("New York", NewsLocal.marketOf("07030"))
        assertEquals("Boston", NewsLocal.marketOf("02139"))
        assertNull(NewsLocal.marketOf("99501"))
        assertNull(NewsLocal.marketOf(""))
    }

    @Test
    fun `with a ZIP, Local holds only that area, its main station first`() {
        val local = newsRows(stories, NewsTopic.TOP, "New York").first { it.key == NewsTopic.LOCAL.id }
        assertEquals(listOf("CBS News New York", "News12 New York", "Rain on Monday"), local.stories.map { it.title })
        assertEquals("New York, NY  ·  2 live channels", local.note)
    }

    @Test
    fun `without a ZIP, Local holds every city's stations and no one's stories`() {
        val local = newsRows(stories, NewsTopic.NATIONAL, null).first { it.key == NewsTopic.LOCAL.id }
        assertEquals(3, local.stories.size)
        assertTrue(local.stories.all { it.isLive })
    }

    @Test
    fun `a row switched off is not on the page`() {
        val keys = newsRows(stories, NewsTopic.NATIONAL, "New York", hidden = setOf(NewsTopic.LOCAL.id, NewsTopic.TOP.id)).map { it.key }
        assertTrue(NewsTopic.LOCAL.id !in keys && NewsTopic.TOP.id !in keys)
    }

    @Test
    fun `a feed gives titles without the newsroom's name, and skips Shorts and live streams`() {
        val bbc = NEWS_PUBLISHERS.first { it.name == "BBC News" }
        val body = entry("ccccccccccc", "Who&#39;s next? | BBC News", "2026-12-12T01:00:00+00:00") +
            entry("ddddddddddd", "Short", "2026-12-12T01:00:00+00:00", "https://www.youtube.com/shorts/ddddddddddd") +
            entry("eeeeeeeeeee", "LIVE: Senate", "2026-12-12T01:00:00+00:00")
        assertEquals(listOf("Who's next?"), NewsStories.parse(bbc, body).map { it.title })
    }

    @Test
    fun `spare streams are found under a station's name however it is written`() {
        val spares = NewsStations.parseSpares(
            "#EXTM3U\n#EXTINF:-1 tvg-id=\"News12NewYork.us@SD\",News 12 New York (720p)\nhttps://example.test/1.m3u8\n" +
                "#EXTINF:-1 tvg-id=\"\",CBS News Philadelphia (720p)\nhttps://example.test/2.m3u8\n" +
                "#EXTINF:-1 tvg-id=\"x\",CBS News Miami (720p) [Geo-blocked]\nhttps://example.test/3.m3u8\n"
        )
        assertEquals(listOf("https://example.test/1.m3u8"), spares[NewsStations.stationKey("News12 New York")])
        assertEquals(listOf("https://example.test/2.m3u8"), spares[NewsStations.stationKey("CBS News Philly")])
        assertNull(spares[NewsStations.stationKey("CBS News Miami")])
    }
}
