package tv.amiro.app.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tv.amiro.core.model.AppState
import tv.amiro.core.store.StateStore
import java.io.File

/**
 * Single source of truth for the app's saved data. Updates apply immediately in memory;
 * saving happens in the background, latest state wins.
 */
class AppRepository(
    file: File,
    scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val store = StateStore(file)
    private val _state = MutableStateFlow(store.load())
    val state: StateFlow<AppState> = _state.asStateFlow()
    private val saves = Channel<AppState>(Channel.CONFLATED)

    init {
        scope.launch {
            for (s in saves) withContext(io) { runCatching { store.save(s) } }
        }
    }

    fun update(transform: (AppState) -> AppState) {
        _state.update(transform)
        saves.trySend(_state.value)
    }
}
