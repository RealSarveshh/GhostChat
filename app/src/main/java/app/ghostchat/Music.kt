package app.ghostchat

import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.ghostchat.network.CloudflareApi
import app.ghostchat.network.Video
import kotlinx.coroutines.launch

private const val PLAYER = """<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body,iframe{margin:0;width:100%;height:100%;background:#000}</style><div id="p"></div>
<script src="https://www.youtube.com/iframe_api"></script><script>
var p,ready=false,next=null,cur='',quiet=0;
function onYouTubeIframeAPIReady(){p=new YT.Player('p',{width:'100%',height:'100%',playerVars:{playsinline:1},events:{
 onReady:function(){ready=true;if(next)apply.apply(null,next)},
 onStateChange:function(e){if(Date.now()>quiet&&(e.data==1||e.data==2))Host.report(e.data==1,p.getCurrentTime())}}})}
function apply(id,play,at){if(!ready){next=[id,play,at];return}quiet=Date.now()+2000;
 if(cur!=id){cur=id;play?p.loadVideoById(id,at):p.cueVideoById(id,at)}else{p.seekTo(at,true);play?p.playVideo():p.pauseVideo()}}
</script>"""

/** YouTube's own player, kept visible. Play, pause and seek are mirrored through the couple entry "yt". */
@Composable
fun ListenTogether(code: String, d: CoupleData) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Video>()) }
    var status by remember { mutableStateOf("") }
    var video by remember { mutableStateOf(true) }
    val web = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            addJavascriptInterface(object {
                @JavascriptInterface
                fun report(playing: Boolean, at: Double) {
                    post {
                        val id = tag as? String ?: return@post
                        Couple.put(code, "yt", "$id|$playing|$at|${Couple.data(code).me}")
                    }
                }
            }, "Host")
            loadDataWithBaseURL("https://app.ghostchat", PLAYER, "text/html", "utf-8", null)
        }
    }
    fun apply(id: String, play: Boolean, at: Double) {
        if (!id.matches(Regex("[\\w-]{11}"))) return
        web.tag = id
        web.evaluateJavascript("apply('$id',$play,$at)", null)
    }
    // The saved song opens paused; later changes from the partner are followed.
    var first by remember { mutableStateOf(true) }
    val shared = d.e["yt"]?.v.orEmpty()
    LaunchedEffect(shared) {
        val part = shared.split('|')
        if (part.size == 4 && (first || part[3] != d.me))
            apply(part[0], !first && part[1] == "true", part[2].toDoubleOrNull() ?: 0.0)
        first = false
    }
    DisposableEffect(Unit) {
        val lifecycle = (context as ComponentActivity).lifecycle
        val watcher = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) web.evaluateJavascript("p&&p.pauseVideo&&p.pauseVideo()", null)
        }
        lifecycle.addObserver(watcher)
        onDispose { lifecycle.removeObserver(watcher); web.destroy() }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        AndroidView({ web }, if (video) Modifier.fillMaxWidth().height(240.dp) else Modifier.size(200.dp))
        Row {
            FilterChip(video, { video = true }, { Text("Video") }, Modifier.padding(end = 8.dp))
            FilterChip(!video, { video = false }, { Text("Small player") })
        }
        OutlinedTextField(query, { query = it.take(80) }, label = { Text("Search YouTube") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
        Button(enabled = query.isNotBlank(), onClick = {
            status = "Searching…"
            scope.launch {
                runCatching { CloudflareApi().youtube(query.trim()) }
                    .onSuccess { results = it; status = if (it.isEmpty()) "No results" else "" }
                    .onFailure { status = it.message ?: "Search failed" }
            }
        }) { Text("Search") }
        Subtitle(status)
        results.forEach { item ->
            val title = item.title.orEmpty()
            SettingRow(null, title, item.channel, {
                val id = item.id.orEmpty()
                apply(id, true, 0.0)
                Couple.put(code, "yt", "$id|true|0|${d.me}")
            })
        }
    }
}
