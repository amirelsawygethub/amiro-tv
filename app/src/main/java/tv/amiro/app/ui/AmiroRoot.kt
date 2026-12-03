package tv.amiro.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import tv.amiro.app.data.AppRepository
import tv.amiro.app.ui.components.DialogOption
import tv.amiro.app.ui.components.TvDialog
import tv.amiro.core.update.ReleaseInfo
import tv.amiro.app.ui.home.HomeActions
import tv.amiro.app.ui.home.HomeScreen
import tv.amiro.app.ui.pin.PinEntryScreen
import tv.amiro.app.ui.pin.PinSetScreen
import tv.amiro.app.ui.settings.SettingsActions
import tv.amiro.app.ui.settings.SettingsScreen
import tv.amiro.app.ui.site.EditSiteScreen
import tv.amiro.app.ui.theme.AmiroColors
import tv.amiro.app.ui.theme.AmiroTheme
import tv.amiro.core.library.newSiteId
import tv.amiro.core.library.upsertSite

/** Hooks the root needs from the platform (browser, filters, updates). Defaults make the UI testable alone. */
class RootServices(
    val browser: @Composable (Screen.Browser) -> Unit = {},
    val refreshFilters: () -> Unit = {},
    val checkForUpdates: () -> Unit = {},
    val settingsStatus: @Composable () -> String? = { null },
    val updateOffer: StateFlow<ReleaseInfo?> = MutableStateFlow(null),
    val installUpdate: (ReleaseInfo) -> Unit = {},
    val dismissUpdate: () -> Unit = {},
)

@Composable
fun AmiroRoot(
    repository: AppRepository,
    navigator: Navigator,
    onExit: () -> Unit,
    versionName: String,
    services: RootServices = RootServices(),
) {
    val state by repository.state.collectAsState()
    val screen by navigator.current.collectAsState()
    val homeFocus = remember { mutableStateOf<String?>(null) }
    var pinRequest by remember { mutableStateOf<(() -> Unit)?>(null) }
    var settingPin by remember { mutableStateOf(false) }
    val update by services.updateOffer.collectAsState()
    val showUpdate = update != null && screen !is Screen.Browser

    val guard: (() -> Unit) -> Unit = { action ->
        if (repository.state.value.settings.pinHash == null) action() else pinRequest = action
    }

    AmiroTheme {
        Box(Modifier.fillMaxSize().background(AmiroColors.Background)) {
            when (val s = screen) {
                Screen.Home -> HomeScreen(
                    state = state,
                    externalDialog = showUpdate || pinRequest != null || settingPin,
                    focusMemory = homeFocus,
                    actions = HomeActions(
                        openSite = { navigator.go(Screen.Browser(it.id, it.url)) },
                        openEntry = { navigator.go(Screen.Browser(it.siteId, it.url)) },
                        addSite = { navigator.go(Screen.EditSite(null)) },
                        editSite = { navigator.go(Screen.EditSite(it.id)) },
                        openSettings = { navigator.go(Screen.Settings) },
                        update = repository::update,
                        exit = onExit,
                        guard = guard,
                    ),
                )
                is Screen.EditSite -> EditSiteScreen(
                    site = s.siteId?.let { id -> state.sites.firstOrNull { it.id == id } },
                    newId = state.newSiteId(),
                    defaultBlockLevel = state.settings.defaultBlockLevel,
                    onSave = { site -> repository.update { it.upsertSite(site) }; navigator.back() },
                    onCancel = { navigator.back() },
                )
                Screen.Settings -> SettingsScreen(
                    state = state,
                    overlay = showUpdate || pinRequest != null || settingPin,
                    versionName = versionName,
                    statusMessage = services.settingsStatus(),
                    actions = SettingsActions(
                        update = repository::update,
                        refreshFilters = services.refreshFilters,
                        checkForUpdates = services.checkForUpdates,
                        setPin = { settingPin = true },
                        back = { navigator.back() },
                    ),
                )
                is Screen.Browser -> services.browser(s)
                is Screen.PinGate -> LaunchedEffect(s) { guard { navigator.replace(s.next) } }
            }
            // Safety net: if focus is ever lost, Back still behaves (closes the top layer, or goes back a screen)
            // instead of reaching the system and closing the app.
            BackHandler(enabled = screen is Screen.Settings || screen is Screen.EditSite) { navigator.back() }
            BackHandler(enabled = pinRequest != null || settingPin) { pinRequest = null; settingPin = false }
            pinRequest?.let { action ->
                PinEntryScreen(
                    pinHash = state.settings.pinHash,
                    onSuccess = { pinRequest = null; action() },
                    onCancel = { pinRequest = null },
                )
            }
            val offer = update
            if (showUpdate && offer != null) {
                TvDialog(
                    title = "Amiro TV ${offer.version} is available",
                    message = offer.notes.ifBlank { null }?.take(400),
                    options = listOf(
                        DialogOption("Install now") { services.installUpdate(offer) },
                        DialogOption("Later") { services.dismissUpdate() },
                    ),
                    onDismiss = services.dismissUpdate,
                )
            }
            if (settingPin) {
                PinSetScreen(
                    onSet = { hash -> repository.update { it.copy(settings = it.settings.copy(pinHash = hash)) }; settingPin = false },
                    onCancel = { settingPin = false },
                )
            }
        }
    }
}
