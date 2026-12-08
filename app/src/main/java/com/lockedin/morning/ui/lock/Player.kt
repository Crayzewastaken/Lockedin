package com.lockedin.morning.ui.lock

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.lockedin.morning.App
import com.lockedin.morning.learn.Progress
import java.io.ByteArrayInputStream

/**
 * State of the embedded YouTube player.
 * "Watched" = the furthest point you reached by actually playing. Rewinding is free; the
 * frontier only moves forward at normal speed, so skipping ahead doesn't count.
 */
@Stable
class PlayerState(startWatched: Int, startPos: Int) {
    var current by mutableDoubleStateOf(startPos.toDouble())
    var duration by mutableIntStateOf(0)
    var furthest by mutableDoubleStateOf(startWatched.toDouble())
    var playing by mutableStateOf(false)
    var ready by mutableStateOf(false)
    var error by mutableIntStateOf(0)
    var ended by mutableStateOf(false)
    internal var web: WebView? = null
    private var lastTickWall = 0L
    private var watchAcc = 0.0

    fun play() = js("doPlay()")
    fun pause() = js("doPause()")
    fun toggle() = if (playing) pause() else play()
    fun seek(sec: Double) = js("seek(${sec.coerceAtLeast(0.0).toInt()})")
    fun rewind(sec: Int) = seek(current - sec)
    fun jumpToFurthest() = seek(furthest - 2)

    private fun js(code: String) { web?.evaluateJavascript(code, null) }

    internal fun onTick(cur: Double, dur: Double, state: Int) {
        val now = SystemClock.elapsedRealtime()
        playing = state == 1
        if (state == 1) {
            if (lastTickWall > 0) {
                val dt = ((now - lastTickWall) / 1000.0).coerceAtMost(2.0)
                watchAcc += dt
                if (watchAcc >= 10) { val s = watchAcc.toInt(); watchAcc -= s; Progress.bump { it.copy(watchSec = it.watchSec + s) } }
            }
            val allowance = if (lastTickWall > 0) (now - lastTickWall) / 1000.0 * 1.25 + 1.0 else 3.0
            if (cur > furthest && cur <= furthest + allowance) furthest = cur
            lastTickWall = now
        } else {
            lastTickWall = 0L
        }
        current = cur
        if (dur > 0) duration = dur.toInt()
        App.lock.positionSec = cur.toInt()
        App.lock.watchedSec = furthest.toInt()
    }

    fun flush() {
        val s = watchAcc.toInt()
        if (s > 0) { watchAcc -= s; Progress.bump { it.copy(watchSec = it.watchSec + s) } }
    }
}

private const val HOST = "player.lockedin.local"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePlayer(videoId: String, state: PlayerState, modifier: Modifier = Modifier) {
    val ui = remember { Handler(Looper.getMainLooper()) }
    val start = remember(videoId) { (minOf(App.lock.positionSec, App.lock.watchedSec) - 3).coerceAtLeast(0) }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(Color.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                webChromeClient = WebChromeClient()
                val html = html(videoId, start)
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? =
                        if (request?.url?.host == HOST) WebResourceResponse("text/html", "utf-8", ByteArrayInputStream(html.toByteArray())) else null

                    // Never let the page navigate away from the player.
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean =
                        request != null && request.isForMainFrame && request.url?.host != HOST
                }
                addJavascriptInterface(object {
                    @JavascriptInterface fun onTick(cur: Double, dur: Double, st: Int) { ui.post { state.onTick(cur, dur, st) } }
                    @JavascriptInterface fun onState(st: Int) { ui.post { if (st == 0) state.ended = true; state.playing = st == 1 } }
                    @JavascriptInterface fun onReady() { ui.post { state.ready = true } }
                    @JavascriptInterface fun onError(code: Int) { ui.post { state.error = code } }
                }, "Android")
                loadUrl("https://$HOST/")
                state.web = this
            }
        },
    )
    DisposableEffect(videoId) {
        onDispose {
            state.flush()
            state.web?.let { it.stopLoading(); it.loadUrl("about:blank"); it.destroy() }
            state.web = null
        }
    }
}

private fun html(videoId: String, start: Int) = """
<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{position:absolute;inset:0;width:100%;height:100%}#shield{position:absolute;inset:0;z-index:10}</style>
</head><body><div id="p"></div><div id="shield"></div>
<script>
var player=null, ready=false;
var tag=document.createElement('script'); tag.src='https://www.youtube.com/iframe_api'; document.head.appendChild(tag);
function onYouTubeIframeAPIReady(){
  player=new YT.Player('p',{width:'100%',height:'100%',videoId:'$videoId',
    playerVars:{autoplay:1,controls:0,disablekb:1,fs:0,rel:0,iv_load_policy:3,playsinline:1,modestbranding:1,start:$start,origin:'https://$HOST'},
    events:{
      onReady:function(e){ready=true;try{e.target.setPlaybackRate(1);}catch(x){} e.target.playVideo(); Android.onReady();},
      onStateChange:function(e){Android.onState(e.data);},
      onError:function(e){Android.onError(e.data);}
    }});
}
setInterval(function(){
  if(!ready||!player||!player.getCurrentTime) return;
  try{ if(player.getPlaybackRate && player.getPlaybackRate()!=1) player.setPlaybackRate(1);
       Android.onTick(player.getCurrentTime(), player.getDuration(), player.getPlayerState()); }catch(x){}
},1000);
function doPlay(){ if(ready&&player) player.playVideo(); }
function doPause(){ if(ready&&player) player.pauseVideo(); }
function seek(t){ if(ready&&player) player.seekTo(Math.max(0,t), true); }
</script></body></html>
""".trimIndent()
