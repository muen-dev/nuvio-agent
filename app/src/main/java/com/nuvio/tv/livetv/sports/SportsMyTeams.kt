package com.nuvio.tv.livetv.sports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/*
 * Bits shared by the Sports pages. My Sports itself is the same catalog frame as All Events (see
 * SportsCatalogScreen): Live & Upcoming, then a row per followed team and league, with the same
 * 158 x 88 cards. That is what makes switching tabs feel like one app.
 */

/** "Today", "Tomorrow", "Yesterday", or "Sat 24 Oct". */
internal fun dayWord(ms: Long, now: Long): String {
    fun day(t: Long) = Calendar.getInstance().apply {
        timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val diff = Math.round((day(ms) - day(now)) / 86_400_000.0).toInt()
    return when (diff) {
        0 -> "Today"
        1 -> "Tomorrow"
        -1 -> "Yesterday"
        else -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(ms))
    }
}

/** The thin line between groups of buttons on the top bar. */
@Composable
internal fun ChipGap(width: Dp = 2.dp) {
    Box(Modifier.padding(horizontal = width).width(1.dp).height(20.dp).background(SportsLook.Divider))
}
