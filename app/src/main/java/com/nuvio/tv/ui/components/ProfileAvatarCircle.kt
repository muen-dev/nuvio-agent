package com.nuvio.tv.ui.components

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.nuvio.tv.ui.theme.NuvioPrimitives
import com.nuvio.tv.core.util.firstGraphemeOrNull
import kotlinx.coroutines.delay

private const val AVATAR_SLOW_MS = 1_000L
private val AVATAR_RETRY_MS = longArrayOf(1_500, 5_000, 15_000)

@Composable
fun ProfileAvatarCircle(
    name: String,
    colorHex: String,
    modifier: Modifier = Modifier,
    size: Dp = 80.dp,
    isSelected: Boolean = false,
    avatarImageUrl: String? = null,
    imageCrossfade: Boolean = true
) {
    val avatarColor = runCatching { Color(android.graphics.Color.parseColor(colorHex)) }
        .getOrDefault(NuvioPrimitives.blue500)
    val initial = name.firstGraphemeOrNull()?.uppercase() ?: "?"
    val fontSize = (size.value * 0.4f).sp
    val context = LocalContext.current
    // A picture that fails (a slow TV mid sign-in, a busy host) is tried again a few times; until
    // then, or while it is slow, the circle shows the initial instead of a blank disc.
    var attempt by remember(avatarImageUrl) { mutableIntStateOf(0) }
    var failed by remember(avatarImageUrl) { mutableStateOf(false) }
    var loaded by remember(avatarImageUrl) { mutableStateOf(false) }
    var slow by remember(avatarImageUrl) { mutableStateOf(false) }
    LaunchedEffect(avatarImageUrl) {
        delay(AVATAR_SLOW_MS)
        slow = true
    }
    LaunchedEffect(avatarImageUrl, failed) {
        if (!failed || attempt >= AVATAR_RETRY_MS.size) return@LaunchedEffect
        delay(AVATAR_RETRY_MS[attempt])
        attempt++
        failed = false
    }
    val imageRequest = remember(context, avatarImageUrl, imageCrossfade) {
        avatarImageUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .crossfade(imageCrossfade)
                .build()
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(avatarColor, CircleShape)
            .then(
                if (isSelected) {
                    Modifier.border(3.dp, Color.White, CircleShape)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (imageRequest != null) {
            // A new key per try: Coil ignores a request equal to the last one.
            key(attempt) {
                AsyncImage(
                    model = imageRequest,
                    onSuccess = { loaded = true; failed = false },
                    onError = { state ->
                        // The host and the reason only: the address can be personal.
                        val host = runCatching { android.net.Uri.parse(avatarImageUrl).host }.getOrNull()
                        Log.w("ProfileAvatar", "Picture failed (try ${attempt + 1}) from $host: ${state.result.throwable.javaClass.simpleName} ${(state.result.throwable as? coil3.network.HttpException)?.response?.code ?: ""}")
                        failed = true
                    },
                    contentDescription = name,
                    modifier = Modifier
                        .size(size)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            }
        }
        if (avatarImageUrl == null || (!loaded && (slow || failed || attempt > 0))) {
            Text(
                text = initial,
                color = Color.White,
                fontSize = fontSize,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
