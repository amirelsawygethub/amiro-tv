package tv.amiro.app.ui.site

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import kotlinx.coroutines.android.awaitFrame
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.common.TvTextField
import tv.amiro.core.library.upsertSite
import tv.amiro.core.model.AppState
import tv.amiro.core.model.BlockLevel
import tv.amiro.core.model.NavMode
import tv.amiro.core.model.Site
import tv.amiro.core.net.UrlResult
import tv.amiro.core.net.hostOf
import tv.amiro.core.net.normalizeUserUrl

fun BlockLevel.label() = when (this) {
    BlockLevel.STANDARD -> "Standard"
    BlockLevel.STRICT -> "Strict"
    BlockLevel.RELAXED -> "Relaxed"
}

fun BlockLevel.next() = BlockLevel.entries[(ordinal + 1) % BlockLevel.entries.size]

@Composable
fun EditSiteScreen(siteId: String?, state: AppState, nav: Navigator, onUpdate: ((AppState) -> AppState) -> Unit) {
    BackHandler { nav.back() }
    val existing = remember(siteId) { state.sites.firstOrNull { it.id == siteId } }
    var name by remember(siteId) { mutableStateOf(existing?.name ?: "") }
    var address by remember(siteId) { mutableStateOf(existing?.url ?: "") }
    var blockLevel by remember(siteId) { mutableStateOf(existing?.blockLevel ?: state.settings.defaultBlockLevel) }
    var mobile by remember(siteId) { mutableStateOf(existing?.mobileLayout ?: false) }
    var navMode by remember(siteId) { mutableStateOf(existing?.navMode ?: NavMode.LINKS) }
    var trusted by remember(siteId) { mutableStateOf(existing?.trustedHosts ?: emptySet()) }
    var error by remember { mutableStateOf<String?>(null) }
    val nameFocus = remember { FocusRequester() }
    val addressFocus = remember { FocusRequester() }
    var focusAddress by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) { awaitFrame(); runCatching { nameFocus.requestFocus() } }
    LaunchedEffect(focusAddress) { if (focusAddress > 0) { awaitFrame(); runCatching { addressFocus.requestFocus() } } }

    fun save() {
        when (val r = normalizeUserUrl(address)) {
            is UrlResult.Invalid -> { error = r.message; focusAddress++ }
            is UrlResult.Ok -> {
                val host = hostOf(r.url) ?: r.url
                val site = Site(
                    id = existing?.id ?: ("s" + System.currentTimeMillis().toString(36)),
                    name = name.trim().ifEmpty { host.removePrefix("www.") },
                    url = r.url,
                    logoUrl = existing?.logoUrl,
                    blockLevel = blockLevel,
                    mobileLayout = mobile,
                    navMode = navMode,
                    trustedHosts = trusted,
                )
                onUpdate { it.upsertSite(site) }
                nav.back()
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 96.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(if (existing == null) "Add site" else "Edit site", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        TvTextField("Name (optional)", name, { name = it }, tag = "edit:name", focusRequester = nameFocus)
        TvTextField("Address", address, { address = it; error = null }, tag = "edit:address",
            keyboardType = KeyboardType.Uri, error = error, focusRequester = addressFocus)
        OutlinedButton(onClick = { blockLevel = blockLevel.next() }, modifier = Modifier.testTag("edit:blocklevel")) {
            Text("Ad blocking: ${blockLevel.label()}")
        }
        OutlinedButton(onClick = { mobile = !mobile }, modifier = Modifier.testTag("edit:layout")) {
            Text("Layout: ${if (mobile) "Mobile" else "Desktop"}")
        }
        OutlinedButton(onClick = { navMode = if (navMode == NavMode.LINKS) NavMode.POINTER else NavMode.LINKS }, modifier = Modifier.testTag("edit:navmode")) {
            Text("Remote: ${if (navMode == NavMode.LINKS) "Jump between links" else "Pointer"}")
        }
        if (trusted.isNotEmpty()) {
            Text("Trusted sites (jumps allowed)", color = Color(0xFFB8C2CC), fontSize = 16.sp)
            trusted.sorted().forEach { h ->
                OutlinedButton(onClick = { trusted = trusted - h }) { Text("Remove $h") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = { save() }, modifier = Modifier.testTag("edit:save")) { Text("Save") }
            OutlinedButton(onClick = { nav.back() }, modifier = Modifier.testTag("edit:cancel")) { Text("Cancel") }
        }
    }
}
