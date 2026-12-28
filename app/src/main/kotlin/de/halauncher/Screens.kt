package de.halauncher

import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ScreenPadding = PaddingValues(12.dp)

private fun List<AppEntry>.matching(query: String, layout: LayoutData) =
    filter { !layout.appConfig(it.refs).hidden && layout.label(it).contains(query.trim(), ignoreCase = true) }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { layout.label(it) })

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, count: Int, onGo: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        placeholder = { Text(tr("$count Apps durchsuchen", "Search $count apps")) },
        leadingIcon = { MdiIcon("magnify", tint = LocalHaColors.current.secondaryText) },
        singleLine = true,
        shape = CardShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun AppsScreen(
    apps: List<AppEntry>,
    layout: LayoutData,
    badges: Map<String, Int>,
    focusSearch: Boolean,
    onApp: (AppEntry) -> Unit,
    onAppLong: (AppEntry) -> Unit,
    onStore: () -> Unit,
    repository: AppRepository,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusSearch) { if (focusSearch) focus.requestFocus() }
    val shown = apps.matching(query, layout)

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 12.dp)) {
        // Eingabetaste startet den ersten Treffer.
        SearchField(query, { query = it }, apps.size, { if (query.isNotBlank()) shown.firstOrNull()?.let(onApp) },
            Modifier.padding(top = 12.dp).focusRequester(focus))
        LazyVerticalGrid(GridCells.Fixed(layout.settings.iconsPerRow), Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(shown, key = { it.key }) { app ->
                IconCell(
                    layout.image(app), layout.label(app), layout.settings.iconsPerRow,
                    Modifier.height(IconCellHeight).clip(CardShape).combinedClickable(onClick = { onApp(app) }, onLongClick = { onAppLong(app) }),
                    badge = badges[app.owner()] ?: 0,
                )
            }
            val space = repository.privateSpace
            // Bei einer Suche bleibt der private Bereich außen vor.
            if (space != null && query.isBlank()) {
                item(key = "private-space", span = { GridItemSpan(maxLineSpan) }) { PrivateSpaceHeader(space, repository) }
                items(space.apps, key = { it.key }) { app ->
                    IconCell(
                        CardImage(app.icon), app.label, layout.settings.iconsPerRow,
                        // Langer Druck öffnet die App-Info; Umbenennen und Ablegen gibt es hier nicht.
                        Modifier.height(IconCellHeight).clip(CardShape)
                            .combinedClickable(onClick = { repository.launch(app) }, onLongClick = { repository.showInfo(app) }),
                    )
                }
            }
        }
        TextButton(onStore, Modifier.align(Alignment.CenterHorizontally)) {
            MdiIcon("plus", tint = LocalHaColors.current.primary)
            Spacer(Modifier.width(8.dp))
            Text(tr("App installieren", "Install app"))
        }
    }
}

@Composable
private fun PrivateSpaceHeader(space: AppRepository.PrivateSpace, repository: AppRepository) {
    val ha = LocalHaColors.current
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        MdiIcon(if (space.locked) "lock" else "lock-open-variant", size = 20.dp, tint = ha.secondaryText)
        Spacer(Modifier.width(8.dp))
        Text(tr("Privater Bereich", "Private space"), Modifier.weight(1f), color = ha.text)
        if (!space.locked) {
            repository.privateSpaceSettings()?.let { settings ->
                MdiButton("cog", tr("Einstellungen des privaten Bereichs", "Private space settings"), { repository.openPrivateSpaceSettings(settings) })
            }
        }
        TextButton({ repository.setPrivateLocked(space, !space.locked) }) { Text(if (space.locked) tr("Entsperren", "Unlock") else tr("Sperren", "Lock")) }
    }
}

@Composable
fun AppPicker(apps: List<AppEntry>, layout: LayoutData, selected: Set<String>? = null, onPick: (AppEntry) -> Unit) {
    var query by remember { mutableStateOf("") }
    val shown = apps.matching(query, layout)
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        SearchField(query, { query = it }, apps.size, { shown.firstOrNull()?.let(onPick) })
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.key }) { app ->
                Row(Modifier.fillMaxWidth().clickable { onPick(app) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardIcon(layout.image(app), 40.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(layout.label(app), Modifier.weight(1f), color = LocalHaColors.current.text)
                    if (selected != null) Checkbox(app.key in selected, onCheckedChange = { onPick(app) })
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    HaCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontSize = 18.sp, color = LocalHaColors.current.text)
            content()
        }
    }
}

