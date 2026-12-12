package com.nuvio.tv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nuvio.tv.SidebarLabel
import com.nuvio.tv.livetv.ui.LocalSideMenuFit
import com.nuvio.tv.livetv.ui.shrinkToFit
import com.nuvio.tv.ui.theme.NuvioMotion
import com.nuvio.tv.ui.theme.NuvioStrokes
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.accentBrush
import com.nuvio.tv.ui.util.rememberRawSvgPainter

/**
 * One entry in the side menu.
 *
 * Settings is [pinnedBottom], so the rail can render the same list for every page
 * without route-specific branches. There are no separators: the list is one
 * continuous column (the owner does not want a rule between the Nuvio pages and
 * Live TV's).
 */
data class NavRailItem(
    val route: String,
    val label: String,
    val iconRes: Int? = null,
    val icon: ImageVector? = null,
    /** Opens its own list (or, as that list's top row, goes back) instead of opening a page. */
    val isGroup: Boolean = false,
    /** The group's list is showing (this is its "‹ back" row). */
    val groupOpen: Boolean = false,
    /** A page in a group's list. */
    val isChild: Boolean = false,
    /** A small red dot (something is recording). */
    val badge: Boolean = false,
    /** The name shown in the small floating menu pill, when not [label]. */
    val pillLabel: String? = null,
    /** Kept at the bottom of the menu, below the rest (Settings). */
    val pinnedBottom: Boolean = false
)

/**
 * Focus requesters for the rail's entries. Created once by [rememberNavRailState]
 * so the drawer's open/close effects and the rail itself address the same list.
 */
@Stable
class NavRailState internal constructor(
    internal val focusRequesters: Map<String, FocusRequester>
) {
    fun focusRequester(route: String): FocusRequester? = focusRequesters[route]
}

@Composable
fun rememberNavRailState(items: List<NavRailItem>): NavRailState {
    val requesters = remember { linkedMapOf<String, FocusRequester>() }
    val valid = items.map { it.route }.toSet()
    requesters.keys.retainAll(valid)
    items.forEach { item -> requesters.getOrPut(item.route) { FocusRequester() } }
    return remember { NavRailState(requesters) }
}

/**
 * Nuvio's own side-menu geometry, to the dp: the owner compares this menu with Nuvio's side by
 * side. Rows, icons and labels are always this size; only the gap between rows gives way
 * (10 dp down to 4 dp) when there are more pages than Nuvio has.
 */
private val NavRailRowHeight = 52.dp
private val NavRailRowWidth = 148.dp
private val NavRailClosedRowWidth = 48.dp
private val NavRailRowStart = 24.dp
private val NavRailMaxGap = 10.dp
private val NavRailMinGap = 4.dp
private val NavRailIconSize = 22.dp
private val NavRailIconStart = 13.dp
private val NavRailLabelStart = 54.dp
/** Nuvio centres the pages a little below the middle of the screen, under the profile. */
private val NavRailCentreOffset = 28.dp
private val NavRailScreenMargin = 12.dp
private val NavRailProfileTop = 42.dp
private val NavRailAvatarSize = 34.dp
private const val NavRailFocusScale = 1.1f

/** Where the pages sit. The same whether the menu is open or closed, so icons never move. */
internal data class NavRailPlacement(
    val top: Dp,
    val gap: Dp,
    val profileTop: Dp,
    /** The pages don't fit even at the smallest gap: shrink or scroll them. */
    val overflows: Boolean
)

internal fun navRailPlacement(screenHeight: Dp, count: Int): NavRailPlacement {
    // Room kept at the top for the profile row, used by the open menu.
    val firstTop = NavRailScreenMargin * 2 + NavRailRowHeight + 8.dp
    val lastBottom = screenHeight - NavRailScreenMargin
    val room = lastBottom - firstTop
    val rows = NavRailRowHeight * count
    val gap = if (count < 2) NavRailMaxGap
        else ((room - rows) / (count - 1)).coerceIn(NavRailMinGap, NavRailMaxGap)
    val height = rows + gap * (count - 1).coerceAtLeast(0)
    val centred = screenHeight / 2 + NavRailCentreOffset - height / 2
    val top = minOf(centred, lastBottom - height).coerceAtLeast(firstTop)
    return NavRailPlacement(
        top = top,
        gap = gap,
        profileTop = minOf(NavRailProfileTop, top - NavRailRowHeight - 8.dp),
        overflows = height > room + 0.5.dp
    )
}

