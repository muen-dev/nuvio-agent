package com.nuvio.tv.livetv.news

/**
 * The News page's shelves, shaped after Prime Video's news page and Haystack News.
 *
 * Prime leads with the market's own station, then "Your local news and weather", "National news",
 * "Global and business news", "Sports and entertainment news". Haystack runs Local, News,
 * Business, SciTech, Sports, Entertainment with a continent row behind each. This keeps both:
 * Local opens the page, and the merged rows sit above the continent rows that follow.
 *
 * The channels come from iptv-org's public playlists (no key, no account). [CURATED] is the
 * popularity filter: a channel lands on a shelf only if it is a known brand, a market feed, or a
 * continent row's channel.
 */
internal enum class NewsTopic(val id: String, val label: String, val icon: String, val short: String = label) {
    TOP("top", "Top stories", "◉"),
    LOCAL("local", "Local", "⌂"),
    NATIONAL("national", "National news", "◈", "National"),
    GLOBAL_BUSINESS("global", "Global & business", "◍", "Global"),
    EUROPE("europe", "Europe", "◐"),
    ASIA("asia", "Asia", "◧"),
    AFRICA("africa", "Africa", "⬢"),
    AMERICAS("americas", "Americas", "◑"),
    TECH("tech", "Science & tech", "✳", "Science"),
    SPORTS_ENT("sports", "Sports & entertainment", "●", "Sports");

    companion object {
        /** The live channels' rows, in order: Local first, as Prime orders its page. */
        val SHELVES: List<NewsTopic> = listOf(
            LOCAL, NATIONAL, GLOBAL_BUSINESS, EUROPE, ASIA, AFRICA, AMERICAS, TECH, SPORTS_ENT
        )

        /** The shortcuts: few enough to read. The continents are further down the page. */
        val TILES: List<NewsTopic> = listOf(TOP, LOCAL, NATIONAL, GLOBAL_BUSINESS, TECH, SPORTS_ENT)

        fun named(id: String): NewsTopic? = entries.firstOrNull { it.id == id }
    }
}

/** One playlist the page fetches. [id] is what a failed fetch is reported against. */
internal class NewsPlaylist(val id: String, val url: String)

private const val IPTV = "https://iptv-org.github.io/iptv"

internal val NEWS_PLAYLISTS: List<NewsPlaylist> = listOf(
    NewsPlaylist("news", "$IPTV/categories/news.m3u"),
    NewsPlaylist("business", "$IPTV/categories/business.m3u"),
    NewsPlaylist("science", "$IPTV/categories/science.m3u"),
    NewsPlaylist("sports", "$IPTV/categories/sports.m3u"),
    NewsPlaylist("entertainment", "$IPTV/categories/entertainment.m3u"),
    // US locals live here: the affiliates and the city feeds are what Local uses.
    NewsPlaylist("us", "$IPTV/countries/us.m3u")
)

internal class Curated(val name: String, vararg topics: NewsTopic) {
    val topics: Set<String> = topics.map { it.id }.toSet()
}