/** Was die Einstellungsseite auslösen kann. */
class SettingsActions(
    val theme: (ThemeMode) -> Unit,
    val swipeUpSearch: (Boolean) -> Unit,
    val requestHome: () -> Unit,
    val androidSettings: (String) -> Unit,
    val unhide: (AppEntry) -> Unit,
    val openFile: () -> Unit,
    val createFile: () -> Unit,
    val editConfig: () -> Unit,
    val login: (HaConfig) -> Unit,
    val addDashboard: () -> Unit,
    val importDashboard: () -> Unit,
)

@Composable
fun SettingsScreen(
    layout: LayoutData,
    apps: List<AppEntry>,
    sync: ConfigSync,
    server: HaClient,
    isDefaultHome: Boolean,
    actions: SettingsActions,
) {
    val ha = LocalHaColors.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { HomeAssistantCard(layout.homeAssistant, server, actions) }
        item {
            SettingsCard(tr("Konfigurationsdatei", "Configuration file")) {
                val name = sync.fileName
                if (name == null) {
                    Text(tr("Nur auf diesem Gerät gespeichert.", "Stored only on this device."), color = ha.secondaryText)
                    OutlineButton("file-find-outline", tr("Vorhandene Datei in Drive wählen", "Choose existing file in Drive"), actions.openFile)
                    OutlineButton("file-plus-outline", tr("Neue Datei in Drive anlegen", "Create new file in Drive"), actions.createFile)
                } else {
                    Text(name, color = ha.text)
                    Text(sync.status, color = ha.secondaryText, fontSize = 12.sp)
                    sync.error?.let { Text(it, color = ha.accent) }
                    if (sync.conflict) {
                        Text(tr("Handy und Drive unterscheiden sich. Welche Fassung gilt?", "Phone and Drive differ. Which version counts?"), color = ha.accent)
                        OutlineButton("cloud-download-outline", tr("Fassung aus Drive übernehmen", "Use the version from Drive")) { sync.takeRemote() }
                        OutlineButton("cloud-upload-outline", tr("Fassung vom Handy nach Drive", "Copy the phone's version to Drive")) { sync.takeLocal() }
                    } else {
                        OutlineButton("sync", tr("Jetzt abgleichen", "Sync now")) { sync.sync() }
                        OutlineButton("cloud-download-outline", tr("Aus Drive laden", "Load from Drive")) { sync.takeRemote() }
                        OutlineButton("cloud-upload-outline", tr("Nach Drive speichern", "Save to Drive")) { sync.takeLocal() }
                    }
                    TextButton({ sync.unlink() }) { Text(tr("Verbindung zur Datei lösen", "Unlink the file")) }
                }
                OutlineButton("code-braces", tr("Als YAML bearbeiten", "Edit as YAML"), actions.editConfig)
            }
        }
        item {
            SettingsCard(tr("Darstellung", "Appearance")) {
                ThemeMode.entries.forEach {
                    Row(Modifier.fillMaxWidth().clickable { actions.theme(it) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = it == layout.settings.theme, onClick = { actions.theme(it) })
                        Text(it.label, color = ha.text)
                    }
                }
                val swipeUp = layout.settings.swipeUpSearch
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).toggleable(swipeUp, role = Role.Switch, onValueChange = actions.swipeUpSearch),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("Von unten nach oben wischen öffnet alle Apps", "Swipe up to open all apps"), Modifier.weight(1f).padding(end = 12.dp), color = ha.text)
                    Switch(checked = swipeUp, onCheckedChange = null)
                }
                Text(tr("Farben, Raster und Seitenleiste stellst du in der YAML ein.", "Colors, grid and sidebar are set in the YAML."), color = ha.secondaryText, fontSize = 12.sp)
            }
        }
        item {
            SettingsCard("System") {
                if (isDefaultHome) {
                    OutlineButton("home-switch", tr("Anderen Startbildschirm wählen", "Choose another home screen")) {
                        actions.androidSettings(AndroidSettings.ACTION_HOME_SETTINGS)
                    }
                } else {
                    OutlineButton("home-switch", tr("Als Startbildschirm festlegen", "Set as home screen"), actions.requestHome)
                }
                OutlineButton("cog", tr("Android-Einstellungen", "Android settings")) { actions.androidSettings(AndroidSettings.ACTION_SETTINGS) }
            }
        }
        val hidden = apps.filter { layout.appConfig(it.refs).hidden }
        if (hidden.isNotEmpty()) item {
            SettingsCard(tr("Ausgeblendete Apps", "Hidden apps")) {
                hidden.forEach { app ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CardIcon(layout.image(app), 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(layout.label(app), Modifier.weight(1f), color = ha.text)
                        TextButton({ actions.unhide(app) }) { Text(tr("Einblenden", "Show")) }
                    }
                }
            }
        }
    }
}

