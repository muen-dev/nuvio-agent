package com.nuvio.tv.ui.screens.search

import com.nuvio.tv.ui.util.isRtlLayout
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.screens.home.HeroBackdropState

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.focusGroup
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.ui.util.recompositionHighlighter
import com.nuvio.tv.ui.util.dpadRepeatThrottle
import com.nuvio.tv.ui.util.rememberLongPressKeyTracker
import com.nuvio.tv.ui.util.ImeTeardownKeyBypass
import com.nuvio.tv.ui.util.imeTeardownKeyBypass
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.nuvio.tv.ui.util.RtlKeyUtils
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.IconButton as TvIconButton
import androidx.tv.material3.IconButtonDefaults as TvIconButtonDefaults
import androidx.tv.material3.Text
import com.nuvio.tv.ui.components.EmptyScreenState
import com.nuvio.tv.ui.components.ErrorState
import com.nuvio.tv.ui.components.LoadingIndicator
import com.nuvio.tv.ui.components.MonochromePosterPlaceholder
import com.nuvio.tv.ui.components.PosterCardDefaults
import com.nuvio.tv.ui.components.PosterCardStyle
import com.nuvio.tv.ui.components.WatchedMarker
import com.nuvio.tv.ui.components.placeholderCardShimmer
import com.nuvio.tv.ui.components.rememberPlaceholderShimmerOffsetState
import com.nuvio.tv.domain.model.DiscoverLocation
import android.view.inputmethod.CompletionInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.platform.LocalView
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R

/** Skeleton rows shown while a search is pending, matching the two mobile renders. */
private const val SEARCH_SKELETON_ROW_COUNT = 2
private const val IME_FOCUS_RESET_WINDOW_MS = 500L

/** iptv-design `.grid-posters` is fixed at seven columns. */
private const val TOP_RESULTS_COLUMNS = 7
private const val TOP_RESULTS_ROW_KEY = "top_results"

/** iptv-design `.grid-posters` gap: 22 px rows / 18 px columns, halved for the 2x TV. */
private val SEARCH_GRID_COLUMN_GAP = 9.dp
private val SEARCH_GRID_ROW_GAP = 11.dp

private val SEARCH_YEAR_REGEX = Regex("""\b(19|20)\d{2}\b""")

/** One card in the merged "Top results" grid, with the addon that can open it. */
private data class SearchGridEntry(
    val item: com.nuvio.tv.domain.model.MetaPreview,
    val addonBaseUrl: String
) {
    /** Titles are deduplicated by id, so this is stable for focus requesters and keys. */
    val key: String get() = item.id
}

private fun isSearchSelectKey(keyCode: Int): Boolean {
    return keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == KeyEvent.KEYCODE_ENTER ||
        keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
}

/** The reference's `.row-head`: title on the left, match count on the right. */
@Composable
private fun TopResultsHeader(matchCount: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = NuvioTheme.spacing.lg),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = "Top results",
            color = NuvioTheme.colors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.15).sp
        )
        Text(
            text = if (matchCount == 1) "1 match" else "$matchCount matches",
            color = NuvioTheme.colors.TextSecondary,
            fontSize = 10.sp
        )
    }
}

/** One wrapped row of the grid. Each row is its own LazyColumn item so rows stay lazy. */
@Composable
private fun SearchResultsGridRow(
    entries: List<SearchGridEntry>,
    rowIndex: Int,
    columns: Int,
    requesterFor: (Int, String) -> FocusRequester,
    upFocusRequester: FocusRequester?,
    isItemWatched: (com.nuvio.tv.domain.model.MetaPreview) -> Boolean,
    onFocused: (Int, SearchGridEntry) -> Unit,
    onClick: (Int, SearchGridEntry) -> Unit,
    onLongPress: (SearchGridEntry) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NuvioTheme.spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(SEARCH_GRID_COLUMN_GAP)
    ) {
        entries.forEachIndexed { column, entry ->
            val itemIndex = rowIndex * columns + column
            SearchGridCard(
                entry = entry,
                modifier = Modifier.weight(1f),
                focusRequester = requesterFor(itemIndex, entry.key),
                upFocusRequester = if (itemIndex == 0) upFocusRequester else null,
                isWatched = isItemWatched(entry.item),
                onFocused = { onFocused(itemIndex, entry) },
                onClick = { onClick(itemIndex, entry) },
                onLongPress = { onLongPress(entry) }
            )
        }
        // Last row: keep the remaining columns empty instead of stretching the cards.
        repeat(columns - entries.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

/** iptv-design `.poster`: 2:3 art, 10 sp name and 9 sp meta underneath. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SearchGridCard(
    entry: SearchGridEntry,
    focusRequester: FocusRequester,
    upFocusRequester: FocusRequester?,
    isWatched: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val item = entry.item
    var longPressTriggered by remember(item.id) { mutableStateOf(false) }
    val longPressKeyTracker = rememberLongPressKeyTracker()
    val cardShape = remember { RoundedCornerShape(8.dp) }
    val placeholderColor = NuvioTheme.colors.BackgroundCard
    val placeholderPainter = remember(placeholderColor) {
        androidx.compose.ui.graphics.painter.ColorPainter(placeholderColor)
    }
    val metaText = remember(item.id, item.releaseInfo, item.imdbRating) { searchMetaText(item) }

    Column(modifier = modifier) {
        Card(
            onClick = {
                if (longPressTriggered) longPressTriggered = false else onClick()
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .focusRequester(focusRequester)
                .focusProperties {
                    if (upFocusRequester != null) up = upFocusRequester
                }
                .onFocusChanged { state ->
                    if (state.isFocused) onFocused()
                }
                .onPreviewKeyEvent { event ->
                    val native = event.nativeKeyEvent
                    if (native.action == KeyEvent.ACTION_DOWN &&
                        native.keyCode == KeyEvent.KEYCODE_MENU
                    ) {
                        longPressTriggered = true
                        onLongPress()
                        return@onPreviewKeyEvent true
                    }
                    if (longPressKeyTracker.handle(native, ::isSearchSelectKey) {
                            longPressTriggered = true
                            onLongPress()
                        }
                    ) {
                        if (native.action == KeyEvent.ACTION_UP) longPressTriggered = false
                        return@onPreviewKeyEvent true
                    }
                    if (native.action == KeyEvent.ACTION_UP && longPressTriggered &&
                        (isSearchSelectKey(native.keyCode) || native.keyCode == KeyEvent.KEYCODE_MENU)
                    ) {
                        longPressTriggered = false
                        return@onPreviewKeyEvent true
                    }
                    false
                },
            shape = CardDefaults.shape(shape = cardShape),
            colors = CardDefaults.colors(
                containerColor = Color.Transparent,
                focusedContainerColor = Color.Transparent
            ),
            border = CardDefaults.border(
                focusedBorder = Border(
                    border = NuvioTheme.focusRing.border(2.dp),
                    shape = cardShape
                )
            ),
            scale = CardDefaults.scale(focusedScale = 1.03f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(cardShape)
                    .background(placeholderColor)
            ) {
                if (item.poster.isNullOrBlank()) {
                    MonochromePosterPlaceholder(contentDescription = item.name)
                } else {
                    AsyncImage(
                        model = item.poster,
                        contentDescription = item.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        placeholder = placeholderPainter,
                        error = placeholderPainter,
                        fallback = placeholderPainter
                    )
                }
                if (isWatched) {
                    WatchedMarker(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .zIndex(2f),
                        size = 18.dp,
                        iconSize = 15.dp
                    )
                }
            }
        }
        Text(
            text = item.name,
            color = NuvioTheme.colors.TextPrimary,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp)
        )
        if (metaText.isNotEmpty()) {
            Text(
                text = metaText,
                color = NuvioTheme.colors.TextSecondary,
                fontSize = 9.sp,
                lineHeight = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 1.dp)
            )
        }
    }
}

/** Year + rating under a grid card, as in the reference ("2026 · 7.4"). */
private fun searchMetaText(item: com.nuvio.tv.domain.model.MetaPreview): String {
    val year = item.releaseInfo?.let { SEARCH_YEAR_REGEX.find(it)?.value }
    val rating = item.imdbRating?.let { String.format(java.util.Locale.US, "%.1f", it) }
    return listOfNotNull(year, rating).joinToString(" · ")
}

/** The grid's loading state: the same seven columns, empty. */
@Composable
private fun SearchResultsSkeleton(modifier: Modifier = Modifier) {
    val shimmerOffset = rememberPlaceholderShimmerOffsetState("searchResultsSkeleton")
    val cardShape = remember { RoundedCornerShape(8.dp) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = NuvioTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(SEARCH_GRID_ROW_GAP)
    ) {
        repeat(SEARCH_SKELETON_ROW_COUNT) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SEARCH_GRID_COLUMN_GAP)
            ) {
                repeat(TOP_RESULTS_COLUMNS) {
                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .clip(cardShape)
                                .background(NuvioTheme.colors.BackgroundCard)
                                .placeholderCardShimmer(shimmerOffset)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .padding(top = 5.dp)
                                .height(10.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(NuvioTheme.colors.BackgroundCard)
                                .placeholderCardShimmer(shimmerOffset)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .padding(top = 3.dp)
                                .height(8.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(NuvioTheme.colors.BackgroundCard)
                                .placeholderCardShimmer(shimmerOffset)
                        )
                    }
                }
            }
        }
    }
}

