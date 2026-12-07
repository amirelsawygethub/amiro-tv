package tv.amiro.app.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import tv.amiro.app.live.LiveRepository
import java.io.File
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
class LiveRepositoryTest {
    private val playlist = "#EXTM3U\n#EXTINF:-1 group-title=\"Egypt\",One\nhttps://a.example/1.m3u8\n#EXTINF:-1,Two\nhttps://a.example/2.m3u8\n"

    @Test fun loadsAndCaches_thenUsesCacheWithoutDownloading() = runTest {
        val dir = Files.createTempDirectory("live").toFile()
        var downloads = 0
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = LiveRepository(dir, TestScope(dispatcher), dispatcher, download = { _, f -> downloads++; f.writeText(playlist) })
        repo.ensure(listOf("freetv"))
        advanceUntilIdle()
        assertEquals(listOf("One", "Two"), repo.state.value["freetv"]!!.channels.map { it.name })
        assertFalse(repo.state.value["freetv"]!!.loading)
        assertEquals(1, downloads)
        assert(File(dir, "freetv.m3u").exists())

        val second = LiveRepository(dir, TestScope(dispatcher), dispatcher, download = { _, _ -> downloads++; error("offline") })
        second.ensure(listOf("freetv"))
        advanceUntilIdle()
        assertEquals(2, second.state.value["freetv"]!!.channels.size)
        assertEquals(1, downloads) // The fresh saved copy was used.
    }

    @Test fun failedDownload_keepsOldChannelsAndReportsError() = runTest {
        val dir = Files.createTempDirectory("live").toFile()
        File(dir, "iptv-eg.m3u").writeText(playlist)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = LiveRepository(dir, TestScope(dispatcher), dispatcher, download = { _, _ -> error("offline") })
        repo.refresh(listOf("iptv-eg"))
        advanceUntilIdle()
        val s = repo.state.value["iptv-eg"]!!
        assertEquals(2, s.channels.size)
        assertNotNull(s.error)
    }

    @Test fun emptyOrHtmlResponse_isAnError() = runTest {
        val dir = Files.createTempDirectory("live").toFile()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = LiveRepository(dir, TestScope(dispatcher), dispatcher, download = { _, f -> f.writeText("<html>blocked</html>") })
        repo.ensure(listOf("iptv-news", "unknown-id"))
        advanceUntilIdle()
        assertNotNull(repo.state.value["iptv-news"]!!.error)
        assertNull(repo.state.value["unknown-id"])
        assertFalse(File(dir, "iptv-news.m3u").exists())
    }
}
