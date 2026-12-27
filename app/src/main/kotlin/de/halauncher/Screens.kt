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
        placeholder = { Text("$count Apps durchsuchen") },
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
        }
        TextButton(onStore, Modifier.align(Alignment.CenterHorizontally)) {
            MdiIcon("plus", tint = LocalHaColors.current.primary)
            Spacer(Modifier.width(8.dp))
            Text("App installieren")
        }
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
            SettingsCard("Konfigurationsdatei") {
                val name = sync.fileName
                if (name == null) {
                    Text("Nur auf diesem Gerät gespeichert.", color = ha.secondaryText)
                    OutlineButton("file-find-outline", "Vorhandene Datei in Drive wählen", actions.openFile)
                    OutlineButton("file-plus-outline", "Neue Datei in Drive anlegen", actions.createFile)
                } else {
                    Text(name, color = ha.text)
                    Text(sync.status, color = ha.secondaryText, fontSize = 12.sp)
                    sync.error?.let { Text(it, color = ha.accent) }
                    if (sync.conflict) {
                        Text("Handy und Drive unterscheiden sich. Welche Fassung gilt?", color = ha.accent)
                        OutlineButton("cloud-download-outline", "Fassung aus Drive übernehmen") { sync.takeRemote() }
                        OutlineButton("cloud-upload-outline", "Fassung vom Handy nach Drive") { sync.takeLocal() }
                    } else {
                        OutlineButton("sync", "Jetzt abgleichen") { sync.sync() }
                        OutlineButton("cloud-download-outline", "Aus Drive laden") { sync.takeRemote() }
                        OutlineButton("cloud-upload-outline", "Nach Drive speichern") { sync.takeLocal() }
                    }
                    TextButton({ sync.unlink() }) { Text("Verbindung zur Datei lösen") }
                }
                OutlineButton("code-braces", "Als YAML bearbeiten", actions.editConfig)
            }
        }
        item {
            SettingsCard("Darstellung") {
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
                    Text("Von unten nach oben wischen öffnet alle Apps", Modifier.weight(1f).padding(end = 12.dp), color = ha.text)
                    Switch(checked = swipeUp, onCheckedChange = null)
                }
                Text("Farben, Raster und Seitenleiste stellst du in der YAML ein.", color = ha.secondaryText, fontSize = 12.sp)
            }
        }
        item {
            SettingsCard("System") {
                if (isDefaultHome) {
                    OutlineButton("home-switch", "Anderen Startbildschirm wählen") {
                        actions.androidSettings(AndroidSettings.ACTION_HOME_SETTINGS)
                    }
                } else {
                    OutlineButton("home-switch", "Als Startbildschirm festlegen", actions.requestHome)
                }
                OutlineButton("cog", "Android-Einstellungen") { actions.androidSettings(AndroidSettings.ACTION_SETTINGS) }
            }
        }
        val hidden = apps.filter { layout.appConfig(it.refs).hidden }
        if (hidden.isNotEmpty()) item {
            SettingsCard("Ausgeblendete Apps") {
                hidden.forEach { app ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CardIcon(layout.image(app), 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(layout.label(app), Modifier.weight(1f), color = ha.text)
                        TextButton({ actions.unhide(app) }) { Text("Einblenden") }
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
            server.activeUrl?.let { "Verbunden mit $it" } ?: server.error
                ?: if (server.signedIn) "Angemeldet, nicht verbunden" else "Nicht angemeldet",
            color = if (server.error != null) colors.accent else colors.secondaryText,
        )
        field(internal, "Adresse im Heimnetz (http://…:8123)") { internal = it; invalid = false }
        field(external, "Adresse von unterwegs (https://…)") { external = it; invalid = false }
        if (invalid) Text("Bitte nur die Adresse ohne Pfad angeben, unterwegs mit https.", color = colors.accent)
        OutlineButton("login", if (server.signedIn) "Speichern und neu anmelden" else "Speichern und anmelden") {
            val new = HaConfig(normalized(internal), normalized(external))
            if (new.urls.isEmpty() || (internal.isNotBlank() && new.internalUrl == null) || (external.isNotBlank() && new.externalUrl?.startsWith("https://") != true)) {
                invalid = true
            } else {
                actions.login(new)
            }
        }
        if (server.signedIn) {
            OutlineButton("view-dashboard-outline", "HA-Dashboard als Seite hinzufügen", actions.addDashboard)
            TextButton({ server.signOut() }) { Text("Abmelden") }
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
        OutlineButton("content-save-outline", "Prüfen und übernehmen") {
            try {
                store.replace(text)
                onSaved()
            } catch (e: ConfigError) {
                error = e.message
            }
        }
    }
}
