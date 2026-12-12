package com.nuvio.tv.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import com.nuvio.tv.livetv.model.LiveChannel
import com.nuvio.tv.ui.theme.NuvioTheme

/** What the bottom panel is showing. */
internal enum class PanelMode { LIVE, CATCHUP, SHIFT }

/**
 * The panel's controls, in the order the highlight moves through them. The bar itself only has
 * the timeline, back 30, play/pause, forward 30 and the gear; the rest are kept for the keys
 * that still name them, and live in the gear panel.
 */
internal enum class PanelControl { TIMELINE, BACK, PLAY, FORWARD, LIVE, CC, AUDIO, SIZE, SLEEP, PIN, BELL, BACKUPS, RECORDINGS, SPORTS, MORE }

/** Timeline: everything in wall-clock milliseconds. */
internal data class PanelTimeline(
    val startMs: Long,
    val endMs: Long,
    val positionMs: Long,
    /** Where "live" is on the line (pause and rewind), or null. */
    val liveMs: Long? = null,
    /** The recorded stretch ends here (pause and rewind; in catch-up, how far is saved or loaded), or null. */
    val recordedUntilMs: Long? = null,
    val leftLabel: String,
    val rightLabel: String,
    val status: String,
    val statusLive: Boolean = false
)

/** The parts of the bar you can switch off (⚙ → Play bar layout). Saved by these names. */
internal object BarPart {
    const val POSTER = "poster"
    const val CHANNEL = "channel"
    const val GROUP = "group"
    const val TAGS = "tags"
    const val DESCRIPTION = "description"
    const val PROGRESS = "progress"
    const val CLOCK = "clock"
    const val NEXT = "next"
    const val RECENT = "recent"
    const val BELL = "bell"

    /** In the order the toggles show, with what each is called there. */
    val ALL: List<Triple<String, String, String?>> = listOf(
        Triple(POSTER, "Poster", null),
        Triple(CHANNEL, "Channel name & logo", null),
        Triple(GROUP, "Group name", "On the bar and in the backups lists"),
        Triple(TAGS, "Tags", "Picture, sound, catch-up"),
        Triple(DESCRIPTION, "Description", null),
        Triple(PROGRESS, "Progress bar", "Always shown while paused"),
        Triple(CLOCK, "Clock", null),
        Triple(NEXT, "Up next", null),
        Triple(RECENT, "Quick channels tab", "The row under the bar (▼ opens it)"),
        Triple(BELL, "Bell", "Follow the show, or put the movie on your Calendar")
    )

    fun parse(raw: String): Set<String> = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** Parts that start switched off: they're saved as "+name" once switched on (so older saved layouts keep them off). */
    private val OFF_BY_DEFAULT = setOf(GROUP)

    /** The parts that are off for this saved layout (use this, not [parse], for the full-screen bar). */
    fun hiddenOf(raw: String): Set<String> {
        val saved = parse(raw)
        return saved.filterNot { it.startsWith("+") }.toSet() + OFF_BY_DEFAULT.filter { "+$it" !in saved }
    }

    /** The saved layout after switching [part] on or off. */
    fun toggled(raw: String, part: String): String {
        val cur = parse(raw)
        val key = if (part in OFF_BY_DEFAULT) "+$part" else part
        return join(if (key in cur) cur - key else cur + key)
    }
    fun join(set: Set<String>): String = set.sorted().joinToString(",")
}

/** Which controls the bar offers: back 30 / forward 30 only where you can skip, and the gear. */
internal fun panelControls(mode: PanelMode, paused: Boolean, canSkip: Boolean, bell: Boolean = false, pin: Boolean = false, backups: Boolean = false, sports: Boolean = false): List<PanelControl> = buildList {
    val transport = mode != PanelMode.LIVE || paused
    // The timeline itself can be grabbed (Up from the buttons) and moved with ◀ / ▶.
    if (transport && canSkip) add(PanelControl.TIMELINE)
    if (transport && canSkip) add(PanelControl.BACK)
    add(PanelControl.PLAY)
    if (transport && canSkip) add(PanelControl.FORWARD)
    // Sports: pin the live game's score to the corner.
    if (pin) add(PanelControl.PIN)
    // The Calendar's bell, beside the gear.
    if (bell) add(PanelControl.BELL)
    // Other copies of this channel (same name, any quality or playlist), right before the gear.
    if (backups) add(PanelControl.BACKUPS)
    // Recordings: what is recorded and set to record (the guide's ● moved here, with the gear).
    add(PanelControl.RECORDINGS)
    if (sports) add(PanelControl.SPORTS)
    add(PanelControl.MORE)
}