internal val CURATED: List<Curated> = listOf(
    Curated("Al Jazeera English", NewsTopic.GLOBAL_BUSINESS),
    Curated("DW English", NewsTopic.GLOBAL_BUSINESS, NewsTopic.EUROPE),
    Curated("France 24 English", NewsTopic.GLOBAL_BUSINESS, NewsTopic.EUROPE),
    Curated("Sky News", NewsTopic.GLOBAL_BUSINESS, NewsTopic.EUROPE),
    Curated("Euronews English", NewsTopic.GLOBAL_BUSINESS, NewsTopic.EUROPE),
    Curated("TRT World", NewsTopic.GLOBAL_BUSINESS, NewsTopic.EUROPE),
    Curated("TVP World", NewsTopic.GLOBAL_BUSINESS, NewsTopic.EUROPE),
    Curated("NHK World-Japan", NewsTopic.GLOBAL_BUSINESS, NewsTopic.ASIA),
    Curated("CNA International", NewsTopic.GLOBAL_BUSINESS, NewsTopic.ASIA),
    Curated("Arirang TV HD", NewsTopic.GLOBAL_BUSINESS, NewsTopic.ASIA),
    Curated("India Today", NewsTopic.GLOBAL_BUSINESS, NewsTopic.ASIA),
    Curated("CGTN", NewsTopic.GLOBAL_BUSINESS, NewsTopic.ASIA),
    Curated("Al Arabiya English", NewsTopic.GLOBAL_BUSINESS, NewsTopic.ASIA),
    Curated("i24NEWS English World", NewsTopic.GLOBAL_BUSINESS),
    Curated("Africanews English", NewsTopic.GLOBAL_BUSINESS, NewsTopic.AFRICA),
    Curated("CBC News Network", NewsTopic.GLOBAL_BUSINESS, NewsTopic.AMERICAS),
    Curated("Reuters TV", NewsTopic.GLOBAL_BUSINESS),
    Curated("Bloomberg TV", NewsTopic.GLOBAL_BUSINESS),
    Curated("Bloomberg TV +", NewsTopic.GLOBAL_BUSINESS),
    Curated("Bloomberg TV Asia", NewsTopic.GLOBAL_BUSINESS, NewsTopic.ASIA),
    Curated("BNN Bloomberg", NewsTopic.GLOBAL_BUSINESS, NewsTopic.AMERICAS),
    Curated("CNBC Asia HD", NewsTopic.GLOBAL_BUSINESS, NewsTopic.ASIA),
    Curated("CGTN Global Biz", NewsTopic.GLOBAL_BUSINESS),

    Curated("ABC News", NewsTopic.NATIONAL),
    Curated("CBS News 24/7", NewsTopic.NATIONAL),
    Curated("NBC News NOW", NewsTopic.NATIONAL),
    Curated("CNN International", NewsTopic.NATIONAL),
    Curated("Scripps News", NewsTopic.NATIONAL),
    Curated("Fox Weather", NewsTopic.NATIONAL),

    Curated("Wonder", NewsTopic.TECH),
    Curated("Smithsonian Channel Selects (United States)", NewsTopic.TECH),
    Curated("Discovery Science Europe UK", NewsTopic.TECH, NewsTopic.EUROPE),

    Curated("ESPN 2 (United States) HD", NewsTopic.SPORTS_ENT),
    Curated("Entertainment Tonight", NewsTopic.SPORTS_ENT),
    Curated("E! (United States) East", NewsTopic.SPORTS_ENT)
)

private val CURATED_BY_NAME: Map<String, Curated> = CURATED.associateBy { it.name }

internal fun curatedFor(name: String): Curated? = CURATED_BY_NAME[name]

private val ASIA = setOf(
    "cn", "jp", "kr", "in", "tw", "hk", "sg", "th", "vn", "id", "my", "ph", "pk", "bd", "lk",
    "np", "qa", "ae", "sa", "il", "tr", "lb", "jo", "ir", "iq", "kw", "om", "bh", "az", "kz"
)

private val EUROPE = setOf(
    "uk", "de", "fr", "it", "es", "nl", "pt", "se", "no", "dk", "fi", "pl", "ie", "be", "at",
    "ch", "gr", "cz", "ro", "hu", "bg", "hr", "rs", "sk", "si", "ua", "ee", "lv", "lt", "is"
)

private val AFRICA = setOf(
    "za", "ng", "ke", "eg", "gh", "ma", "tn", "dz", "et", "ug", "tz", "sn", "cm", "zm", "zw",
    "mz", "ao", "ci", "ml", "bf", "rw", "na", "bw"
)

private val AMERICAS = setOf(
    "ca", "mx", "br", "ar", "cl", "co", "pe", "ve", "ec", "uy", "py", "bo", "cr", "pa", "do",
    "gt", "hn", "sv", "ni", "cu", "jm", "tt", "pr", "ht"
)

internal class NewsCountry(val code: String, val name: String)

