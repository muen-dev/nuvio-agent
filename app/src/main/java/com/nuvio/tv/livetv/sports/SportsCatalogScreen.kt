package com.nuvio.tv.livetv.sports

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.livetv.ui.LiveText
import com.nuvio.tv.livetv.ui.formatClock
import com.nuvio.tv.ui.components.contentStartDp
import com.nuvio.tv.ui.theme.NuvioTheme

/*
 * The Sports hub, composed like the design harness's sports page: a full-bleed hero for the game
 * on now (or the next one), a row of shortcut tiles, then each sport's games as catalog cards.
 *
 * Harness values are 1920-px device pixels: px / 2 is dp, and the text is scaled ~1.45x for a
 * 10-foot view, the same ratio Home, Search and Live TV use.
 */

/** The hero is 400 px in the harness; at this screen height it keeps the same share. */
private val HERO_HEIGHT = 200.dp
private val HERO_TEXT_WIDTH = 470.dp
private val TILE_HEIGHT = 36.dp
private val CARD_WIDTH = 158.dp // 312 px + the row's gutters, so exactly five fit
private val CARD_HEIGHT = 88.dp // 176 px
private val CARD_GAP = 12.dp // 24 px

/**
 * One row of the hub, with the line that sits on the right of its heading: a sport's games on All
 * Events, or one followed team / league (and Live & Upcoming) on My Sports.
 */
internal class SportCatalogRow(
    /** The row's identity (the sport's name, "up", "t:<team>"…): its card focus requesters. */
    val key: String,
    val title: String,
    val events: List<SportsEvent>,
    val note: String,
    /** Where the row opens: the first game that isn't over (My Sports; 0 on All Events). */
    val startIndex: Int = 0,
    /** The followed team (a badge before the heading), or the league, or nothing. */
    val team: FollowedTeam? = null,
    val league: League? = null,
    /** My Sports' "Live & Upcoming": the red dot before the heading. */
    val upcoming: Boolean = false,
    /** A name you follow: the gold star before the heading. */
    val word: Boolean = false
)

/** A button on the hero when the page has no game to show (the empty state's ways out). */
internal class CatalogAction(val label: String, val primary: Boolean = false, val onClick: () -> Unit)

/** A card's focus requester key: the same game can sit in several My Sports rows. */
internal fun cardFocusKey(rowKey: String, eventId: String): String = "$rowKey|$eventId"

/** A shortcut tile: the harness's KSTV lists, here the pages and filters the app has. */
internal class CatalogShortcut(
    val key: String,
    val icon: String,
    val label: String,
    val detail: String,
    val current: Boolean,
    val requester: FocusRequester? = null,
    val onClick: () -> Unit
)

/** The sports of a day, in the app's order, each with its games (live first, as the page sorts them). */
internal fun sportsCatalogRows(sections: DaySections, order: List<Sport>): List<SportCatalogRow> {
    val all = (sections.live + sections.upcoming + sections.weekLong + sections.finished).distinctBy { it.id }
    return all.groupBy { SportsCatalog.league(it.leagueId)?.sport ?: Sport.OTHER }
        .entries
        .sortedBy { order.indexOf(it.key).let { i -> if (i < 0) 99 else i } }
        .map { (sport, events) ->
            val leagues = events.mapNotNull { SportsCatalog.league(it.leagueId)?.short }.distinct()
            val live = events.count { it.state == GameState.LIVE }
            val note = buildString {
                if (leagues.isNotEmpty()) {
                    append(leagues.take(3).joinToString(", "))
                    if (leagues.size > 3) append(" +").append(leagues.size - 3)
                    append("  ·  ")
                }
                append(if (events.size == 1) "1 game" else "${events.size} games")
                if (live > 0) append("  ·  ").append(if (live == 1) "1 live" else "$live live")
            }
            SportCatalogRow(key = sport.name, title = sport.label, events = events, note = note)
        }
}

/**
 * My Sports as the same rows: Live & Upcoming first, then one row per followed team, league and
 * name (in your own order), each with its count. [places] (team key -> "2nd in Premier League")
 * rides along in a team row's note, as it used to sit beside the heading.
 */