/** The ground behind the bar and the panels over the video: the guide's page colour, a little see-through. */
internal fun glassColor(level: String): Color =
    LiveTone.Page.copy(alpha = when (level) { "solid" -> 1f; "darker" -> 0.92f; else -> 0.80f })

/** The info bar above the guide: "Standard" is exactly as dark as the guide's own tiles. */
@Composable
internal fun guideInfoGlass(level: String): Color {
    val c = NuvioTheme.colors.Background
    val base = if (c.luminance() < 0.003f) Color(0xFF0E0E12) else c
    return base.copy(alpha = when (level) { "solid" -> 0.97f; "darker" -> 0.86f; else -> 0.66f })
}

/** A panel over the video: flat, in the guide's colour, with the guide's small corners (no gradient, no edge). */
internal fun Modifier.glass(color: Color, shape: androidx.compose.ui.graphics.Shape = LiveTone.PanelShape): Modifier =
    this.clip(shape).background(color)

/**
 * The full-screen player's bar: one strip across the bottom of the screen, in the guide's
 * language. The poster (or the channel's logo), the channel line, the title and the description,
 * with the clock and what's next on the right; under them the timeline across the whole width,
 * then the buttons. The button you're on is filled like the guide's selected show and says what
 * it does.
 *  - compact ([full] = false): changing channels and channel surfing (no buttons);
 *  - full (OK, or paused): the buttons too, and the Channel Row underneath.
 * Parts in [hidden] are left out and the rest closes up (⚙ → Play bar layout).
 */