/**
 * The side menu: Nuvio's, with this app's extra pages in it.
 *
 * Closed it is a column of icons; open, the same icons with their labels, over the page, and the
 * profile above them. Every icon has one position, worked out from the number of pages alone
 * ([navRailPlacement]), so opening the menu never moves them.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun NavRail(
    items: List<NavRailItem>,
    selectedRoute: String?,
    expanded: Boolean,
    state: NavRailState,
    onItemClick: (NavRailItem) -> Unit,
    modifier: Modifier = Modifier,
    expandedWidth: Dp = 196.dp,
    collapsedWidth: Dp = 72.dp,
    onRequestClose: () -> Unit = {},
    onInteraction: () -> Unit = {},
    /** The signed-in profile, shown at the top of the open menu. */
    profileName: String = "",
    profileColorHex: String = "#1E88E5",
    profileAvatarUrl: String? = null,
    onProfileClick: (() -> Unit)? = null
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Settings last, straight after the other pages.
    val rows = remember(items) { items.filter { !it.pinnedBottom } + items.filter { it.pinnedBottom } }
    val rowWidth by animateDpAsState(
        targetValue = if (expanded) NavRailRowWidth else NavRailClosedRowWidth,
        animationSpec = tween(NuvioMotion.tokens.durations.fast, easing = NuvioMotion.tokens.easings.standard),
        label = "navRailRowWidth"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(if (expanded) expandedWidth else collapsedWidth)
            .background(NuvioTheme.colors.Background)
            .selectableGroup()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) onInteraction()
                val closeKey = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                if (keyEvent.key == closeKey && keyEvent.type == KeyEventType.KeyDown) {
                    onRequestClose()
                    true
                } else {
                    false
                }
            }
    ) {
        val screenHeight = maxHeight
        val place = navRailPlacement(screenHeight, rows.size)
        // Room above the first row for the highlighted item, which grows a little.
        val growRoom = 4.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = place.top - growRoom)
                .then(
                    if (place.overflows) Modifier.fillMaxHeight().verticalScroll(rememberScrollState())
                    else Modifier
                )
                .padding(vertical = growRoom)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shrinkToFit(
                        LocalSideMenuFit.current && place.overflows,
                        screenHeight - NavRailScreenMargin - place.top,
                        0f
                    ),
                verticalArrangement = Arrangement.spacedBy(place.gap)
            ) {
                rows.forEachIndexed { i, item ->
                    key(item.route) {
                        NavRailRow(
                            item = item,
                            selected = selectedRoute == item.route,
                            expanded = expanded,
                            focusRequester = state.focusRequester(item.route),
                            up = rows.getOrNull(i - 1)?.let { state.focusRequester(it.route) },
                            down = rows.getOrNull(i + 1)?.let { state.focusRequester(it.route) },
                            onClick = { onItemClick(item) },
                            modifier = Modifier
                                .padding(start = NavRailRowStart)
                                .width(rowWidth)
                        )
                    }
                }
            }
        }

        if (expanded && profileName.isNotBlank()) {
            NavRailProfile(
                name = profileName,
                colorHex = profileColorHex,
                avatarUrl = profileAvatarUrl,
                onClick = onProfileClick,
                modifier = Modifier
                    .padding(start = NavRailRowStart, top = place.profileTop)
                    .width(NavRailRowWidth)
            )
        }
    }
}

