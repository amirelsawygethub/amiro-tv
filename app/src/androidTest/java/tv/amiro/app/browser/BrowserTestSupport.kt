package tv.amiro.app.browser

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.ComposeTestRule
import tv.amiro.app.filters.FilterProvider
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.Screen
import tv.amiro.core.filter.FilterEngine
import tv.amiro.core.filter.FilterSet
import tv.amiro.core.model.AppState
import tv.amiro.core.model.Site

const val TEST_BASE = "https://appassets.androidplatform.net/assets/test/"

fun testSite(page: String) = Site("t", "Test", TEST_BASE + page)

fun stateWith(site: Site): MutableState<AppState> = mutableStateOf(AppState.defaults().copy(sites = listOf(site)))

fun installTestFilters() {
    val rules = sequenceOf("||ads.amiro-test.invalid^", "##.amiro-test-ad", "##.amiro-late-ad")
    FilterProvider.overrideForTest(FilterSet(FilterEngine.build(listOf(rules)), FilterEngine.EMPTY, FilterEngine.EMPTY))
}

/** Opens the browser on [site] and waits until the page controller exists. */
fun ComposeTestRule.openBrowser(nav: Navigator, site: Site): BrowserController {
    runOnIdle { nav.go(Screen.Browser(site.id, site.url)) }
    waitUntil(10_000) { BrowserTestHook.current != null }
    return BrowserTestHook.current!!
}
