package com.nuvio.tv.livetv.news

import androidx.compose.ui.graphics.Color

/**
 * The News page's sources and topics, organised the way Haystack News organises its own shelves:
 * My Headlines, Local, then News / Business / SciTech / Politics / Entertainment / Sports and the
 * region row it keeps per continent. Haystack's own site names them "News, Local News, Business,
 * SciTech, Politics, Entertainment, Sports, Popular, Live" plus every country's local stations.
 *
 * The channels come from iptv-org's public playlists (no key, no account). [CURATED] is the
 * short list of brands the page actually shows: the popularity filter, so a shelf is a set of
 * channels a person recognises instead of 900 entries nobody would scroll.
 */
internal enum class NewsTopic(val id: String, val label: String, val icon: String) {
    TOP("top", "Top stories", "◉"),
    LOCAL("local", "Local", "⌂"),
    US("us", "US", "◈"),
    WORLD("world", "World", "◍"),
    EUROPE("europe", "Europe", "◐"),
    ASIA("asia", "Asia", "◧"),
    AFRICA("africa", "Africa", "⬢"),
    AMERICAS("americas", "Americas", "◑"),
    BUSINESS("business", "Business", "▲"),
    TECH("tech", "Science & tech", "✳"),
    SPORTS("sports", "Sports", "●"),
    ENTERTAINMENT("entertainment", "Entertainment", "◆");

