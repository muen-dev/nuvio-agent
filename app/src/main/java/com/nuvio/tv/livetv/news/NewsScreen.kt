package com.nuvio.tv.livetv.news

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.tv.livetv.ui.LoadingSpinner
import com.nuvio.tv.livetv.ui.LiveText
import com.nuvio.tv.ui.components.contentStartDp
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay

/*
 * The News page, built like the Sports hub: a full-bleed hero for the newest story, a row of
 * shortcut tiles (the topics plus Refresh), then each topic's stories as 16:9 cards.
 *
 * The channels come from the public iptv-org playlists (see NewsCatalog / NewsFeed) and are
 * played by the app's own player — no YouTube app and no sign-in involved.
 */

/** The hero is 200 dp, the same share of the screen Sports' hero uses at this screen height. */
private val HERO_HEIGHT = 200.dp
private val HERO_TEXT_WIDTH = 404.dp
private val HERO_ART_WIDTH = 270.dp
private val TILE_HEIGHT = 36.dp

/** A 16:9 story card: 200 dp wide, so four fit beside the 84 dp rail. */
private val CARD_WIDTH = 200.dp
private const val CARD_RATIO = 16f / 9f
private val CARD_GAP = 12.dp

private const val LEVEL_HERO = 0
private const val LEVEL_TILES = 1
private const val LEVEL_ROWS = 2

