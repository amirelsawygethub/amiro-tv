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

/** Simple back stack. Home is always at the bottom. */
class Navigator {
    private val stack = ArrayDeque<Screen>(listOf(Screen.Home))
    private val _current = MutableStateFlow<Screen>(Screen.Home)
    val current: StateFlow<Screen> = _current.asStateFlow()

    fun go(s: Screen) { stack.addLast(s); _current.value = s }

    fun replace(s: Screen) {
        if (stack.size > 1) stack.removeLast()
        go(s)
    }

    /** Returns false when already at Home (caller shows the exit prompt). */
    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeLast()
        _current.value = stack.last()
        return true
    }

    fun home() { stack.clear(); stack.addLast(Screen.Home); _current.value = Screen.Home }
}