    companion object {
        /** The tiles beside the hero, in order: Haystack's shelves, minus the ones it derives. */
        val TILES: List<NewsTopic> = listOf(
            LOCAL, US, WORLD, EUROPE, ASIA, AFRICA, AMERICAS, BUSINESS, TECH, SPORTS, ENTERTAINMENT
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
    // US locals live here: the affiliates' call letters are what Local is built from.
    NewsPlaylist("us", "$IPTV/countries/us.m3u")
)

/**
 * The brands the page shows. [name] is the cleaned channel name from the playlist (quality and
 * bracketed tags already stripped); [topics] are the shelves it appears on.
 *
 * Everything not in here is still parsed (regions fall back to it), but it never reaches a
 * brand shelf — that is the "popular channels only" rule.
 */
internal class Curated(val name: String, vararg topics: NewsTopic) {
    val topics: Set<String> = topics.map { it.id }.toSet()
}

internal val CURATED: List<Curated> = listOf(
    // World / wire services.
    Curated("Al Jazeera English", NewsTopic.WORLD),
    Curated("DW English", NewsTopic.WORLD, NewsTopic.EUROPE),
    Curated("France 24 English", NewsTopic.WORLD, NewsTopic.EUROPE),
    Curated("Sky News", NewsTopic.WORLD, NewsTopic.EUROPE),
    Curated("Euronews English", NewsTopic.WORLD, NewsTopic.EUROPE),
    Curated("TRT World", NewsTopic.WORLD, NewsTopic.EUROPE),
    Curated("TVP World", NewsTopic.WORLD, NewsTopic.EUROPE),
    Curated("NHK World-Japan", NewsTopic.WORLD, NewsTopic.ASIA),
    Curated("CNA International", NewsTopic.WORLD, NewsTopic.ASIA),
    Curated("Arirang TV HD", NewsTopic.WORLD, NewsTopic.ASIA),
    Curated("India Today", NewsTopic.WORLD, NewsTopic.ASIA),
    Curated("CGTN", NewsTopic.WORLD, NewsTopic.ASIA),
    Curated("Al Arabiya English", NewsTopic.WORLD, NewsTopic.ASIA),
    Curated("i24NEWS English World", NewsTopic.WORLD),
    Curated("Africanews English", NewsTopic.WORLD, NewsTopic.AFRICA),
    Curated("CBC News Network", NewsTopic.WORLD, NewsTopic.AMERICAS),
    Curated("Reuters TV", NewsTopic.WORLD),

    // US.
    Curated("ABC News", NewsTopic.US),
    Curated("CBS News 24/7", NewsTopic.US),
    Curated("NBC News NOW", NewsTopic.US),
    Curated("CNN International", NewsTopic.US),
    Curated("Scripps News", NewsTopic.US),
    Curated("Fox Weather", NewsTopic.US),

    // Business (Bloomberg and CNBC are the two the playlist actually carries).
    Curated("Bloomberg TV", NewsTopic.BUSINESS),
    Curated("Bloomberg TV +", NewsTopic.BUSINESS),
    Curated("Bloomberg TV Asia", NewsTopic.BUSINESS, NewsTopic.ASIA),
    Curated("BNN Bloomberg", NewsTopic.BUSINESS, NewsTopic.AMERICAS),
    Curated("CNBC Asia HD", NewsTopic.BUSINESS, NewsTopic.ASIA),
    Curated("CGTN Global Biz", NewsTopic.BUSINESS),

    // Science & tech.
    Curated("Wonder", NewsTopic.TECH),
    Curated("Smithsonian Channel Selects (United States)", NewsTopic.TECH),
    Curated("Discovery Science Europe UK", NewsTopic.TECH, NewsTopic.EUROPE),

    // Sports.
    Curated("ESPN 2 (United States) HD", NewsTopic.SPORTS, NewsTopic.US),

    // Entertainment.
    Curated("Entertainment Tonight", NewsTopic.ENTERTAINMENT),
    Curated("E! (United States) East", NewsTopic.ENTERTAINMENT, NewsTopic.US)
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
    "ua" to "Ukraine", "tr" to "Türkiye", "ru" to "Russia", "jp" to "Japan", "kr" to "South Korea",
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
    "zw" to "Zimbabwe", "mz" to "Mozambique", "ao" to "Angola", "ci" to "Côte d'Ivoire",
    "rw" to "Rwanda", "na" to "Namibia", "bw" to "Botswana", "om" to "Oman", "kw" to "Kuwait",
    "bh" to "Bahrain", "az" to "Azerbaijan", "ir" to "Iran"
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
 * The shelves a parsed channel belongs to: its curated shelves, its continent, and Local when it
 * is a US affiliate (the call letters in a US tvg-id).
 */
internal fun topicsFor(name: String, code: String, tvgId: String, playlistId: String): Set<String> {
    val topics = LinkedHashSet<String>()
    curatedFor(name)?.let { topics += it.topics }
    regionOf(code)?.let { topics += it.id }
    if (playlistId == "business") topics += NewsTopic.BUSINESS.id
    if (playlistId == "science") topics += NewsTopic.TECH.id
    if (playlistId == "sports") topics += NewsTopic.SPORTS.id
    if (playlistId == "entertainment") topics += NewsTopic.ENTERTAINMENT.id
    if (code == "us" && isLocalAffiliate(tvgId)) topics += NewsTopic.LOCAL.id
    return topics
}

/** A US affiliate's id starts with its call letters: `KNXVTV611.us@HD`, `WATCDT571.us@HD`. */
internal fun isLocalAffiliate(tvgId: String): Boolean {
    val id = tvgId.substringBefore('@')
    if (!id.endsWith(".us", ignoreCase = true)) return false
    val call = id.removeSuffix(".us").removeSuffix(".US")
    return call.length in 3..12 && (call.startsWith("K") || call.startsWith("W"))
}

internal fun countryAccent(code: String): Color {
    val hue = (code.hashCode().mod(360) + 360) % 360
    return Color.hsl(hue.toFloat(), 0.45f, 0.42f)
}

private val BY_CODE: Map<String, NewsCountry> = COUNTRY_NAMES.keys.mapNotNull { newsCountry(it) }
    .associateBy { it.code }

internal fun newsCountryOrNull(code: String): NewsCountry? = BY_CODE[code.trim().lowercase()]

/**
 * The page's rows: one per topic tile, in tile order, each capped so a topic can't fill the
 * screen. Curated brands come first (that is the "popular" part), then the topic's other
 * channels. The hero's channel is used up first, so it never appears twice.
 */
internal fun newsRows(stories: List<NewsStory>, topic: NewsTopic, perRow: Int = 14): List<NewsRow> {
    val used = HashSet<String>()
    stories.firstOrNull { if (topic == NewsTopic.TOP) true else it.inTopic(topic) }
        ?.let { used += it.videoId }

    return NewsTopic.TILES.mapNotNull { t ->
        val pool = stories.filter { it.inTopic(t) && it.videoId !in used && it.url.isNotEmpty() }
            .sortedByDescending { if (curatedFor(it.title) != null) 1 else 0 }
        val take = pool.take(perRow)
        if (take.isEmpty()) return@mapNotNull null
        used += take.map { it.videoId }
        NewsRow(key = t.id, title = t.label, stories = take, note = "${take.size} channels")
    }
}

/** The hero's channel: a curated brand if there is one, otherwise the first channel. */
internal fun newsHero(stories: List<NewsStory>, topic: NewsTopic): NewsStory? {
    val pool = if (topic == NewsTopic.TOP) stories else stories.filter { it.inTopic(topic) }
    return pool.firstOrNull { curatedFor(it.title) != null } ?: pool.firstOrNull()
}
