package tv.amiro.app.browser

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.app.ui.AppTestHost
import tv.amiro.app.ui.DOWN
import tv.amiro.app.ui.LEFT
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.OK
import tv.amiro.app.ui.RIGHT
import tv.amiro.app.ui.press

@RunWith(AndroidJUnit4::class)
class RemoteNavTest {
    @get:Rule val rule = createComposeRule()

    @Test fun linkMode_rightDownOk_opensCell22() {
        val site = testSite("grid.html")
        val nav = Navigator()
        rule.setContent { AppTestHost(stateWith(site), nav) }
        val b = rule.openBrowser(nav, site)
        rule.waitUntil("grid loaded", 15_000) { b.state.pageTitle.value == "Grid" }
        rule.waitUntil("first link focused", 10_000) { b.state.navReady.value }
        rule.press(RIGHT)
        rule.press(DOWN)
        rule.press(OK)
        rule.waitUntil("cell 22 opened", 15_000) { b.state.pageTitle.value == "Target 22" }
    }

    @Test fun pointerMode_okClicksElementUnderCursor() {
        val site = testSite("pointer.html")
        val nav = Navigator()
        rule.setContent { AppTestHost(stateWith(site), nav) }
        val b = rule.openBrowser(nav, site)
        rule.waitUntil("pointer page loaded", 15_000) { b.state.pageTitle.value == "Pointer" }
        rule.runOnIdle { b.state.pointerMode.value = true }
        rule.waitForIdle()
        rule.press(RIGHT) // cursor starts in the middle of the page; nudge it and back, still over the button
        rule.press(LEFT)
        rule.waitUntil("pointer shown", 5_000) { b.state.pointerX.value > 0 }
        rule.press(OK)
        try {
            rule.waitUntil("button clicked", 10_000) { b.state.pageTitle.value == "Clicked" }
        } catch (e: Throwable) {
            var size = ""
            rule.runOnIdle { size = "${b.webView.width}x${b.webView.height}" }
            val latch = java.util.concurrent.CountDownLatch(1)
            var js = ""
            rule.runOnIdle {
                b.webView.evaluateJavascript("JSON.stringify({w:innerWidth,h:innerHeight,dpr:devicePixelRatio,s:visualViewport.scale,el:(document.elementFromPoint(innerWidth/2,innerHeight/2)||{}).id})") { js = it; latch.countDown() }
            }
            latch.await(5, java.util.concurrent.TimeUnit.SECONDS)
            throw AssertionError("tap=${b.state.lastTap.value} view=$size page=$js ptr=${b.state.pointerX.value},${b.state.pointerY.value}", e)
        }
    }
}