@Composable
fun NewsScreen(
    onPlay: (NewsStory) -> Unit = {},
    viewModel: NewsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()

    var topicId by rememberSaveable { mutableStateOf(NewsTopic.TOP.id) }
    val topic = NewsTopic.TILES.firstOrNull { it.id == topicId } ?: NewsTopic.TOP
    val stories = state.stories
    // The hero follows the filter, so picking Tech shows the newest Tech story above Tech's row.
    val context = androidx.compose.ui.platform.LocalContext.current
    // Local: the market the typed ZIP belongs to (Prime opens the page on the market's station).
    var market by remember { mutableStateOf(NewsLocal.marketOf(NewsLocal.zip(context))) }
    var zipOpen by remember { mutableStateOf(false) }
    val hero = remember(stories, topic.id, market) { newsHero(stories, topic, market) }
    val rows = remember(stories, topic.id, market) { newsRows(stories, topic, market) }

    // Focus: the hero -> the shortcuts -> a topic's cards; Back climbs one step at a time.
    val heroFocus = remember { FocusRequester() }
    val tileFocus = remember { HashMap<String, FocusRequester>() }
    val cardFocus = remember { HashMap<String, FocusRequester>() }
    fun tileReq(id: String) = tileFocus.getOrPut(id) { FocusRequester() }
    fun cardReq(key: String) = cardFocus.getOrPut(key) { FocusRequester() }
    var level by remember { mutableStateOf(LEVEL_HERO) }

    // Back climbs the page one level at a time (cards -> shortcuts -> hero) and then opens the
    // side menu, as Sports does. While the menu is open, Back is left to the app.
    val openSidebar = com.nuvio.tv.LocalOpenSidebar.current
    val sidebarOpen = com.nuvio.tv.LocalSidebarExpanded.current
    BackHandler(enabled = !sidebarOpen) {
        when (level) {
            LEVEL_ROWS -> {
                level = LEVEL_TILES
                runCatching { tileReq(topic.id).requestFocus() }
            }
            LEVEL_TILES -> {
                level = LEVEL_HERO
                runCatching { heroFocus.requestFocus() }
            }
            else -> openSidebar()
        }
    }

    LaunchedEffect(Unit) {
        // After the page has laid out (and the menu that opened it has closed).
        delay(80)
        runCatching { heroFocus.requestFocus() }
    }

    val openStory: (NewsStory) -> Unit = onPlay

    val rowStates = remember { HashMap<String, LazyListState>() }
    fun rowState(key: String) = rowStates.getOrPut(key) { LazyListState() }

    Column(
        Modifier
            .fillMaxSize()
            .background(NuvioTheme.colors.Background)
    ) {
        NewsHero(
            story = hero,
            state = state,
            now = now,
            emptyTitle = when {
                state.loading -> "Fetching the news…"
                stories.isNotEmpty() -> "Nothing in ${topic.label} yet"
                else -> "No stories yet"
            },
            focus = heroFocus,
            onFocused = { level = LEVEL_HERO },
            onWatch = { hero?.let(openStory) },
            onRefresh = viewModel::refresh
        )
        Column(Modifier.fillMaxWidth().weight(1f).padding(start = contentStartDp(), end = 28.dp)) {
            Row(Modifier.fillMaxWidth().height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                LiveText("News shortcuts", size = 18.sp, weight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                LiveText(
                    headerNote(state, now),
                    color = NewsLook.Dim,
                    size = 9.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 14.dp)
                )
            }
            Row(
                Modifier.fillMaxWidth().height(TILE_HEIGHT),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NewsTopic.TILES.forEach { t ->
                    val count = remember(stories, t.id) { stories.count { it.inTopic(t) } }
                    NewsShortcutTile(
                        icon = t.icon,
                        label = t.label,
                        detail = if (count == 1) "1 story" else "$count stories",
                        current = t == topic,
                        requester = tileReq(t.id),
                        onFocused = { level = LEVEL_TILES },
                        onClick = { topicId = t.id },
                        modifier = Modifier.weight(1f)
                    )
                }
                NewsShortcutTile(
                    icon = "↻",
                    label = "Refresh",
                    detail = when {
                        state.refreshing -> "Fetching…"
                        state.updatedAt > 0 -> newsAgo(state.updatedAt, now)
                        else -> "Now"
                    },
                    current = false,
                    requester = tileReq("refresh"),
                    onFocused = { level = LEVEL_TILES },
                    onClick = viewModel::refresh,
                    modifier = Modifier.weight(1f)
                )
                // Local: until a ZIP is set, the shelf offers to take one (Prime's market step).
                if (market == null) {
                    NewsShortcutTile(
                        icon = "⌂",
                        label = "Enter ZIP",
                        detail = "Local news",
                        current = false,
                        requester = tileReq("zip"),
                        onFocused = { level = LEVEL_TILES },
                        onClick = { zipOpen = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            NewsRows(
                rows = rows,
                now = now,
                state = state,
                rowState = ::rowState,
                requesterFor = ::cardReq,
                onFocused = { level = LEVEL_ROWS },
                onOpen = openStory,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

// ------------------------------------------------------------------ the hero

@Composable
private fun NewsHero(
    story: NewsStory?,
    state: NewsState,
    now: Long,
    emptyTitle: String,
    focus: FocusRequester,
    onFocused: () -> Unit,
    onWatch: () -> Unit,
    onRefresh: () -> Unit
) {
    val accent = story?.let { countryAccent(it.channelId) } ?: NuvioTheme.colors.Secondary
    val page = NuvioTheme.colors.Background
    Box(
        Modifier
            .fillMaxWidth()
            .height(HERO_HEIGHT)
            .drawBehind {
                // Without a picture (first load, offline and nothing cached) the hero still has
                // the channel's colour, not an empty black band.
                drawRect(
                    Brush.linearGradient(
                        0f to NewsLook.band(accent),
                        1f to NewsLook.band(accent).copy(alpha = 0.55f),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    )
                )
            }
    ) {
        if (story != null) {
            AsyncImage(
                model = story.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(0.62f)
            )
        }
        // The Sports hero's three scrims: left for the text, the top edge, and the bottom
        // dissolving into the page.
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(
                    Brush.horizontalGradient(
                        0f to Color(0x0B0C0E).copy(alpha = 0.96f),
                        0.30f to Color(0x0B0C0E).copy(alpha = 0.90f),
                        0.62f to Color(0x0B0C0E).copy(alpha = 0.44f),
                        0.86f to Color(0x0B0C0E).copy(alpha = 0.10f),
                        1f to Color.Transparent
                    )
                )
                drawRect(
                    Brush.verticalGradient(
                        0f to Color(0x090A0C).copy(alpha = 0.52f),
                        0.34f to Color.Transparent,
                        1f to page.copy(alpha = 0.92f)
                    )
                )
            }
        )
        Row(
            Modifier.fillMaxSize().padding(start = contentStartDp(), end = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.width(HERO_TEXT_WIDTH).padding(vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (story?.isLive == true) {
                        LiveBadge()
                        Spacer(Modifier.width(9.dp))
                    }
                    LiveText(
                        story?.let { "${it.channelName.uppercase()}  ·  ${newsAgo(it.publishedMs, now).uppercase()}" }
                            ?: "NEWS",
                        color = Color.White.copy(alpha = 0.70f),
                        size = 9.sp,
                        weight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = story?.title ?: emptyTitle,
                    color = Color.White,
                    fontSize = 30.sp,
                    lineHeight = 33.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.5).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                LiveText(
                    story?.summary?.takeIf { it.isNotBlank() }
                        ?: story?.let { "${it.channelName} · live" }
                        ?: if (state.loading) "Fetching the live news channels. This takes a moment." else "",
                    color = Color.White.copy(alpha = 0.66f),
                    size = 11.sp,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().height(30.dp)
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (story != null) {
                        NewsPill(
                            label = "Watch live",
                            primary = true,
                            focusRequester = focus,
                            onFocused = onFocused,
                            onClick = onWatch
                        )
                    } else {
                        NewsPill(
                            label = "Refresh",
                            primary = true,
                            focusRequester = focus,
                            onFocused = onFocused,
                            onClick = onRefresh
                        )
                    }
                    Spacer(Modifier.width(13.dp))
                    val status = when {
                        state.refreshing -> "Refreshing…"
                        state.error != null -> state.error
                        state.updatedAt > 0 -> "Updated ${newsAgo(state.updatedAt, now)}"
                        else -> ""
                    }
                    if (status.isNotBlank()) {
                        LiveText(
                            status,
                            color = if (state.error != null) NewsLook.Warn else Color.White.copy(alpha = 0.50f),
                            size = 9.sp,
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (story != null) {
                // A clean 16:9 window on the story the hero is about (the background is the same
                // picture, cropped and scrimmed; this one is the thumbnail as the feed gives it).
                Box(
                    Modifier
                        .width(HERO_ART_WIDTH)
                        .aspectRatio(CARD_RATIO)
                        .clip(RoundedCornerShape(14.dp))
                        .background(NewsLook.Card)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                ) {
                    AsyncImage(
                        model = story.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        Modifier.matchParentSize().drawBehind {
                            drawRect(
                                Brush.verticalGradient(
                                    0.45f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.62f)
                                )
                            )
                        }
                    )
                    Box(
                        Modifier.align(Alignment.Center).size(40.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("▶", color = Color.White, fontSize = 14.sp)
                    }
                    Text(
                        "▶ Live",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 9.dp, bottom = 7.dp)
                    )
                }
            }
        }
    }
}

/** The hero's primary button, drawn like Sports' hero pills (white primary, glass secondary). */
@Composable
private fun NewsPill(
    label: String,
    primary: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .height(34.dp)
            .graphicsLayer { val s = if (focused) 1.03f else 1f; scaleX = s; scaleY = s }
            .clip(shape)
            .background(if (focused) Color(0xE60B0C0E) else Color.Transparent)
            .then(if (focused) Modifier.border(2.dp, Color.White, shape) else Modifier)
            .padding(4.dp)
            .focusRequester(focusRequester)
            .clip(shape)
            .background(if (primary) Color(0xFFF2F4F6) else Color.White.copy(alpha = 0.09f))
            .then(if (primary) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = 0.26f), shape))
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (primary) {
                Text("▶", color = Color(0xFF0B0C0E), fontSize = 9.sp)
                Spacer(Modifier.width(6.dp))
            }
            Text(
                label,
                color = if (primary) Color(0xFF0B0C0E) else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

// ------------------------------------------------------------------ the shortcuts

@Composable
private fun NewsShortcutTile(
    icon: String,
    label: String,
    detail: String,
    current: Boolean,
    requester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier
            .height(TILE_HEIGHT)
            .graphicsLayer { val s = if (focused) 1.02f else 1f; scaleX = s; scaleY = s }
            .clip(shape)
            .background(
                if (focused) Color.White.copy(alpha = 0.11f)
                else if (current) Color.White.copy(alpha = 0.075f)
                else Color.White.copy(alpha = 0.045f)
            )
            .border(
                if (focused) NuvioTheme.focusRing.border(2.dp)
                else androidx.compose.foundation.BorderStroke(
                    1.dp,
                    Color.White.copy(alpha = if (current) 0.42f else 0.075f)
                ),
                shape
            )
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
            .focusRequester(requester)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(19.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center
        ) {
            LiveText(icon, color = Color.White.copy(alpha = 0.86f), size = 10.sp)
        }
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            LiveText(label, color = Color.White, size = 11.sp, weight = FontWeight.Medium, maxLines = 1)
            LiveText(
                detail,
                color = Color.White.copy(alpha = if (current) 0.60f else 0.44f),
                size = 8.sp,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(3.dp))
        LiveText("›", color = Color.White.copy(alpha = 0.34f), size = 10.sp)
    }
}

// ------------------------------------------------------------------ the topic rows

@OptIn(ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun NewsRows(
    rows: List<NewsRow>,
    now: Long,
    state: NewsState,
    rowState: (String) -> LazyListState,
    requesterFor: (String) -> FocusRequester,
    onFocused: () -> Unit,
    onOpen: (NewsStory) -> Unit,
    modifier: Modifier = Modifier
) {
    val hasStories = rows.any { it.stories.isNotEmpty() }
    if (!hasStories) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (state.loading) {
                    LoadingSpinner()
                    Spacer(Modifier.height(10.dp))
                    LiveText("Reading the news playlists…", color = NewsLook.Dim, size = 12.sp)
                } else {
                    LiveText(
                        state.error ?: "No stories in this topic yet.",
                        color = if (state.error != null) NewsLook.Warn else NewsLook.Dim,
                        size = 12.sp,
                        maxLines = 3
                    )
                    Spacer(Modifier.height(6.dp))
                    LiveText("Use Refresh, or pick another topic above.", color = NewsLook.Dim, size = 9.sp)
                }
            }
        }
        return
    }
    LazyColumn(
        state = remember { LazyListState() },
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(rows, key = { _, r -> r.key }) { _, row ->
            Column {
                Row(
                    Modifier.fillMaxWidth().height(22.dp).padding(start = 2.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(5.dp).clip(CircleShape)
                            .background(row.stories.firstOrNull()?.let { countryAccent(it.channelId) } ?: Color.White.copy(alpha = 0.4f))
                    )
                    Spacer(Modifier.width(7.dp))
                    LiveText(row.title, color = Color.White, size = 18.sp, weight = FontWeight.Medium, maxLines = 1)
                    Spacer(Modifier.weight(1f))
                    LiveText(
                        row.note,
                        color = NewsLook.Dim,
                        size = 9.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 14.dp)
                    )
                }
                if (row.stories.isEmpty()) {
                    Row(Modifier.padding(start = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        LiveText("Nothing from this topic yet.", color = NewsLook.Dim, size = 10.sp)
                        Spacer(Modifier.width(10.dp))
                        LiveText("↻ Refresh", color = Color.White.copy(alpha = 0.7f), size = 9.sp)
                    }
                    return@Column
                }
                val listState = rowState(row.key)
                val lastOnRow = remember(row.key) { arrayOfNulls<String>(1) }
                LazyRow(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRestorer {
                            val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }
                            val remembered = lastOnRow[0]?.let { id -> row.stories.indexOfFirst { it.videoId == id } }
                                ?.takeIf { it >= 0 && it in visible }
                            val index = remembered ?: visible.firstOrNull()
                            index?.let { requesterFor(cardKey(row.key, row.stories[it].videoId)) }
                                ?: FocusRequester.Default
                        }
                        .focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(CARD_GAP),
                    contentPadding = PaddingValues(start = 2.dp, end = 320.dp, top = 2.dp, bottom = 4.dp)
                ) {
                    itemsIndexed(row.stories, key = { _, s -> s.videoId }) { _, story ->
                        NewsCard(
                            story = story,
                            now = now,
                            modifier = Modifier
                                .focusRequester(requesterFor(cardKey(row.key, story.videoId)))
                                .onFocusChanged { if (it.isFocused) lastOnRow[0] = story.videoId },
                            onFocused = onFocused,
                            onClick = { onOpen(story) }
                        )
                    }
                }
            }
        }
    }
}

/** A story as a 16:9 card: the feed's thumbnail, a LIVE badge if the title says LIVE, and the title, channel and time over a scrim. */
@Composable
private fun NewsCard(
    story: NewsStory,
    now: Long,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val accent = runCatching { countryAccent(story.channelId) }.getOrElse { Color(0xFF2B303B) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .width(CARD_WIDTH)
            .aspectRatio(CARD_RATIO)
            .graphicsLayer {
                val s = if (focused) 1.03f else 1f
                scaleX = s; scaleY = s
            }
            .clip(shape)
            .background(NewsLook.Card)
            .then(
                if (focused) Modifier.border(2.dp, NuvioTheme.focusRing.brush(), shape)
                else Modifier.border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            )
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
    ) {
        // The channel's colour behind the picture: offline with nothing cached, the card is still
        // a recognisable tile rather than a black rectangle.
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(
                    Brush.linearGradient(
                        0f to NewsLook.band(accent),
                        1f to Color(0xFF101218),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    )
                )
            }
        )
        AsyncImage(
            model = story.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(
                    Brush.verticalGradient(
                        0.22f to Color.Transparent,
                        0.55f to Color(0x0A0B0E).copy(alpha = 0.78f),
                        1f to Color(0x0A0B0E).copy(alpha = 0.98f)
                    )
                )
            }
        )
        if (story.isLive) {
            Box(Modifier.padding(6.dp)) { LiveBadge() }
        }
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 7.dp)
        ) {
            Text(
                story.title,
                color = Color.White,
                fontSize = 11.5.sp,
                lineHeight = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            LiveText(
                "${story.channelName}  ·  ${newsAgo(story.publishedMs, now)}",
                color = Color.White.copy(alpha = 0.66f),
                size = 8.sp,
                maxLines = 1
            )
        }
        if (focused) {
            Text(
                "▶",
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 7.dp, top = 6.dp)
            )
        }
    }
}

@Composable
private fun LiveBadge() {
    Row(
        Modifier.clip(RoundedCornerShape(2.dp)).background(NewsLook.Live)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(4.dp).clip(CircleShape).background(Color.White))
        Spacer(Modifier.width(4.dp))
        LiveText("LIVE", color = Color.White, size = 7.sp, weight = FontWeight.Medium)
    }
}

