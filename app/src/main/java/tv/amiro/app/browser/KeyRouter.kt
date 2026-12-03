package tv.amiro.app.browser

import android.view.KeyEvent

/** Lets the active screen see remote keys before any view does (needed for fullscreen video and the WebView). */
object KeyRouter {
    fun interface Interceptor { fun onKey(event: KeyEvent): Boolean }

    @Volatile var interceptor: Interceptor? = null

    fun dispatch(event: KeyEvent): Boolean = interceptor?.onKey(event) == true
}
