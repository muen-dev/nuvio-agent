package com.nuvio.tv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import com.nuvio.tv.ui.components.ProfileAvatarCircle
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import com.nuvio.tv.SidebarLabel
import com.nuvio.tv.livetv.ui.LocalSideMenuFit
import com.nuvio.tv.livetv.ui.shrinkToFit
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
 * Geometry from the owner's reference capture (normalised to 1920 wide, dp = px / 2): a 36 dp
 * row pitch, a 22 px icon glyph (14 dp box), labels 56 dp from the panel's left edge and 11 sp
 * labels. The capture is cropped at the panel's left edge (the focus chip touches x=0), so the
 * icon inset here is the one the reference's own 24 dp tile implies.
 */
private val NavRailRowHeight = 40.dp
private val NavRailRowGap = 4.dp
private val NavRailRowPitch = NavRailRowHeight + NavRailRowGap
/** The icon glyph (the reference's icons are smaller than the page type). */
private val NavRailIconSize = 18.dp
/** Icon inset inside the icon cell, after the 6 dp highlight inset. */
private val NavRailIconInset = 12.dp
/** Horizontal room the row highlight keeps from the panel edge. */
private val NavRailRowInset = 6.dp
/** The reference's labels measure ~11 sp (16 px cap height at the 1920 normalisation). */
private val NavRailLabelSize = 16.sp
/** Space between the avatar and its name: the 36 dp icon inset + this gap is the label column. */
private val NavRailProfileGap = 8.dp

/**
 * The side menu, in one place.
 *
 * Collapsed it is a 62 dp icon rail; expanded the labelled panel grows to the right of it, over
 * the page. The icon column is the *same composition* in both states (same icon size, same
 * position, same active styling): opening the menu never re-lays-out or shifts the icons, it
 * only adds the label panel beside them.
 *
 * There is no wordmark or profile header above the items (the reference has none), and the list
 * is one continuous column: no separators. A page is never highlighted by a filled row; only
 * the D-pad focus draws the faint row tint the TV needs to show where it is.
 *
 * Both states are fed by the same [NavRailItem] list, and each menu row is drawn as one Row of
 * [icon][label], so the labels can never drift out of line with the icons.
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
    expandedWidth: Dp = 132.dp,
    collapsedWidth: Dp = 62.dp,
    contentTopPadding: Dp = 32.dp,
    bottomPadding: Dp = 8.dp,
    onRequestClose: () -> Unit = {},
    onInteraction: () -> Unit = {},
    /** The signed-in profile, shown as a small avatar at the top of the open panel. */
    profileName: String = "",
    profileColorHex: String = "#1E88E5",
    profileAvatarUrl: String? = null,
    onProfileClick: (() -> Unit)? = null
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // The labelled panel is drawn to the right of the icon column; the column itself keeps its
    // own width, padding and row geometry no matter which state the menu is in.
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

            // No wordmark: the menu has no brand header. A signed-in profile gets a small
            // avatar and its name at the top of the open panel (nothing in the collapsed rail,
            // which keeps the reference geometry). The avatar sits on the icons' left edge and
            // the name on the labels' left edge, so the header reads as a row of the menu:
            // 6 dp row inset + 12 dp icon inset = the icons; the 8 dp gap lands the name at the
            // label column (collapsedWidth - 6 dp).
            if (expanded && profileName.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .padding(
                            start = NavRailRowInset + NavRailIconInset,
                            top = 4.dp,
                            end = 8.dp,
                            bottom = 6.dp
                        )
                        .then(if (onProfileClick != null) Modifier.clickable { onProfileClick() } else Modifier),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileAvatarCircle(
                        name = profileName,
                        colorHex = profileColorHex,
                        size = 30.dp,
                        avatarImageUrl = profileAvatarUrl,
                        imageCrossfade = false
                    )
                    Spacer(Modifier.width(NavRailProfileGap))
                    Text(
                        text = profileName,
                        color = NuvioTheme.colors.TextSecondary,
                        fontSize = NavRailLabelSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
            // The small top band keeps the cluster off the very top of the screen in both states.
            Spacer(Modifier.height(contentTopPadding))

            // macOS-style nav: centre the page cluster between the top band and the pinned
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
 * One menu row. The icon cell is always the collapsed icon column, drawn exactly as the closed
 * rail draws it; the label cell is added to its right when the menu is open. Both are children of
 * the same Row, so a label always sits level with its icon.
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
    focusRequester: FocusRequester?,
    onClick: () -> Unit
) {
    key(item.route) {
        var rowFocused by remember { mutableStateOf(false) }
        // No fill marks the current page. Only the D-pad focus draws a tint, and it is very
        // light: a focus cue, never a pill or a filled row.
        val rowFill by animateColorAsState(
            targetValue = if (rowFocused) Color.White.copy(alpha = 0.06f) else Color.Transparent,
            label = "navRailRowFill"
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(NavRailRowHeight)
                .padding(horizontal = NavRailRowInset)
                .clip(NuvioTheme.shapes.navItem)
                .background(rowFill)
        ) {
            NavRailIconCell(
                label = item.label,
                iconRes = item.iconRes,
                icon = item.icon,
                selected = selected,
                focused = rowFocused,
                badge = item.badge,
                modifier = Modifier
                    .width(collapsedWidth - NavRailRowInset * 2)
                    .fillMaxHeight()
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
 * The icon half of a row: the collapsed rail's icon, at the same x and y in both states. Not
 * focusable and never a focus target, so opening the menu cannot change a single pixel of it.
 */
@Composable
private fun NavRailIconCell(
    label: String,
    iconRes: Int?,
    icon: ImageVector?,
    selected: Boolean,
    focused: Boolean,
    badge: Boolean,
    modifier: Modifier = Modifier
) {
    // The reference puts the icon tile flush to the panel edge: 12 dp of highlight inset, then
    // the 14 dp glyph; the label starts one icon column in, at 56 dp.
    val iconTint = when {
        focused -> NuvioTheme.colors.TextPrimary
        selected -> NuvioTheme.colors.Secondary
        else -> NuvioTheme.colors.TextTertiary
    }
    val selectedIconBrush = if (selected && !focused) NuvioTheme.palette.accentBrush() else null
    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(start = NavRailIconInset)
                .size(NavRailIconSize)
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
                modifier = Modifier.fillMaxSize()
            )
            if (badge) {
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
                fontSize = NavRailLabelSize,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 0.dp, end = 8.dp)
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
