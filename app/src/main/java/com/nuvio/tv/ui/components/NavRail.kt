package com.nuvio.tv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.TransformOrigin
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
import com.nuvio.tv.ui.theme.NuvioMotion
import com.nuvio.tv.ui.theme.NuvioStrokes
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.accentBrush
import com.nuvio.tv.ui.util.rememberRawSvgPainter

/**
 * One entry in the side menu.
 *
 * Sections are marked with [sectionStart] (a thin rule above the item) and the
 * Settings entry is [pinnedBottom], so the rail can render the same list for
 * every page without route-specific branches.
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
    /** A thin line above this item (it starts a new part of the menu). */
    val sectionStart: Boolean = false,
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

/**
 * The side menu, in one place.
 *
 * Collapsed it is a 72 dp icon rail; expanded it is the 196 dp labelled panel.
 * Both states are the same composition: the icons, labels, active/selected
 * styling, badge dots, section rules and the pinned Settings row all come from
 * the same [NavRailItem] list. Pages that need a different top offset, profile
 * slot or wordmark pass a parameter instead of writing their own menu.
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
    val railWidth = if (expanded) expandedWidth else collapsedWidth
    val itemWidth by animateDpAsState(
        targetValue = if (expanded) itemWidthExpanded else itemWidthCollapsed,
        animationSpec = tween(
            durationMillis = NuvioMotion.tokens.durations.fast,
            easing = NuvioMotion.tokens.easings.standard
        ),
        label = "navRailItemWidth"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(railWidth)
            .background(NuvioTheme.colors.Background)
            .padding(
                horizontal = NuvioTheme.spacing.card.outer,
                vertical = NuvioTheme.spacing.card.outer
            )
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
        if (expanded) {
            NavRailHeader(
                itemWidth = itemWidth,
                profile = profile,
                showWordmark = showWordmark,
                topPadding = headerTopPadding,
                itemHeight = sidebarTokens.itemHeight
            )
        }

        // One menu for every page: sections stay in list order, Settings is pinned
        // to the bottom no matter what else the page adds.
        val mainItems = items.filter { !it.pinnedBottom }
        val pinnedItems = items.filter { it.pinnedBottom }
        val itemPitch = 46.dp
        val itemGap = 4.dp

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxSize()
                .padding(top = contentTopPadding, bottom = bottomPadding)
        ) {
            val fitMenu = LocalSideMenuFit.current
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val room = maxHeight - 8.dp
                // macOS-style nav: centre the page cluster between the header and
                // the pinned Settings row when every page fits.
                val menuTopPad = ((room - itemPitch * mainItems.size) / 2)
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
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(itemGap),
                        horizontalAlignment = Alignment.Start
                    ) {
                        mainItems.forEach { item ->
                            NavRailEntry(
                                item = item,
                                items = items,
                                state = state,
                                selected = selectedRoute == item.route,
                                expanded = expanded,
                                itemWidth = itemWidth,
                                focusRequester = state.focusRequester(item.route),
                                onClick = { onItemClick(item) }
                            )
                        }
                    }
                }
            }
            Column(
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(itemGap),
                horizontalAlignment = Alignment.Start
            ) {
                pinnedItems.forEach { item ->
                    NavRailEntry(
                        item = item,
                        items = items,
                        state = state,
                        selected = selectedRoute == item.route,
                        expanded = expanded,
                        itemWidth = itemWidth,
                        focusRequester = state.focusRequester(item.route),
                        onClick = { onItemClick(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.NavRailHeader(
    itemWidth: Dp,
    profile: NavRailProfile?,
    showWordmark: Boolean,
    topPadding: Dp,
    itemHeight: Dp
) {
    Column(
        modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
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
private fun NavRailEntry(
    item: NavRailItem,
    items: List<NavRailItem>,
    state: NavRailState,
    selected: Boolean,
    expanded: Boolean,
    itemWidth: Dp,
    focusRequester: FocusRequester?,
    onClick: () -> Unit
) {
    key(item.route) {
        Column {
            if (item.sectionStart) {
                Box(
                    modifier = Modifier
                        .offset(x = NuvioTheme.spacing.md)
                        .width(itemWidth)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.14f))
                )
            }
            NavRailButton(
                label = item.label,
                iconRes = item.iconRes,
                icon = item.icon,
                selected = selected,
                expanded = expanded,
                badge = item.badge,
                onClick = onClick,
                modifier = Modifier
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    // Up / Down go to the item above / below, so the pinned row is
                    // reachable from the last page item too.
                    .focusProperties {
                        val i = items.indexOfFirst { it.route == item.route }
                        items.getOrNull(i + 1)
                            ?.let { n -> state.focusRequester(n.route)?.let { down = it } }
                        if (i > 0) {
                            items.getOrNull(i - 1)
                                ?.let { p -> state.focusRequester(p.route)?.let { up = it } }
                        }
                    }
                    .width(itemWidth)
                    .offset(x = NuvioTheme.spacing.md)
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun NavRailButton(
    label: String,
    iconRes: Int?,
    icon: ImageVector?,
    selected: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    badge: Boolean = false,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val itemShape = NuvioTheme.shapes.navItem
    val backgroundColor by animateColorAsState(
        targetValue = when {
            isFocused -> NuvioTheme.colors.FocusBackground
            else -> Color.Transparent
        },
        label = "navRailItemBackground"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            isFocused -> NuvioTheme.colors.TextPrimary
            expanded && selected -> NuvioTheme.colors.TextPrimary
            else -> NuvioTheme.colors.TextSecondary
        },
        label = "navRailItemContent"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            isFocused -> NuvioTheme.colors.TextPrimary
            expanded && selected -> NuvioTheme.colors.OnSecondary
            selected -> NuvioTheme.colors.Secondary
            !expanded -> NuvioTheme.colors.TextTertiary
            else -> NuvioTheme.colors.TextSecondary
        },
        label = "navRailItemIconTint"
    )
    val selectedCollapsedIconBrush = if (selected && !expanded) {
        NuvioTheme.palette.accentBrush()
    } else {
        null
    }
    val itemScale by animateFloatAsState(
        targetValue = if (isFocused && expanded) 1.1f else 1f,
        animationSpec = tween(
            durationMillis = NuvioMotion.tokens.durations.fast,
            easing = NuvioMotion.tokens.easings.standard
        ),
        label = "navRailItemScale"
    )

    val tileSize = if (expanded) 24.dp else 36.dp
    val tileRadius = if (expanded) 6.5.dp else 10.dp
    val tileOffset = if (expanded) 4.5.dp else 6.dp
    val tileIconSize = if (expanded) 14.dp else NuvioComponents.tokens.sidebar.iconSize
    val tileIconOffset = if (expanded) 9.5.dp else 13.dp
    val labelStart = if (expanded) 45.dp else 54.dp
    val labelSize = if (expanded) 12.sp else null

    Card(
        onClick = onClick,
        modifier = modifier
            .height(if (expanded) NuvioComponents.tokens.sidebar.itemHeight else 42.dp)
            .graphicsLayer {
                scaleX = itemScale
                scaleY = itemScale
                transformOrigin = TransformOrigin.Center
            }
            .focusProperties { canFocus = expanded }
            .onFocusChanged { isFocused = it.hasFocus },
        colors = CardDefaults.colors(
            containerColor = backgroundColor,
            focusedContainerColor = backgroundColor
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
                    contentDescription = label
                    role = Role.Tab
                    this.selected = selected
                }
        ) {
            if (expanded && selected) {
                // Active page: a white rounded tile behind the icon.
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = tileOffset)
                        .size(tileSize)
                        .background(
                            Color(0xFFF2F4F6),
                            RoundedCornerShape(tileRadius)
                        )
                )
            }
            NavRailIcon(
                iconRes = iconRes,
                icon = icon,
                tint = if (expanded && selected) Color(0xFF0B0C0E) else iconTint,
                brush = selectedCollapsedIconBrush,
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
            if (expanded) {
                SidebarLabel(
                    text = label,
                    color = contentColor,
                    textAlign = TextAlign.Start,
                    key = label,
                    fontSize = labelSize,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = labelStart, end = 14.dp)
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
