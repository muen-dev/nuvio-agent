/*
 * This file is part of the Nuvio Agent fork.
 *
 * The guide rendering method here is adapted from OpenTV v0.14.10 (GuideGrid.kt and
 * GuideTimeline.kt), Copyright (C) 2026 The OpenTV Contributors, licensed GPL-3.0-or-later.
 * It is a gated spike: the normal Nuvio Live TV guide remains the default path.
 */
package com.nuvio.tv.livetv.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.livetv.model.ChannelGroup
import com.nuvio.tv.livetv.model.EpgProgram
import com.nuvio.tv.livetv.model.LiveChannel
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/*
 * The guide's clock. The old Nuvio guide handed every row a clock that changes each minute;
 * this spike keeps the same rule: a minute tick must not invalidate rows during a scroll.
 */
private const val OT_MINUTE_MS = 60_000L
private const val OT_HALF_HOUR_MS = 30L * 60L * 1000L
private const val OT_WINDOW_MS = 6L * 60L * 60L * 1000L
private const val OT_HOURS_IN_WINDOW = 6
private const val OT_MINUTE_DP = 4f
private val OT_CHANNEL_COLUMN = 240.dp
private val OT_COLUMN_GAP = 4.dp
private val OT_HALF_HOUR_WIDTH = (30 * OT_MINUTE_DP).dp
// One-line default: 34.dp rows + a 2.dp gap = 36.dp pitch -> 8 channels. Two-line mode uses
// 44.dp rows + 2.dp gap = 46.dp pitch and a shorter preview, so exactly 7 channels fit.
private val OT_ROW_HEIGHT = 34.dp
private val OT_ROW_HEIGHT_TWO_LINE = 44.dp
private val OT_ROW_GAP = 2.dp
private val OT_HEADER_HEIGHT = 28.dp
private val OT_PREVIEW_HEIGHT = 220.dp
private val OT_PREVIEW_HEIGHT_TWO_LINE = 192.dp
private val OT_EMPTY_STRIP_WIDTH = (OT_WINDOW_MS / 60000f * OT_MINUTE_DP).dp

private fun otFloorHalfHour(ms: Long) = ms - Math.floorMod(ms, OT_HALF_HOUR_MS)

/** One piece of a row's programme strip, in whole pixels from the window start. */
@Immutable
private sealed interface OtSlot {
    val widthPx: Int

    @Immutable
    data class Gap(override val widthPx: Int) : OtSlot

    @Immutable
    data class Block(val index: Int, val startPx: Int, val endPx: Int) : OtSlot {
        override val widthPx: Int get() = endPx - startPx
    }
}

@Immutable
private data class OtSpan(val fromPx: Int, val toPx: Int)

private data class OpenTvProgrammeTarget(val channel: LiveChannel, val programme: EpgProgram)

/**
 * Arithmetic behind the OpenTV guide strip, kept out of Compose.
 *
 * Blocks are placed at absolute pixel offsets from the window start. Only the blocks around
 * the visible span (and the focused one) are composed; the rest of the strip still keeps its
 * full width. This is the part of OpenTV's method the spike is testing.
 */
private object OtStrip {
    private const val SPAN_NEIGHBOURS = 1
    private const val FOCUS_NEIGHBOURS = 3

    fun px(dp: Float, density: Float): Int = (dp * density).roundToInt()

    fun layout(
        starts: List<Long>,
        ends: List<Long>,
        windowStartMillis: Long,
        minuteDp: Float,
        minBlockDp: Float,
        density: Float,
    ): List<OtSlot> {
        val slots = ArrayList<OtSlot>(starts.size * 2)
        var cursor = windowStartMillis
        var x = 0f
        var lastEndPx = 0
        var debt = 0f
        for (i in starts.indices) {
            val start = starts[i].coerceAtLeast(windowStartMillis)
            val gap = widthDp(cursor, start, minuteDp)
            val repaid = minOf(debt, gap)
            debt -= repaid
            x += gap - repaid
            val end = ends[i]
            val trueWidth = widthDp(start, end, minuteDp)
            val drawn = maxOf(trueWidth, minBlockDp)
            debt += drawn - trueWidth
            val startPx = px(x, density)
            val endPx = px(x + drawn, density)
            if (startPx > lastEndPx) slots += OtSlot.Gap(startPx - lastEndPx)
            slots += OtSlot.Block(i, startPx, endPx)
            lastEndPx = endPx
            x += drawn
            cursor = end
        }
        return slots
    }

    fun span(scrollPx: Int, viewportPx: Int): OtSpan? {
        if (viewportPx <= 0) return null
        val step = maxOf(1, viewportPx / 4)
        val snapped = scrollPx / step * step
        return OtSpan(snapped - step, snapped + viewportPx + 2 * step)
    }