@Composable
private fun NavRailProfile(
    name: String,
    colorHex: String,
    avatarUrl: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .height(NavRailRowHeight)
            .background(
                if (focused) NuvioTheme.colors.FocusBackground else Color.Transparent,
                NuvioTheme.shapes.navItem
            )
            .onFocusChanged { focused = it.isFocused }
            .then(
                if (onClick != null) Modifier.clickable { onClick() }.semantics { role = Role.Button }
                else Modifier
            )
            .padding(start = 18.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProfileAvatarCircle(
            name = name,
            colorHex = colorHex,
            size = NavRailAvatarSize,
            avatarImageUrl = avatarUrl,
            imageCrossfade = false
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = name,
            color = if (focused) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.TextSecondary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** One page: Nuvio's menu button, plus the red "recording" dot. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun NavRailRow(
    item: NavRailItem,
    selected: Boolean,
    expanded: Boolean,
    focusRequester: FocusRequester?,
    up: FocusRequester?,
    down: FocusRequester?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val shape = NuvioTheme.shapes.navItem
    val fill by animateColorAsState(
        targetValue = when {
            focused -> NuvioTheme.colors.FocusBackground
            expanded && selected -> NuvioTheme.colors.Secondary
            else -> Color.Transparent
        },
        label = "navRailFill"
    )
    val labelColor by animateColorAsState(
        targetValue = when {
            focused -> NuvioTheme.colors.TextPrimary
            expanded && selected -> NuvioTheme.colors.OnSecondary
            else -> NuvioTheme.colors.TextSecondary
        },
        label = "navRailLabel"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            focused -> NuvioTheme.colors.TextPrimary
            expanded && selected -> NuvioTheme.colors.OnSecondary
            selected -> NuvioTheme.colors.Secondary
            !expanded -> NuvioTheme.colors.TextTertiary
            else -> NuvioTheme.colors.TextSecondary
        },
        label = "navRailIcon"
    )
    val scale by animateFloatAsState(
        targetValue = if (focused && expanded) NavRailFocusScale else 1f,
        animationSpec = tween(NuvioMotion.tokens.durations.fast, easing = NuvioMotion.tokens.easings.standard),
        label = "navRailScale"
    )
    Card(
        onClick = onClick,
        modifier = modifier
            .height(NavRailRowHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .focusProperties {
                canFocus = expanded
                up?.let { this.up = it }
                down?.let { this.down = it }
            }
            .onFocusChanged { focused = it.hasFocus },
        colors = CardDefaults.colors(containerColor = fill, focusedContainerColor = fill, pressedContainerColor = fill),
        border = CardDefaults.border(
            border = androidx.tv.material3.Border.None,
            focusedBorder = androidx.tv.material3.Border(
                border = BorderStroke(NuvioStrokes.tokens.thin, Color.Transparent),
                shape = shape
            )
        ),
        shape = CardDefaults.shape(shape = shape),
        scale = CardDefaults.scale(focusedScale = 1f, pressedScale = 1f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = item.label
                    role = Role.Tab
                    this.selected = selected
                }
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = NavRailIconStart)
                    .size(NavRailIconSize)
            ) {
                NavRailIcon(
                    iconRes = item.iconRes,
                    icon = item.icon,
                    tint = iconTint,
                    brush = if (selected && !expanded) NuvioTheme.palette.accentBrush() else null,
                    modifier = Modifier.fillMaxSize()
                )
                if (item.badge) {
                    // Something is recording: a small red dot on the icon.
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 3.dp, y = (-3).dp)
                            .size(8.dp)
                            .background(Color(0xFFE53935), CircleShape)
                    )
                }
            }
            if (expanded) {
                SidebarLabel(
                    text = item.label,
                    color = labelColor,
                    textAlign = TextAlign.Start,
                    key = item.label,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = NavRailLabelStart, end = 14.dp)
                )
            }
        }
    }
}

@Composable
private fun NavRailIcon(
    iconRes: Int?,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    tint: Color = androidx.tv.material3.LocalContentColor.current,
    brush: Brush? = null
) {
    val iconModifier = if (brush == null) {
        modifier
    } else {
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                onDrawWithContent {
                    drawContent()
                    drawRect(brush = brush, blendMode = BlendMode.SrcIn)
                }
            }
    }
    val iconTint = if (brush == null) tint else Color.White
    when {
        icon != null -> Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = iconModifier
        )

        iconRes != null -> Icon(
            painter = rememberRawSvgPainter(iconRes),
            contentDescription = null,
            tint = iconTint,
            modifier = iconModifier
        )
    }
}