private val NAVIGATION_KEYS = setOf(
    KeyEvent.KEYCODE_DPAD_UP,
    KeyEvent.KEYCODE_DPAD_DOWN,
    KeyEvent.KEYCODE_DPAD_LEFT,
    KeyEvent.KEYCODE_DPAD_RIGHT,
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER,
    KeyEvent.KEYCODE_NUMPAD_ENTER
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel = hiltViewModel(),
    onNavigateToDetail: (String, String, String) -> Unit,
    onNavigateToSeeAll: (catalogId: String, addonId: String, type: String) -> Unit = { _, _, _ -> },
    onOpenDiscover: () -> Unit = {},
    onOpenLiveTv: () -> Unit = {},
    // Live TV fork: your provider's On Demand titles (the On Demand row).
    onOpenOnDemand: (itemId: String, itemType: String, addonBaseUrl: String?, onDemandUid: String) -> Unit = { _, _, _, _ -> },
    onPlayOnDemand: (url: String, title: String, type: String, poster: String?, contentId: String, contentName: String, season: Int?, episode: Int?, episodeName: String?) -> Unit = { _, _, _, _, _, _, _, _, _ -> }
) {
    val uiState by viewModel.uiState.collectAsState()
    val watchedMovieIds by viewModel.watchedMovieIds.collectAsState()
    val watchedSeriesIds by viewModel.watchedSeriesIds.collectAsState()
    val context = LocalContext.current
    val view = LocalView.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val strVoiceNoSpeech = stringResource(R.string.search_voice_no_speech)
    val strVoiceMicPermission = stringResource(R.string.search_voice_mic_permission)
    val strVoiceFailed = stringResource(R.string.search_voice_failed)
    val strVoiceUnavailable = stringResource(R.string.search_voice_unavailable)
    val voiceFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }
    val discoverFirstItemFocusRequester = remember { FocusRequester() }
    val recentClearHistoryFocusRequester = remember { FocusRequester() }
    val discoverButtonFocusRequester = remember { FocusRequester() }
    var isSearchFieldFocused by remember { mutableStateOf(false) }
    // Track the whole input row, including voice and Discover.
    var inputRowHasFocus by remember { mutableStateOf(false) }
    var isRecentSearchSectionFocused by remember { mutableStateOf(false) }
    var focusResults by remember { mutableStateOf(false) }
    var pendingFocusMoveToResultsQuery by remember { mutableStateOf<String?>(null) }
    var pendingFocusMoveSawSearching by remember { mutableStateOf(false) }
    var pendingFocusMoveHadExistingSearchRows by remember { mutableStateOf(false) }
    var isVoiceListening by remember { mutableStateOf(false) }
    var voiceRmsLevel by remember { mutableStateOf(0f) }
    var discoverFocusedItemIndex by rememberSaveable { mutableStateOf(0) }
    var restoreDiscoverFocus by rememberSaveable { mutableStateOf(false) }
    var pendingDiscoverRestoreOnResume by rememberSaveable { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    // Latches the Back-to-field step until the user navigates, types or submits. Focus alone cannot
    // lift it: closing the Fire TV keyboard moves focus into the recent searches with no key press,
    // which would otherwise re-enable this handler.
    var backToFieldLatched by remember { mutableStateOf(false) }
    val onVoiceQueryResultState = rememberUpdatedState<(String) -> Unit> { recognized ->
        if (recognized.isNotBlank()) {
            backToFieldLatched = false
            viewModel.onEvent(SearchEvent.QueryChanged(recognized))
            viewModel.onEvent(SearchEvent.SubmitSearch)
            focusResults = false
            pendingFocusMoveToResultsQuery = recognized
            pendingFocusMoveSawSearching = false
            pendingFocusMoveHadExistingSearchRows =
                uiState.submittedQuery.trim().length >= MIN_SEARCH_QUERY_LENGTH &&
                    uiState.catalogRows.any { it.items.isNotEmpty() }
        } else {
            Toast.makeText(context, strVoiceNoSpeech, Toast.LENGTH_SHORT).show()
        }
    }
    val isVoiceSearchAvailable = remember(context) { SpeechRecognizer.isRecognitionAvailable(context) }
    val topInputFocusRequester = remember(isVoiceSearchAvailable) {
        if (isVoiceSearchAvailable) voiceFocusRequester else searchFocusRequester
    }
    // Whichever of voice/text field was focused last is where Up or Back from results returns to.
    var lastInputWasVoice by remember { mutableStateOf(isVoiceSearchAvailable) }
    val lastInputFocusRequester =
        if (isVoiceSearchAvailable && lastInputWasVoice) voiceFocusRequester else searchFocusRequester
    val speechRecognizer = remember(context, isVoiceSearchAvailable) {
        if (isVoiceSearchAvailable) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        } else {
            null
        }
    }
    val buildRecognizeIntent: () -> Intent = {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
    }
    val hasRecordAudioPermission by remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var recordAudioPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val requestAudioPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        recordAudioPermissionGranted = granted
        if (granted) {
            isVoiceListening = true
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.startListening(buildRecognizeIntent())
            }.onFailure {
                isVoiceListening = false
                Toast.makeText(context, strVoiceUnavailable, Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, strVoiceMicPermission, Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(hasRecordAudioPermission) {
        recordAudioPermissionGranted = hasRecordAudioPermission
    }
    DisposableEffect(speechRecognizer) {
        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) {
                // Normalize RMS dB to 0..1 range. Typical values: -2 (silence) to 10 (loud).
                voiceRmsLevel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            }
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onError(error: Int) {
                isVoiceListening = false
                voiceRmsLevel = 0f
                Log.w("SearchScreen", "Voice recognition error: $error")
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        Toast.makeText(context, strVoiceNoSpeech, Toast.LENGTH_SHORT).show()
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_CLIENT -> Unit
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        Toast.makeText(context, strVoiceMicPermission, Toast.LENGTH_SHORT).show()
                    else ->
                        Toast.makeText(context, strVoiceFailed, Toast.LENGTH_SHORT).show()
                }
            }

            override fun onResults(results: Bundle?) {
                isVoiceListening = false
                voiceRmsLevel = 0f
                val recognized = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                    .trim()
                onVoiceQueryResultState.value(recognized)
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
        }

        speechRecognizer?.setRecognitionListener(listener)
        onDispose {
            speechRecognizer?.setRecognitionListener(null)
            speechRecognizer?.destroy()
        }
    }
    val launchVoiceSearch: () -> Unit = {
        if (!isVoiceSearchAvailable || speechRecognizer == null) {
            Toast.makeText(context, strVoiceUnavailable, Toast.LENGTH_SHORT).show()
        } else if (!recordAudioPermissionGranted) {
            requestAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            isVoiceListening = true
            runCatching {
                speechRecognizer.cancel()
                speechRecognizer.startListening(buildRecognizeIntent())
            }.onFailure {
                isVoiceListening = false
                Toast.makeText(context, strVoiceUnavailable, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val posterCardStyle = remember(uiState.posterCardCornerRadiusDp) {
        PosterCardStyle(
            cornerRadius = uiState.posterCardCornerRadiusDp.dp,
            focusedBorderWidth = PosterCardDefaults.Style.focusedBorderWidth,
            focusedScale = PosterCardDefaults.Style.focusedScale
        )
    }

    val trimmedQuery = remember(uiState.query) { uiState.query.trim() }
    val trimmedSubmittedQuery = remember(uiState.submittedQuery) { uiState.submittedQuery.trim() }
    // Live TV fork: what this search shows (by where it was opened from: the guide and On Demand
    // as set in Live TV settings; from anywhere else, everything).
    val searchScope = com.nuvio.tv.livetv.ui.rememberSearchScope()
    // Live TV fork: matching IPTV channels and programmes.
    val liveTvResults = com.nuvio.tv.livetv.ui.rememberLiveTvSearchResults(
        query = trimmedSubmittedQuery,
        onOpened = onOpenLiveTv,
        enabled = searchScope.live
    )
    val liveTvRowFocusRequester = remember { FocusRequester() }
    val hasLiveTvResults = trimmedSubmittedQuery.length >= MIN_SEARCH_QUERY_LENGTH && liveTvResults.hits.isNotEmpty()
    // Live TV fork: your provider's own movies and series (also ones none of your addons have).
    val onDemandResults = com.nuvio.tv.livetv.ondemand.rememberOnDemandSearchResults(
        query = trimmedSubmittedQuery,
        enabled = searchScope.onDemand
    )
    val onDemandRowFocusRequester = remember { FocusRequester() }
    val hasOnDemandResults = trimmedSubmittedQuery.length >= MIN_SEARCH_QUERY_LENGTH && onDemandResults.items.isNotEmpty()
    // The first of the fork's rows (above the addon rows): where Down from the field goes.
    val hasForkResults = hasLiveTvResults || hasOnDemandResults
    val forkEntryFocusRequester = if (hasLiveTvResults) liveTvRowFocusRequester else onDemandRowFocusRequester

    // The results grid is one section, so it has one remembered focus index and one requester
    // per card (recreated lazily, keyed by the title).
    val gridEntryFocusRequester = remember { FocusRequester() }
    val gridCardFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    // Mirrors the focused card so Back and the poster options know where they are.
    var focusedGridIndex by remember { mutableIntStateOf(viewModel.savedFocusItemIndex.coerceAtLeast(0)) }
    var lastFocusedRowKey by remember { mutableStateOf(viewModel.savedFocusRowKey) }
    var posterOptionsRowKey by remember { mutableStateOf<String?>(null) }

    val saveSearchFocusForDetail: (Int) -> Unit = { index ->
        viewModel.savedFocusRowKey = TOP_RESULTS_ROW_KEY
        viewModel.savedFocusItemIndex = index
        viewModel.hasSavedSearchFocus = true
    }

    // Live TV fork: every search shows everything (Live TV, movies and series), wherever it
    // was opened from, unless set otherwise for the guide and On Demand in Live TV settings.
    // Back to "everything" once this search is closed for good (not while a details page it
    // opened is on top, so coming back keeps the same results).
    val searchLifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    remember(searchLifecycle) {
        searchLifecycle.lifecycle.addObserver(androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_DESTROY) {
                com.nuvio.tv.livetv.ui.LiveTvSearchBridge.origin.value = com.nuvio.tv.livetv.ui.LiveTvSearchBridge.HOME
            }
        })
        true
    }
    // Live TV fork: the harness's scope chips (All / Movies / Series / Live TV). They filter the
    // sections the app already has — the harness's "Sports" chip has no search scope here yet.
    var searchChip by rememberSaveable { mutableStateOf(SearchChip.All) }
    // iptv-design .grid-posters: one "Top results" section across every addon instead of a row
    // per addon. Entries keep their addon because opening a title needs its base URL.
    val searchGridItems = remember(uiState.catalogRows, searchScope.catalog, searchChip) {
        if (!searchScope.catalog || searchChip == SearchChip.LiveTv) {
            emptyList()
        } else {
            val seenIds = HashSet<String>()
            buildList {
                uiState.catalogRows.forEach { row ->
                    val include = when (searchChip) {
                        SearchChip.All -> true
                        SearchChip.Movies -> row.type == com.nuvio.tv.domain.model.ContentType.MOVIE
                        SearchChip.Series -> row.type == com.nuvio.tv.domain.model.ContentType.SERIES
                        SearchChip.LiveTv -> false
                    }
                    if (!include) return@forEach
                    row.items.forEach { item ->
                        // Skeleton placeholders are not results; the grid draws its own.
                        if (item.id.startsWith("__placeholder_")) return@forEach
                        // The same title can come back from several addons; show it once.
                        if (seenIds.add(item.id)) {
                            add(SearchGridEntry(item = item, addonBaseUrl = row.addonBaseUrl))
                        }
                    }
                }
            }
        }
    }
    val hasCatalogResults = searchGridItems.isNotEmpty()
    val gridRows = remember(searchGridItems) { searchGridItems.chunked(TOP_RESULTS_COLUMNS) }
    val visibleGridItemKeys = remember(searchGridItems) {
        searchGridItems.mapTo(mutableSetOf()) { it.key }
    }
    // Drop requesters for cards a new search removed, and keep the first card's requester shared
    // with the entry requester so Down from the field always lands on it.
    LaunchedEffect(visibleGridItemKeys) {
        gridCardFocusRequesters.keys.retainAll(visibleGridItemKeys)
    }
    // Set once the grid is on screen so the first card can take the focus requester.
    val gridCardRequesterFor: (Int, String) -> FocusRequester = { index, key ->
        if (index == 0) {
            gridCardFocusRequesters[key] = gridEntryFocusRequester
            gridEntryFocusRequester
        } else {
            gridCardFocusRequesters.getOrPut(key) { FocusRequester() }
        }
    }
    // Live TV fork: the sections in the order set in Live TV settings (Search & Streams), only
    // the ones with results. Down from the field goes to the first; Up from each to the one above.
    val presentSections = searchScope.order.filter { kind ->
        when (searchChip) {
            SearchChip.Movies, SearchChip.Series -> kind == "catalog" && hasCatalogResults
            SearchChip.LiveTv -> (kind == "live" && hasLiveTvResults) || (kind == "ondemand" && hasOnDemandResults)
            SearchChip.All -> when (kind) {
                "live" -> hasLiveTvResults
                "ondemand" -> hasOnDemandResults
                else -> hasCatalogResults
            }
        }
    }
    fun sectionEntry(kind: String): FocusRequester? = when (kind) {
        "live" -> liveTvRowFocusRequester
        "ondemand" -> onDemandRowFocusRequester
        "catalog" -> gridEntryFocusRequester
        else -> null
    }
    /** What Up from a section's first row goes to: the section above it, or the search field. */
    fun sectionUp(kind: String): FocusRequester? {
        val i = presentSections.indexOf(kind)
        if (i <= 0) return searchFocusRequester
        // Below the addon rows: plain Up reaches their last row.
        return sectionEntry(presentSections[i - 1])
    }
    val catalogIndexInOrder = searchScope.order.indexOf("catalog").coerceAtLeast(0)
    val forkBeforeCatalog = searchScope.order.take(catalogIndexInOrder)
    val forkAfterCatalog = searchScope.order.drop(catalogIndexInOrder + 1)
    val presentSectionKey = presentSections.joinToString(",")

    val isDiscoverMode = remember(uiState.discoverLocation, trimmedQuery, trimmedSubmittedQuery) {
        shouldShowDiscoverInSearch(
            discoverLocation = uiState.discoverLocation,
            query = trimmedQuery,
            submittedQuery = trimmedSubmittedQuery
        )
    }
    LaunchedEffect(isDiscoverMode) {
        if (isDiscoverMode) viewModel.ensureDiscoverLoaded()
    }
    val hasPendingUnsubmittedQuery = remember(isDiscoverMode, trimmedQuery, trimmedSubmittedQuery) {
        !isDiscoverMode &&
            trimmedQuery.length >= MIN_SEARCH_QUERY_LENGTH &&
            trimmedQuery != trimmedSubmittedQuery
    }
    val showRecentSearches = remember(
        trimmedQuery,
        uiState.recentSearches
    ) {
        trimmedQuery.isEmpty() &&
            uiState.recentSearches.isNotEmpty()
    }
    val canMoveToResults = remember(
        isDiscoverMode,
        trimmedSubmittedQuery,
        hasCatalogResults
    ) {
        if (isDiscoverMode) {
            false
        } else {
            trimmedSubmittedQuery.length >= MIN_SEARCH_QUERY_LENGTH && hasCatalogResults
        }
    }
    val submitCurrentQuery: (String) -> Unit = { submittedQuery ->
        viewModel.onEvent(SearchEvent.SubmitSearch)
        // Submitting moves focus into the results without a key event on an on-screen keyboard.
        backToFieldLatched = false
        focusResults = false
        if (submittedQuery.length >= MIN_SEARCH_QUERY_LENGTH) {
            pendingFocusMoveToResultsQuery = submittedQuery
            pendingFocusMoveSawSearching = false
            pendingFocusMoveHadExistingSearchRows =
                trimmedSubmittedQuery.length >= MIN_SEARCH_QUERY_LENGTH && hasCatalogResults
        } else {
            pendingFocusMoveToResultsQuery = null
            pendingFocusMoveSawSearching = false
            pendingFocusMoveHadExistingSearchRows = false
        }
    }
    // Live TV fork: a programme sent from the TV guide ("Find & stream in Nuvio").
    LaunchedEffect(Unit) {
        com.nuvio.tv.livetv.ui.LiveTvSearchBridge.pending.collect { title ->
            if (title == null) return@collect
            com.nuvio.tv.livetv.ui.LiveTvSearchBridge.consume()
            viewModel.onEvent(SearchEvent.QueryChanged(title))
            submitCurrentQuery(title)
        }
    }
    val handleQueryChanged: (String) -> Unit = { nextQuery ->
        // A real edit is user intent. An IME that re-commits the same text on dismiss is not.
        if (nextQuery != uiState.query) backToFieldLatched = false
        val previousQuery = uiState.query.trim()
        val trimmedNextQuery = nextQuery.trim()
        val selectedSuggestion = trimmedNextQuery.length >= MIN_SEARCH_QUERY_LENGTH &&
            trimmedNextQuery != trimmedSubmittedQuery &&
            uiState.suggestions.any { it.equals(trimmedNextQuery, ignoreCase = true) } &&
            trimmedNextQuery.startsWith(previousQuery, ignoreCase = true) &&
            trimmedNextQuery.length - previousQuery.length > 1

        focusResults = false
        pendingFocusMoveToResultsQuery = null
        pendingFocusMoveSawSearching = false
        pendingFocusMoveHadExistingSearchRows = false
        viewModel.onEvent(SearchEvent.QueryChanged(nextQuery))
        if (selectedSuggestion) {
            submitCurrentQuery(trimmedNextQuery)
        }
    }
    val handleQueryCleared: () -> Unit = {
        backToFieldLatched = false
        focusResults = false
        pendingFocusMoveToResultsQuery = null
        pendingFocusMoveSawSearching = false
        pendingFocusMoveHadExistingSearchRows = false
        viewModel.onEvent(SearchEvent.ClearQuery)
    }
    val submitRecentSearch: (String) -> Unit = { recentQuery ->
        val trimmedRecentQuery = recentQuery.trim()
        if (trimmedRecentQuery.isNotEmpty()) {
            runCatching { topInputFocusRequester.requestFocus() }
            viewModel.onEvent(SearchEvent.QueryChanged(trimmedRecentQuery))
            submitCurrentQuery(trimmedRecentQuery)
        }
    }

    LaunchedEffect(focusResults, isDiscoverMode, uiState.discoverResults.size) {
        if (focusResults && isDiscoverMode && uiState.discoverResults.isNotEmpty()) {
            delay(100)
            runCatching { discoverFirstItemFocusRequester.requestFocus() }
            focusResults = false
            pendingFocusMoveToResultsQuery = null
            pendingFocusMoveSawSearching = false
            pendingFocusMoveHadExistingSearchRows = false
        }
    }

    LaunchedEffect(
        pendingFocusMoveToResultsQuery,
        pendingFocusMoveSawSearching,
        pendingFocusMoveHadExistingSearchRows,
        uiState.isSearching,
        uiState.submittedQuery,
        canMoveToResults,
        isDiscoverMode
    ) {
        val pendingQuery = pendingFocusMoveToResultsQuery ?: return@LaunchedEffect
        val currentSubmittedQuery = uiState.submittedQuery.trim()
        if (currentSubmittedQuery != pendingQuery) return@LaunchedEffect

        if (uiState.isSearching) {
            pendingFocusMoveSawSearching = true
            return@LaunchedEffect
        }

        val shouldRequireSeenSearching = pendingFocusMoveHadExistingSearchRows
        if ((shouldRequireSeenSearching && !pendingFocusMoveSawSearching) || !canMoveToResults) {
            return@LaunchedEffect
        }

        if (isDiscoverMode) {
            focusResults = true
        } else {
            // Use explicit first-item focus for deterministic landing on row 1 / column 1.
            delay(80)
            focusResults = true
        }
        pendingFocusMoveToResultsQuery = null
        pendingFocusMoveSawSearching = false
        pendingFocusMoveHadExistingSearchRows = false
    }

    // Submitting (or an on-screen keyboard's Done) lands on the first result, whichever section
    // comes first, exactly like Down from the search field.
    LaunchedEffect(focusResults, presentSectionKey, hasCatalogResults) {
        if (!focusResults) return@LaunchedEffect
        val firstSection = presentSections.firstOrNull()
        if (firstSection == null) {
            focusResults = false
            return@LaunchedEffect
        }
        delay(80)
        sectionEntry(firstSection)?.let { runCatching { it.requestFocus() } }
        focusResults = false
    }

    val initialFocusRequester = topInputFocusRequester

    LaunchedEffect(Unit) {
        if (viewModel.hasSavedSearchFocus) return@LaunchedEffect
        if (pendingDiscoverRestoreOnResume || restoreDiscoverFocus) return@LaunchedEffect
        repeat(2) { withFrameNanos { } }
        runCatching { initialFocusRequester.requestFocus() }
    }

    // Restore the Discover button after returning.
    LaunchedEffect(restoreDiscoverFocus) {
        if (!restoreDiscoverFocus) return@LaunchedEffect
        repeat(2) { withFrameNanos { } }
        runCatching { discoverButtonFocusRequester.requestFocus() }
        restoreDiscoverFocus = false
    }

    // Push search suggestions to the native keyboard suggestion bar. Keyed on the query as well
    // as the list: the keyboard rebuilds its strip as the query changes, so completions have to
    // be pushed again even when the list is unchanged.
    LaunchedEffect(uiState.query, uiState.suggestions) {
        val imm = context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            ?: return@LaunchedEffect
        val completions = uiState.suggestions.mapIndexed { index, name ->
            CompletionInfo(index.toLong(), index, name)
        }.toTypedArray()
        imm.displayCompletions(view, completions)
    }

    var isScreenActive by remember { mutableStateOf(true) }
    val latestPendingDiscoverRestore by rememberUpdatedState(pendingDiscoverRestoreOnResume)
    val latestInitialFocusRequester by rememberUpdatedState(initialFocusRequester)
    val latestShouldKeepSearchFocus by rememberUpdatedState(
        focusResults || uiState.isSearching || isVoiceListening
    )
    val latestGridItems by rememberUpdatedState(searchGridItems)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isScreenActive = true
                if (latestPendingDiscoverRestore) {
                    restoreDiscoverFocus = true
                    pendingDiscoverRestoreOnResume = false
                } else if (viewModel.hasSavedSearchFocus) {
                    // Returning from details: land back on the card the user opened.
                    val targetIndex = viewModel.savedFocusItemIndex.coerceAtLeast(0)
                    val targetKey = latestGridItems.getOrNull(targetIndex)?.key
                    coroutineScope.launch {
                        repeat(2) { withFrameNanos { } }
                        val requester = targetKey?.let { gridCardFocusRequesters[it] }
                            ?: gridEntryFocusRequester
                        runCatching { requester.requestFocus() }
                        viewModel.hasSavedSearchFocus = false
                    }
                } else if (!latestShouldKeepSearchFocus) {
                    // Keep resume and entry consistent; ON_RESUME also fires on entry.
                    coroutineScope.launch {
                        repeat(2) { withFrameNanos { } }
                        runCatching { latestInitialFocusRequester.requestFocus() }
                    }
                }
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                isScreenActive = false
                keyboardController?.hide()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val imeTeardownKeyBypass = remember { ImeTeardownKeyBypass() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imeTeardownKeyBypass(imeTeardownKeyBypass)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                    keyEvent.nativeKeyEvent.keyCode in NAVIGATION_KEYS
                ) {
                    backToFieldLatched = false
                }
                false
            }
            .background(NuvioTheme.colors.Background),
        contentAlignment = Alignment.TopCenter
    ) {
        // Live TV fork: a channel picked in the results plays behind them (TiviMate style).
        com.nuvio.tv.livetv.ui.LiveTvSearchPreview(liveTvResults, Modifier.matchParentSize())
        val listState = rememberLazyListState()

        // Step back within Search before falling through to the root handler.
        BackHandler(
            enabled = !inputRowHasFocus && !backToFieldLatched &&
                (isRecentSearchSectionFocused || (!isDiscoverMode && lastFocusedRowKey != null))
        ) {
            backToFieldLatched = true
            coroutineScope.launch {
                listState.scrollToItem(0)
                runCatching { lastInputFocusRequester.requestFocus() }
                // The focus request can start an input session and show the keyboard.
                keyboardController?.hide()
            }
        }

        // Skip the initial composition; there is nothing stale to reset yet.
        var lastScrollResetQuery by remember { mutableStateOf(uiState.query) }
        LaunchedEffect(uiState.query) {
            if (uiState.query == lastScrollResetQuery) return@LaunchedEffect
            lastScrollResetQuery = uiState.query
            // Clear stale focus so the restorer cannot return to an item from the previous query.
            focusedGridIndex = 0
            viewModel.savedFocusItemIndex = 0
            viewModel.savedFocusRowKey = null
            viewModel.hasSavedSearchFocus = false
            viewModel.savedRowScrollPositions = emptyMap()
            listState.scrollToItem(0)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .recompositionHighlighter()
                .dpadRepeatThrottle(),
            state = listState,
            contentPadding = PaddingValues(
                top = if (isDiscoverMode) 10.dp else NuvioTheme.spacing.lg,
                bottom = NuvioTheme.spacing.lg
            ),
            verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.lg)
        ) {
            item(key = "search_title") {
                // iptv-design .page-title (34 px) at 10-foot scale; .page-pad starts the page
                // 44 px in, i.e. 22 dp after the sidebar panel.
                Text(
                    text = "Search",
                    color = NuvioTheme.colors.TextPrimary,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.4).sp,
                    modifier = Modifier.padding(start = NuvioTheme.spacing.lg, top = NuvioTheme.spacing.sm)
                )
            }
            item(key = "search_input") {
                SearchInputField(
                    modifier = Modifier.onFocusChanged { inputRowHasFocus = it.hasFocus },
                    query = uiState.query,
                    canMoveToResults = (canMoveToResults && searchScope.catalog) || hasForkResults,
                    voiceFocusRequester = if (isVoiceSearchAvailable) voiceFocusRequester else null,
                    searchFocusRequester = searchFocusRequester,
                    onSearchFieldFocusChanged = { focused ->
                        isSearchFieldFocused = focused
                        imeTeardownKeyBypass.onTextFieldFocusChanged(focused)
                        if (focused) lastInputWasVoice = false
                    },
                    onVoiceFocusChanged = { focused -> if (focused) lastInputWasVoice = true },
                    onQueryChanged = handleQueryChanged,
                    onQueryCleared = handleQueryCleared,
                    onSubmit = {
                        submitCurrentQuery(uiState.query.trim())
                    },
                    showVoiceSearch = isVoiceSearchAvailable,
                    isVoiceListening = isVoiceListening,
                    voiceRmsLevel = voiceRmsLevel,
                    onVoiceSearch = launchVoiceSearch,
                    onMoveToResults = {
                        // D-pad down from the text field is the user's confirmation that the
                        // live-search results are useful, even before a particular card opens.
                        viewModel.onEvent(SearchEvent.RememberSearchFromTextInput)
                        // Live TV fork: to the first section in the set order (Live TV or On Demand
                        // when they come first; otherwise the addon rows, as usual).
                        val firstEntry = presentSections.firstOrNull()?.let { sectionEntry(it) }
                        if (firstEntry != null && runCatching { firstEntry.requestFocus() }.isSuccess) {
                            focusResults = false
                        } else {
                            focusResults = true
                        }
                    },
                    onOpenDiscover = {
                        // Arm the restore so coming back lands on this button rather than the
                        // default entry focus.
                        pendingDiscoverRestoreOnResume = true
                        onOpenDiscover()
                    },
                    discoverFocusRequester = discoverButtonFocusRequester,
                    showDiscoverButton = uiState.discoverLocation == DiscoverLocation.IN_SEARCH,
                    keyboardController = keyboardController,
                    clearHistoryFocusRequester = if (showRecentSearches) recentClearHistoryFocusRequester else null,
                    isScreenActive = isScreenActive
                )
            }

            item(key = "search_chips") {
                SearchChips(
                    selected = searchChip,
                    onSelect = { searchChip = it },
                    modifier = Modifier.padding(start = NuvioTheme.spacing.lg, top = NuvioTheme.spacing.xs)
                )
            }

            if (isDiscoverMode) {
                if (showRecentSearches) {
                    item(key = "recent_searches") {
                        RecentSearchesSection(
                            recentSearches = uiState.recentSearches,
                            onSearchSelected = submitRecentSearch,
                            onClearHistory = {
                                viewModel.onEvent(SearchEvent.ClearRecentSearches)
                            },
                            onRemoveSearch = { query ->
                                viewModel.onEvent(SearchEvent.RemoveRecentSearch(query))
                            },
                            onSectionFocusChanged = { focused -> isRecentSearchSectionFocused = focused },
                            clearHistoryFocusRequester = recentClearHistoryFocusRequester,
                            emptyHistoryFocusRequester = searchFocusRequester,
                            modifier = Modifier.padding(horizontal = 52.dp)
                        )
                    }
                } else {
                    item(key = "search_start") {
                        EmptyScreenState(
                            title = stringResource(R.string.search_start_title),
                            subtitle = stringResource(R.string.search_start_subtitle),
                            icon = Icons.Default.Search
                        )
                    }
                }
            } else {
                // The "press Done to search" hint is gone: search now runs as you type, so the
                // instruction is wrong, and it was re-appearing on every keystroke. Neither the
                // mobile nor the desktop client shows an equivalent message.

                // Live TV fork: the Live TV and On Demand rows, above or below the addon rows as
                // set in Live TV settings (Search & Streams).
                fun androidx.compose.foundation.lazy.LazyListScope.forkSection(kind: String) {
                    when (kind) {
                        "live" -> if (hasLiveTvResults) {
                            item(key = "live_tv_results") {
                                com.nuvio.tv.livetv.ui.LiveTvSearchRow(
                                    results = liveTvResults,
                                    entryFocusRequester = liveTvRowFocusRequester,
                                    upFocusRequester = sectionUp("live"),
                                    posterCardStyle = posterCardStyle
                                )
                            }
                        }
                        "ondemand" -> if (hasOnDemandResults) {
                            item(key = "on_demand_results") {
                                com.nuvio.tv.livetv.ondemand.OnDemandSearchRow(
                                    results = onDemandResults,
                                    entryFocusRequester = onDemandRowFocusRequester,
                                    upFocusRequester = sectionUp("ondemand"),
                                    onOpenDetail = onOpenOnDemand,
                                    onPlay = onPlayOnDemand,
                                    posterCardStyle = posterCardStyle
                                )
                            }
                        }
                    }
                }
                forkBeforeCatalog.forEach { forkSection(it) }

                when {
                    trimmedSubmittedQuery.length < MIN_SEARCH_QUERY_LENGTH && !hasPendingUnsubmittedQuery -> {
                        item {
                            if (showRecentSearches) {
                                RecentSearchesSection(
                                    recentSearches = uiState.recentSearches,
                                    onSearchSelected = submitRecentSearch,
                                    onClearHistory = {
                                        viewModel.onEvent(SearchEvent.ClearRecentSearches)
                                    },
                                    onRemoveSearch = { query ->
                                        viewModel.onEvent(SearchEvent.RemoveRecentSearch(query))
                                    },
                                    onSectionFocusChanged = { focused ->
                                        isRecentSearchSectionFocused = focused
                                    },
                                    clearHistoryFocusRequester = recentClearHistoryFocusRequester,
                                    emptyHistoryFocusRequester = searchFocusRequester,
                                    modifier = Modifier.padding(horizontal = 52.dp)
                                )
                            } else {
                                EmptyScreenState(
                                    title = stringResource(R.string.search_start_title),
                                    subtitle = if (uiState.discoverLocation == DiscoverLocation.OFF) {
                                        stringResource(R.string.search_start_subtitle_no_discover)
                                    } else {
                                        stringResource(R.string.search_start_subtitle)
                                    },
                                    icon = Icons.Default.Search
                                )
                            }
                        }
                    }

                    // Nothing to show yet, either still waiting on the debounce or on the first
                    // responses. The grid gets its own skeleton cells, laid out like the results.
                    searchScope.catalog && searchChip != SearchChip.LiveTv &&
                        (hasPendingUnsubmittedQuery || uiState.isSearching) && !hasCatalogResults -> {
                        item(key = "search_skeleton_grid") {
                            SearchResultsSkeleton()
                        }
                    }

                    searchScope.catalog && uiState.error != null && uiState.catalogRows.isEmpty() -> {
                        item {
                            ErrorState(
                                message = uiState.error ?: stringResource(R.string.search_error_failed),
                                onRetry = { viewModel.onEvent(SearchEvent.Retry) }
                            )
                        }
                    }

                    // Live TV fork: On Demand is still looking (big providers take a few seconds):
                    // say so, instead of "no results" until its row turns up.
                    (!searchScope.catalog || (!uiState.isSearching && !hasPendingUnsubmittedQuery)) &&
                        !hasCatalogResults &&
                        liveTvResults.hits.isEmpty() && onDemandResults.items.isEmpty() && onDemandResults.searching -> {
                        item {
                            EmptyScreenState(
                                title = "Still searching…",
                                subtitle = "Looking through your On Demand movies and series",
                                icon = Icons.Default.Search
                            )
                        }
                    }

                    (!searchScope.catalog || (!uiState.isSearching && !hasPendingUnsubmittedQuery)) &&
                        !hasCatalogResults &&
                        liveTvResults.hits.isEmpty() && onDemandResults.items.isEmpty() -> {
                        item {
                            EmptyScreenState(
                                title = stringResource(R.string.search_no_results_title),
                                subtitle = stringResource(R.string.search_no_results_subtitle),
                                icon = Icons.Default.Search
                            )
                        }
                    }

                    else -> {
                        if (hasCatalogResults) {
                            itemsIndexed(
                                items = gridRows,
                                key = { rowIndex, _ -> "top_results_row_$rowIndex" },
                                contentType = { _, _ -> "top_results_row" }
                            ) { rowIndex, rowEntries ->
                                Column {
                                    // The row head belongs to the first row so the grid sits
                                    // close under it, as in the harness (.row-head margin 14 px).
                                    if (rowIndex == 0) {
                                        TopResultsHeader(
                                            matchCount = searchGridItems.size,
                                            modifier = Modifier.padding(bottom = SEARCH_GRID_ROW_GAP)
                                        )
                                    }
                                    SearchResultsGridRow(
                                        entries = rowEntries,
                                        rowIndex = rowIndex,
                                        columns = TOP_RESULTS_COLUMNS,
                                        requesterFor = gridCardRequesterFor,
                                        upFocusRequester = if (rowIndex == 0) sectionUp("catalog") else null,
                                        isItemWatched = { item ->
                                            val isSeries = item.apiType.equals("series", ignoreCase = true) ||
                                                item.apiType.equals("tv", ignoreCase = true)
                                            if (isSeries) item.id in watchedSeriesIds else item.id in watchedMovieIds
                                        },
                                        onFocused = { itemIndex, entry ->
                                            if (focusResults) focusResults = false
                                            // User manually navigated to the grid — cancel any
                                            // pending auto-focus so it doesn't steal focus later.
                                            pendingFocusMoveToResultsQuery = null
                                            focusedGridIndex = itemIndex
                                            lastFocusedRowKey = TOP_RESULTS_ROW_KEY
                                            // Prefetch meta for the focused item to warm the detail screen.
                                            viewModel.prefetchMetaOnFocus(entry.item.id, entry.item.rawType)
                                        },
                                        onClick = { itemIndex, entry ->
                                            focusedGridIndex = itemIndex
                                            lastFocusedRowKey = TOP_RESULTS_ROW_KEY
                                            saveSearchFocusForDetail(itemIndex)
                                            val backdrop = viewModel.getCachedBackdrop(
                                                entry.item.id,
                                                entry.item.apiType
                                            ) ?: entry.item.backdropUrl
                                            HeroBackdropState.update(backdrop)
                                            onNavigateToDetail(
                                                entry.item.id,
                                                entry.item.apiType,
                                                entry.addonBaseUrl
                                            )
                                        },
                                        onLongPress = { entry ->
                                            posterOptionsRowKey = TOP_RESULTS_ROW_KEY
                                            viewModel.posterOptions.show(entry.item, entry.addonBaseUrl)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                // Live TV fork: sections set to come after the addon rows.
                forkAfterCatalog.forEach { forkSection(it) }
            }
        }
    }

    val posterOptionsState by viewModel.posterOptions.state.collectAsState()
    com.nuvio.tv.ui.components.posteroptions.PosterOptionsHost(
        calendarBell = true,
        state = posterOptionsState,
        controller = viewModel.posterOptions,
        onNavigateToDetail = { id, type, addonBaseUrl ->
            // Consume it, so a later navigation cannot reuse this card.
            posterOptionsRowKey?.let { saveSearchFocusForDetail(focusedGridIndex) }
            posterOptionsRowKey = null
            val clickedItem = uiState.catalogRows
                .flatMap { it.items }
                .firstOrNull { it.id == id }
                ?: uiState.discoverResults.firstOrNull { it.id == id }
            HeroBackdropState.update(clickedItem?.backdropUrl)
            onNavigateToDetail(id, type, addonBaseUrl)
        }
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RecentSearchesSection(
    recentSearches: List<String>,
    onSearchSelected: (String) -> Unit,
    onClearHistory: () -> Unit,
    onRemoveSearch: (String) -> Unit,
    onSectionFocusChanged: (Boolean) -> Unit,
    clearHistoryFocusRequester: FocusRequester,
    emptyHistoryFocusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    val isRtl = isRtlLayout()
    val searchFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val removeFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    var pendingDownwardFocus by remember { mutableStateOf<Pair<String, String>?>(null) }
    // Downward focus enters the query column. The remove buttons are reached with right.
    val firstSearchFocusRequester = searchFocusRequesters.getOrPut(recentSearches.first()) {
        FocusRequester()
    }
    LaunchedEffect(recentSearches, pendingDownwardFocus) {
        val visibleQueries = recentSearches.toSet()
        searchFocusRequesters.keys.retainAll(visibleQueries)
        removeFocusRequesters.keys.retainAll(visibleQueries)

        val (removedQuery, replacementQuery) = pendingDownwardFocus
            ?: return@LaunchedEffect
        if (removedQuery !in visibleQueries) {
            removeFocusRequesters[replacementQuery]?.let { requester ->
                runCatching { requester.requestFocus() }
            }
            pendingDownwardFocus = null
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .focusGroup()
            .onFocusChanged { state ->
                onSectionFocusChanged(state.hasFocus || state.isFocused)
            },
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.search_recent_title),
                style = androidx.tv.material3.MaterialTheme.typography.titleMedium,
                color = NuvioTheme.colors.TextPrimary
            )
            Button(
                onClick = onClearHistory,
                modifier = Modifier
                    .focusRequester(clearHistoryFocusRequester)
                    .focusProperties {
                        down = firstSearchFocusRequester
                    },
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundCard,
                    contentColor = NuvioTheme.colors.TextPrimary,
                    focusedContainerColor = NuvioTheme.colors.FocusBackground,
                    focusedContentColor = NuvioTheme.colors.Primary
                ),
                shape = ButtonDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md))
            ) {
                Text(text = stringResource(R.string.search_recent_clear))
            }
        }

        recentSearches.forEachIndexed { index, recentQuery ->
            key(recentQuery) {
                val searchFocusRequester = searchFocusRequesters.getOrPut(recentQuery) {
                    FocusRequester()
                }
                val removeFocusRequester = removeFocusRequesters.getOrPut(recentQuery) {
                    FocusRequester()
                }
                val previousRemoveFocusRequester = if (index == 0) {
                    clearHistoryFocusRequester
                } else {
                    removeFocusRequesters.getOrPut(recentSearches[index - 1]) { FocusRequester() }
                }
                val nextRemoveFocusRequester = recentSearches.getOrNull(index + 1)?.let {
                    removeFocusRequesters.getOrPut(it) { FocusRequester() }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.lg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    var isSearchFocused by remember(recentQuery) { mutableStateOf(false) }
                    val searchScale by animateFloatAsState(
                        targetValue = if (isSearchFocused) 1.02f else 1f,
                        animationSpec = tween(durationMillis = 140),
                        label = "recentSearchScale"
                    )
                    Button(
                        onClick = { onSearchSelected(recentQuery) },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocusRequester)
                            .focusProperties {
                                if (isRtl) {
                                    left = removeFocusRequester
                                } else {
                                    right = removeFocusRequester
                                }
                            }
                            .onFocusChanged { isSearchFocused = it.isFocused }
                            .graphicsLayer {
                                scaleX = searchScale
                                scaleY = searchScale
                                transformOrigin = TransformOrigin(
                                    pivotFractionX = if (isRtl) 1f else 0f,
                                    pivotFractionY = 0.5f
                                )
                            },
                        colors = ButtonDefaults.colors(
                            containerColor = NuvioTheme.colors.BackgroundCard,
                            contentColor = NuvioTheme.colors.TextPrimary,
                            focusedContainerColor = NuvioTheme.colors.FocusBackground,
                            focusedContentColor = NuvioTheme.colors.Primary
                        ),
                        scale = ButtonDefaults.scale(focusedScale = 1f),
                        shape = ButtonDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md))
                    ) {
                        Text(
                            text = recentQuery,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    var isRemoveFocused by remember(recentQuery) { mutableStateOf(false) }
                    TvIconButton(
                        onClick = {
                            val nextQuery = recentSearches.getOrNull(index + 1)
                            val previousQuery = recentSearches.getOrNull(index - 1)
                            when {
                                nextQuery != null -> {
                                    pendingDownwardFocus = recentQuery to nextQuery
                                }
                                previousQuery != null -> {
                                    runCatching {
                                        removeFocusRequesters.getValue(previousQuery).requestFocus()
                                    }
                                }
                                else -> {
                                    runCatching { emptyHistoryFocusRequester.requestFocus() }
                                }
                            }
                            onRemoveSearch(recentQuery)
                        },
                        modifier = Modifier
                            .focusRequester(removeFocusRequester)
                            .focusProperties {
                                up = previousRemoveFocusRequester
                                down = nextRemoveFocusRequester ?: FocusRequester.Cancel
                                if (isRtl) {
                                    right = searchFocusRequester
                                } else {
                                    left = searchFocusRequester
                                }
                            }
                            .onFocusChanged { isRemoveFocused = it.isFocused }
                            .size(36.dp)
                            .then(
                                if (isRemoveFocused) {
                                    Modifier.border(
                                        width = NuvioTheme.spacing.xxs,
                                        color = NuvioTheme.colors.FocusRing,
                                        shape = RoundedCornerShape(NuvioTheme.radii.md)
                                    )
                                } else {
                                    Modifier
                                }
                            ),
                        colors = TvIconButtonDefaults.colors(
                            containerColor = Color.Transparent,
                            focusedContainerColor = NuvioTheme.colors.FocusBackground,
                            contentColor = NuvioTheme.colors.TextPrimary,
                            focusedContentColor = NuvioTheme.colors.TextPrimary
                        ),
                        scale = TvIconButtonDefaults.scale(focusedScale = 1f),
                        shape = TvIconButtonDefaults.shape(
                            shape = RoundedCornerShape(NuvioTheme.radii.md)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(
                                R.string.cd_remove_recent_search,
                                recentQuery
                            ),
                            modifier = Modifier.size(18.dp),
                            tint = NuvioTheme.colors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchInputField(
    modifier: Modifier = Modifier,
    query: String,
    canMoveToResults: Boolean,
    voiceFocusRequester: FocusRequester?,
    searchFocusRequester: FocusRequester,
    onSearchFieldFocusChanged: (Boolean) -> Unit,
    onVoiceFocusChanged: (Boolean) -> Unit,
    onQueryChanged: (String) -> Unit,
    onQueryCleared: () -> Unit,
    onSubmit: () -> Unit,
    showVoiceSearch: Boolean,
    isVoiceListening: Boolean,
    voiceRmsLevel: Float,
    onVoiceSearch: () -> Unit,
    onMoveToResults: () -> Unit,
    onOpenDiscover: () -> Unit,
    discoverFocusRequester: FocusRequester? = null,
    showDiscoverButton: Boolean,
    keyboardController: androidx.compose.ui.platform.SoftwareKeyboardController?,
    clearHistoryFocusRequester: FocusRequester?,
    isScreenActive: Boolean = true
) {
    var isDiscoverButtonFocused by remember { mutableStateOf(false) }
    var isVoiceButtonFocused by remember { mutableStateOf(false) }
    val isRtl = isRtlLayout()

    // iptv-design .searchbox: one card that holds the magnifier, the text and the right-hand
    // actions (voice, Discover, clear) instead of separate buttons beside the field.
    var isFieldFocused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .widthIn(max = 720.dp)
            .fillMaxWidth()
            .padding(horizontal = NuvioTheme.spacing.lg)
            .height(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(NuvioTheme.colors.BackgroundCard)
            .focusGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Keep the first control's focus ring off the card edge, which clipped it.
        Spacer(Modifier.width(6.dp))
        if (showVoiceSearch) {
            val themeAccent = NuvioTheme.colors.Secondary

            // Pulsating animation (constant rhythm while listening)
            val pulseTransition = rememberInfiniteTransition(label = "voicePulse")
            val pulseScale by pulseTransition.animateFloat(
                initialValue = 1f,
                targetValue = 1.35f,
                animationSpec = infiniteRepeatable(
                    animation = tween(800, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "pulseScale"
            )
            val pulseAlpha by pulseTransition.animateFloat(
                initialValue = 0.5f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(800, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "pulseAlpha"
            )

            // RMS-based ring — smoothly follows mic input level
            val animatedRms by animateFloatAsState(
                targetValue = if (isVoiceListening) voiceRmsLevel else 0f,
                animationSpec = tween(100),
                label = "rmsRing"
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(44.dp) // extra room for rings
            ) {
                // Layer 1: Pulsating ring (constant rhythm)
                if (isVoiceListening) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val radius = (size.minDimension / 2f) * pulseScale
                        drawCircle(
                            color = themeAccent.copy(alpha = pulseAlpha * 0.4f),
                            radius = radius
                        )
                    }
                }

                // Layer 2: RMS level ring (voice-reactive)
                if (isVoiceListening && animatedRms > 0.01f) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val rmsRadius = (size.minDimension / 2f) * (1f + animatedRms * 0.35f)
                        drawCircle(
                            color = themeAccent.copy(alpha = 0.25f + animatedRms * 0.25f),
                            radius = rmsRadius,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = 2.5f + animatedRms * 3f
                            )
                        )
                    }
                }

                // Layer 3: Actual button
                IconButton(
                    onClick = onVoiceSearch,
                    modifier = Modifier
                        .then(
                            if (voiceFocusRequester != null) {
                                Modifier.focusRequester(voiceFocusRequester)
                            } else {
                                Modifier
                            }
                        )
                        .onFocusChanged {
                            isVoiceButtonFocused = it.isFocused
                            onVoiceFocusChanged(it.isFocused)
                        }
                        .size(44.dp)
                        .border(
                            width = if (isVoiceButtonFocused || isVoiceListening) NuvioTheme.spacing.xxs else NuvioTheme.spacing.hairline,
                            color = if (isVoiceListening) themeAccent else if (isVoiceButtonFocused) NuvioTheme.colors.FocusRing else Color.Transparent,
                            shape = RoundedCornerShape(NuvioTheme.radii.md)
                        )
                        .background(
                            color = if (isVoiceListening) themeAccent.copy(alpha = 0.15f) else NuvioTheme.colors.BackgroundCard,
                            shape = RoundedCornerShape(NuvioTheme.radii.md)
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = stringResource(R.string.cd_voice_search),
                        tint = if (isVoiceListening) themeAccent else NuvioTheme.colors.TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.width(NuvioTheme.spacing.md))
        }

        // Clear button, requested in review. Placed beside the field rather than as a trailing
        // icon so it is reachable with the D-pad, matching the voice button's treatment.
        // The Leanback IME restarts its input session when the field regains focus or is selected
        // again, and within milliseconds reports an empty value that nobody typed. Such an edit
        // is dropped so the query survives.
        var focusGainedAtMs by remember { mutableLongStateOf(Long.MIN_VALUE) }
        // Hold the TextFieldValue here instead of using the String overload. That overload starts
        // its selection at 0 whenever the field is recreated, which happens each time this
        // LazyColumn item scrolls out and back in, so the cursor landed before the query.
        var fieldValue by remember {
            mutableStateOf(TextFieldValue(text = query, selection = TextRange(query.length)))
        }
        if (fieldValue.text != query) {
            // External change (voice, recent search, clear): keep the cursor at the end.
            fieldValue = TextFieldValue(text = query, selection = TextRange(query.length))
        }

        OutlinedTextField(
            value = fieldValue,
            onValueChange = { newValue ->
                val isImeResetOnFocus = newValue.text.isEmpty() && fieldValue.text.isNotEmpty() &&
                    SystemClock.uptimeMillis() - focusGainedAtMs < IME_FOCUS_RESET_WINDOW_MS
                if (!isImeResetOnFocus) {
                    fieldValue = newValue
                    if (newValue.text != query) onQueryChanged(newValue.text)
                }
            },
            modifier = Modifier
                .weight(1f)
                .focusRequester(searchFocusRequester)
                .focusProperties {
                    canFocus = isScreenActive
                }
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) focusGainedAtMs = SystemClock.uptimeMillis()
                    isFieldFocused = focusState.isFocused
                    onSearchFieldFocusChanged(focusState.isFocused)
                }
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER &&
                        keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN
                    ) {
                        // Selecting the field reopens the keyboard, which resets the same way.
                        focusGainedAtMs = SystemClock.uptimeMillis()
                    }
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                onSubmit()
                            }
                            return@onPreviewKeyEvent true
                        }

                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (canMoveToResults) {
                                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                    keyboardController?.hide()
                                    onMoveToResults()
                                }
                                return@onPreviewKeyEvent true
                            }
                        }

                        else -> {
                            val clearHistoryKey = RtlKeyUtils.getClearHistoryDpadKey(isRtl)
                            if (keyEvent.nativeKeyEvent.keyCode == clearHistoryKey) {
                                if (clearHistoryFocusRequester != null) {
                                    if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                        keyboardController?.hide()
                                        runCatching { clearHistoryFocusRequester.requestFocus() }
                                    }
                                    return@onPreviewKeyEvent true
                                }
                            }
                        }
                    }
                    false
                },
            keyboardOptions = KeyboardOptions.Default.copy(
                 imeAction = ImeAction.Done,
                 autoCorrectEnabled = false
             ),
            keyboardActions = KeyboardActions(
                onDone = {
                    onSubmit()
                    keyboardController?.hide()
                }
            ),
            singleLine = true,
            shape = RoundedCornerShape(NuvioTheme.radii.md),
            placeholder = {
                Text(
                    text = "Search movies, shows, channels…",
                    color = NuvioTheme.colors.TextTertiary,
                    fontSize = 13.sp
                )
            },
            textStyle = TextStyle(
                textDirection = TextDirection.Content
            ),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = NuvioTheme.colors.TextPrimary,
                unfocusedTextColor = NuvioTheme.colors.TextPrimary,
                cursorColor = NuvioTheme.colors.FocusRing
            )
        )

        if (showDiscoverButton) {
            IconButton(
                onClick = onOpenDiscover,
                modifier = Modifier
                    .then(
                        discoverFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier
                    )
                    .onFocusChanged { isDiscoverButtonFocused = it.isFocused }
                    .size(44.dp)
                    .border(
                        width = if (isDiscoverButtonFocused) NuvioTheme.spacing.xxs else NuvioTheme.spacing.hairline,
                        color = if (isDiscoverButtonFocused) NuvioTheme.colors.FocusRing else Color.Transparent,
                        shape = RoundedCornerShape(NuvioTheme.radii.md)
                    )
                    .background(color = Color.Transparent, shape = RoundedCornerShape(NuvioTheme.radii.md))
            ) {
                Icon(
                    imageVector = Icons.Default.Explore,
                    contentDescription = stringResource(R.string.cd_open_discover),
                    tint = NuvioTheme.colors.TextPrimary
                )
            }

            Spacer(modifier = Modifier.width(NuvioTheme.spacing.md))
        }

        if (query.isNotEmpty()) {
            var isClearButtonFocused by remember { mutableStateOf(false) }
            Spacer(modifier = Modifier.width(NuvioTheme.spacing.md))
            IconButton(
                onClick = {
                    // Clearing drops this button from the row, so hand focus back first.
                    runCatching { searchFocusRequester.requestFocus() }
                    onQueryCleared()
                },
                modifier = Modifier
                    .onFocusChanged { isClearButtonFocused = it.isFocused }
                    .size(44.dp)
                    .border(
                        width = if (isClearButtonFocused) NuvioTheme.spacing.xxs else NuvioTheme.spacing.hairline,
                        color = if (isClearButtonFocused) NuvioTheme.colors.FocusRing else Color.Transparent,
                        shape = RoundedCornerShape(NuvioTheme.radii.md)
                    )
                    .background(color = Color.Transparent, shape = RoundedCornerShape(NuvioTheme.radii.md))
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cd_clear_search),
                    tint = NuvioTheme.colors.TextPrimary
                )
            }
        }
    }
}


/** Live TV fork: the harness's search scopes. */
internal enum class SearchChip(val label: String) {
    All("All"),
    Movies("Movies"),
    Series("Series"),
    LiveTv("Live TV")
}

@Composable
private fun SearchChips(
    selected: SearchChip,
    onSelect: (SearchChip) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
        SearchChip.entries.forEach { chip ->
            val on = chip == selected
            var focused by remember { mutableStateOf(false) }
            val bg = when {
                on -> NuvioTheme.colors.TextPrimary
                focused -> NuvioTheme.colors.BackgroundCard
                else -> NuvioTheme.colors.Background.copy(alpha = 0.6f)
            }
            Box(
                modifier = Modifier
                    .height(30.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(bg)
                    .border(
                        width = NuvioTheme.spacing.hairline,
                        color = if (focused) NuvioTheme.colors.FocusRing else NuvioTheme.colors.Border,
                        shape = RoundedCornerShape(15.dp)
                    )
                    .clickable { onSelect(chip) }
                    .onFocusChanged { focused = it.isFocused }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = chip.label,
                    color = if (on) NuvioTheme.colors.Background else NuvioTheme.colors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
