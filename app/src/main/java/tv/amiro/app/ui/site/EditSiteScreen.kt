package tv.amiro.app.ui.site

import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import tv.amiro.app.ui.components.Button
import androidx.tv.material3.MaterialTheme
import tv.amiro.app.ui.components.OutlinedButton
import androidx.tv.material3.Text
import tv.amiro.app.ui.components.ChoiceRow
import tv.amiro.app.ui.components.SectionLabel
import tv.amiro.app.ui.components.TvTextField
import tv.amiro.app.ui.components.onBackKey
import tv.amiro.app.ui.theme.AmiroColors
import tv.amiro.core.model.BlockLevel
import tv.amiro.core.model.NavMode
import tv.amiro.core.model.Site
import tv.amiro.core.net.UrlResult
import tv.amiro.core.net.hostOf
import tv.amiro.core.net.normalizeUserUrl

@Composable
fun EditSiteScreen(
    site: Site?,
    newId: String,
    onSave: (Site) -> Unit,
    onCancel: () -> Unit,
    defaultBlockLevel: BlockLevel = BlockLevel.STANDARD,
) {
    var name by remember { mutableStateOf(site?.name ?: "") }
    var address by remember { mutableStateOf(site?.url ?: "") }
    var block by remember { mutableStateOf(site?.blockLevel ?: defaultBlockLevel) }
    var mobile by remember { mutableStateOf(site?.mobileLayout ?: false) }
    var nav by remember { mutableStateOf(site?.navMode ?: NavMode.LINKS) }
    var trusted by remember { mutableStateOf(site?.trustedHosts ?: emptySet()) }
    var error by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    val saveButton = remember { FocusRequester() }
    var refocusSave by remember { mutableStateOf(false) }
    LaunchedEffect(refocusSave) { if (refocusSave) { runCatching { saveButton.requestFocus() }; refocusSave = false } }

    fun save() {
        when (val r = normalizeUserUrl(address)) {
            is UrlResult.Invalid -> error = r.message
            is UrlResult.Ok -> {
                // normalizeUserUrl guarantees a host; stay defensive rather than crash the TV.
                val host = hostOf(r.url)?.removePrefix("www.") ?: run { error = "Enter a web address like cno.to"; return }
                val sameAddress = site != null && hostOf(site.url) == hostOf(r.url)
                onSave(
                    Site(
                        id = site?.id ?: newId,
                        name = name.trim().ifEmpty { host },
                        url = r.url,
                        logoUrl = if (sameAddress) site?.logoUrl else null,
                        blockLevel = block,
                        mobileLayout = mobile,
                        navMode = nav,
                        trustedHosts = trusted,
                    ),
                )
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(AmiroColors.Background)
            .onBackKey(onCancel)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 64.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (site == null) "Add a site" else "Edit ${site.name}", style = MaterialTheme.typography.headlineMedium, color = AmiroColors.TextPrimary)
        SectionLabel("Web address")
        TvTextField(address, { address = it; error = null }, "field:address", "e.g. cno.to or fmoviess.org", KeyboardType.Uri, error, Modifier.focusRequester(first))
        SectionLabel("Name on the home screen (optional)")
        TvTextField(name, { name = it }, "field:name", "Leave blank to use the address")
        SectionLabel("Ad blocking")
        ChoiceRow("block", listOf(BlockLevel.STANDARD to "Standard", BlockLevel.STRICT to "Strict", BlockLevel.RELAXED to "Relaxed"), block) { block = it }
        Text(
            "Use Relaxed only if this site refuses to play videos. Popups and redirects stay blocked.",
            color = AmiroColors.TextSecondary, style = MaterialTheme.typography.bodySmall,
        )
        SectionLabel("Page layout")
        ChoiceRow("layout", listOf(false to "Desktop", true to "Mobile"), mobile, tagOf = { if (it) "mobile" else "desktop" }) { mobile = it }
        SectionLabel("Remote control on this site")
        ChoiceRow("nav", listOf(NavMode.LINKS to "Jump between links", NavMode.POINTER to "Pointer"), nav) { nav = it }
        if (trusted.isNotEmpty()) {
            SectionLabel("Sites this one may open")
            trusted.sorted().forEach { h ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(h, color = AmiroColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
                    OutlinedButton(onClick = { trusted = trusted - h; refocusSave = true }, modifier = Modifier.testTag("trusted:remove:$h")) { Text("Remove") }
                }
            }
        }
        Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = ::save, modifier = Modifier.focusRequester(saveButton).testTag("save")) { Text("Save") }
            OutlinedButton(onClick = onCancel, modifier = Modifier.testTag("cancel")) { Text("Cancel") }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}