private val COUNTRY_NAMES = mapOf(
    "us" to "United States", "uk" to "United Kingdom", "qa" to "Qatar", "ae" to "UAE",
    "de" to "Germany", "fr" to "France", "it" to "Italy", "es" to "Spain", "pt" to "Portugal",
    "nl" to "Netherlands", "ie" to "Ireland", "se" to "Sweden", "no" to "Norway",
    "dk" to "Denmark", "fi" to "Finland", "pl" to "Poland", "at" to "Austria", "ch" to "Switzerland",
    "gr" to "Greece", "ro" to "Romania", "hu" to "Hungary", "cz" to "Czechia", "bg" to "Bulgaria",
    "ua" to "Ukraine", "tr" to "Turkiye", "ru" to "Russia", "jp" to "Japan", "kr" to "South Korea",
    "cn" to "China", "tw" to "Taiwan", "hk" to "Hong Kong", "in" to "India", "pk" to "Pakistan",
    "bd" to "Bangladesh", "sg" to "Singapore", "th" to "Thailand", "vn" to "Vietnam",
    "id" to "Indonesia", "my" to "Malaysia", "ph" to "Philippines", "au" to "Australia",
    "nz" to "New Zealand", "ca" to "Canada", "br" to "Brazil", "mx" to "Mexico", "ar" to "Argentina",
    "za" to "South Africa", "ng" to "Nigeria", "ke" to "Kenya", "eg" to "Egypt", "il" to "Israel",
    "sa" to "Saudi Arabia", "lb" to "Lebanon", "jo" to "Jordan", "ma" to "Morocco",
    "ir" to "Iran", "iq" to "Iraq", "kz" to "Kazakhstan", "cl" to "Chile", "co" to "Colombia",
    "pe" to "Peru", "ve" to "Venezuela", "ec" to "Ecuador", "uy" to "Uruguay", "py" to "Paraguay",
    "bo" to "Bolivia", "cr" to "Costa Rica", "pa" to "Panama", "do" to "Dominican Republic",
    "gt" to "Guatemala", "hn" to "Honduras", "sv" to "El Salvador", "ni" to "Nicaragua",
    "cu" to "Cuba", "jm" to "Jamaica", "tt" to "Trinidad and Tobago", "pr" to "Puerto Rico",
    "ht" to "Haiti", "gh" to "Ghana", "tn" to "Tunisia", "dz" to "Algeria", "et" to "Ethiopia",
    "ug" to "Uganda", "tz" to "Tanzania", "sn" to "Senegal", "cm" to "Cameroon", "zm" to "Zambia",
    "zw" to "Zimbabwe", "mz" to "Mozambique", "ao" to "Angola", "ci" to "Cote d Ivoire",
    "rw" to "Rwanda", "na" to "Namibia", "bw" to "Botswana", "om" to "Oman", "kw" to "Kuwait",
    "bh" to "Bahrain", "az" to "Azerbaijan"
)

internal fun newsCountry(code: String): NewsCountry? {
    val c = code.trim().lowercase()
    if (c.length != 2) return null
    return NewsCountry(c, COUNTRY_NAMES[c] ?: c.uppercase())
}

private fun regionOf(code: String): NewsTopic? = when (code) {
    "us" -> null
    in EUROPE -> NewsTopic.EUROPE
    in ASIA -> NewsTopic.ASIA
    in AFRICA -> NewsTopic.AFRICA
    in AMERICAS -> NewsTopic.AMERICAS
    else -> null
}

/**
 * The shelves a parsed channel belongs to: its curated shelves, its market (Local), its continent,
 * and the shelf of the playlist it came from.
 */
internal fun topicsFor(name: String, code: String, playlistId: String): Set<String> {
    val topics = LinkedHashSet<String>()
    curatedFor(name)?.let { topics += it.topics }
    regionOf(code)?.let { topics += it.id }
    if (NewsLocal.marketOfChannel(name) != null) topics += NewsTopic.LOCAL.id
    when (playlistId) {
        "business" -> topics += NewsTopic.GLOBAL_BUSINESS.id
        "science" -> topics += NewsTopic.TECH.id
        "sports", "entertainment" -> topics += NewsTopic.SPORTS_ENT.id
    }
    return topics
}

private val BY_CODE: Map<String, NewsCountry> = COUNTRY_NAMES.keys.mapNotNull { newsCountry(it) }
    .associateBy { it.code }