@Composable
internal fun LiveTvPlayerPanel(
    channel: LiveChannel,
    mode: PanelMode,
    full: Boolean,
    title: String,
    meta: String,
    description: String?,
    poster: String?,
    showPosters: Boolean,
    timeline: PanelTimeline?,
    paused: Boolean,
    controls: List<PanelControl>,
    focused: PanelControl?,
    captionsOn: Boolean,
    audioLabel: String,
    sizeLabel: String,
    sleepLabel: String?,
    clock: String,
    resolution: String?,
    showNumber: Boolean,
    /** What's on next ("World Tonight") and when ("7:00 – 8:00 PM"), shown on the right. */
    nextTitle: String? = null,
    nextTime: String? = null,
    /** The channel offers catch-up (a tag beside the channel). */
    catchupAvailable: Boolean = false,
    /** The channels in the Channel Row's list that's showing, or null for no row. */
    recent: List<PanelRecent>? = null,
    /** The highlighted tile in the Channel Row: 0 TV Guide, 1… the channels, then Clear. */
    recentFocus: Int? = null,
    /** A Clear tile at the end of the row (Recently watched only). */
    recentClear: Boolean = true,
    /** The Channel Row's lists that are switched on (empty: no row). */
    rowLists: List<PanelRowTab> = emptyList(),
    /** The list the row is showing. */
    rowSelected: String? = null,
    /** The highlight is on the row's list buttons (Up from the channels). */
    rowPillsFocused: Boolean = false,
    /** The channel playing, marked "Watching" in the row. */
    playingKey: String? = null,
    /** Channel surfing: this is a channel you're looking at, not the one playing. */
    browsing: Boolean = false,
    modifier: Modifier = Modifier,
    /** The sound of what's playing, next to the picture size ("5.1", "DD+ 5.1", "STEREO"). */
    audioBadge: String? = null,
    /** How see-through the glass is: "standard", "darker" or "solid" (Live TV settings). */
    background: String = "standard",
    /** Parts switched off (see [BarPart]). */
    hidden: Set<String> = emptySet(),
    /** The Calendar's bell is on for what's playing. */
    bellOn: Boolean = false,
    /** The game on this channel is pinned to the corner (the pin button shows filled). */
    pinOn: Boolean = false,
    /** Where the backup button is on screen (bounds in the window), so its list can open right above it. */
    onBackupsBounds: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    /** Opens the Sports games, streams and layout controls from the Now Playing bar. */
    onMultiview: () -> Unit = {},
    /** Something is recording: the Recordings button on the bar is red (as the guide's ● was). */
    recordingNow: Boolean = false,
) {
    val colors = NuvioTheme.colors
    val accent = colors.Secondary
    fun on(part: String) = part !in hidden
    // Moving through a recording or a replay needs the bar, whatever the setting.
    val showProgress = timeline != null && (on(BarPart.PROGRESS) || mode != PanelMode.LIVE || paused)
    val showPoster = on(BarPart.POSTER) && showPosters
    val showChannel = on(BarPart.CHANNEL)
    val showTags = on(BarPart.TAGS)
    val groupName = channel.group.takeIf { on(BarPart.GROUP) && it.isNotBlank() }
    val showClock = on(BarPart.CLOCK) && clock.isNotEmpty()
    val showNext = on(BarPart.NEXT) && nextTitle != null && mode == PanelMode.LIVE
    val desc = description?.takeIf { it.isNotBlank() && on(BarPart.DESCRIPTION) }
    // The Channel Row: a small tab under the bar until Down opens it.
    val withRow = full && recent != null && rowLists.isNotEmpty() && on(BarPart.RECENT)
    val inRow = recentFocus != null || rowPillsFocused
    val rowOpen = withRow && inRow
    val selectedTab = rowLists.firstOrNull { it.id == rowSelected } ?: rowLists.firstOrNull()

    val muted = colors.TextSecondary
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(glassColor(background))
            .padding(start = BAR_INSET, end = BAR_INSET, top = 16.dp, bottom = if (full) 12.dp else 18.dp)
    ) {
        val density = LocalDensity.current
        var middleHeight by remember { mutableStateOf(0.dp) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // ---- left: the poster, or the channel's logo on a block
            if (showPoster && !poster.isNullOrBlank()) {
                // As tall as the text beside it, and 2:3 like a poster.
                val posterHeight = middleHeight.coerceIn(72.dp, 96.dp)
                Box(
                    Modifier.width(posterHeight * (2f / 3f)).height(posterHeight)
                        .clip(LiveTone.BlockShape).background(LiveTone.Block),
                    contentAlignment = Alignment.Center
                ) {
                    LivePosterImage(poster, Modifier.fillMaxSize()) { ChannelLogo(channel.logo, 30.dp) }
                }
                Spacer(Modifier.width(18.dp))
            } else if ((showPoster || showChannel) && !channel.logo.isNullOrBlank()) {
                Box(
                    Modifier.width(104.dp).height(62.dp).clip(LiveTone.BlockShape).background(LiveTone.Block),
                    contentAlignment = Alignment.Center
                ) { ChannelLogo(channel.logo, 44.dp) }
                Spacer(Modifier.width(18.dp))
            }

            // ---- middle: the channel line, the title, the description
            Column(Modifier.weight(1f).onSizeChanged { middleHeight = with(density) { it.height.toDp() } }) {
                if (showChannel || showTags || groupName != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (showChannel) {
                            if (showNumber) {
                                LiveText("${channel.number}", size = 13.sp, color = muted)
                                Spacer(Modifier.width(8.dp))
                            }
                            LiveText(channel.name, size = 13.sp, weight = FontWeight.Medium, color = colors.TextPrimary, maxLines = 1, modifier = Modifier.widthIn(max = 320.dp))
                            Spacer(Modifier.width(12.dp))
                        }
                        if (showTags) {
                            when (mode) {
                                // Live is the normal case: only said when there's something to tell apart.
                                PanelMode.LIVE -> Unit
                                PanelMode.CATCHUP -> { LiveTag("CATCH-UP", accent, colors.OnSecondary); Spacer(Modifier.width(10.dp)) }
                                PanelMode.SHIFT -> { LiveTag(if (paused) "PAUSED" else "BEHIND LIVE", LiveTone.Selected, Color.White); Spacer(Modifier.width(10.dp)) }
                            }
                            // The score first, so a long line of facts can't push it off the bar.
                            if (mode == PanelMode.LIVE) com.nuvio.tv.livetv.sports.SportsScoreTag(channel.key)
                        }
                        // Plain words, not a chip each: the group, the picture, the sound, catch-up.
                        val facts = listOfNotNull(
                            groupName,
                            resolution.takeIf { showTags },
                            audioBadge.takeIf { showTags && !it.isNullOrBlank() },
                            "Catch-up".takeIf { showTags && catchupAvailable && mode == PanelMode.LIVE }
                        ).joinToString("  ·  ")
                        if (facts.isNotEmpty()) LiveText(facts, size = 12.sp, color = colors.TextTertiary, maxLines = 1)
                    }
                    Spacer(Modifier.height(3.dp))
                }
                LiveText(title, size = 21.sp, weight = FontWeight.Medium, maxLines = 1, marquee = true, color = colors.TextPrimary)
                val line = listOfNotNull(meta.takeIf { it.isNotBlank() }, desc).joinToString("  ·  ")
                if (on(BarPart.DESCRIPTION) && (line.isNotEmpty() || browsing)) {
                    Spacer(Modifier.height(3.dp))
                    ScrollingDescription(line.ifEmpty { " " }, size = 13.sp, color = muted, maxLines = if (full) 2 else 1)
                }
            }

            // ---- right: the clock and what's next
            if (showClock || showNext) {
                Spacer(Modifier.width(32.dp))
                Column(Modifier.widthIn(min = 70.dp, max = if (showNext) 220.dp else 110.dp), horizontalAlignment = Alignment.End) {
                    if (showClock) LiveText(clock, size = 19.sp, weight = FontWeight.Medium, color = colors.TextPrimary)
                    if (showNext) {
                        if (showClock) Spacer(Modifier.height(8.dp))
                        LiveText("Next" + (nextTime?.let { "  ·  " + it.substringBefore(" –") } ?: ""), size = 12.sp, color = colors.TextTertiary)
                        LiveText(nextTitle!!, size = 13.sp, color = muted, maxLines = if (full) 2 else 1, align = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
            }
        }

        // ---- the timeline, across the whole bar
        if (timeline != null) {
            Spacer(Modifier.height(12.dp))
            if (showProgress) GlassTimeline(timeline, grabbed = focused == PanelControl.TIMELINE)
            // Progress bar off: the times, as words.
            else LiveText(timeline.leftLabel + " – " + timeline.rightLabel + "  ·  " + timeline.status, size = 12.sp, color = muted)
        }

        // ---- the buttons
        if (full) {
            Spacer(Modifier.height(8.dp))
            // The first button's icon lines up with the timeline above it.
            Row(Modifier.offset(x = (-BUTTON_PAD)), verticalAlignment = Alignment.CenterVertically) {
                controls.forEach { c ->
                    val here = focused == c && !inRow
                    when (c) {
                        PanelControl.BACK -> BarButton(Icons.Default.Replay30, "Back 30 seconds", here)
                        PanelControl.PLAY -> BarButton(if (paused) Icons.Default.PlayArrow else Icons.Default.Pause, if (paused) "Play" else "Pause", here)
                        PanelControl.FORWARD -> BarButton(Icons.Default.Forward30, "Forward 30 seconds", here)
                        PanelControl.PIN -> BarButton(if (pinOn) Icons.Default.PushPin else Icons.Outlined.PushPin, if (pinOn) "Unpin score" else "Pin score", here)
                        PanelControl.BELL -> BarButton(if (bellOn) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone, if (bellOn) "Following" else "Follow", here)
                        PanelControl.BACKUPS -> Box(Modifier.onGloballyPositioned { onBackupsBounds(it.boundsInWindow()) }) {
                            BarButton(Icons.Default.FilterNone, "Backup channels", here)
                        }
                        // Red while something is recording.
                        PanelControl.RECORDINGS -> BarButton(Icons.Default.RadioButtonChecked, "Recordings", here, tint = if (recordingNow) LIVE_RED else null)
                        PanelControl.SPORTS -> BarButton(Icons.Default.GridView, "Multiview", here, onClick = onMultiview)
                        PanelControl.MORE -> BarButton(Icons.Default.Settings, "Options", here)
                        else -> Unit
                    }
                }
                Spacer(Modifier.weight(1f))
                // What the remote does from here: seeking, and the Channel Row below.
                val seekable = showProgress && PanelControl.TIMELINE in controls
                val hint = when {
                    seekable && focused == PanelControl.TIMELINE -> "◀ ▶  Seek     OK  Play or pause"
                    inRow -> null
                    else -> listOfNotNull(
                        "▲  Seek".takeIf { seekable },
                        selectedTab?.title?.takeIf { withRow && recent.orEmpty().isNotEmpty() }?.let { "▼  $it" }
                    ).joinToString("     ").ifEmpty { null }
                }
                hint?.let { LiveText(it, size = 12.sp, color = colors.TextTertiary, modifier = Modifier.offset(x = BUTTON_PAD)) }
            }
        }
        if (rowOpen && selectedTab != null) {
            Spacer(Modifier.height(10.dp))
            RowHeader(rowLists, selectedTab, rowPillsFocused)
            Spacer(Modifier.height(6.dp))
            RecentRow(recent.orEmpty(), recentFocus, recentClear, playingKey, showNumber)
        }
    }
}

private val BAR_INSET = 48.dp
private val BUTTON_PAD = 10.dp

/**
 * A button on the bar: its icon, and while you're on it the guide's selection fill with its name
 * beside it, so an icon never has to be guessed.
 */
@Composable
private fun BarButton(
    icon: ImageVector,
    label: String,
    focused: Boolean,
    /** The icon's colour (Recordings goes red while recording). */
    tint: Color? = null,
    onClick: (() -> Unit)? = null
) {
    val cell = liveCellColors(focused, Color.Transparent, NuvioTheme.colors.TextSecondary)
    Row(
        Modifier
            .height(34.dp)
            .clip(LiveTone.PanelShape)
            .background(cell.background)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = BUTTON_PAD),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = tint ?: cell.text, modifier = Modifier.size(20.dp))
        if (focused) {
            Spacer(Modifier.width(8.dp))
            LiveText(label, size = 13.sp, weight = FontWeight.Medium, color = cell.text)
        }
    }
}

