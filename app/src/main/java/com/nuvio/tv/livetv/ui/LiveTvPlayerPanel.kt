package com.nuvio.tv.livetv.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.ui.focus.focusProperties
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
 * The panel's controls, in the order the highlight moves through them. Back 30, play
 * and forward 30 are in the middle, the rest at the right end; a few are only kept for the keys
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
        Triple(RECENT, "Quick channels", "Channel cards (▼ opens them)"),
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

/** Which controls the bar offers, left to right (the timeline only where it can be moved). */
internal fun panelControls(mode: PanelMode, paused: Boolean, canSkip: Boolean, bell: Boolean = false, pin: Boolean = false, backups: Boolean = false, sports: Boolean = false): List<PanelControl> = buildList {
    val transport = mode != PanelMode.LIVE || paused
    // The timeline itself can be grabbed (Up from the buttons) and moved with ◀ / ▶.
    if (transport && canSkip) add(PanelControl.TIMELINE)
    // Always the three in the middle (dimmed where there's nowhere to skip to).
    add(PanelControl.BACK)
    add(PanelControl.PLAY)
    add(PanelControl.FORWARD)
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
 * The full-screen player's bar: a card along the bottom with the picture showing all
 * round it, in the guide's language. The poster (or the channel's logo), the channel line, the title and the description,
 * with the clock and what's next on the right; under them the timeline across the card, then
 * back 30, play and forward 30 in the middle and the other buttons at the right end. The button
 * you're on is white, with its name beside it.
 *  - compact ([full] = false): changing channels and channel surfing (no buttons);
 *  - full (OK, or paused): the buttons too; Down swaps the card for the Channel Row, just its
 *    tiles over the picture, and Up or Back brings the card back.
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
    /** There's something to skip back to (catch-up, a pause buffer, a recording). */
    canSkip: Boolean = false,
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
    // The Channel Row: Down from the buttons shows it in the card's place.
    val withRow = full && recent != null && rowLists.isNotEmpty() && on(BarPart.RECENT)
    val inRow = recentFocus != null || rowPillsFocused
    val rowOpen = withRow && inRow
    val selectedTab = rowLists.firstOrNull { it.id == rowSelected } ?: rowLists.firstOrNull()

    val muted = colors.TextSecondary
    androidx.compose.animation.AnimatedContent(
        targetState = rowOpen,
        transitionSpec = {
            androidx.compose.animation.ContentTransform(
                fadeIn(tween(160)), fadeOut(tween(90)), sizeTransform = null
            )
        },
        contentAlignment = Alignment.BottomStart,
        label = "barOrRow"
    ) { showRow ->
    if (showRow) {
        Column(Modifier.fillMaxWidth().padding(bottom = CARD_BOTTOM)) {
            // Only said when there's more than one list to be on.
            if (rowLists.size > 1 && selectedTab != null) {
                RowHeader(rowLists, selectedTab, rowPillsFocused, glassColor(background))
                Spacer(Modifier.height(8.dp))
            }
            RecentRow(recent.orEmpty(), recentFocus, recentClear, playingKey, showNumber)
        }
        return@AnimatedContent
    }
    // Not clipped: the seek thumbnail stands above the card.
    Column(
        modifier = Modifier
            .padding(start = BAR_INSET, end = BAR_INSET, bottom = CARD_BOTTOM)
            .then(modifier)
            .fillMaxWidth()
            .background(glassColor(background), CARD_SHAPE)
            .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = if (full) 10.dp else 16.dp)
    ) {
        val density = LocalDensity.current
        var middleHeight by remember { mutableStateOf(0.dp) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // ---- left: the poster, or the channel's logo on a block
            if (showPoster && !poster.isNullOrBlank()) {
                // As tall as the text beside it, and 2:3 like a poster.
                val posterHeight = middleHeight.coerceIn(66.dp, 84.dp)
                Box(
                    Modifier.width(posterHeight * (2f / 3f)).height(posterHeight)
                        .clip(LiveTone.BlockShape).background(LiveTone.Block),
                    contentAlignment = Alignment.Center
                ) {
                    LivePosterImage(poster, Modifier.fillMaxSize()) { ChannelLogo(channel.logo, 30.dp) }
                }
                Spacer(Modifier.width(14.dp))
            } else if ((showPoster || showChannel) && !channel.logo.isNullOrBlank()) {
                Box(
                    Modifier.width(88.dp).height(56.dp).clip(LiveTone.BlockShape).background(LiveTone.Block),
                    contentAlignment = Alignment.Center
                ) { ChannelLogo(channel.logo, 38.dp) }
                Spacer(Modifier.width(14.dp))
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
                LiveText(title, size = 19.sp, weight = FontWeight.Medium, maxLines = 1, marquee = true, color = colors.TextPrimary)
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
                    if (showClock) LiveText(clock, size = 17.sp, weight = FontWeight.Medium, color = colors.TextPrimary)
                    if (showNext) {
                        if (showClock) Spacer(Modifier.height(6.dp))
                        LiveText("Next" + (nextTime?.let { "  ·  " + it.substringBefore(" –") } ?: ""), size = 12.sp, color = colors.TextTertiary)
                        LiveText(nextTitle!!, size = 13.sp, color = muted, maxLines = if (full) 2 else 1, align = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
            }
        }

        // ---- the timeline, across the card
        if (timeline != null) {
            Spacer(Modifier.height(10.dp))
            if (showProgress) GlassTimeline(timeline, grabbed = focused == PanelControl.TIMELINE)
            // Progress bar off: the times, as words.
            else LiveText(timeline.leftLabel + " – " + timeline.rightLabel + "  ·  " + timeline.status, size = 12.sp, color = muted)
        }

        // ---- under it: back 30, play, forward 30 in the middle; the other buttons at the right end
        if (full) {
            Spacer(Modifier.height(if (timeline != null) 4.dp else 10.dp))
            Box(Modifier.fillMaxWidth()) {
                // What the remote does from here.
                val seekable = showProgress && PanelControl.TIMELINE in controls
                val hint = if (seekable && focused == PanelControl.TIMELINE) "◀ ▶  Seek     OK  Play or pause"
                    else listOfNotNull(
                        "▲  Seek".takeIf { seekable },
                        selectedTab?.title?.takeIf { withRow && recent.orEmpty().isNotEmpty() }?.let { "▼  $it" }
                    ).joinToString("     ")
                LiveText(hint, size = 12.sp, color = colors.TextTertiary, modifier = Modifier.align(Alignment.CenterStart).widthIn(max = 300.dp))

                Row(
                    Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BarButton(Icons.Default.Replay30, "Back 30 seconds", focused == PanelControl.BACK, size = 38.dp, dim = !canSkip)
                    BarButton(
                        if (paused) Icons.Default.PlayArrow else Icons.Default.Pause, if (paused) "Play" else "Pause",
                        focused == PanelControl.PLAY, size = 44.dp, idle = Color.White.copy(alpha = 0.14f)
                    )
                    // Live: nothing ahead of you.
                    BarButton(Icons.Default.Forward30, "Forward 30 seconds", focused == PanelControl.FORWARD, size = 38.dp, dim = !canSkip || mode == PanelMode.LIVE)
                }

                Row(
                    Modifier.align(Alignment.CenterEnd),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // The name of the one you're on, so an icon never has to be guessed.
                    focused?.let { barName(it, bellOn, pinOn) }?.takeIf { it.isNotEmpty() }?.let {
                        LiveText(it, size = 12.sp, weight = FontWeight.Medium, color = colors.TextPrimary, modifier = Modifier.padding(end = 6.dp))
                    }
                    controls.forEach { c ->
                        val icon = barIcon(c, bellOn, pinOn) ?: return@forEach
                        Box(if (c == PanelControl.BACKUPS) Modifier.onGloballyPositioned { onBackupsBounds(it.boundsInWindow()) } else Modifier) {
                            BarButton(
                                icon, barName(c, bellOn, pinOn), focused == c,
                                // Red while something is recording.
                                tint = if (c == PanelControl.RECORDINGS && recordingNow) LIVE_RED else null,
                                onClick = if (c == PanelControl.SPORTS) onMultiview else null
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

internal val BAR_INSET = 48.dp
/** How far the player card is off the bottom of the screen. */
internal val CARD_BOTTOM = 28.dp
private val CARD_SHAPE = RoundedCornerShape(12.dp)

/** The icon of a button at the right end of the bar, or null for what isn't one. */
private fun barIcon(c: PanelControl, bellOn: Boolean, pinOn: Boolean): ImageVector? = when (c) {
    PanelControl.PIN -> if (pinOn) Icons.Default.PushPin else Icons.Outlined.PushPin
    PanelControl.BELL -> if (bellOn) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone
    PanelControl.BACKUPS -> Icons.Default.FilterNone
    PanelControl.RECORDINGS -> Icons.Default.RadioButtonChecked
    PanelControl.SPORTS -> Icons.Default.GridView
    PanelControl.MORE -> Icons.Default.Settings
    else -> null
}

/** What that button does, said beside them while you're on it. */
private fun barName(c: PanelControl, bellOn: Boolean, pinOn: Boolean): String = when (c) {
    PanelControl.PIN -> if (pinOn) "Unpin score" else "Pin score"
    PanelControl.BELL -> if (bellOn) "Following" else "Follow"
    PanelControl.BACKUPS -> "Backup channels"
    PanelControl.RECORDINGS -> "Recordings"
    PanelControl.SPORTS -> "Multiview"
    PanelControl.MORE -> "Options"
    else -> ""
}

/** A round button on the bar: its icon, on white while you're on it. */
@Composable
private fun BarButton(
    icon: ImageVector,
    label: String,
    focused: Boolean,
    size: Dp = 34.dp,
    /** The circle while you're not on it (only play has one). */
    idle: Color = Color.Transparent,
    /** The icon's colour (Recordings goes red while recording). */
    tint: Color? = null,
    /** It can't do anything just now. */
    dim: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (focused) Color.White else idle)
            // For a tap or a mouse only. The remote's highlight is kept by the player: if this could
            // take it, Down in the options panel landed here and the next press changed channel.
            .then(if (onClick != null) Modifier.focusProperties { canFocus = false }.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, contentDescription = label,
            tint = (tint ?: if (focused) LiveTone.Page else NuvioTheme.colors.TextPrimary)
                .let { if (dim) it.copy(alpha = 0.38f) else it },
            modifier = Modifier.size(size * 0.6f)
        )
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

/** Above the open row: a button per list (Up from the channels, then ◀ ▶ switch list). */
@Composable
private fun RowHeader(lists: List<PanelRowTab>, selected: PanelRowTab, pillsFocused: Boolean, ground: Color) {
    val colors = NuvioTheme.colors
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    val sel = lists.indexOf(selected).coerceAtLeast(0)
    LaunchedEffect(sel) {
        val info = state.layoutInfo
        val visible = info.visibleItemsInfo.filter { it.offset >= 0 && it.offset + it.size <= info.viewportEndOffset - info.afterContentPadding }
        if (visible.none { it.index == sel }) state.animateScrollToItem(sel)
    }
    androidx.compose.foundation.lazy.LazyRow(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = BAR_INSET),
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
                        .background(ground).background(cell.background)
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

/** TV Guide · the channels · Clear, scrolling to keep the highlight on screen. */
@Composable
private fun RecentRow(recent: List<PanelRecent>, focus: Int?, showClear: Boolean, playingKey: String?, showNumber: Boolean) {
    val colors = NuvioTheme.colors
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(focus, recent.size) {
        val f = focus ?: return@LaunchedEffect
        val info = state.layoutInfo
        val fully = info.visibleItemsInfo.filter { it.offset >= 0 && it.offset + it.size <= info.viewportEndOffset - info.afterContentPadding }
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
        // Runs edge to edge, starting in line with the card.
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = BAR_INSET),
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
                    focused = f, width = 132.dp, progress = r.progress, dim = watching && !f,
                    corner = if (showNumber || watching) {
                        {
                            if (showNumber) LiveText("${r.channel.number}", size = 10.sp, weight = FontWeight.Medium, color = fgDim)
                            Spacer(Modifier.weight(1f))
                            if (watching) LiveText("WATCHING", size = 9.sp, weight = FontWeight.Medium, color = if (f) fg else LIVE_RED)
                        }
                    } else null
                ) {
                    if (!r.channel.logo.isNullOrBlank()) ChannelLogo(r.channel.logo, 28.dp)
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

private val TILE_H = 76.dp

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
            .width(width)
            .height(TILE_H)
            .clip(LiveTone.PanelShape)
            .background(cell.background)
    ) {
    // Only what's in the tile fades: the tile itself sits right on the picture.
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (dim) 0.6f else 1f }) {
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
}
