package com.nuvio.tv.livetv.news

import android.content.Context

/**
 * Local news, the way Prime Video's news page does it: the page opens on the market's own
 * station instead of a national feed. The ZIP stays on this TV.
 *
 * The free channels that carry a market are the CBS News city feeds ("CBS News Chicago") and the
 * News 12 New York family. [ZIP3_MARKETS] maps a ZIP's first three digits to the market those
 * feeds serve, so one typed ZIP is enough to put the right station at the top.
 */
internal object NewsLocal {

    /** The market a ZIP belongs to, or null when no free local feed covers it. */
    fun marketOf(zip: String): String? {
        val digits = zip.filter { it.isDigit() }
        if (digits.length < 3) return null
        return ZIP3_MARKETS[digits.take(3)]
    }

    /** The market a channel name belongs to ("CBS News Philly" -> Philadelphia). */
    fun marketOfChannel(name: String): String? {
        val n = name.lowercase()
        return when {
            n.startsWith("cbs news ") -> {
                val city = n.removePrefix("cbs news ").trim()
                when {
                    city.startsWith("philly") -> "Philadelphia"
                    city.startsWith("bay area") -> "Bay Area"
                    city.startsWith("colorado") -> "Colorado"
                    city.startsWith("minnesota") -> "Minnesota"
                    city.startsWith("new york") -> "New York"
                    city.startsWith("los angeles") -> "Los Angeles"
                    city.startsWith("sacramento") -> "Sacramento"
                    city.startsWith("baltimore") -> "Baltimore"
                    city.startsWith("boston") -> "Boston"
                    city.startsWith("chicago") -> "Chicago"
                    city.startsWith("detroit") -> "Detroit"
                    city.startsWith("miami") -> "Miami"
                    city.startsWith("pittsburgh") -> "Pittsburgh"
                    else -> null
                }
            }
            n.startsWith("news12") || n.startsWith("news 12") -> "New York"
            else -> null
        }
    }

    /** "New York, NY": how a market is written beside a ZIP. */
    fun placeOf(market: String): String = when (market) {
        "New York" -> "New York, NY"
        "Boston" -> "Boston, MA"
        "Philadelphia" -> "Philadelphia, PA"
        "Pittsburgh" -> "Pittsburgh, PA"
        "Baltimore" -> "Baltimore, MD"
        "Miami" -> "Miami, FL"
        "Detroit" -> "Detroit, MI"
        "Chicago" -> "Chicago, IL"
        "Los Angeles" -> "Los Angeles, CA"
        "Bay Area" -> "Bay Area, CA"
        "Sacramento" -> "Sacramento, CA"
        else -> market
    }

    /** The market's own newsroom, for local stories with photos (Baltimore's and the Bay Area's have no
     *  current public feed: only their live stations show). */
    fun newsroomOf(market: String?): NewsPublisher? = when (market) {
        "New York" -> NewsPublisher("UCNZyLULUQBp5e9Q1cKtvk6Q", "CBS New York")
        "Boston" -> NewsPublisher("UCi4fcBVyo4CAnmdgXeO-NvA", "CBS Boston")
        "Chicago" -> NewsPublisher("UCkBS_xU1WQ7FVsDoQ_OPeDg", "CBS Chicago")
        "Philadelphia" -> NewsPublisher("UCVuFPbAjTi3mqpH-0veJRWg", "CBS Philadelphia")
        "Pittsburgh" -> NewsPublisher("UCOEvClYLRZcT5bNCCI5eMKg", "CBS Pittsburgh")
        "Detroit" -> NewsPublisher("UCXVcNr1VztNcc0YVTJAmpKw", "CBS Detroit")
        "Miami" -> NewsPublisher("UCXJryYh6xcW5iEeJGzK191A", "CBS Miami")
        "Minnesota" -> NewsPublisher("UCry2gCVdntv6r661sKUiKXw", "WCCO")
        "Colorado" -> NewsPublisher("UC_-gT7OYiRCK9Sp8SIv9WgQ", "CBS Colorado")
        "Los Angeles" -> NewsPublisher("UCkH1uDkyuO9sVjSqdqBygOg", "CBS LA")
        "Sacramento" -> NewsPublisher("UCxZMOY2RdtK6LQUbIYgec4A", "CBS Sacramento")
        else -> null
    }

    private const val PREFS = "news_local"

    /** The rows switched off in Settings > News (NewsTopic ids). */
    fun hiddenRows(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet("hidden_rows", null).orEmpty().toSet()

    fun setHiddenRows(context: Context, ids: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet("hidden_rows", ids).apply()
    }

    fun zip(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("zip", "").orEmpty()

    fun setZip(context: Context, zip: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("zip", zip.filter { it.isDigit() }.take(5))
            .apply()
    }
}