// ------------------------------------------------------------------ text helpers

private fun cardKey(rowKey: String, videoId: String): String = "$rowKey|$videoId"

/** "Updated 12 min ago  ·  315 stories  ·  21 channels", or what the last refresh is doing. */
private fun headerNote(state: NewsState, now: Long): String = when {
    state.refreshing -> "Refreshing…"
    state.updatedAt > 0 -> buildString {
        append("Updated ").append(newsAgo(state.updatedAt, now))
        append("  ·  ").append(state.stories.size).append(if (state.stories.size == 1) " story" else " stories")
        append("  ·  ").append(state.channelCount).append(if (state.channelCount == 1) " channel" else " channels")
    }
    else -> "No stories yet"
}

internal object NewsLook {
    val Card = Color(0xFF171A21)
    val Dim = Color(0xFF8B90A0)
    val Live = Color(0xFFE53935)
    val Warn = Color(0xFFFFC46B)

    /** A channel colour made dark enough for white text over it. */
    fun band(c: Color): Color {
        val r = c.red * 255f; val g = c.green * 255f; val b = c.blue * 255f
        val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        val k = if (luma > 0.5f) 0.52f else if (luma > 0.25f) 0.30f else 0.10f
        return Color(
            red = c.red * (1f - k),
            green = c.green * (1f - k),
            blue = c.blue * (1f - k),
            alpha = 1f
        )
    }
}

