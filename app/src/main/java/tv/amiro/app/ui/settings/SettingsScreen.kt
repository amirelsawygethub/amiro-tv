package tv.amiro.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import tv.amiro.app.ui.components.Button
import androidx.tv.material3.MaterialTheme
import tv.amiro.app.ui.components.OutlinedButton
import androidx.tv.material3.Text
import tv.amiro.app.ui.components.ChoiceRow
import tv.amiro.app.ui.components.DialogOption
import tv.amiro.app.ui.components.SectionLabel
import tv.amiro.app.ui.components.TvDialog
import tv.amiro.app.ui.components.onBackKey
import tv.amiro.app.ui.theme.AmiroColors
import tv.amiro.core.library.clearHistory
import tv.amiro.core.model.AppState
import tv.amiro.core.model.BlockLevel
import java.text.DateFormat
import java.util.Date

class SettingsActions(
    val update: ((AppState) -> AppState) -> Unit,
    val refreshFilters: () -> Unit,
    val checkForUpdates: () -> Unit,
    val setPin: () -> Unit,
    val back: () -> Unit,
)

@Composable
fun SettingsScreen(
    state: AppState,
    versionName: String,
    actions: SettingsActions,
    statusMessage: String? = null,
    /** True while the caller shows something on top (the PIN pad). */
    overlay: Boolean = false,
) {
    var confirmClear by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    // Focus returns to the button last used whenever a dialog closes or a button swaps out (PIN on/off).
    var lastFocused by remember { mutableStateOf<String?>(null) }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    fun req(tag: String) = requesters.getOrPut(tag) { FocusRequester() }
    fun Modifier.tracked(tag: String) = focusRequester(req(tag)).onFocusChanged { if (it.isFocused) lastFocused = tag }.testTag(tag)
    val pinOn = state.settings.pinHash != null
    val blocked = confirmClear || overlay
    // Captured before focus moves: Compose re-homes focus to the first button when the focused one disappears.
    var restoreKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(blocked, pinOn) {
        if (blocked) {
            if (restoreKey == null) restoreKey = lastFocused
            return@LaunchedEffect
        }
        val key = restoreKey ?: lastFocused ?: return@LaunchedEffect
        restoreKey = null
        val target = when (key) {
            "settings:pin-on", "settings:pin-off", "settings:pin-change" -> if (pinOn) "settings:pin-change" else "settings:pin-on"
            else -> key
        }
        runCatching { req(target).requestFocus() }
    }
    Box(Modifier.fillMaxSize().background(AmiroColors.Background)) {
        Column(
            Modifier
                .fillMaxSize()
                .onBackKey { if (!blocked) actions.back() }
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 64.dp, vertical = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = AmiroColors.TextPrimary)
            if (statusMessage != null) Text(statusMessage, color = AmiroColors.Accent, style = MaterialTheme.typography.bodyLarge)

            SectionLabel("Ad blocking for new sites")
            Box(Modifier.focusRequester(first)) {
                ChoiceRow(
                    "default-block",
                    listOf(BlockLevel.STANDARD to "Standard", BlockLevel.STRICT to "Strict", BlockLevel.RELAXED to "Relaxed"),
                    state.settings.defaultBlockLevel,
                ) { level -> actions.update { it.copy(settings = it.settings.copy(defaultBlockLevel = level)) } }
            }

            SectionLabel("Ad-blocking lists")
            val updated = state.settings.filtersUpdatedAt
            Text(
                if (updated == 0L) "Using the lists built into this version" else "Last updated " + DateFormat.getDateInstance().format(Date(updated)),
                color = AmiroColors.TextSecondary,
            )
            OutlinedButton(onClick = actions.refreshFilters, modifier = Modifier.tracked("settings:filters")) { Text("Update lists now") }

            SectionLabel("Watch history")
            OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.tracked("settings:clear-history")) { Text("Clear Continue Watching") }

            SectionLabel("PIN lock")
            Text(
                if (state.settings.pinHash == null) "Off. Anyone can add, edit or remove sites." else "On. Adding, editing or removing sites and opening Settings need the PIN.",
                color = AmiroColors.TextSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.settings.pinHash == null) {
                    OutlinedButton(onClick = actions.setPin, modifier = Modifier.tracked("settings:pin-on")) { Text("Turn on PIN") }
                } else {
                    OutlinedButton(onClick = actions.setPin, modifier = Modifier.tracked("settings:pin-change")) { Text("Change PIN") }
                    OutlinedButton(
                        onClick = {
                            restoreKey = "settings:pin-off"
                            actions.update { it.copy(settings = it.settings.copy(pinHash = null)) }
                        },
                        modifier = Modifier.tracked("settings:pin-off"),
                    ) { Text("Turn off PIN") }
                }
            }

            SectionLabel("App")
            Text("Version $versionName", color = AmiroColors.TextSecondary)
            Button(onClick = actions.checkForUpdates, modifier = Modifier.tracked("settings:update")) { Text("Check for updates") }
        }
        if (confirmClear) {
            TvDialog(
                title = "Clear watch history?",
                message = "Continue Watching will be emptied. My List is kept.",
                options = listOf(
                    DialogOption("Clear", danger = true) { actions.update { it.clearHistory() }; confirmClear = false },
                    DialogOption("Cancel") { confirmClear = false },
                ),
                onDismiss = { confirmClear = false },
            )
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}
