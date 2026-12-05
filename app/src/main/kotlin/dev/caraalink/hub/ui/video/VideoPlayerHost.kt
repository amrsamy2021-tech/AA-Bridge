package dev.caraalink.hub.ui.video

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/** What the video screen needs from a player: stop now, and un-freeze later without playing. */
interface HubVideoPlayer {
    fun pause()
    /** Back to an interactive page after a pause. Never starts playback by itself. */
    fun unfreeze()
}

/** Makes the player view. The app uses [WebViewPlayerHost]; tests swap in a fake through [LocalVideoPlayerHost]. */
interface VideoPlayerHost {
    @Composable
    fun Player(modifier: Modifier, onReady: (HubVideoPlayer) -> Unit)
}

val LocalVideoPlayerHost = staticCompositionLocalOf<VideoPlayerHost> { WebViewPlayerHost }

/** YouTube's mobile site in a WebView. Playback always needs a tap: nothing autoplays. */
object WebViewPlayerHost : VideoPlayerHost {
    const val START_URL = "https://m.youtube.com"

    private const val PAUSE_JS =
        "document.querySelectorAll('video,audio').forEach(function(m){try{m.pause()}catch(e){}})"

    @Composable
    override fun Player(modifier: Modifier, onReady: (HubVideoPlayer) -> Unit) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                @SuppressLint("SetJavaScriptEnabled") // YouTube's site does not work without JavaScript.
                val web = WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = true
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()
                    loadUrl(START_URL)
                }
                onReady(object : HubVideoPlayer {
                    override fun pause() {
                        web.evaluateJavascript(PAUSE_JS, null)
                        web.onPause()
                    }
                    override fun unfreeze() = web.onResume()
                })
                web
            },
            onRelease = { it.destroy() },
        )
    }
}
