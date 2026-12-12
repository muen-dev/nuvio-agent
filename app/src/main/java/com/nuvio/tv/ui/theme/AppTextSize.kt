package com.nuvio.tv.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * Settings → Appearance → Text Size: every text in the app, on top of the TV's own text size.
 * Kept on this TV only (like the app language), as the right size depends on the screen, and read
 * before the first screen is built, so pop-ups follow it too.
 */
object AppTextSize {
    const val DEFAULT = 100
    /** Percent. Above 130 the guide's rows and the cards run out of room. */
    val CHOICES = listOf(80, 85, 90, 95, 100, 105, 110, 115, 120, 130)

    private const val PREFS = "app_text_size"
    private const val KEY = "percent"
    /** Nuvio's own limit on the TV's setting. */
    private const val MAX_SYSTEM_SCALE = 1.15f

    fun percent(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY, DEFAULT)
            .coerceIn(CHOICES.first(), CHOICES.last())

    fun save(context: Context, percent: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, percent).apply()
    }

    fun scale(systemScale: Float, percent: Int): Float =
        systemScale.coerceAtMost(MAX_SYSTEM_SCALE) * percent / 100f
}

/**
 * A height made for text at the normal size, with the room larger text needs. [text] is the part
 * of it that is text (all of it unless given); smaller text leaves it as it is.
 */
@Composable
internal fun Dp.roomForText(text: Dp = this): Dp =
    this + text * (LocalDensity.current.fontScale - 1f).coerceAtLeast(0f)
