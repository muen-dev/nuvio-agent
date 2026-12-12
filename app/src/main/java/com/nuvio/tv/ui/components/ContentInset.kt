package com.nuvio.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.tv.LocalDockedSidebarWidth
import com.nuvio.tv.LocalFloatingMenu
import com.nuvio.tv.LocalRootContentInset

/**
 * Left edge for a page's content, in dp.
 *
 * Live TV fork: the macOS panel from `iptv-design` is docked on content pages, so a page has to
 * start after the whole panel, not after the old 72 dp icon rail. Root destinations that go
 * through `rootComposable` already get the inset from the shell; pages that draw their own
 * full-bleed chrome (Home, On Demand and the Live TV pages) call this instead of the hardcoded
 * 84 dp the fork used while the rail was always collapsed.
 *
 * When the sidebar is collapsed — or the page keeps the compact rail, as Live TV and Sports do —
 * [fallback] is returned, which is the 84 dp (72 dp rail + 12 dp gutter) those screens were
 * tuned to.
 */
@Composable
fun contentStartDp(gutter: Dp = 24.dp, fallback: Dp = 84.dp): Dp {
    val docked = LocalDockedSidebarWidth.current
    return if (docked > 0.dp) docked + gutter else fallback
}

/** Nuvio's own left edge for Home: clear of the icon menu, or 52 dp when the menu floats. */
@Composable
fun homeStartDp(): Dp = if (LocalFloatingMenu.current) 52.dp else contentStartDp()

/** What Nuvio leaves for the icon menu in front of Settings; nothing when the menu floats or is hidden. */
@Composable
fun settingsMenuInset(): Dp = if (LocalRootContentInset.current > 0.dp) 54.dp else 0.dp

/**
 * Extra left padding a page needs when it already insets itself by [baseInset] (the value it was
 * tuned to under the 72 dp rail).
 *
 * The panel is never docked in the browse model: it is a 72 dp icon rail that expands over the
 * content when it takes focus. So the only time a page needs extra width is when a panel really
 * is docked ([LocalDockedSidebarWidth] > 0); otherwise this is 0, so a page that already starts
 * after the compact rail (Settings: base 0, Live TV: base 80) gets no stray inset.
 */
@Composable
fun dockedInsetExtra(baseInset: Dp): Dp {
    val docked = LocalDockedSidebarWidth.current
    if (docked <= 0.dp) return 0.dp
    return (docked + 24.dp - baseInset).coerceAtLeast(0.dp)
}