    fun toCompose(slots: List<OtSlot>, span: OtSpan?, focusedIndex: Int = -1): List<OtSlot.Block> {
        val blocks = slots.filterIsInstance<OtSlot.Block>()
        if (span == null) return blocks
        val first = blocks.indexOfFirst { it.endPx > span.fromPx }
        val last = blocks.indexOfLast { it.startPx < span.toPx }
        val from = if (first < 0) blocks.size - 1 else first - SPAN_NEIGHBOURS
        val to = if (last < 0) 0 else last + SPAN_NEIGHBOURS
        val focusFrom = focusedIndex - FOCUS_NEIGHBOURS
        val focusTo = focusedIndex + FOCUS_NEIGHBOURS
        return blocks.filter { it.index in from..to || (focusedIndex >= 0 && it.index in focusFrom..focusTo) }
    }

    fun totalWidthPx(slots: List<OtSlot>): Int =
        (slots.lastOrNull { it is OtSlot.Block } as OtSlot.Block?)?.endPx ?: 0

    private fun widthDp(fromMillis: Long, toMillis: Long, minuteDp: Float): Float {
        val minutes = ((toMillis - fromMillis) / OT_MINUTE_MS).coerceAtLeast(0)
        return minutes * minuteDp
    }
}

/**
 * Feature-gated guide adapter spike. Data, groups, programme listings and the player still
 * belong to Nuvio's LiveTvViewModel. Only the guide/layout layer is replaced.
 *
 * The shared LivePlayerSurface is drawn over the info pane's preview box and grows to the
 * whole screen for full screen. Row OK uses Nuvio's preview + fullscreen request. Still NOT
 * ported: program-cell focus/click actions, reminders, recording/catch-up menus, search, and
 * full row-menu parity.
 */