private fun normalized(input: String): String? {
    val text = input.trim().trimEnd('/')
    if (text.isEmpty()) return null
    val url = if ("://" in text) text else "https://$text"
    return url.takeIf { Regex("https?://[^/\\s?#@]+").matches(it) }
}

@Composable
private fun HomeAssistantCard(config: HaConfig, server: HaClient, actions: SettingsActions) {
    val colors = LocalHaColors.current
    var internal by rememberSaveable(config.internalUrl) { mutableStateOf(config.internalUrl.orEmpty()) }
    var external by rememberSaveable(config.externalUrl) { mutableStateOf(config.externalUrl.orEmpty()) }
    var invalid by remember { mutableStateOf(false) }

    @Composable
    fun field(value: String, label: String, onChange: (String) -> Unit) = OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
    )

    SettingsCard("Home Assistant") {
        Text(
            server.activeUrl?.let { tr("Verbunden mit $it", "Connected to $it") } ?: server.error
                ?: if (server.signedIn) tr("Angemeldet, nicht verbunden", "Signed in, not connected") else tr("Nicht angemeldet", "Not signed in"),
            color = if (server.error != null) colors.accent else colors.secondaryText,
        )
        field(internal, tr("Adresse im Heimnetz (http://…:8123)", "Home network address (http://…:8123)")) { internal = it; invalid = false }
        field(external, tr("Adresse von unterwegs (https://…)", "Remote address (https://…)")) { external = it; invalid = false }
        if (invalid) Text(tr("Bitte nur die Adresse ohne Pfad angeben, unterwegs mit https.", "Enter only the address without a path; the remote one must use https."), color = colors.accent)
        OutlineButton("login", if (server.signedIn) tr("Speichern und neu anmelden", "Save and sign in again") else tr("Speichern und anmelden", "Save and sign in")) {
            val new = HaConfig(normalized(internal), normalized(external))
            if (new.urls.isEmpty() || (internal.isNotBlank() && new.internalUrl == null) || (external.isNotBlank() && new.externalUrl?.startsWith("https://") != true)) {
                invalid = true
            } else {
                actions.login(new)
            }
        }
        if (server.signedIn) {
            OutlineButton("view-dashboard-outline", tr("HA-Dashboard als Seite hinzufügen", "Add HA dashboard as page"), actions.addDashboard)
            OutlineButton("import", tr("HA-Dashboard in native Karten umwandeln", "Convert HA dashboard into native cards"), actions.importDashboard)
            TextButton({ server.signOut() }) { Text(tr("Abmelden", "Sign out")) }
        }
    }
}

/** Die Konfiguration als Text, wie der YAML-Editor in Home Assistant. */
@Composable
fun ConfigEditor(store: LayoutStore, onSaved: () -> Unit) {
    val ha = LocalHaColors.current
    var text by rememberSaveable { mutableStateOf(store.text) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().imePadding().padding(12.dp)) {
        error?.let { Text(it, color = ha.accent, modifier = Modifier.padding(bottom = 8.dp)) }
        HaCard(Modifier.fillMaxWidth().weight(1f)) {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = ha.text),
                cursorBrush = SolidColor(ha.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxSize().padding(12.dp),
            )
        }
        OutlineButton("content-save-outline", tr("Prüfen und übernehmen", "Check and apply")) {
            try {
                store.replace(text)
                onSaved()
            } catch (e: ConfigError) {
                error = e.message
            }
        }
    }
}