/**
 * The progress bar: start, the bar, end · how long is left. While moving through a recording
 * or replay, a handle with the time you're at, and a red line where live is.
 */
@Composable
private fun GlassTimeline(t: PanelTimeline, grabbed: Boolean) {
    val colors = NuvioTheme.colors
    val span = (t.endMs - t.startMs).coerceAtLeast(1L).toFloat()
    fun frac(ms: Long) = ((ms - t.startMs) / span).coerceIn(0f, 1f)
    val left = t.leftLabel.removePrefix("From ")
    val right = t.rightLabel.removePrefix("Live ")
    val scrubber = t.liveMs != null || grabbed
    // As thin as the guide's progress bar; thicker only while you're moving it.
    val line = if (grabbed) 5.dp else 3.dp
    val round = RoundedCornerShape(3.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        LiveText(left, size = 12.sp, color = colors.TextSecondary)
        Spacer(Modifier.width(14.dp))
        BoxWithConstraints(modifier = Modifier.weight(1f).height(18.dp)) {
            val w = maxWidth
            Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(line).clip(round).background(Color.White.copy(alpha = 0.18f)))
            t.recordedUntilMs?.let { r ->
                Box(Modifier.align(Alignment.CenterStart).width(w * frac(r)).height(line).clip(round).background(Color.White.copy(alpha = 0.36f)))
            }
            Box(Modifier.align(Alignment.CenterStart).width(w * frac(t.positionMs)).height(line).clip(round).background(Color.White))
            t.liveMs?.let { l ->
                Box(Modifier.align(Alignment.CenterStart).offset(x = (w * frac(l)) - 1.dp).width(2.dp).height(12.dp).background(LIVE_RED))
            }
            if (scrubber) {
                val knob = if (grabbed) 16.dp else 10.dp
                Box(
                    Modifier.align(Alignment.CenterStart).offset(x = (w * frac(t.positionMs)) - knob / 2).size(knob)
                        .clip(CircleShape).background(Color.White)
                )
            }
            // Seek thumbnails (recordings, sports replays), or why there are none, while seeking.
            com.nuvio.tv.livetv.thumbs.LiveTvTimelineThumb(
                startMs = t.startMs, endMs = t.endMs, positionMs = t.positionMs, grabbed = grabbed,
                modifier = Modifier.align(Alignment.TopStart)
            )
        }
        Spacer(Modifier.width(14.dp))
        LiveText(right, size = 12.sp, color = if (t.liveMs != null) LIVE_RED else colors.TextSecondary)
        Spacer(Modifier.width(14.dp))
        LiveText(t.status, size = 12.sp, color = if (t.statusLive) LIVE_RED else colors.TextTertiary)
    }
}