internal fun mySportsCatalogRows(page: MyTeamsPage, places: Map<String, String> = emptyMap()): List<SportCatalogRow> =
    page.rows.map { row ->
        val live = row.events.count { it.state == GameState.LIVE }
        val note = if (row.kind == SportsRow.Kind.UPCOMING) {
            "Everything you follow, soonest first"
        } else buildString {
            row.team?.let { t -> places[t.key]?.let { append(it).append("  ·  ") } }
            append(if (row.events.size == 1) "1 game" else "${row.events.size} games")
            if (live > 0) append("  ·  ").append(if (live == 1) "1 live" else "$live live")
        }
        SportCatalogRow(
            key = row.key,
            title = row.title,
            events = row.events,
            note = note,
            startIndex = row.startIndex,
            team = row.team,
            league = row.league,
            upcoming = row.kind == SportsRow.Kind.UPCOMING,
            word = row.kind == SportsRow.Kind.WORD
        )
    }

@Composable
internal fun SportsCatalogScreen(
    hero: SportsEvent?,
    heroLeague: League?,
    rows: List<SportCatalogRow>,
    shortcuts: List<CatalogShortcut>,
    headerNote: String,
    emptyTitle: String,
    emptyDesc: String,
    /** When the page has no game (the empty state): the ways out it offers. */
    emptyActions: List<CatalogAction> = emptyList(),
    onShowAll: () -> Unit,
    onPickLeagues: () -> Unit,
    onOpen: (SportsEvent) -> Unit,
    onQuickWatch: (SportsEvent) -> Unit,
    dayTabs: @Composable (Modifier) -> Unit,
    matches: Map<String, List<ChannelMatch>>,
    follows: SportsFollows,
    settings: SportsSettings,
    now: Long,
    use24h: Boolean,
    playingKey: String?,
    videoOn: Boolean,
    videoSlot: @Composable (Modifier) -> Unit,
    listState: LazyListState,
    firstContent: FocusRequester,
    requesterFor: (String) -> FocusRequester,
    /** Each row's own scroll state (kept across a game page, so Back finds the card where it was). */
    rowState: (String, Int) -> LazyListState,
    /** My Sports: on a followed team or league row, games and results. */
    loading: Boolean = false,
    /** What the rows area says when there are no rows (null: the day's "nothing on" line). */
    emptyRows: (@Composable (Modifier) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val start = contentStartDp()
    Column(modifier.fillMaxSize()) {
        CatalogHero(
            ev = hero,
            league = heroLeague,
            emptyTitle = emptyTitle,
            emptyDesc = emptyDesc,
            emptyActions = emptyActions,
            matches = matches,
            follows = follows,
            settings = settings,
            now = now,
            use24h = use24h,
            playingKey = playingKey,
            videoOn = videoOn,
            videoSlot = videoSlot,
            primaryFocus = firstContent,
            onShowAll = onShowAll,
            onPickLeagues = onPickLeagues,
            onOpen = onOpen,
            onQuickWatch = onQuickWatch
        )
        Column(Modifier.fillMaxWidth().weight(1f).padding(start = start, end = 28.dp)) {
            // The harness's heading: "KSTV shortcuts" with what it links to on the right.
            Row(Modifier.fillMaxWidth().height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                LiveText("Sports shortcuts", size = 18.sp, weight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                LiveText(headerNote, color = SportsLook.Dim, size = 9.sp, maxLines = 1, modifier = Modifier.padding(start = 14.dp))
            }
            Row(
                Modifier.fillMaxWidth().height(TILE_HEIGHT),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                shortcuts.forEach { sc -> ShortcutTile(sc, Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(26.dp)) { dayTabs(Modifier.fillMaxWidth()) }
            Spacer(Modifier.height(2.dp))
            CatalogRows(
                rows = rows,
                matches = matches,
                follows = follows,
                settings = settings,
                now = now,
                use24h = use24h,
                playingKey = playingKey,
                listState = listState,
                requesterFor = requesterFor,
                rowState = rowState,
                loading = loading,
                emptyRows = emptyRows,
                onOpen = onOpen,
                onQuickWatch = onQuickWatch,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

// ------------------------------------------------------------------ the hero

@Composable
private fun CatalogHero(
    ev: SportsEvent?,
    league: League?,
    emptyTitle: String,
    emptyDesc: String,
    emptyActions: List<CatalogAction>,
    matches: Map<String, List<ChannelMatch>>,
    follows: SportsFollows,
    settings: SportsSettings,
    now: Long,
    use24h: Boolean,
    playingKey: String?,
    videoOn: Boolean,
    videoSlot: @Composable (Modifier) -> Unit,
    primaryFocus: FocusRequester,
    onShowAll: () -> Unit,
    onPickLeagues: () -> Unit,
    onOpen: (SportsEvent) -> Unit,
    onQuickWatch: (SportsEvent) -> Unit
) {
    val bg = NuvioTheme.colors.Background
    val sport = league?.sport ?: Sport.OTHER
    val sides = remember(ev, sport) { ev?.ordered(sport).orEmpty() }
    val showScore = ev != null && ev.hasScore && !settings.hideScores
    val c1 = when {
        sides.getOrNull(0) != null -> teamColor(sides[0].team)
        league != null -> leagueColor(league)
        else -> NuvioTheme.colors.Secondary
    }
    val c2 = when {
        sides.getOrNull(1) != null -> teamColor(sides[1].team)
        league != null -> androidx.compose.ui.graphics.lerp(leagueColor(league), Color.Black, 0.45f)
        else -> androidx.compose.ui.graphics.lerp(NuvioTheme.colors.Secondary, Color.Black, 0.55f)
    }
    val mono = remember(ev) {
        val raw = if (sides.size == 2) {
            sides[1].team.abbr.ifBlank { sides[1].team.name }
        } else ev?.title.orEmpty()
        raw.filter { it.isLetterOrDigit() }.take(3).uppercase()
    }
    val channelName = ev?.let { matches[it.id]?.firstOrNull()?.channel?.name ?: it.broadcasts.firstOrNull() }
    val playingHere = ev != null && playingKey != null && matches[ev.id]?.any { it.channel.key == playingKey } == true
    // The bay's art uses the same monogram as the hero; a page with no game falls back to the league.
    val bayMono = remember(mono, league) { mono.ifBlank { league?.short?.take(3)?.uppercase().orEmpty() } }
    // The bay is the player only while a channel is actually on; otherwise it is the hero's own art.
    val bayPlaying = playingKey != null
    // A page with no game has no teams to paint the bay with: it only appears if something is playing.
    val bayShown = videoOn && (ev != null || bayPlaying)

    Box(
        Modifier
            .fillMaxWidth()
            .height(HERO_HEIGHT)
            .drawBehind {
                // The reference's stadium photograph becomes the two teams' colours, washed
                // diagonally under the same scrims.
                drawRect(
                    Brush.linearGradient(
                        0f to bandColor(c1),
                        1f to bandColor(c2),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height * 0.7f)
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.16f, 0f),
                        radius = size.width * 0.95f
                    )
                )
                // The reference's three scrims: left for the text, the top edge, and the bottom
                // dissolving into the page.
                drawRect(
                    Brush.horizontalGradient(
                        0f to Color(0x0B0C0E).copy(alpha = 0.95f),
                        0.30f to Color(0x0B0C0E).copy(alpha = 0.88f),
                        0.62f to Color(0x0B0C0E).copy(alpha = 0.42f),
                        0.86f to Color(0x0B0C0E).copy(alpha = 0.08f),
                        1f to Color.Transparent
                    )
                )
                drawRect(
                    Brush.verticalGradient(
                        0f to Color(0x090A0C).copy(alpha = 0.52f),
                        0.34f to Color.Transparent,
                        1f to bg.copy(alpha = 0.92f)
                    )
                )
            }
    ) {
        // The bay carries the monogram when it is on screen; the full-hero watermark would only
        // double it (and poke out under the bay).
        if (mono.isNotEmpty() && !bayShown) {
            Text(
                text = mono,
                color = Color.White.copy(alpha = 0.075f),
                fontSize = 64.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-2).sp,
                maxLines = 1,
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 10.dp, y = 20.dp)
            )
        }
        Row(
            Modifier.fillMaxSize().padding(start = contentStartDp(), end = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.width(HERO_TEXT_WIDTH).padding(vertical = 12.dp)) {
                // Kicker: LIVE badge + competition/round, as in the harness.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (ev?.state == GameState.LIVE) {
                        Row(
                            Modifier.clip(RoundedCornerShape(2.dp)).background(SportsLook.Live).padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(5.dp).clip(CircleShape).background(Color.White))
                            Spacer(Modifier.width(4.dp))
                            LiveText("LIVE", color = Color.White, size = 7.5.sp, weight = FontWeight.Medium)
                        }
                        Spacer(Modifier.width(9.dp))
                    }
                    val kicker = when {
                        ev == null -> "SPORTS"
                        else -> listOfNotNull(
                            league?.short?.uppercase(),
                            heroRound(ev.subtitle)?.uppercase()
                        ).joinToString("  ·  ")
                    }
                    LiveText(
                        kicker,
                        color = Color.White.copy(alpha = 0.66f),
                        size = 9.sp,
                        weight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.height(4.dp))
                // The fixture, big.
                val titleText = if (ev != null && sides.size == 2) {
                    buildAnnotatedString {
                        append(sides[0].team.name)
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.42f), fontSize = 29.sp)) { append("  vs  ") }
                        append(sides[1].team.name)
                    }
                } else {
                    buildAnnotatedString { append(ev?.title ?: emptyTitle) }
                }
                Text(
                    text = titleText,
                    color = Color.White,
                    fontSize = 36.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-1).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                if (ev != null) {
                    HeroBoard(
                        ev = ev,
                        league = league,
                        sides = sides,
                        showScore = showScore,
                        hideScores = settings.hideScores,
                        now = now,
                        use24h = use24h,
                        playing = playingHere
                    )
                } else {
                    LiveText(
                        emptyDesc,
                        color = Color.White.copy(alpha = 0.66f),
                        size = 11.sp,
                        maxLines = 2,
                        modifier = Modifier.height(34.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                // The description: only what the feeds know (round, venue, channel).
                if (ev != null) {
                    val desc = remember(ev, channelName, league) {
                        listOfNotNull(
                            ev.subtitle,
                            ev.note,
                            channelName?.let { if (ev.state == GameState.PRE) "Starts on $it" else "Live on $it" }
                        ).distinct().joinToString("  ·  ").ifBlank {
                            listOfNotNull(league?.name, startLabel(ev, use24h)).joinToString("  ·  ")
                        }
                    }
                    LiveText(
                        desc,
                        color = Color.White.copy(alpha = 0.66f),
                        size = 11.sp,
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth().height(30.dp)
                    )
                } else {
                    Spacer(Modifier.height(30.dp))
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (ev == null) {
                        // The empty state: the ways out (Pick Your Teams / Choose Leagues, or
                        // All Events / Choose leagues on a day with nothing on).
                        val actions = emptyActions.ifEmpty {
                            listOf(
                                CatalogAction("All Events", primary = true, onClick = onShowAll),
                                CatalogAction("Choose leagues", onClick = onPickLeagues)
                            )
                        }
                        actions.forEachIndexed { i, action ->
                            if (i > 0) Spacer(Modifier.width(10.dp))
                            HeroPill(
                                label = action.label,
                                primary = action.primary,
                                focusRequester = if (i == 0) primaryFocus else null,
                                onClick = action.onClick
                            )
                        }
                    } else {
                        val primaryLabel = when {
                            ev.state == GameState.LIVE -> "Watch live"
                            ev.state == GameState.POST -> "Watch replay"
                            else -> "Watch"
                        }
                        HeroPill(
                            label = primaryLabel,
                            primary = true,
                            focusRequester = primaryFocus,
                            onClick = {
                                // Live and already on one of your channels: straight into the window.
                                if (ev.state == GameState.LIVE && matches[ev.id]?.isNotEmpty() == true) onQuickWatch(ev)
                                else onOpen(ev)
                            }
                        )
                        Spacer(Modifier.width(10.dp))
                        HeroPill(
                            label = "More details",
                            primary = false,
                            onClick = { onOpen(ev) }
                        )
                    }
                    if (channelName != null) {
                        Spacer(Modifier.width(13.dp))
                        LiveText(
                            "on $channelName",
                            color = Color.White.copy(alpha = 0.44f),
                            size = 9.sp,
                            maxLines = 1,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (bayShown) {
                Box(Modifier.width(220.dp).aspectRatio(16f / 9f)) {
                    // Something on: the player window. Nothing on: the same team-colour art as
                    // the hero behind it, never an empty black rectangle.
                    if (bayPlaying) {
                        videoSlot(Modifier.fillMaxSize())
                    } else {
                        HeroBayArt(c1 = c1, c2 = c2, mono = bayMono, modifier = Modifier.fillMaxSize())
                    }
                    Box(
                        Modifier.matchParentSize().clip(RoundedCornerShape(14.dp))
                            .border(1.dp, Color.White.copy(alpha = if (bayPlaying) 0.16f else 0.10f), RoundedCornerShape(14.dp))
                    )
                }
            }
        }
    }
}

/**
 * The hero's idle bay: the teams' colours washed diagonally (and a monogram), the same art as the
 * hero behind it. It takes the player's place only while nothing is playing.
 */
@Composable
private fun HeroBayArt(c1: Color, c2: Color, mono: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .drawBehind {
                drawRect(
                    Brush.linearGradient(
                        0f to bandColor(c1),
                        1f to bandColor(c2),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height * 0.85f)
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(size.width * 0.12f, 0f),
                        radius = size.width * 1.05f
                    )
                )
                // A quiet dark edge so the bay still reads as a window in the hero.
                drawRect(
                    Brush.verticalGradient(
                        0f to Color(0x090A0C).copy(alpha = 0.22f),
                        0.55f to Color.Transparent,
                        1f to Color(0x090A0C).copy(alpha = 0.42f)
                    )
                )
            }
    ) {
        if (mono.isNotEmpty()) {
            Text(
                text = mono,
                color = Color.White.copy(alpha = 0.16f),
                fontSize = 58.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-2).sp,
                maxLines = 1,
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 16.dp)
            )
        }
    }
}

@Composable
private fun HeroBoard(
    ev: SportsEvent,
    league: League?,
    sides: List<Side>,
    showScore: Boolean,
    hideScores: Boolean,
    now: Long,
    use24h: Boolean,
    playing: Boolean
) {
    val red = SportsLook.Live
    val status = when {
        playing -> "PLAYING HERE"
        ev.state == GameState.LIVE -> if (hideScores) "LIVE" else "LIVE" + (ev.status?.let { " $it" } ?: "")
        ev.state == GameState.POST -> ev.status ?: "Final"
        ev.state == GameState.OFF -> ev.status ?: "Postponed"
        else -> if (ev.hasTime) dayWord(ev.startMs, now) else "All day"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (sides.size == 2) {
            HeroSide(sides[0], league, alignEnd = false)
            Spacer(Modifier.width(14.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (showScore) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScoreText(sides[0].score.orEmpty())
                        Text(
                            " – ",
                            color = Color.White.copy(alpha = 0.32f),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                        ScoreText(sides[1].score.orEmpty())
                    }
                } else {
                    Text(
                        if (ev.hasTime) formatClock(ev.startMs, use24h) else "All day",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 1.dp)) {
                    if (ev.state == GameState.LIVE || playing) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(red))
                        Spacer(Modifier.width(5.dp))
                    }
                    LiveText(
                        status,
                        color = if (ev.state == GameState.LIVE || playing) Color(0xFFFF6B6F) else Color.White.copy(alpha = 0.46f),
                        size = 8.5.sp,
                        weight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            HeroSide(sides[1], league, alignEnd = true)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EventMark(ev, league, 30.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.width(210.dp)) {
                    LiveText(league?.name ?: "Sports", color = Color.White, size = 15.sp, weight = FontWeight.Medium)
                    LiveText(ev.subtitle ?: ev.note.orEmpty(), color = Color.White.copy(alpha = 0.5f), size = 8.5.sp, maxLines = 1)
                }
                Spacer(Modifier.width(16.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    LiveText(status, color = if (ev.state == GameState.LIVE) Color(0xFFFF6B6F) else Color.White, size = 13.sp, weight = FontWeight.Medium)
                    if (ev.state == GameState.PRE) {
                        LiveText(startLabel(ev, use24h), color = Color.White.copy(alpha = 0.46f), size = 9.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroSide(side: Side, league: League?, alignEnd: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (alignEnd) {
            Column(Modifier.width(126.dp), horizontalAlignment = Alignment.End) {
                LiveText(side.team.name, color = Color.White, size = 17.sp, weight = FontWeight.Medium, maxLines = 1, align = androidx.compose.ui.text.style.TextAlign.End)
                LiveText(heroSub(side, league), color = Color.White.copy(alpha = 0.46f), size = 8.sp, maxLines = 1, align = androidx.compose.ui.text.style.TextAlign.End)
            }
            Spacer(Modifier.width(9.dp))
            TeamLogo(side.team, 30.dp)
        } else {
            TeamLogo(side.team, 30.dp)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.width(126.dp)) {
                LiveText(side.team.name, color = Color.White, size = 17.sp, weight = FontWeight.Medium, maxLines = 1)
                LiveText(heroSub(side, league), color = Color.White.copy(alpha = 0.46f), size = 8.sp, maxLines = 1)
            }
        }
    }
}

/** "Week 10", "Matchday 14", "Round 5": the part of a subtitle the harness puts in its kicker. */
private fun heroRound(subtitle: String?): String? =
    subtitle?.split(" · ")?.firstOrNull { p ->
        p.startsWith("Week ") || p.startsWith("Round ") || p.startsWith("Matchday ") || p.startsWith("Game ")
    }

private fun heroSub(side: Side, league: League?): String =
    listOfNotNull(league?.short, side.record?.takeIf { it.isNotBlank() }).joinToString(" · ")

@Composable
private fun ScoreText(text: String) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 28.sp,
        fontWeight = FontWeight.Medium,
        style = androidx.compose.material3.LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
        maxLines = 1
    )
}

/** The harness's pill button: white primary, glass ghost, theme focus ring outside both. */
@Composable
private fun HeroPill(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            // 4 dp of dark between the white ring and the pill: on the white primary a ring
            // drawn right against the fill disappeared.
            .height(34.dp)
            .graphicsLayer { val s = if (focused) 1.03f else 1f; scaleX = s; scaleY = s }
            .clip(shape)
            .background(if (focused) Color(0xE60B0C0E) else Color.Transparent)
            .then(if (focused) Modifier.border(2.dp, Color.White, shape) else Modifier)
            .padding(4.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .clip(shape)
            .background(if (primary) Color(0xFFF2F4F6) else Color.White.copy(alpha = 0.09f))
            .then(if (primary) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = 0.26f), shape))
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (primary && label.startsWith("Watch")) {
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

// ------------------------------------------------------------------ shortcuts

@Composable
private fun ShortcutTile(sc: CatalogShortcut, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier
            .height(TILE_HEIGHT)
            .graphicsLayer { val s = if (focused) 1.02f else 1f; scaleX = s; scaleY = s }
            .clip(shape)
            .background(if (focused) Color.White.copy(alpha = 0.11f) else if (sc.current) Color.White.copy(alpha = 0.075f) else Color.White.copy(alpha = 0.045f))
            .border(
                if (focused) NuvioTheme.focusRing.border(2.dp)
                else androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = if (sc.current) 0.42f else 0.075f)),
                shape
            )
            .onFocusChanged { focused = it.isFocused }
            .then(if (sc.requester != null) Modifier.focusRequester(sc.requester) else Modifier)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = sc.onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center
        ) { LiveText(sc.icon, color = Color.White.copy(alpha = 0.86f), size = 11.sp) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            LiveText(sc.label, color = Color.White, size = 11.sp, weight = FontWeight.Medium, maxLines = 1)
            LiveText(sc.detail, color = Color.White.copy(alpha = 0.44f), size = 8.sp, maxLines = 1)
        }
        Spacer(Modifier.width(4.dp))
        LiveText("›", color = Color.White.copy(alpha = 0.34f), size = 10.sp)
    }
}

// ------------------------------------------------------------------ sports and their cards

@OptIn(ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun CatalogRows(
    rows: List<SportCatalogRow>,
    matches: Map<String, List<ChannelMatch>>,
    follows: SportsFollows,
    settings: SportsSettings,
    now: Long,
    use24h: Boolean,
    playingKey: String?,
    listState: LazyListState,
    requesterFor: (String) -> FocusRequester,
    rowState: (String, Int) -> LazyListState,
    loading: Boolean,
    emptyRows: (@Composable (Modifier) -> Unit)?,
    onOpen: (SportsEvent) -> Unit,
    onQuickWatch: (SportsEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    fun playing(ev: SportsEvent) = playingKey != null && matches[ev.id]?.any { it.channel.key == playingKey } == true
    if (rows.isEmpty()) {
        if (loading) {
            Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                com.nuvio.tv.livetv.ui.LoadingSpinner()
            }
        } else if (emptyRows != null) {
            Box(modifier.fillMaxWidth()) { emptyRows(Modifier.fillMaxWidth()) }
        } else {
            Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                LiveText("Nothing on this day. Try another day, or choose the leagues you want.", color = SportsLook.Dim, size = 12.sp)
            }
        }
        return
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val defaultSpec = LocalBringIntoViewSpec.current
    val rowSpec = remember(density, defaultSpec) {
        val start = with(density) { 4.dp.toPx() }
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            override val scrollAnimationSpec = defaultSpec.scrollAnimationSpec
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val child = kotlin.math.abs(size)
                val leading = if (child <= containerSize && containerSize - start < child) containerSize - child else start
                return offset - leading
            }
        }
    }
    LazyColumn(
            state = listState,
            modifier = modifier.fillMaxWidth().keepFocusWhileHeld(horizontal = false),
            contentPadding = PaddingValues(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(rows, key = { _, r -> r.key }) { _, row ->
                Column {
                    Row(
                        Modifier.fillMaxWidth().height(22.dp).padding(start = 2.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RowMark(row)
                        LiveText(row.title, color = Color.White, size = 18.sp, weight = FontWeight.Medium, maxLines = 1)
                        Spacer(Modifier.weight(1f))
                        LiveText(
                            row.note,
                            color = SportsLook.Dim,
                            size = 9.sp,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 14.dp)
                        )
                    }
                    if (row.events.isEmpty()) {
                        LiveText(
                            "No games in the next week yet.",
                            color = SportsLook.Dim, size = 10.sp,
                            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                        )
                        return@Column
                    }
                    val state = rowState(row.key, row.startIndex)
                    val lastOnRow = remember(row.key) { arrayOfNulls<String>(1) }
                    CompositionLocalProvider(LocalBringIntoViewSpec provides rowSpec) {
                    LazyRow(
                        state = state,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRestorer {
                                val visible = state.layoutInfo.visibleItemsInfo.map { it.index }
                                val back = lastOnRow[0]?.let { id -> row.events.indexOfFirst { it.id == id } }
                                    ?.takeIf { it >= 0 && it in visible }
                                val idx = back ?: visible.firstOrNull()
                                idx?.let { requesterFor(cardFocusKey(row.key, row.events[it].id)) } ?: FocusRequester.Default
                            }
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(CARD_GAP),
                        contentPadding = PaddingValues(start = 2.dp, end = 520.dp, top = 2.dp, bottom = 4.dp)
                    ) {
                        itemsIndexed(row.events, key = { _, ev -> ev.id }) { i, ev ->
                            EventTile(
                                ev = ev,
                                follows = follows,
                                now = now,
                                use24h = use24h,
                                hideScores = settings.hideScores,
                                channel = matches[ev.id]?.firstOrNull()?.channel?.name ?: ev.broadcasts.firstOrNull(),
                                playing = playing(ev),
                                modifier = Modifier
                                    .focusRequester(requesterFor(cardFocusKey(row.key, ev.id)))
                                    .onFocusChanged { if (it.isFocused) lastOnRow[0] = ev.id }
                                    .steadyRowKeys(state, i, row.events.size) { j -> requesterFor(cardFocusKey(row.key, row.events[j].id)) },
                                onClick = { onOpen(ev) },
                                onLongClick = { onQuickWatch(ev) }
                            )
                        }
                    }
                    }
                }
            }
    }
}

/** What sits before a row's heading: a team's badge, a league's mark, the live dot, or a star. */
@Composable
private fun RowMark(row: SportCatalogRow) {
    val team = row.team
    val league = row.league
    when {
        team != null -> {
            TeamLogo(TeamInfo(team.leagueId, team.teamId, team.name, team.name, team.abbr, null, team.color, null, team.logo), 16.dp)
            Spacer(Modifier.width(7.dp))
        }
        league != null -> {
            LeagueMark(league, 16.dp)
            Spacer(Modifier.width(7.dp))
        }
        row.upcoming -> {
            Box(Modifier.size(7.dp).clip(CircleShape).background(SportsLook.Live))
            Spacer(Modifier.width(7.dp))
        }
        row.word -> {
            LiveText("★", color = Color(0xFFF5C400), size = 13.sp)
            Spacer(Modifier.width(5.dp))
        }
    }
}

/**
 * A game as the harness draws it: split team colours, a big team monogram, the competition and
 * state on top, both teams with logos and records, then the channel. OK opens the game; holding
 * OK watches it, as everywhere in Sports.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EventTile(
    ev: SportsEvent,
    follows: SportsFollows,
    now: Long,
    use24h: Boolean,
    hideScores: Boolean,
    channel: String?,
    playing: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val league = SportsCatalog.league(ev.leagueId)
    val sport = league?.sport ?: Sport.OTHER
    val sides = ev.ordered(sport)
    val look = if (sides.size != 2) eventLook(ev, league) else null
    val premium = look?.premium == true
    val c1 = sides.getOrNull(0)?.let { teamColor(it.team) } ?: leagueColor(league)
    val c2 = sides.getOrNull(1)?.let { teamColor(it.team) }
        ?: androidx.compose.ui.graphics.lerp(leagueColor(league), Color.Black, 0.45f)
    val mono = remember(ev) {
        val raw = if (sides.size == 2) sides[1].team.abbr.ifBlank { sides[1].team.name } else ev.title
        raw.filter { it.isLetterOrDigit() }.take(3).uppercase()
    }
    val showScore = ev.hasScore && !hideScores
    val lead = if (showScore) sides.maxByOrNull { it.score?.toDoubleOrNull() ?: 0.0 } else null
    val tied = showScore && sides.getOrNull(0)?.score == sides.getOrNull(1)?.score
    val reminded = follows.reminders.any { it.eventId == ev.id }
    val recording = isRecording(ev)
    Box(
        modifier
            .width(CARD_WIDTH)
            .height(CARD_HEIGHT)
            .sportsFrame(focused, premium, Color(0xFFFFCE54), radius = 7.dp)
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            Modifier.fillMaxSize().drawBehind {
                // The harness's 117deg split (50.6% / 51.4%) and wash.
                drawRect(
                    Brush.linearGradient(
                        0f to bandColor(c1),
                        0.505f to bandColor(c1),
                        0.515f to bandColor(c2),
                        1f to bandColor(c2),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height * 0.55f)
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.1f, 0f),
                        radius = size.width * 0.95f
                    )
                )
                drawRect(
                    Brush.verticalGradient(
                        0f to Color(0x08090B).copy(alpha = 0.30f),
                        0.55f to Color(0x08090B).copy(alpha = 0.52f),
                        1f to Color(0x08090B).copy(alpha = 0.78f)
                    )
                )
            }
        )
        if (mono.isNotEmpty()) {
            Text(
                text = mono,
                color = Color.White.copy(alpha = 0.07f),
                fontSize = 62.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-2).sp,
                maxLines = 1,
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 7.dp, y = 17.dp)
            )
        }
        Column(Modifier.fillMaxSize().padding(start = 8.dp, end = 7.dp, top = 5.dp, bottom = 5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiveText(
                    league?.short?.uppercase().orEmpty(),
                    color = Color.White.copy(alpha = 0.74f),
                    size = 7.5.sp,
                    weight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(4.dp))
                TileState(ev, playing, use24h, hideScores)
            }
            Spacer(Modifier.weight(1f))
            if (sides.size == 2) {
                sides.forEachIndexed { i, side ->
                    if (i > 0) Spacer(Modifier.height(3.dp))
                    TileTeamLine(
                        side = side,
                        showScore = showScore,
                        dim = showScore && !tied && side != lead,
                        followed = follows.followsTeam(ev.leagueId, side.team.id)
                    )
                }
            } else if (look != null) {
                LiveText(
                    look.headline,
                    color = look.text,
                    size = 12.sp,
                    weight = FontWeight.Medium,
                    maxLines = 1,
                    marquee = focused
                )
                look.label?.let {
                    LiveText(it, color = Color.White.copy(alpha = 0.62f), size = 7.sp, weight = FontWeight.Medium, maxLines = 1)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiveText(
                    channel.orEmpty(),
                    color = Color.White.copy(alpha = 0.54f),
                    size = 7.5.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (reminded) LiveText("  🔔", size = 7.5.sp)
                if (recording) LiveText("  ● REC", color = SportsLook.Live, size = 7.sp, weight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                if (focused) {
                    LiveText(
                        if (ev.state == GameState.LIVE) "Watch ›" else "Details ›",
                        color = Color.White,
                        size = 7.5.sp,
                        weight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun TileState(ev: SportsEvent, playing: Boolean, use24h: Boolean, hideScores: Boolean) {
    val (text, bg, fg) = when {
        playing -> Triple("▶ PLAYING", NuvioTheme.colors.Secondary, NuvioTheme.colors.OnSecondary)
        ev.state == GameState.LIVE -> Triple(if (hideScores) "LIVE" else ev.status?.takeIf { it.isNotBlank() } ?: "LIVE", SportsLook.Live, Color.White)
        ev.state == GameState.POST -> Triple("FINAL", Color.Black.copy(alpha = 0.42f), Color.White)
        ev.state == GameState.OFF -> Triple((ev.status ?: "POSTPONED").uppercase(), Color.Black.copy(alpha = 0.42f), Color.White)
        else -> Triple(startLabel(ev, use24h), Color.Black.copy(alpha = 0.42f), Color.White)
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(2.dp))
            .background(bg)
            .border(
                1.dp,
                if (ev.state == GameState.LIVE || playing) Color.Transparent else Color.White.copy(alpha = 0.18f),
                RoundedCornerShape(2.dp)
            )
            .padding(horizontal = 4.dp, vertical = 1.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (ev.state == GameState.LIVE && !playing) {
            Box(Modifier.size(4.dp).clip(CircleShape).background(Color.White))
            Spacer(Modifier.width(3.dp))
        }
        LiveText(text, color = fg, size = 7.sp, weight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun TileTeamLine(side: Side, showScore: Boolean, dim: Boolean, followed: Boolean) {
    Row(Modifier.fillMaxWidth().height(18.dp), verticalAlignment = Alignment.CenterVertically) {
        TeamLogo(side.team, 14.dp)
        Spacer(Modifier.width(5.dp))
        LiveText(
            side.team.name + if (followed) " ★" else "",
            color = if (dim) Color.White.copy(alpha = 0.74f) else Color.White,
            size = 10.5.sp,
            weight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        side.record?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.width(4.dp))
            LiveText(it, color = Color.White.copy(alpha = 0.52f), size = 7.sp, maxLines = 1)
        }
        if (showScore) {
            Spacer(Modifier.width(5.dp))
            Text(
                side.score.orEmpty(),
                color = if (dim) Color.White.copy(alpha = 0.55f) else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                style = androidx.compose.material3.LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                maxLines = 1
            )
        }
    }
}
