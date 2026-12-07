package tv.amiro.core.browser

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import tv.amiro.core.filter.ResourceType

private val IMAGE_EXT = setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "avif", "bmp")
private val FONT_EXT = setOf("woff", "woff2", "ttf", "otf", "eot")
private val MEDIA_EXT = setOf("mp4", "m3u8", "ts", "webm", "mpd", "m4s", "m4a", "mp3", "aac", "mkv", "mov")

/** Best guess of what a WebView request is, from its URL and Accept header. */
fun resourceTypeFor(url: String, accept: String?, isMainFrame: Boolean): ResourceType {
    if (isMainFrame) return ResourceType.DOCUMENT
    val a = accept?.lowercase() ?: ""
    if (a.startsWith("text/html") || a.contains("application/xhtml")) return ResourceType.SUBDOCUMENT
    if (a.startsWith("text/css")) return ResourceType.STYLESHEET
    if (a.startsWith("image/")) return ResourceType.IMAGE
    if (a.startsWith("video/") || a.startsWith("audio/")) return ResourceType.MEDIA
    val path = url.substringBefore('#').substringBefore('?').substringAfterLast('/')
    val ext = path.substringAfterLast('.', "").lowercase()
    return when {
        ext == "js" || ext == "mjs" -> ResourceType.SCRIPT
        ext == "css" -> ResourceType.STYLESHEET
        ext in IMAGE_EXT -> ResourceType.IMAGE
        ext in FONT_EXT -> ResourceType.FONT
        ext in MEDIA_EXT -> ResourceType.MEDIA
        ext == "html" || ext == "htm" || ext == "php" -> ResourceType.SUBDOCUMENT
        else -> ResourceType.XHR
    }
}

enum class BackAction { EXIT_FULLSCREEN, HIDE_OVERLAY, GO_BACK, LEAVE }

/** Back never strands the user: fullscreen, then overlays, then page history, then Home. */
fun decideBack(isFullscreen: Boolean, overlayShown: Boolean, canGoBack: Boolean): BackAction = when {
    isFullscreen -> BackAction.EXIT_FULLSCREEN
    overlayShown -> BackAction.HIDE_OVERLAY
    canGoBack -> BackAction.GO_BACK
    else -> BackAction.LEAVE
}

/** Decides when a page counts as "watched" (10 s of playback) so it joins Continue Watching once. */
class WatchTracker(private val thresholdSeconds: Double = 10.0) {
    private val recorded = HashSet<String>()

    fun onProgress(pageUrl: String, playedSeconds: Double): Boolean {
        if (playedSeconds < thresholdSeconds) return false
        return recorded.add(pageUrl.substringBefore('#'))
    }
}

/** Turns the WebView's mobile user agent into a desktop Chrome one, so sites serve their big-screen layout. */
fun desktopUserAgent(defaultUa: String): String {
    var ua = defaultUa.replace(Regex("\\(Linux; Android[^)]*\\)"), "(X11; Linux x86_64)")
    ua = ua.replace("Version/4.0 ", "").replace(" Mobile Safari/", " Safari/").replace("; wv", "")
    return ua
}

/**
 * JavaScript that installs element-hiding CSS. Each chunk is inserted separately, and a chunk with an
 * unsupported selector falls back to one rule per selector, so one bad selector cannot disable the rest.
 * The base CSS ([extra] false) is installed once per document; [extra] CSS (generic rules matched to the
 * page's classes and ids as they appear) goes into a new style element each time.
 */
fun cosmeticInjectionJs(css: String, extra: Boolean = false): String {
    if (css.isBlank()) return ""
    val chunks = JsonArray(css.split('\n').filter { it.isNotBlank() }.map { JsonPrimitive(it) }).toString()
    val start = if (extra) "var el=document.createElement('style');el.className='__amiro_cssg';"
    else "if(window.__amiroCss)return;window.__amiroCss=true;var el=document.createElement('style');el.id='__amiro_css';"
    return """
(function(){try{
 $start(document.head||document.documentElement).appendChild(el);
 var sheet=el.sheet;var chunks=$chunks;
 for(var i=0;i<chunks.length;i++){var c=chunks[i];
  try{sheet.insertRule(c,sheet.cssRules.length);}catch(e){
   var b=c.lastIndexOf('{');var body=c.substring(b);var sels=c.substring(0,b).split(',');
   for(var j=0;j<sels.length;j++){try{sheet.insertRule(sels[j]+body,sheet.cssRules.length);}catch(e2){}}
  }}
}catch(e){}})();
""".trim()
}

/** Keeps the remote pointer on screen; null until the page view has been laid out. */
fun clampCursor(x: Float, y: Float, width: Float, height: Float): Pair<Float, Float>? {
    if (width <= 0f || height <= 0f) return null
    return x.coerceIn(0f, width - 1f) to y.coerceIn(0f, height - 1f)
}