@Composable
internal fun OpenTvGuideSpikeScreen(
    viewModel: LiveTvViewModel,
    onOpenFullscreen: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenRecordings: () -> Unit = {},
    onFindInNuvio: () -> Unit = {},
    onOpenNuvioSearch: () -> Unit = onFindInNuvio,
    onOpenMultiview: () -> Unit = {},
    onOpenSportsMultiview: (Int) -> Unit = {},
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val programs by viewModel.programs.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val user by viewModel.userState.collectAsStateWithLifecycle()
    val pictureShapes by viewModel.pictureShapes.collectAsStateWithLifecycle()
    val playlistNames by viewModel.playlistNames.collectAsStateWithLifecycle()
    val collapsedPlaylists by viewModel.collapsedPlaylists.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val sharedScroll = rememberScrollState() // horizontal timeline shared by all rows
    val firstFocus = remember { FocusRequester() }
    val focusedKey = remember { mutableStateOf<String?>(null) }
    var groupsOpen by remember { mutableStateOf(false) }
    var focusEpoch by remember { mutableIntStateOf(0) }
    var fullscreen by remember { mutableStateOf(false) }
    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    var previewBounds by remember { mutableStateOf<Rect?>(null) }
    var programmeTarget by remember { mutableStateOf<OpenTvProgrammeTarget?>(null) }

    DisposableEffect(Unit) {
        viewModel.playback.attach()
        onDispose {
            viewModel.playback.detach()
            LiveTvFullscreen.active.value = false
        }
    }
    PauseLiveTvInBackground(viewModel.playback)
    LaunchedEffect(fullscreen) { LiveTvFullscreen.active.value = fullscreen }
    // The legacy onOpenFullscreen route raises this request and returns to live_tv. Consume it
    // here for the adapter, exactly as the normal guide body does for its embedded full screen.
    val fullscreenRequests by LiveTvFullscreen.requests.collectAsStateWithLifecycle()
    LaunchedEffect(fullscreenRequests) {
        if (!LiveTvFullscreen.pending) return@LaunchedEffect
        LiveTvFullscreen.pending = false
        delay(80)
        fullscreen = true
    }
    BackHandler(enabled = fullscreen) {
        fullscreen = false
        if (!settings.showPreview) viewModel.playback.stop()
    }
    // honour the Settings -> Live TV -> Guide -> Live preview toggle while the guide is open
    LaunchedEffect(settings.showPreview) {
        if (!settings.showPreview && !fullscreen &&
            viewModel.playbackState.value.channelKey != null) {
            viewModel.playback.stop()
        }
    }
    // Same preload intent as the normal guide: rows that scroll into view later shouldn't
    // suddenly have to fetch their listings on the scroll path.
    LaunchedEffect(ui.selectedGroupId, ui.channels.size) {
        delay(350)
        viewModel.ensureGroupFullRange(ui.channels.map { it.key })
    }

    // Focus the first channel after a group change or after the group chooser closes. This is
    // deliberately only on explicit group/epoch changes, never on every recomposition.
    LaunchedEffect(ui.selectedGroupId, ui.channels.firstOrNull()?.key, groupsOpen, focusEpoch) {
        if (!groupsOpen && ui.channels.isNotEmpty()) {
            delay(70)
            // Closing the group folder panel returns to the channel row you were on; a group
            // change cleared focusedKey in onPick, so that case still lands at the top.
            val restoreIndex = ui.channels.indexOfFirst { it.key == focusedKey.value }.coerceAtLeast(0)
            runCatching { listState.scrollToItem(restoreIndex) }
            waitForAFrame()
            runCatching { firstFocus.requestFocus() }
        }
    }

    val windowStart = remember(now) { otFloorHalfHour(now) }
    val channels = ui.channels
    val guideFocusIndex = channels.indexOfFirst { it.key == focusedKey.value }.coerceAtLeast(0)
    val twoLineGuide = settings.twoLineGuide
    val guidePreviewHeight = if (twoLineGuide) OT_PREVIEW_HEIGHT_TWO_LINE else OT_PREVIEW_HEIGHT
    val groupTitle = ui.groups.firstOrNull { it.id == ui.selectedGroupId }?.title ?: "All channels"
    val density = LocalDensity.current.density
    val screenWidthPx = LocalContext.current.resources.displayMetrics.widthPixels
    val stripSpan = remember(sharedScroll, screenWidthPx) {
        derivedStateOf {
            OtStrip.span(sharedScroll.value, sharedScroll.viewportSize.takeIf { it > 0 } ?: screenWidthPx)
        }
    }

    Box(
        Modifier.fillMaxSize().background(NuvioTheme.colors.Background)
            .onGloballyPositioned { rootBounds = it.boundsInRoot() },
    ) {
        // The groups folder panel now overlays the live guide (drawn later, above the video),
        // like the normal guide's group column. The guide stays behind it.
        Column(Modifier.fillMaxSize()) {
                OpenTvInfoPane(
                    channels = channels,
                    programs = programs,
                    focusedKey = focusedKey,
                    now = now,
                    groupTitle = groupTitle,
                    livePreviewEnabled = settings.showPreview,
                    previewHeight = guidePreviewHeight,
                    onPreviewBounds = { previewBounds = it },
                )
                Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp)) {
                    OpenTvTimeHeader(
                        windowStartMillis = windowStart,
                        nowMillis = now,
                        scroll = sharedScroll,
                        use24Hour = settings.use24HourClock,
                    )
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 0.dp),
                            verticalArrangement = Arrangement.spacedBy(OT_ROW_GAP),
                        ) {
                            itemsIndexed(channels, key = { _, channel -> channel.key }) { index, channel ->
                                OpenTvGuideRow(
                                channel = channel,
                                programmes = programs[channel.key].orEmpty(),
                                windowStartMillis = windowStart,
                                nowMillis = now,
                                span = stripSpan.value,
                                scroll = sharedScroll,
                                firstFocus = if (index == guideFocusIndex) firstFocus else null,
                                isPlaying = playback.channelKey == channel.key,
                                isFavourite = channel.key in user.favorites,
                                onFocused = {
                                    if (focusedKey.value != channel.key) focusedKey.value = channel.key
                                },
                                onOpenGroups = { groupsOpen = true },
                                onClick = {
                                    viewModel.preview(channel)
                                    if (settings.openFullscreenOnSelect) onOpenFullscreen()
                                },
                                onProgramme = { programme ->
                                    programmeTarget = OpenTvProgrammeTarget(channel, programme)
                                },
                                twoLineGuide = twoLineGuide,
                                )
                            }
                        }
                        // The live "now" line runs down the programme grid from the row edge;
                        // its dot is drawn above the rows, in the time-header band.
                        val nowMarker = NuvioTheme.colors.Secondary
                        Canvas(Modifier.fillMaxSize()) {
                            val millis = (now - windowStart).toFloat() / OT_WINDOW_MS.toFloat()
                            val programWidthPx = (OT_WINDOW_MS / 60_000f * OT_MINUTE_DP).dp.toPx()
                            val startPx = (OT_CHANNEL_COLUMN + OT_COLUMN_GAP).toPx()
                            val x = kotlin.math.round(startPx + millis * programWidthPx - sharedScroll.value).toFloat()
                            if (now in windowStart until windowStart + OT_WINDOW_MS && x >= startPx && x <= size.width) {
                                val line = 2.dp.toPx()
                                drawRect(
                                    nowMarker.copy(alpha = 0.35f),
                                    topLeft = Offset(x - line / 2f, 0f),
                                    size = Size(line, size.height),
                                )
                            }
                        }
                    }
                }
            }
        // ---------------------------------------------------------------- the video
        // One player surface, drawn above the guide: it either fills the info pane's preview
        // box or grows to the whole screen. This is the normal Nuvio guide's approach.
        // No channel playing (or live preview switched off): leave the info pane's logo visible
        // instead of drawing an empty black video surface over it.
        val previewVisible = settings.showPreview && playback.channelKey != null
        val pb = previewBounds
        val rb = rootBounds
        val densityNow = LocalDensity.current
        val videoModifier = when {
            fullscreen -> Modifier.fillMaxSize()
            previewVisible && pb != null && rb != null && pb.width > 1f -> with(densityNow) {
                Modifier
                    .offset { IntOffset((pb.left - rb.left).toInt(), (pb.top - rb.top).toInt()) }
                    .size(pb.width.toDp(), pb.height.toDp())
            }
            else -> Modifier.size(1.dp)
        }
        if (fullscreen) Box(Modifier.fillMaxSize().background(Color.Black))
        val pictureShape = com.nuvio.tv.livetv.player.PictureShape.of(
            playback.channelKey?.let { pictureShapes[it] }
        )
        LivePlayerSurface(
            player = viewModel.playback.player,
            useSurfaceView = true,
            modifier = videoModifier,
            onAttached = { viewModel.playback.onSurfaceAttached() },
            aspectMode = if (fullscreen) aspectModeOf(settings.aspectMode) else null,
            pictureShape = pictureShape,
        )
        // The normal guide draws its full-screen UI over the same video view: the channel card,
        // progress/clock, d-pad controls, options/audio/subs menus and the rest. `embedded` means
        // it only draws the controls; our LivePlayerSurface above supplies the picture.
        if (fullscreen) {
            LiveTvPlayerScreen(
                onBack = {
                    fullscreen = false
                    if (!settings.showPreview) viewModel.playback.stop()
                },
                onFindInNuvio = {
                    fullscreen = false
                    if (!settings.showPreview) viewModel.playback.stop()
                    onFindInNuvio()
                },
                onBackToGroups = {
                    fullscreen = false
                    if (!settings.showPreview) viewModel.playback.stop()
                    groupsOpen = true
                },
                embedded = true,
                onOpenSettings = onOpenSettings,
                viewModel = viewModel,
                onOpenSportsMultiview = onOpenSportsMultiview,
                onOpenMultiview = onOpenMultiview,
                onOpenRecordings = onOpenRecordings,
            )
        }
        // Groups are a folder tree in a compact column over the left of the guide, not a
        // full-screen list. Drawn after the video so a preview surface cannot show through it.
        if (groupsOpen) {
            OpenTvGroupPicker(
                groups = ui.groups,
                selectedId = ui.selectedGroupId,
                playlistNames = playlistNames,
                collapsed = collapsedPlaylists,
                onToggleCollapse = { sourceId -> viewModel.togglePlaylistCollapsed(sourceId) },
                onPick = { id ->
                    viewModel.selectGroup(id)
                    focusedKey.value = null
                    groupsOpen = false
                    focusEpoch++
                },
                onDismiss = {
                    groupsOpen = false
                    focusEpoch++
                },
            )
        }
        programmeTarget?.let { target ->
            val p = target.programme
            val nowReal = System.currentTimeMillis()
            val isLive = nowReal in p.startMs until p.stopMs
            val canCatchup = !isLive && p.stopMs <= nowReal &&
                com.nuvio.tv.livetv.data.CatchupUrlBuilder.isAvailable(target.channel, p, nowReal)
            val context = LocalContext.current
            OpenTvProgrammeDialog(
                channel = target.channel,
                programme = p,
                use24Hour = settings.use24HourClock,
                canWatch = isLive || canCatchup,
                isLive = isLive,
                onWatch = {
                    val ok = if (isLive) {
                        viewModel.preview(target.channel, ui.selectedGroupId)
                        true
                    } else {
                        viewModel.playCatchup(target.channel, p)
                    }
                    if (ok) {
                        programmeTarget = null
                        if (settings.openFullscreenOnSelect) onOpenFullscreen()
                    } else {
                        Toast.makeText(context, "Catch-up is not available for this programme", Toast.LENGTH_SHORT).show()
                    }
                },
                onRecord = {
                    val msg = viewModel.toggleScheduled(target.channel, p)
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    programmeTarget = null
                },
                onRemind = {
                    viewModel.toggleReminder(target.channel, p)
                    Toast.makeText(context, "Reminder updated", Toast.LENGTH_SHORT).show()
                    programmeTarget = null
                },
                onDismiss = { programmeTarget = null },
            )
        }
    }
}