/** A channel in the info panel's Recent row: what's on now and how far into it. */
internal data class PanelRecent(
    val channel: LiveChannel,
    val title: String?,
    val progress: Float?
)

/** One of the Channel Row's lists, as its button shows it. */
internal data class PanelRowTab(val id: String, val title: String, val kind: Kind) {
    enum class Kind { RECENT, FAVORITES, GROUP }
}

@Composable
private fun rowIcon(kind: PanelRowTab.Kind): ImageVector = when (kind) {
    PanelRowTab.Kind.RECENT -> Icons.Default.History
    PanelRowTab.Kind.FAVORITES -> Icons.Default.Star
    PanelRowTab.Kind.GROUP -> Icons.Outlined.Folder
}

/**
 * Above the open row: a button per list (Up from the channels, then ◀ ▶ switch list), or just the
 * list's name when there's only one; what the buttons do on the right.
 */
@Composable
private fun RowHeader(lists: List<PanelRowTab>, selected: PanelRowTab, pillsFocused: Boolean) {
    val colors = NuvioTheme.colors
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    val sel = lists.indexOf(selected).coerceAtLeast(0)
    LaunchedEffect(sel) {
        val info = state.layoutInfo
        val visible = info.visibleItemsInfo.filter { it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }
        if (visible.none { it.index == sel }) state.animateScrollToItem(sel)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (lists.size == 1) {
            Icon(rowIcon(selected.kind), contentDescription = null, tint = colors.TextSecondary, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(6.dp))
            LiveText(selected.title, size = 12.sp, weight = FontWeight.Medium, color = colors.TextPrimary, modifier = Modifier.weight(1f))
        } else {
            androidx.compose.foundation.lazy.LazyRow(
                state = state,
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 2.dp),
                userScrollEnabled = false
            ) {
                lists.forEach { t ->
                    item(key = t.id) {
                        val isSel = t.id == selected.id
                        val focused = isSel && pillsFocused
                        val cell = liveCellColors(focused, if (isSel) LiveTone.Raised else Color.Transparent)
                        val fg = if (focused) cell.text else if (isSel) colors.TextPrimary else colors.TextSecondary
                        Row(
                            Modifier
                                .height(28.dp)
                                .clip(LiveTone.PanelShape)
                                .background(cell.background)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(rowIcon(t.kind), contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(7.dp))
                            // A long name is cut short; highlighted, it scrolls.
                            LiveText(
                                t.title, size = 13.sp, weight = FontWeight.Medium, color = fg,
                                marquee = focused, modifier = Modifier.widthIn(max = 170.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        LiveText(
            when {
                pillsFocused -> "◀ ▶  Switch list     ▼  Channels"
                lists.size > 1 -> "▲  Lists     OK  Watch"
                else -> "OK  Watch"
            },
            size = 12.sp, color = colors.TextTertiary
        )
    }
}

/** TV Guide · the channels · Clear, scrolling to keep the highlight on screen. */
@Composable
private fun RecentRow(recent: List<PanelRecent>, focus: Int?, showClear: Boolean, playingKey: String?, showNumber: Boolean) {
    val colors = NuvioTheme.colors
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(focus, recent.size) {
        val f = focus ?: return@LaunchedEffect
        val info = state.layoutInfo
        val fully = info.visibleItemsInfo.filter { it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }
        val first = fully.firstOrNull()?.index ?: 0
        val last = fully.lastOrNull()?.index ?: 0
        when {
            fully.isEmpty() -> state.scrollToItem(f)
            f < first -> state.animateScrollToItem(f)
            f > last -> state.animateScrollToItem((f - (fully.size - 1).coerceAtLeast(0)).coerceAtLeast(0))
        }
    }
    androidx.compose.foundation.lazy.LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 2.dp),
        userScrollEnabled = false
    ) {
        item(key = "guide") {
            val f = focus == 0
            val fg = focusedTextColor(f)
            RecentTile(focused = f, width = 72.dp) {
                Icon(Icons.Default.GridView, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                Spacer(Modifier.height(3.dp))
                LiveText("TV Guide", size = 11.sp, weight = FontWeight.Medium, color = fg)
            }
        }
        if (recent.isEmpty()) item(key = "empty") {
            Box(Modifier.height(TILE_H).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                LiveText("No channels here yet", size = 11.sp, color = colors.TextTertiary)
            }
        }
        recent.forEachIndexed { i, r ->
            item(key = "ch:" + r.channel.key) {
                val f = focus == i + 1
                val watching = r.channel.key == playingKey
                val fg = focusedTextColor(f)
                val fgDim = focusedSecondaryTextColor(f)
                RecentTile(
                    focused = f, width = 124.dp, progress = r.progress, dim = watching && !f,
                    corner = if (showNumber || watching) {
                        {
                            if (showNumber) LiveText("${r.channel.number}", size = 10.sp, weight = FontWeight.Medium, color = fgDim)
                            Spacer(Modifier.weight(1f))
                            if (watching) LiveText("WATCHING", size = 9.sp, weight = FontWeight.Medium, color = if (f) fg else LIVE_RED)
                        }
                    } else null
                ) {
                    if (!r.channel.logo.isNullOrBlank()) ChannelLogo(r.channel.logo, 20.dp)
                    // No logo: the name (cut short; highlighted, it scrolls).
                    else LiveText(r.channel.name, size = 12.sp, weight = FontWeight.Medium, color = fg, marquee = f)
                    Spacer(Modifier.height(3.dp))
                    LiveText(r.title ?: r.channel.name, size = 11.sp, color = fgDim, marquee = f)
                }
            }
        }
        if (showClear) item(key = "clear") {
            val f = focus == recent.size + 1
            val fg = if (f) focusedTextColor(true) else colors.TextSecondary
            RecentTile(focused = f, width = 72.dp) {
                Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                Spacer(Modifier.height(3.dp))
                LiveText("Clear", size = 11.sp, weight = FontWeight.Medium, color = fg)
            }
        }
    }
}

private val TILE_H = 64.dp

@Composable
private fun RecentTile(
    focused: Boolean,
    width: Dp,
    progress: Float? = null,
    /** The channel playing: faded, so the others stand out. */
    dim: Boolean = false,
    /** A line along the top (the channel number, "WATCHING"). */
    corner: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val colors = NuvioTheme.colors
    // A block like the guide's shows; the one you're on is filled like the guide's selected show.
    val cell = liveCellColors(focused, LiveTone.Block)
    Box(
        modifier = Modifier
            .graphicsLayer { alpha = if (dim) 0.6f else 1f }
            .width(width)
            .height(TILE_H)
            .clip(LiveTone.BlockShape)
            .background(cell.background)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = content
        )
        corner?.let { c ->
            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = c
            )
        }
        progress?.let { p ->
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth(p.coerceIn(0f, 1f)).height(3.dp)
                    .background(colors.Secondary)
            )
        }
    }
}
