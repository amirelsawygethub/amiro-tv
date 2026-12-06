package tv.amiro.core.store

import kotlinx.serialization.json.Json
import tv.amiro.core.model.AppState
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Loads and saves [AppState] as JSON. Saves are atomic (write temp file, then rename). */
class StateStore(private val file: File) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): AppState {
        if (!file.exists()) return AppState.defaults()
        val text = try { file.readText() } catch (e: Exception) { null }
        return try {
            json.decodeFromString(AppState.serializer(), text ?: error("unreadable"))
        } catch (e: Exception) {
            runCatching { file.copyTo(File(file.parentFile, file.name + ".bak"), overwrite = true) }
            AppState.defaults()
        }
    }

    fun save(state: AppState) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(AppState.serializer(), state))
        try {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
