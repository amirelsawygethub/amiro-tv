package tv.amiro.app.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface Screen {
    data object Home : Screen
    data class Browser(val siteId: String, val url: String) : Screen
    data class EditSite(val siteId: String?) : Screen
    data object Settings : Screen
    data class PinGate(val next: Screen) : Screen
}

/** A simple back stack. [back] returns false when already on Home. */
class Navigator {
    private val stack = ArrayDeque<Screen>(listOf(Screen.Home))
    private val _current = MutableStateFlow<Screen>(Screen.Home)
    val current: StateFlow<Screen> = _current.asStateFlow()

    fun go(screen: Screen) {
        stack.addLast(screen)
        _current.value = screen
    }

    /** Replaces the current screen (used when a PIN gate opens its target). */
    fun replace(screen: Screen) {
        if (stack.size > 1) stack.removeLast()
        go(screen)
    }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeLast()
        _current.value = stack.last()
        return true
    }

    fun home() {
        stack.clear()
        stack.addLast(Screen.Home)
        _current.value = Screen.Home
    }
}
