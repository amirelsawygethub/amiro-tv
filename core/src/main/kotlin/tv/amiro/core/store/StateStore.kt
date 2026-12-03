package tv.amiro.core.store

import kotlinx.serialization.json.Json
import tv.amiro.core.model.AppState
import java.io.File

/** Persists [AppState] as JSON. Writes are atomic (temp file + rename); a corrupt file is backed up and replaced by defaults. */
class StateStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): AppState {
        if (!file.exists()) return AppState.defaults()
        val text = runCatching { file.readText() }.getOrNull() ?: return AppState.defaults()
        return try {
            json.decodeFromString(AppState.serializer(), text)
        } catch (e: Exception) {
            runCatching { File(file.path + ".bak").writeText(text) }
            AppState.defaults()
        }
    }

    @Synchronized
    fun save(state: AppState) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(json.encodeToString(AppState.serializer(), state))
        if (!tmp.renameTo(file)) {
            file.delete()
            check(tmp.renameTo(file)) { "Could not replace ${file.path}" }
        }
    }
}
