package com.nuvio.tv.livetv.news

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import coil3.request.allowHardware
import com.nuvio.tv.livetv.ui.LoadingSpinner
import com.nuvio.tv.livetv.ui.LiveText
import com.nuvio.tv.livetv.record.LiveTvNotice
import com.nuvio.tv.ui.components.contentStartDp
import com.nuvio.tv.ui.theme.roomForText
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * The News page, built like the Sports hub: a full-bleed hero for the newest story, a row of
 * shortcut tiles, then Top stories with their photos and the live channels' rows.
 *
 * The channels come from the public iptv-org playlists (NewsCatalog / NewsFeed) and play in the
 * app's own player; the stories come from newsrooms' public feeds (NewsStories) and also play
 * in the app after the existing YouTube resolver extracts them (external YouTube is only a fallback).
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
    val scope = rememberCoroutineScope()
    var loadingVideoId by remember { mutableStateOf<String?>(null) }
    // Local: the market the typed ZIP belongs to (Prime opens the page on the market's station).
    val zip by viewModel.zip.collectAsStateWithLifecycle()
    val hidden by viewModel.hiddenRows.collectAsStateWithLifecycle()
    val market = remember(zip) { NewsLocal.marketOf(zip) }
    var zipOpen by remember { mutableStateOf(false) }
    val hero = remember(stories, topic.id, market) { newsHero(stories, topic, market) }
    val rows = remember(stories, topic.id, market, hidden) { newsRows(stories, topic, market, hidden) }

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

    val openStory: (NewsStory) -> Unit = { s ->
        if (!s.isVideo) {
            onPlay(s)
        } else if (loadingVideoId == null) {
            loadingVideoId = s.videoId
            LiveTvNotice.show("Resolving YouTube video…")
            scope.launch {
                val url = try {
                    viewModel.resolveVideoUrl(s)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
                loadingVideoId = null
                if (!url.isNullOrBlank()) {
                    onPlay(s.copy(url = url))
                } else {
                    LiveTvNotice.show("Couldn't play this video inside Nuvio — opening YouTube")
                    NewsWatchLaunch.open(context, s)
                }
            }
        }
    }
    val listState = remember { LazyListState() }
    LaunchedEffect(topicId) { listState.scrollToItem(0) }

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
            onRefresh = viewModel::refresh,
            resolving = hero?.let { it.isVideo && loadingVideoId == it.videoId } == true,
        )
        Column(Modifier.fillMaxWidth().weight(1f).padding(start = contentStartDp(), end = 28.dp)) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(20.dp.roomForText()), verticalAlignment = Alignment.CenterVertically) {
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
            Spacer(Modifier.height(5.dp))
            Row(
                Modifier.fillMaxWidth().height(TILE_HEIGHT),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NewsTopic.TILES.filter { it == NewsTopic.TOP || it.id !in hidden }.forEach { t ->
                    val detail = remember(stories, t.id, market) {
                        when {
                            t == NewsTopic.TOP -> topStories(stories).size.let { if (it == 1) "1 story" else "$it stories" }
                            t == NewsTopic.LOCAL -> market?.let { NewsLocal.placeOf(it) } ?: "Enter your ZIP"
                            else -> stories.count { it.isLive && it.inTopic(t) }.let { if (it == 1) "1 channel" else "$it channels" }
                        }
                    }
                    NewsShortcutTile(
                        icon = t.icon,
                        label = t.short,
                        detail = detail,
                        current = t == topic,
                        requester = tileReq(t.id),
                        onFocused = { level = LEVEL_TILES },
                        // Local asks for a ZIP the first time, and again when it's already picked.
                        onClick = {
                            if (t == NewsTopic.LOCAL && (market == null || topic == t)) zipOpen = true
                            topicId = t.id
                        },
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
            }
            Spacer(Modifier.height(14.dp))
            NewsRows(
                rows = rows,
                listState = listState,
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
    if (zipOpen) {
        ZipDialog(
            initial = zip,
            onDismiss = { zipOpen = false },
            onConfirm = { viewModel.setZip(it); zipOpen = false }
        )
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
    onRefresh: () -> Unit,
    resolving: Boolean = false,
) {
    val page = NuvioTheme.colors.Background
    Box(Modifier.fillMaxWidth().height(HERO_HEIGHT.roomForText(130.dp)).clipToBounds()) {
        if (story?.isVideo == true) {
            StoryPhoto(story, Modifier.fillMaxSize().alpha(0.80f), large = true)
        } else {
            // A live channel has a logo, not a photo: a lit studio blue fills the hero instead.
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(NewsLook.StudioDeep)
                    drawRect(
                        Brush.radialGradient(
                            listOf(NewsLook.Studio, Color.Transparent),
                            center = Offset(size.width * 0.84f, size.height * 0.35f),
                            radius = size.width * 0.50f
                        )
                    )
                }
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
                        1f to page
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
                        story?.let { if (it.isVideo) "${it.channelName.uppercase()}  ·  ${newsAgo(it.publishedMs, now).uppercase()}" else it.channelName.uppercase() }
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
                        ?: story?.let { it.channelName }
                        ?: if (state.loading) "Fetching the live news channels. This takes a moment." else "",
                    color = Color.White.copy(alpha = 0.66f),
                    size = 11.sp,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().height(30.dp.roomForText())
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // One button whatever the hero holds, so the highlight stays on it when the news arrives.
                    NewsPill(
                        label = when {
                            story == null -> "Refresh"
                            story.isVideo -> if (resolving) "Resolving video…" else "Watch video"
                            else -> "Watch live"
                        },
                        primary = true,
                        focusRequester = focus,
                        onFocused = onFocused,
                        onClick = if (story == null) onRefresh else onWatch
                    )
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
                Box(
                    Modifier
                        .width(HERO_ART_WIDTH)
                        .aspectRatio(CARD_RATIO)
                        .clip(RoundedCornerShape(14.dp))
                        .background(NewsLook.Card)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                ) {
                    if (story.isVideo) StoryPhoto(story, Modifier.fillMaxSize(), large = true)
                    else ChannelArt(story, Modifier.fillMaxSize().padding(28.dp), nameSize = 24)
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
            .height(34.dp.roomForText(16.dp))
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
    listState: LazyListState,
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
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        itemsIndexed(rows, key = { _, r -> r.key }) { _, row ->
            Column {
                Row(
                    Modifier.fillMaxWidth().height(22.dp.roomForText()).padding(start = 2.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                val cardsState = rowState(row.key)
                val lastOnRow = remember(row.key) { arrayOfNulls<String>(1) }
                LazyRow(
                    state = cardsState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRestorer {
                            val visible = cardsState.layoutInfo.visibleItemsInfo.map { it.index }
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

/** A 16:9 card: a story's photo under its headline, or a channel's whole logo above its name. */
@Composable
private fun NewsCard(
    story: NewsStory,
    now: Long,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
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
            .background(if (focused) NewsLook.CardFocused else NewsLook.Card)
            .then(
                if (focused) Modifier.border(2.dp, NuvioTheme.focusRing.brush(), shape)
                else Modifier.border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            )
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
    ) {
        if (story.isVideo) {
            StoryPhoto(story, Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(
                        Brush.verticalGradient(
                            0.28f to Color.Transparent,
                            0.56f to Color(0x0A0B0E).copy(alpha = 0.86f),
                            1f to Color(0x0A0B0E).copy(alpha = 0.98f)
                        )
                    )
                }
            )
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
        } else {
            ChannelArt(
                story,
                Modifier.fillMaxWidth().padding(start = 34.dp, end = 34.dp, top = 14.dp).height(54.dp).align(Alignment.TopCenter),
                nameSize = 15
            )
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
            ) {
                LiveText(story.title, color = Color.White, size = 11.sp, weight = FontWeight.Medium, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(4.dp).clip(CircleShape).background(NewsLook.Live))
                    Spacer(Modifier.width(5.dp))
                    LiveText("Live  ·  ${story.channelName}", color = Color.White.copy(alpha = 0.56f), size = 8.sp, maxLines = 1)
                }
            }
        }
    }
}

/** A story's photo. The big one first asks for YouTube's large picture, which not every video has. */
@Composable
private fun StoryPhoto(story: NewsStory, modifier: Modifier, large: Boolean = false) {
    var big by remember(story.videoId) { mutableStateOf(large) }
    AsyncImage(
        model = if (big) story.thumbnailUrl.replace("hqdefault", "maxresdefault") else story.thumbnailUrl,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = { big = false },
        modifier = modifier
    )
}

/**
 * A channel's logo, whole and with nothing cropped. Many are black on see-through: those are put
 * on a pale plate. A channel with no logo (or a dead link) shows its name instead of an empty card.
 */
@Composable
private fun ChannelArt(story: NewsStory, modifier: Modifier, nameSize: Int) {
    val url = story.thumbnailUrl
    var failed by remember(url) { mutableStateOf(url.isBlank() || com.nuvio.tv.livetv.ui.DeadLogos.isDead(url)) }
    var dark by remember(url) { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (failed) {
            Text(
                story.title,
                color = Color.White.copy(alpha = 0.82f),
                fontSize = nameSize.sp,
                lineHeight = (nameSize * 1.15f).sp,
                fontWeight = FontWeight.Medium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            AsyncImage(
                model = coil3.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                    .data(url)
                    .allowHardware(false)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onSuccess = { dark = isDarkLogo(it.result.image) },
                onError = {
                    failed = true
                    com.nuvio.tv.livetv.ui.DeadLogos.failed(url, it.result.throwable)
                },
                modifier = Modifier.fillMaxSize()
                    .then(
                        if (dark) Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFDDE1E5)).padding(6.dp)
                        else Modifier
                    )
            )
        }
    }
}

/** True for a see-through logo with enough near-black in it to vanish on a dark card (a 16 x 16 sample). */
private fun isDarkLogo(image: coil3.Image): Boolean = runCatching {
    val bitmap = (image as? coil3.BitmapImage)?.bitmap ?: return false
    var clear = 0; var solid = 0; var black = 0; var white = 0
    for (gx in 0 until 16) for (gy in 0 until 16) {
        val c = bitmap.getPixel((gx * 2 + 1) * bitmap.width / 32, (gy * 2 + 1) * bitmap.height / 32)
        if (android.graphics.Color.alpha(c) < 128) clear++ else {
            solid++
            val luma = 0.299f * android.graphics.Color.red(c) + 0.587f * android.graphics.Color.green(c) + 0.114f * android.graphics.Color.blue(c)
            if (luma < 48f) black++ else if (luma > 225f) white++
        }
    }
    clear > 12 && black > solid * 0.22f && black > white
}.getOrDefault(false)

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

/** "Updated 12 min ago  ·  1806 live channels", or what the last refresh is doing. */
private fun headerNote(state: NewsState, now: Long): String = when {
    state.refreshing -> "Refreshing…"
    state.updatedAt > 0 -> "Updated ${newsAgo(state.updatedAt, now)}  ·  " +
        if (state.channelCount == 1) "1 live channel" else "${state.channelCount} live channels"
    else -> ""
}

internal object NewsLook {
    val Card = Color(0xFF1B1F24)
    val CardFocused = Color(0xFF303D44)
    val Studio = Color(0xFF28465E)
    val StudioDeep = Color(0xFF10181F)
    val Dim = Color(0xFF8B90A0)
    val Live = Color(0xFFE53935)
    val Warn = Color(0xFFFFC46B)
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
internal fun ZipDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var unknown by remember { mutableStateOf(false) }
    // Only a ZIP some station covers is saved; an empty one goes back to every city.
    fun save(zip: String) {
        if (zip.isEmpty() || (zip.length == 5 && NewsLocal.marketOf(zip) != null)) onConfirm(zip) else unknown = true
    }
    var text by remember { mutableStateOf(initial) }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(360.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF131619))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LiveText("Your ZIP code", color = Color.White, size = 18.sp, weight = FontWeight.Medium)
            LiveText(
                if (unknown) "No free local station covers that ZIP. Check the five digits, or try a bigger city nearby."
                else "Local news comes from the station that covers this ZIP.",
                color = if (unknown) NewsLook.Warn else NewsLook.Dim,
                size = 11.sp
            )
            androidx.compose.foundation.text.BasicTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() }.take(5) },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { save(text) }),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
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
                ZipButton("Clear", onClick = { text = "" })
                ZipButton("Cancel", onClick = onDismiss)
                ZipButton("Save", onClick = { save(text) })
            }
        }
    }
}

@Composable
private fun ZipButton(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .height(36.dp)
            .clip(shape)
            .background(if (focused) Color.White else Color(0xFF232A2F))
            .onFocusChanged { focused = it.hasFocus }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        LiveText(
            label,
            color = if (focused) Color(0xFF0B0C0E) else Color.White,
            size = 12.sp,
            weight = FontWeight.Medium
        )
    }
}
