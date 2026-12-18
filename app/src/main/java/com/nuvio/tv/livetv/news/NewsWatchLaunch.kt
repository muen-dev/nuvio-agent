package com.nuvio.tv.livetv.news

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.nuvio.tv.livetv.record.LiveTvNotice

/**
 * Fallback when in-app YouTube extraction is unavailable or fails: opens a story in the YouTube
 * app on the TV with an ACTION_VIEW intent on the video's watch URL. Normal story playback now
 * resolves the video through the existing in-app YouTube extractor first.
 *
 * If no app takes the watch link, it tries the same URL a second time (an installed YouTube
 * build with a different package still answers ACTION_VIEW) and then the browsers a TV may
 * have. Only when none of them exist does it say so.
 */
internal object NewsWatchLaunch {

    private val BROWSERS = listOf(
        "com.google.android.youtube.tv",
        "com.android.chrome",
        "com.google.android.googlequicksearchbox",
        "org.mozilla.firefox",
        "com.google.android.tv.browser"
    )

    fun open(context: Context, story: NewsStory) {
        val url = story.url
        if (start(context, view(url))) return
        if (start(context, browserView(url))) return
        for (pkg in BROWSERS) {
            if (start(context, view(url).setPackage(pkg))) return
        }
        LiveTvNotice.show("No YouTube app or browser found on this TV")
    }

    private fun view(url: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun browserView(url: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (t: Throwable) {
        false
    }
}
