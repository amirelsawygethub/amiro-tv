package tv.amiro.app.browser

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView

private val ANDROID_PLATFORM = Regex("\\(Linux; Android[^)]*\\)")

/** A desktop-class user agent derived from the WebView default, so sites serve their full layout on the big screen. */
fun desktopUserAgent(default: String): String = default
    .replace(ANDROID_PLATFORM, "(X11; Linux x86_64)")
    .replace("; wv", "")
    .replace("Version/4.0 ", "")
    .replace("Mobile ", "")

@SuppressLint("SetJavaScriptEnabled")
fun createAmiroWebView(context: Context, mobileLayout: Boolean): WebView = WebView(context).apply {
    isFocusable = true
    isFocusableInTouchMode = true
    settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        mediaPlaybackRequiresUserGesture = false
        setSupportMultipleWindows(true)
        javaScriptCanOpenWindowsAutomatically = true
        loadWithOverviewMode = true
        useWideViewPort = !mobileLayout
        builtInZoomControls = false
        displayZoomControls = false
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        userAgentString = if (mobileLayout) userAgentString.replace("; wv", "") else desktopUserAgent(userAgentString)
    }
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
    setBackgroundColor(android.graphics.Color.BLACK)
}