/** "just now", "12 min ago", "3 h ago", "2 days ago". */
internal fun newsAgo(atMs: Long, nowMs: Long): String {
    if (atMs <= 0L) return "never"
    val delta = (nowMs - atMs).coerceAtLeast(0L)
    val min = delta / 60_000L
    return when {
        min < 1 -> "just now"
        min < 60 -> "$min min ago"
        min < 24 * 60 -> "${min / 60} h ago"
        else -> {
            val days = min / (24 * 60)
            if (days == 1L) "1 day ago" else "$days days ago"
        }
    }
}
/**
 * The ZIP step: type a ZIP, and the page opens on that ZIP market's own station next load.
 * Kept as a plain dialog so it works with the TV remote's keyboard.
 */
@Composable
private fun ZipDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(360.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF16181C))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LiveText("Your ZIP code", color = Color.White, size = 18.sp, weight = FontWeight.Medium)
            LiveText(
                "Local news comes from the station that covers this ZIP.",
                color = NewsLook.Dim,
                size = 11.sp
            )
            androidx.compose.foundation.text.BasicTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() }.take(5) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = Color.White,
                    fontSize = 20.sp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(field)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF22262E))
                    .padding(14.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ZipButton("Start over", primary = false, onClick = { text = "" })
                ZipButton("Cancel", primary = false, onClick = onDismiss)
                ZipButton("Save", primary = true, onClick = { onConfirm(text) })
            }
        }
    }
}

@Composable
private fun ZipButton(label: String, primary: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .height(36.dp)
            .clip(shape)
            .background(if (primary) Color.White else Color(0xFF2A2F38))
            .onFocusChanged { focused = it.hasFocus }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        LiveText(
            label,
            color = if (primary) Color(0xFF0B0C0E) else Color.White,
            size = 12.sp,
            weight = FontWeight.Medium
        )
    }
}
