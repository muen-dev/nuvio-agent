package com.nuvio.tv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.SidebarLabel
import com.nuvio.tv.livetv.ui.LocalSideMenuFit
import com.nuvio.tv.livetv.ui.shrinkToFit
import com.nuvio.tv.ui.theme.NuvioComponents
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

/** The profile slot shown at the top of the expanded panel when there is more than one profile. */
data class NavRailProfile(
    val name: String,
    val colorHex: String,
    val avatarImageUrl: String? = null,
    val onClick: () -> Unit = {}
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

/** Height of a menu row: the same in both states, so the icon column never moves. */
private val NavRailRowHeight = 42.dp
private val NavRailRowGap = 4.dp
private val NavRailRowPitch = NavRailRowHeight + NavRailRowGap

/**
 * The side menu, in one place.
 *
 * Collapsed it is a 72 dp icon rail; expanded the labelled panel grows to the right of it, over
 * the page. The icon column is the *same composition* in both states (same tile size, same
 * position, same active styling): opening the menu never re-lays-out or shifts the icons, it
 * only adds the label panel beside them.
 *
 * Both states are fed by the same [NavRailItem] list, and each menu row is drawn as one Row of
 * [icon][label], so the labels can never drift out of line with the icons. Pages that need a
 * different top offset, profile slot or wordmark pass a parameter instead of writing their own
 * menu.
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
    profile: NavRailProfile? = null,
    showWordmark: Boolean = true,
    expandedWidth: Dp = 196.dp,
    collapsedWidth: Dp = 72.dp,
    itemWidthExpanded: Dp = 138.dp,
    itemWidthCollapsed: Dp = 48.dp,
    headerTopPadding: Dp = 30.dp,
    contentTopPadding: Dp = 92.dp,
    bottomPadding: Dp = 8.dp,
    onRequestClose: () -> Unit = {},
    onInteraction: () -> Unit = {}
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val sidebarTokens = NuvioComponents.tokens.sidebar
    // The labelled panel is drawn to the right of the 72 dp icon column; the column itself keeps
    // its own width, padding and row geometry no matter which state the menu is in.
    val labelPanelWidth = expandedWidth
    val railWidth = if (expanded) collapsedWidth + labelPanelWidth else collapsedWidth

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(railWidth)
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = NuvioTheme.spacing.card.outer)
        ) {
            val mainItems = items.filter { !it.pinnedBottom }
            val pinnedItems = items.filter { it.pinnedBottom }
            val fitMenu = LocalSideMenuFit.current

            // The top band holds the wordmark (or the profile slot) in the label panel. It takes
            // the same room as the old content top inset, in both states, so the icons' vertical
            // layout is untouched when the panel opens.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(contentTopPadding)
            ) {
                if (expanded) {
                    Row(Modifier.fillMaxSize()) {
                        Spacer(Modifier.width(collapsedWidth))
                        Box(Modifier.fillMaxHeight().width(labelPanelWidth)) {
                            NavRailHeader(
                                itemWidth = itemWidthExpanded,
                                profile = profile,
                                showWordmark = showWordmark,
                                topPadding = headerTopPadding,
                                itemHeight = sidebarTokens.itemHeight
                            )
                        }
                    }
                }
            }

            // macOS-style nav: centre the page cluster between the header and the pinned
            // Settings row when every page fits. The room, the pitch and the centring are shared
            // by the icons and the labels: one cluster of rows, each row holding both.
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val room = maxHeight - 8.dp
                val menuTopPad = ((room - NavRailRowPitch * mainItems.size) / 2)
                    .coerceAtLeast(0.dp)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        // Room for the highlighted item, which grows a little.
                        .padding(vertical = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = menuTopPad)
                            .shrinkToFit(fitMenu, room, 0f),
                        verticalArrangement = Arrangement.spacedBy(NavRailRowGap),
                        horizontalAlignment = Alignment.Start
                    ) {
                        mainItems.forEach { item ->
                            NavRailRow(
                                item = item,
                                items = items,
                                state = state,
                                selected = selectedRoute == item.route,
                                expanded = expanded,
                                collapsedWidth = collapsedWidth,
                                labelPanelWidth = labelPanelWidth,
                                itemWidth = itemWidthCollapsed,
                                focusRequester = state.focusRequester(item.route),
                                onClick = { onItemClick(item) }
                            )
                        }
                    }
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(NavRailRowGap),
                horizontalAlignment = Alignment.Start
            ) {
                pinnedItems.forEach { item ->
                    NavRailRow(
                        item = item,
                        items = items,
                        state = state,
                        selected = selectedRoute == item.route,
                        expanded = expanded,
                        collapsedWidth = collapsedWidth,
                        labelPanelWidth = labelPanelWidth,
                        itemWidth = itemWidthCollapsed,
                        focusRequester = state.focusRequester(item.route),
                        onClick = { onItemClick(item) }
                    )
                }
            }
            Spacer(Modifier.height(bottomPadding))
        }
    }
}

/**
 * One menu row. The icon cell is always the 72 dp column, drawn exactly as the closed rail draws
 * it; the label cell is added to its right when the menu is open. Both are children of the same
 * Row, so a label always sits level with its icon.
 */
@Composable
private fun NavRailRow(
    item: NavRailItem,
    items: List<NavRailItem>,
    state: NavRailState,
    selected: Boolean,
    expanded: Boolean,
    collapsedWidth: Dp,
    labelPanelWidth: Dp,
    itemWidth: Dp,
    focusRequester: FocusRequester?,
    onClick: () -> Unit
) {
    key(item.route) {
        var rowFocused by remember { mutableStateOf(false) }
        // The highlight covers the icon and the label as one unit; the icon column is not a
        // separate chip. Selected is a quiet fill, focused is the stronger one.
        val rowFill by animateColorAsState(
            targetValue = when {
                rowFocused -> NuvioTheme.colors.FocusBackground
                selected -> Color.White.copy(alpha = 0.07f)
                else -> Color.Transparent
            },
            label = "navRailRowFill"
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(NavRailRowHeight)
                .padding(horizontal = 6.dp)
                .clip(NuvioTheme.shapes.navItem)
                .background(rowFill)
        ) {
            NavRailIconCell(
                label = item.label,
                iconRes = item.iconRes,
                icon = item.icon,
                selected = selected,
                badge = item.badge,
                itemWidth = itemWidth,
                modifier = Modifier.width(collapsedWidth).fillMaxHeight()
            )
            if (expanded) {
                NavRailLabelCell(
                    item = item,
                    items = items,
                    state = state,
                    selected = selected,
                    focusRequester = focusRequester,
                    modifier = Modifier.width(labelPanelWidth).fillMaxHeight(),
                    onClick = onClick,
                    onFocusChanged = { rowFocused = it }
                )
            }
        }
    }
}

/**
 * The icon half of a row: the closed rail's icon tile, at the same x and y in both states. Not
 * focusable and never a focus target, so opening the menu cannot change a single pixel of it.
 */
@Composable
private fun NavRailIconCell(
    label: String,
    iconRes: Int?,
    icon: ImageVector?,
    selected: Boolean,
    badge: Boolean,
    itemWidth: Dp,
    modifier: Modifier = Modifier
) {
    // The closed rail's geometry, exactly: the item's card starts 24 dp into the 72 dp column
    // (12 dp rail padding + the card's own 12 dp offset) and is one item wide.
    val iconTint = if (selected) NuvioTheme.colors.Secondary else NuvioTheme.colors.TextTertiary
    val selectedIconBrush = if (selected) NuvioTheme.palette.accentBrush() else null
    val tileIconSize = NuvioComponents.tokens.sidebar.iconSize
    val tileIconOffset = 13.dp
    Box(
        modifier = modifier.padding(start = 24.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .width(itemWidth)
                .fillMaxHeight()
                .semantics {
                    contentDescription = label
                    role = Role.Tab
                    this.selected = selected
                }
        ) {
            NavRailIcon(
                iconRes = iconRes,
                icon = icon,
                tint = iconTint,
                brush = selectedIconBrush,
                modifier = Modifier
                    .size(tileIconSize)
                    .align(Alignment.CenterStart)
                    .offset(x = tileIconOffset)
            )
            if (badge) {
                // Something is recording: a small red dot on the icon.
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = tileIconOffset + tileIconSize - 6.dp, y = (-9).dp)
                        .size(9.dp)
                        .background(Color(0xFFE53935), CircleShape)
                )
            }
        }
    }
}