private suspend fun waitForAFrame() {
    delay(24)
}

@Composable
private fun OpenTvInfoPane(
    channels: List<LiveChannel>,
    programs: Map<String, List<EpgProgram>>,
    focusedKey: State<String?>,
    now: Long,
    groupTitle: String,
    livePreviewEnabled: Boolean,
    previewHeight: androidx.compose.ui.unit.Dp,
    onPreviewBounds: (Rect) -> Unit,
) {
    // Reading the focused key only here keeps a d-pad move from recomposing all guide rows.
    val focused = focusedKey.value
    val channel = channels.firstOrNull { it.key == focused } ?: channels.firstOrNull()
    val current = channel?.let { ch -> programs[ch.key]?.firstOrNull { now in it.startMs until it.stopMs } }

    Row(
        Modifier.fillMaxWidth().height(previewHeight)
            .background(NuvioTheme.colors.Background)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(280.dp).fillMaxHeight().background(Color.Black, RoundedCornerShape(12.dp))
                .onGloballyPositioned { onPreviewBounds(it.boundsInRoot()) },
            contentAlignment = Alignment.Center,
        ) {
            ChannelLogo(channel?.logo, 128.dp)
        }
        Spacer(Modifier.width(24.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "OPEN-TEST  ·  $groupTitle  ·  ${channels.size} channels  ·  " +
                    if (livePreviewEnabled) "LIVE PREVIEW ON" else "LOGO PREVIEW (live off)",
                color = NuvioTheme.colors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                channel?.name ?: "No channels",
                color = NuvioTheme.colors.TextPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                current?.title ?: "No programme information",
                color = NuvioTheme.colors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val description = current?.description
            if (!description.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    description,
                    color = NuvioTheme.colors.TextSecondary,
                    fontSize = 14.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun OpenTvTimeHeader(
    windowStartMillis: Long,
    nowMillis: Long,
    scroll: androidx.compose.foundation.ScrollState,
    use24Hour: Boolean,
) {
    val labels = remember(windowStartMillis, use24Hour) {
        val format = SimpleDateFormat(if (use24Hour) "HH:mm" else "h:mm", Locale.getDefault())
        List(OT_HOURS_IN_WINDOW * 2) { i -> format.format(Date(windowStartMillis + i * OT_HALF_HOUR_MS)) }
    }
    val clock = remember(nowMillis, use24Hour) {
        SimpleDateFormat(if (use24Hour) "HH:mm" else "h:mm a", Locale.getDefault())
            .format(Date(nowMillis))
    }
    Row(Modifier.fillMaxWidth().height(OT_HEADER_HEIGHT)) {
        Box(Modifier.width(OT_CHANNEL_COLUMN))
        Spacer(Modifier.width(OT_COLUMN_GAP))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.horizontalScroll(scroll).background(NuvioTheme.colors.Background)) {
                val density = LocalDensity.current.density
                repeat(OT_HOURS_IN_WINDOW * 2) { i ->
                    val fromPx = OtStrip.px(i * OT_HALF_HOUR_WIDTH.value, density)
                    val toPx = OtStrip.px((i + 1) * OT_HALF_HOUR_WIDTH.value, density)
                    Box(
                        Modifier.widthPx(toPx - fromPx).fillMaxHeight().padding(start = 6.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            labels[i],
                            color = NuvioTheme.colors.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            // The old guide kept the current clock at the right end of the ruler.
            Text(
                clock,
                color = NuvioTheme.colors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.CenterEnd)
                    .background(NuvioTheme.colors.Background)
                    .padding(start = 8.dp, end = 4.dp),
            )
            // The now dot belongs above the first row, in the bottom of the time-ruler band.
            // The line Canvas starts at the row edge, so the two meet exactly at the bottom.
            val nowMarker = NuvioTheme.colors.Secondary
            Canvas(Modifier.fillMaxSize()) {
                val millis = (nowMillis - windowStartMillis).toFloat() / OT_WINDOW_MS.toFloat()
                val programWidthPx = (OT_WINDOW_MS / 60_000f * OT_MINUTE_DP).dp.toPx()
                val x = kotlin.math.round(millis * programWidthPx - scroll.value).toFloat()
                if (nowMillis in windowStartMillis until windowStartMillis + OT_WINDOW_MS &&
                    x >= 0f && x <= size.width) {
                    val radius = 3.dp.toPx()
                    val centerY = size.height - radius
                    drawLine(
                        nowMarker,
                        Offset(x, centerY),
                        Offset(x, size.height),
                        strokeWidth = 2.dp.toPx(),
                    )
                    drawCircle(nowMarker, radius, Offset(x, centerY))
                }
            }
        }
    }
}

@Composable
private fun OpenTvGuideRow(
    channel: LiveChannel,
    programmes: List<EpgProgram>,
    windowStartMillis: Long,
    nowMillis: Long,
    span: OtSpan?,
    scroll: androidx.compose.foundation.ScrollState,
    firstFocus: FocusRequester?,
    isPlaying: Boolean,
    isFavourite: Boolean,
    onFocused: () -> Unit,
    onOpenGroups: () -> Unit,
    onClick: () -> Unit,
    onProgramme: (EpgProgram) -> Unit,
    twoLineGuide: Boolean,
) {
    var focused by remember { mutableStateOf(false) }
    // One real Compose focus node per row. Which programme is selected inside the row is plain
    // state, not a focus target per block: fewer focus/semantics nodes, the same d-pad actions.
    var programmeMode by remember { mutableStateOf(false) }
    var focusedProgrammeIndex by remember { mutableIntStateOf(-1) }
    val windowProgrammes = remember(channel.key, programmes, windowStartMillis) {
        programmes.asSequence()
            .filter { it.stopMs > windowStartMillis && it.startMs < windowStartMillis + OT_WINDOW_MS }
            .sortedBy { it.startMs }
            .toList()
    }
    val rowModifier = Modifier
        .fillMaxWidth()
        .height(if (twoLineGuide) OT_ROW_HEIGHT_TWO_LINE else OT_ROW_HEIGHT)
        .then(if (firstFocus != null) Modifier.focusRequester(firstFocus) else Modifier)
        .onFocusChanged {
            focused = it.isFocused
            if (it.hasFocus) onFocused()
            if (!it.hasFocus) {
                programmeMode = false
                focusedProgrammeIndex = -1
            }
        }
        .onPreviewKeyEvent { event ->
            if (!focused) return@onPreviewKeyEvent false
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (event.key) {
                Key.DirectionLeft -> {
                    if (programmeMode) {
                        if (focusedProgrammeIndex > 0) {
                            focusedProgrammeIndex--
                        } else {
                            programmeMode = false
                            focusedProgrammeIndex = -1
                        }
                    } else {
                        onOpenGroups()
                    }
                    true
                }
                // Compose's clickable does not reliably get a D-pad Select key from every
                // remote path. OpenTV handles Select explicitly for that reason.
                Key.DirectionCenter, Key.Enter -> {
                    if (programmeMode && focusedProgrammeIndex in windowProgrammes.indices) {
                        onProgramme(windowProgrammes[focusedProgrammeIndex])
                    } else {
                        onClick()
                    }
                    true
                }
                Key.DirectionRight -> {
                    if (programmeMode) {
                        if (focusedProgrammeIndex < windowProgrammes.lastIndex) {
                            focusedProgrammeIndex++
                        }
                        true
                    } else if (windowProgrammes.isNotEmpty()) {
                        programmeMode = true
                        focusedProgrammeIndex = 0
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }
        .clickable(onClick = onClick)

    Row(rowModifier) {
        // Channel cell — the selected row highlights this cell only; the programme strip keeps
        // its own colours. 240 dp plus extra end padding leaves room for longer channel names.
        Row(
            Modifier.width(OT_CHANNEL_COLUMN).fillMaxHeight()
                .background(
                    when {
                        focused && !programmeMode -> Color(0xFF33456F)
                        isPlaying -> Color(0xFF172B35)
                        else -> NuvioTheme.colors.BackgroundCard
                    },
                    RoundedCornerShape(6.dp),
                )
                .padding(start = 10.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                channel.number.toString(),
                color = NuvioTheme.colors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier.width(30.dp),
            )
            ChannelLogo(channel.logo, 24.dp)
            Spacer(Modifier.width(6.dp))
            Text(
                channel.name,
                color = NuvioTheme.colors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = if (twoLineGuide) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (isFavourite) {
                Text(
                    "★",
                    color = androidx.compose.ui.graphics.Color(0xFFF5C451),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
        Spacer(Modifier.width(3.dp))
        Row(Modifier.horizontalScroll(scroll)) {
            if (windowProgrammes.isEmpty()) {
                Box(
                    Modifier.width(OT_EMPTY_STRIP_WIDTH).fillMaxHeight()
                        .padding(end = 3.dp)
                        .background(NuvioTheme.colors.BackgroundCard),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        "No program information",
                        color = NuvioTheme.colors.TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 8.dp, end = 12.dp),
                    )
                }
            } else {
                val density = LocalDensity.current.density
                val slots = remember(windowProgrammes, windowStartMillis, density) {
                    OtStrip.layout(
                        starts = windowProgrammes.map { it.startMs },
                        ends = windowProgrammes.map { it.stopMs },
                        windowStartMillis = windowStartMillis,
                        minuteDp = OT_MINUTE_DP,
                        minBlockDp = 72f,
                        density = density,
                    )
                }
                val activeProgrammeIndex = if (programmeMode) focusedProgrammeIndex else -1
                val shown = remember(slots, span, activeProgrammeIndex) {
                    OtStrip.toCompose(slots, span, activeProgrammeIndex)
                }
                Box(Modifier.widthPx(OtStrip.totalWidthPx(slots)).fillMaxHeight()) {
                    for (block in shown) {
                        val programme = windowProgrammes[block.index]
                        val isNow = nowMillis in programme.startMs until programme.stopMs
                        val blockFocused = programmeMode && focusedProgrammeIndex == block.index
                        val progress = if (isNow) {
                            ((nowMillis - programme.startMs).toFloat() /
                                (programme.stopMs - programme.startMs).coerceAtLeast(1L).toFloat())
                                .coerceIn(0f, 1f)
                        } else 0f
                        Box(
                            Modifier.offsetPx(block.startPx).widthPx(block.widthPx).fillMaxHeight()
                                .padding(end = 3.dp)
                                .background(
                                    when {
                                        blockFocused -> Color(0xFF33456F)
                                        isNow -> NuvioTheme.colors.SurfaceVariant
                                        else -> NuvioTheme.colors.BackgroundCard
                                    },
                                    RoundedCornerShape(6.dp),
                                )
                                .padding(start = 8.dp, end = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                programme.title,
                                color = NuvioTheme.colors.TextPrimary,
                                fontSize = 12.sp,
                                lineHeight = if (twoLineGuide) 15.sp else 14.sp,
                                fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = if (twoLineGuide) 2 else 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isNow && progress > 0f) {
                                Box(
                                    Modifier.align(Alignment.BottomStart)
                                        .fillMaxWidth(progress)
                                        .height(2.dp)
                                        .background(NuvioTheme.colors.Secondary),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class OpenTvGroupRow(
    val key: String,
    val title: String,
    val count: Int?,
    val group: ChannelGroup? = null,
    val sourceId: String? = null,
    val depth: Int = 0,
)

/** Playlists as foldable parent folders, with their groups indented below them. */
private fun openTvGroupRows(
    groups: List<ChannelGroup>,
    playlistNames: Map<String, String>,
    collapsed: Set<String>,
): List<OpenTvGroupRow> = buildList {
    groups.filter { it.sourceId == null }.forEach { group ->
        add(OpenTvGroupRow("g:${group.id}", group.title, group.count, group = group))
    }
    groups.mapNotNull { it.sourceId }.distinct().forEach { sourceId ->
        val children = groups.filter { it.sourceId == sourceId }
        add(
            OpenTvGroupRow(
                key = "p:$sourceId",
                title = playlistNames[sourceId] ?: "Playlist",
                count = children.sumOf { it.count },
                sourceId = sourceId,
            )
        )
        if (sourceId !in collapsed) {
            children.forEach { group ->
                add(
                    OpenTvGroupRow(
                        "g:${group.id}",
                        group.title,
                        group.count,
                        group = group,
                        depth = 1,
                    )
                )
            }
        }
    }
}

@Composable
private fun OpenTvGroupPicker(
    groups: List<ChannelGroup>,
    selectedId: String,
    playlistNames: Map<String, String>,
    collapsed: Set<String>,
    onToggleCollapse: (String) -> Unit,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val listState = rememberLazyListState()
    val initialFocus = remember { FocusRequester() }
    val rows = remember(groups, playlistNames, collapsed) {
        openTvGroupRows(groups, playlistNames, collapsed)
    }
    val initialFocusIndex = remember(rows, selectedId, groups) {
        rows.indexOfFirst { it.group?.id == selectedId }.takeIf { it >= 0 }
            ?: rows.indexOfFirst {
                it.sourceId == groups.firstOrNull { group -> group.id == selectedId }?.sourceId && it.group == null
            }.takeIf { it >= 0 }
            ?: 0
    }
    var focusedRowIndex by remember { mutableIntStateOf(initialFocusIndex) }
    BackHandler(onBack = onDismiss)
    // This runs once when the folder panel opens. Collapsing a folder must not pull focus away
    // from its header back to the current selection.
    LaunchedEffect(Unit) {
        if (rows.isNotEmpty()) {
            listState.scrollToItem((initialFocusIndex - 2).coerceAtLeast(0))
            delay(80)
            runCatching { initialFocus.requestFocus() }
        }
    }
    Column(
        Modifier.width(280.dp).fillMaxHeight()
            .background(NuvioTheme.colors.BackgroundCard)
            .padding(horizontal = 12.dp, vertical = 16.dp)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> focusedRowIndex <= 0
                    Key.DirectionDown -> focusedRowIndex >= rows.lastIndex
                    // Old guide: Right leaves the folder panel for the guide, while Left stays
                    // inside it. Both are consumed so focus cannot leak to the guide behind it.
                    Key.DirectionRight -> {
                        onDismiss()
                        true
                    }
                    Key.DirectionLeft -> true
                    else -> false
                }
            }
    ) {
        Text(
            "Groups",
            color = NuvioTheme.colors.TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
        )
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().weight(1f)) {
            itemsIndexed(rows, key = { _, row -> row.key }) { index, row ->
                var focused by remember { mutableStateOf(false) }
                val group = row.group
                Row(
                    Modifier.fillMaxWidth().height(44.dp)
                        .then(if (index == initialFocusIndex) Modifier.focusRequester(initialFocus) else Modifier)
                        .background(
                            if (focused) Color(0xFF33456F) else Color.Transparent,
                            RoundedCornerShape(8.dp),
                        )
                        .onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused) focusedRowIndex = index
                        }
                        .clickable {
                            if (group != null) onPick(group.id)
                            else row.sourceId?.let(onToggleCollapse)
                        }
                        .padding(start = 8.dp + if (row.depth > 0) 18.dp else 0.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (group == null) {
                        Text(
                            if (row.sourceId != null && row.sourceId in collapsed) "▸" else "▾",
                            color = NuvioTheme.colors.TextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.width(22.dp),
                        )
                    }
                    Text(
                        row.title,
                        color = NuvioTheme.colors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = if (group?.id == selectedId || (group == null && row.sourceId == groups.firstOrNull { it.id == selectedId }?.sourceId))
                            FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    row.count?.let { count ->
                        Text(
                            count.toString(),
                            color = NuvioTheme.colors.TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenTvProgrammeDialog(
    channel: LiveChannel,
    programme: EpgProgram,
    use24Hour: Boolean,
    canWatch: Boolean,
    isLive: Boolean,
    onWatch: () -> Unit,
    onRecord: () -> Unit,
    onRemind: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstAction = remember { FocusRequester() }
    val range = remember(programme.startMs, programme.stopMs, use24Hour) {
        val fmt = SimpleDateFormat(if (use24Hour) "HH:mm" else "h:mm a", Locale.getDefault())
        "${fmt.format(Date(programme.startMs))} – ${fmt.format(Date(programme.stopMs))}"
    }
    LaunchedEffect(channel.key, programme.startMs) {
        delay(90)
        runCatching { firstAction.requestFocus() }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
            Column(
                Modifier.width(760.dp)
                    .background(NuvioTheme.colors.BackgroundCard, RoundedCornerShape(16.dp))
                    .padding(28.dp),
            ) {
                Text(
                    "${channel.name}  ·  $range",
                    color = NuvioTheme.colors.TextSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    programme.title,
                    color = NuvioTheme.colors.TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                val description = programme.description
                if (!description.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        description,
                        color = NuvioTheme.colors.TextSecondary,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(22.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (canWatch) {
                        OpenTvActionButton(
                            label = if (isLive) "Watch now" else "Watch catch-up",
                            requester = firstAction,
                            onClick = onWatch,
                        )
                        OpenTvActionButton("Record", null, onRecord)
                    } else {
                        OpenTvActionButton("Record", firstAction, onRecord)
                    }
                    OpenTvActionButton("Remind me", null, onRemind)
                    OpenTvActionButton("Close", null, onDismiss)
                }
            }
        }
    }
}

@Composable
private fun OpenTvActionButton(
    label: String,
    requester: FocusRequester?,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.height(52.dp)
            .then(if (requester != null) Modifier.focusRequester(requester) else Modifier)
            .background(
                if (focused) Color(0xFF33456F) else Color(0xFF242A38),
                RoundedCornerShape(8.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter)) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = NuvioTheme.colors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** An exact width in pixels: strips are laid out in whole pixels, like OpenTV's guide. */
private fun Modifier.widthPx(px: Int): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = px, maxWidth = px))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

private fun Modifier.offsetPx(x: Int): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.place(x, 0) }
}
