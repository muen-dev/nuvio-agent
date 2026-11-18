package com.nuvio.tv.livetv.news

import android.content.Context

/**
 * Local news, the way Prime Video's news page does it: the page opens on the market's own
 * station instead of a national feed.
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

    private const val PREFS = "news_local"

    fun zip(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("zip", "").orEmpty()

    fun setZip(context: Context, zip: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("zip", zip.filter { it.isDigit() }.take(5))
            .apply()
    }
}
