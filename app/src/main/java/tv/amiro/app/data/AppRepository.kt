package tv.amiro.app.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tv.amiro.core.model.AppState
import tv.amiro.core.store.StateStore
import java.io.File

/** Single source of truth for app data. Updates apply immediately in memory and are saved in order off the main thread. */
class AppRepository(
    file: File,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val store = StateStore(file)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(store.load())
    val state: StateFlow<AppState> = _state.asStateFlow()

    fun update(transform: (AppState) -> AppState) {
        _state.update(transform)
        scope.launch(ioDispatcher) {
            mutex.withLock { store.save(_state.value) }
        }
    }
}
