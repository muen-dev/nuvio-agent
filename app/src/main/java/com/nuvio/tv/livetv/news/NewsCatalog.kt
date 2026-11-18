package com.nuvio.tv.livetv.news

import androidx.compose.ui.graphics.Color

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
internal enum class NewsTopic(val id: String, val label: String, val icon: String) {
    TOP("top", "Top stories", "◉"),
    LOCAL("local", "Local", "⌂"),
    NATIONAL("national", "National news", "◈"),
    GLOBAL_BUSINESS("global", "Global & business", "◍"),
    EUROPE("europe", "Europe", "◐"),
    ASIA("asia", "Asia", "◧"),
    AFRICA("africa", "Africa", "⬢"),
    AMERICAS("americas", "Americas", "◑"),
    TECH("tech", "Science & tech", "✳"),
    SPORTS_ENT("sports", "Sports & entertainment", "●");

    companion object {
        /** The tiles beside the hero, in order: Local first, as Prime orders its page. */
        val TILES: List<NewsTopic> = listOf(
            LOCAL, NATIONAL, GLOBAL_BUSINESS, EUROPE, ASIA, AFRICA, AMERICAS, TECH, SPORTS_ENT
        )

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

internal fun countryAccent(code: String): Color {
    val hue = (code.hashCode().mod(360) + 360) % 360
    return Color.hsl(hue.toFloat(), 0.45f, 0.42f)
}

private val BY_CODE: Map<String, NewsCountry> = COUNTRY_NAMES.keys.mapNotNull { newsCountry(it) }
    .associateBy { it.code }

internal fun newsCountryOrNull(code: String): NewsCountry? = BY_CODE[code.trim().lowercase()]
/**
 * The page's rows: one per topic tile, in tile order, each capped so a topic cannot fill the
 * screen. Curated brands and the viewer's own market come first, then the shelf's other channels.
 * The hero's channel is used up first, so it never appears twice.
 */
internal fun newsRows(
    stories: List<NewsStory>,
    topic: NewsTopic,
    market: String?,
    perRow: Int = 14
): List<NewsRow> {
    val used = HashSet<String>()
    newsHero(stories, topic, market)?.let { used += it.videoId }

    return NewsTopic.TILES.mapNotNull { t ->
        val pool = stories.filter { it.inTopic(t) && it.videoId !in used && it.url.isNotEmpty() }
            .sortedByDescending { story ->
                when {
                    t == NewsTopic.LOCAL && market != null &&
                        NewsLocal.marketOfChannel(story.title) == market -> 3
                    curatedFor(story.title) != null -> 2
                    NewsLocal.marketOfChannel(story.title) != null -> 1
                    else -> 0
                }
            }
        val take = pool.take(perRow)
        if (take.isEmpty()) return@mapNotNull null
        used += take.map { it.videoId }
        val note = if (t == NewsTopic.LOCAL && market != null) "$market · ${take.size} channels"
        else "${take.size} channels"
        NewsRow(key = t.id, title = t.label, stories = take, note = note)
    }
}

/**
 * The hero's channel: the viewer's own market when a ZIP has been set and that market has a
 * feed, otherwise a curated brand, otherwise the first channel on the shelf.
 */
internal fun newsHero(stories: List<NewsStory>, topic: NewsTopic, market: String?): NewsStory? {
    val pool = if (topic == NewsTopic.TOP) stories else stories.filter { it.inTopic(topic) }
    if (market != null) {
        pool.firstOrNull { NewsLocal.marketOfChannel(it.title) == market }?.let { return it }
    }
    return pool.firstOrNull { curatedFor(it.title) != null } ?: pool.firstOrNull()
}
