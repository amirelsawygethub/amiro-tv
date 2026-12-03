package tv.amiro.app.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import tv.amiro.core.library.moveSite
import tv.amiro.core.model.AppState
import tv.amiro.core.store.StateStore
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class AppRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun update_persistsAndEmits() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        val file = File(tmp.root, "state.json")
        val repo = AppRepository(file, scope, dispatcher)
        assertEquals(AppState.defaults(), repo.state.value)

        repo.update { it.moveSite("cno", 1) }
        repo.update { it.copy(settings = it.settings.copy(lastUpdateCheckAt = 7)) }
        assertEquals(listOf("okru", "cno"), repo.state.value.sites.map { it.id })
        assertEquals(7, repo.state.value.settings.lastUpdateCheckAt)

        scope.advanceUntilIdle()
        assertEquals(repo.state.value, StateStore(file).load())
    }
}