internal fun newsCountryOrNull(code: String): NewsCountry? = BY_CODE[code.trim().lowercase()]
/**
 * The page's rows: Top stories with their photos, then one row per shelf of live channels, each
 * capped so a topic cannot fill the screen. The picked shortcut's row moves to the top. Curated
 * brands and the viewer's own market come first in a row, channels without a logo last.
 */
internal fun newsRows(
    stories: List<NewsStory>,
    topic: NewsTopic,
    market: String?,
    hidden: Set<String> = emptySet(),
    perRow: Int = 14
): List<NewsRow> {
    val hero = newsHero(stories, topic, market)
    val used = HashSet<String>()
    hero?.let { used += it.videoId }

    val top = topStories(stories).filter { it.videoId !in used }
    val topRow = if (top.isEmpty() || NewsTopic.TOP.id in hidden) null else
        NewsRow(NewsTopic.TOP.id, NewsTopic.TOP.label, top, "${top.map { it.channelId }.distinct().size} newsrooms")
    val channels = stories.filter { it.isLive && it.url.isNotEmpty() }

    val shelves = NewsTopic.SHELVES.filter { it.id !in hidden }.sortedBy { if (it == topic) 0 else 1 }.mapNotNull { t ->
        // Local with a ZIP: only that area's live stations, then its newsroom's newest stories.
        if (t == NewsTopic.LOCAL && market != null) {
            val stations = localStations(stories, market)
            val take = (stations + localStories(stories, market)).filter { it.videoId !in used }.take(perRow)
            if (take.isEmpty()) return@mapNotNull null
            used += take.map { it.videoId }
            return@mapNotNull NewsRow(
                key = t.id, title = t.label, stories = take,
                note = NewsLocal.placeOf(market) + "  ·  " + if (stations.size == 1) "1 live channel" else "${stations.size} live channels"
            )
        }
        val pool = channels.filter { it.inTopic(t) }
        val take = pool.filter { it.videoId !in used }
            .sortedByDescending { story ->
                val rank = when {
                    curatedFor(story.title) != null -> 2
                    NewsLocal.marketOfChannel(story.title) != null -> 1
                    else -> 0
                }
                rank * 2 + (if (story.thumbnailUrl.isNotBlank()) 1 else 0)
            }
            .take(perRow)
        if (take.isEmpty()) return@mapNotNull null
        used += take.map { it.videoId }
        NewsRow(
            key = t.id,
            title = t.label,
            stories = take,
            note = if (pool.size == 1) "1 channel" else "${pool.size} channels"
        )
    }
    // Picked a shelf: its row first, then Top stories and the rest.
    return if (topic == NewsTopic.TOP || shelves.firstOrNull()?.key != topic.id) listOfNotNull(topRow) + shelves
    else listOf(shelves.first()) + listOfNotNull(topRow) + shelves.drop(1)
}

/** The area's live stations, the main one ("CBS News New York") before the neighbourhood ones. */
internal fun localStations(stories: List<NewsStory>, market: String): List<NewsStory> =
    stories.filter { it.isLive && it.url.isNotEmpty() && NewsLocal.marketOfChannel(it.title) == market }
        .sortedByDescending { it.title.startsWith("CBS News") }

internal fun localStories(stories: List<NewsStory>, market: String): List<NewsStory> {
    val room = NewsLocal.newsroomOf(market) ?: return emptyList()
    return stories.filter { it.isVideo && it.inTopic(NewsTopic.LOCAL) && it.channelId == room.id }
        .sortedByDescending { it.publishedMs }
}

/**
 * The hero: the newest top story with its photo, or on a shelf its first channel (the viewer's own
 * market on Local, then a curated brand).
 */
internal fun newsHero(stories: List<NewsStory>, topic: NewsTopic, market: String?): NewsStory? {
    if (topic == NewsTopic.TOP) topStories(stories, limit = 1).firstOrNull()?.let { return it }
    val pool = stories.filter { it.isLive && (topic == NewsTopic.TOP || it.inTopic(topic)) }
    if (market != null && (topic == NewsTopic.LOCAL || topic == NewsTopic.TOP)) {
        localStations(stories, market).firstOrNull()?.let { return it }
    }
    return pool.firstOrNull { curatedFor(it.title) != null && it.thumbnailUrl.isNotBlank() } ?: pool.firstOrNull()
}