/**
 * The label half of a row: the labelled panel's entry, to the right of the pinned icon column.
 * It is the focusable target (the icons never are), and its highlight is clipped to the panel so
 * it cannot touch the icon column.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun NavRailLabelCell(
    item: NavRailItem,
    items: List<NavRailItem>,
    state: NavRailState,
    selected: Boolean,
    focusRequester: FocusRequester?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onFocusChanged: (Boolean) -> Unit = {}
) {
    var isFocused by remember { mutableStateOf(false) }
    val itemShape = NuvioTheme.shapes.navItem
    val contentColor by animateColorAsState(
        targetValue = when {
            isFocused -> NuvioTheme.colors.TextPrimary
            selected -> NuvioTheme.colors.TextPrimary
            else -> NuvioTheme.colors.TextSecondary
        },
        label = "navRailLabelContent"
    )
    Card(
        onClick = onClick,
        modifier = modifier
            // Label sits close to its icon: the row already draws the fill, so the cell keeps
            // only a small end inset.
            .padding(start = 0.dp, end = 8.dp)
            .height(NavRailRowHeight)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            // Up / Down go to the item above / below, so the pinned row is reachable from the
            // last page item too.
            .focusProperties {
                val i = items.indexOfFirst { it.route == item.route }
                items.getOrNull(i + 1)
                    ?.let { n -> state.focusRequester(n.route)?.let { down = it } }
                if (i > 0) {
                    items.getOrNull(i - 1)
                        ?.let { p -> state.focusRequester(p.route)?.let { up = it } }
                }
            }
            .onFocusChanged { isFocused = it.hasFocus; onFocusChanged(it.hasFocus) },
        colors = CardDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.Transparent
        ),
        border = CardDefaults.border(
            border = androidx.tv.material3.Border.None,
            focusedBorder = androidx.tv.material3.Border(
                border = BorderStroke(NuvioStrokes.tokens.thin, Color.Transparent),
                shape = itemShape
            )
        ),
        shape = CardDefaults.shape(shape = itemShape),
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
            SidebarLabel(
                text = item.label,
                color = contentColor,
                textAlign = TextAlign.Start,
                key = item.label,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 2.dp, end = 10.dp)
            )
        }
    }
}

@Composable
private fun NavRailHeader(
    itemWidth: Dp,
    profile: NavRailProfile?,
    showWordmark: Boolean,
    topPadding: Dp,
    itemHeight: Dp
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NuvioTheme.spacing.card.outer)
    ) {
        Spacer(modifier = Modifier.height(topPadding))
        if (profile != null && profile.name.isNotEmpty()) {
            var isProfileFocused by remember { mutableStateOf(false) }
            val profileItemShape = NuvioTheme.shapes.navItem
            val profileLeadingInset = NuvioTheme.spacing.lg + NuvioTheme.spacing.xxs
            val profileAvatarSize = NuvioTheme.sizes.sidebar.leadingVisual
            val profileLabelStart = 60.dp
            val profileGapAfterAvatar =
                (profileLabelStart - profileLeadingInset - profileAvatarSize)
                    .coerceAtLeast(NuvioTheme.spacing.none)
            val profileBgColor =
                if (isProfileFocused) NuvioTheme.colors.FocusBackground else Color.Transparent
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .width(itemWidth)
                        .height(itemHeight)
                        .background(color = profileBgColor, shape = profileItemShape)
                        .onFocusChanged { isProfileFocused = it.isFocused }
                        .clickable { profile.onClick() }
                        .semantics { role = Role.Button },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.width(profileLeadingInset))
                    ProfileAvatarCircle(
                        name = profile.name,
                        colorHex = profile.colorHex,
                        size = profileAvatarSize,
                        avatarImageUrl = profile.avatarImageUrl,
                        imageCrossfade = false
                    )
                    Spacer(modifier = Modifier.width(profileGapAfterAvatar))
                    Text(
                        text = profile.name,
                        color = if (isProfileFocused) {
                            NuvioTheme.colors.TextPrimary
                        } else {
                            NuvioTheme.colors.TextSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else if (showWordmark) {
            BrandWordmark(
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            )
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
