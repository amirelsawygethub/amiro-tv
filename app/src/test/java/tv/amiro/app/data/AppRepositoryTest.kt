package tv.amiro.app.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import tv.amiro.core.library.moveSite
import tv.amiro.core.library.removeSite
import tv.amiro.core.store.StateStore
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class AppRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun update_persistsAndEmits() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val file = File(tmp.root, "state.json")
        val repo = AppRepository(file, TestScope(dispatcher), ioDispatcher = dispatcher)

        repo.update { it.moveSite("okru", -1) }
        repo.update { it.removeSite("cno") }
        advanceUntilIdle()

        assertEquals(listOf("okru"), repo.state.value.sites.map { it.id })
        assertEquals(listOf("okru"), StateStore(file).load().sites.map { it.id })
    }
}
