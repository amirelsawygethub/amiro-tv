package tv.amiro.core.filter

private val SCRIPT_EXT = setOf("js", "mjs")
private val STYLE_EXT = setOf("css")
private val IMAGE_EXT = setOf("png", "jpg", "jpeg", "gif", "webp", "avif", "svg", "ico", "bmp")
private val FONT_EXT = setOf("woff", "woff2", "ttf", "otf", "eot")
private val MEDIA_EXT = setOf("mp4", "m4s", "m4a", "m3u8", "mpd", "ts", "webm", "mp3", "aac", "ogg", "vtt")

/** Best-effort resource type for a WebView request, from main-frame flag, Accept header and file extension. */
fun classifyRequest(url: String, isForMainFrame: Boolean, accept: String?): ResourceType {
    if (isForMainFrame) return ResourceType.DOCUMENT
    val a = accept?.lowercase() ?: ""
    if (a.startsWith("text/html") || a.startsWith("application/xhtml")) return ResourceType.SUBDOCUMENT
    if (a.startsWith("text/css")) return ResourceType.STYLESHEET
    if (a.startsWith("image/")) return ResourceType.IMAGE
    val path = url.substringBefore('#').substringBefore('?')
    val ext = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
    return when {
        ext in SCRIPT_EXT -> ResourceType.SCRIPT
        ext in STYLE_EXT -> ResourceType.STYLESHEET
        ext in IMAGE_EXT -> ResourceType.IMAGE
        ext in FONT_EXT -> ResourceType.FONT
        ext in MEDIA_EXT -> ResourceType.MEDIA
        a.startsWith("application/json") -> ResourceType.XHR
        else -> ResourceType.OTHER
    }
}
