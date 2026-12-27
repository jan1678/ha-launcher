package de.halauncher

import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Checkbox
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ScreenPadding = PaddingValues(12.dp)

private fun List<AppEntry>.matching(query: String, layout: LayoutData) =
    filter { it.key !in layout.hidden && layout.label(it).contains(query.trim(), ignoreCase = true) }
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
fun AppsScreen(apps: List<AppEntry>, layout: LayoutData, focusSearch: Boolean, onApp: (AppEntry) -> Unit, onAppLong: (AppEntry) -> Unit, onStore: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusSearch) { if (focusSearch) focus.requestFocus() }
    val shown = apps.matching(query, layout)

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 12.dp)) {
        // Eingabetaste startet den ersten Treffer.
        SearchField(query, { query = it }, apps.size, { if (query.isNotBlank()) shown.firstOrNull()?.let(onApp) },
            Modifier.padding(top = 12.dp).focusRequester(focus))
        LazyVerticalGrid(GridCells.Fixed(4), Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(shown, key = { it.key }) { app ->
                IconCell(
                    layout.image(app), layout.label(app),
                    Modifier.height(104.dp).clip(CardShape).combinedClickable(onClick = { onApp(app) }, onLongClick = { onAppLong(app) }),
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
fun AppPicker(apps: List<AppEntry>, layout: LayoutData, selected: List<String>? = null, onPick: (AppEntry) -> Unit) {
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
fun NotificationsScreen() {
    val ha = LocalHaColors.current
    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        MdiIcon("bell-outline", size = 48.dp, tint = ha.secondaryText)
        Spacer(Modifier.height(8.dp))
        Text("Benachrichtigungen folgen in Phase 1.4", color = ha.secondaryText)
    }
}

@Composable
fun SettingsScreen(
    mode: ThemeMode,
    onModeChange: (ThemeMode) -> Unit,
    isDefaultHome: Boolean,
    onRequestHome: () -> Unit,
    onAndroidSettings: (String) -> Unit,
    apps: List<AppEntry>,
    layout: LayoutData,
    onUnhide: (String) -> Unit,
) {
    val ha = LocalHaColors.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            HaCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text("Darstellung", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 18.sp, color = ha.text)
                    ThemeMode.entries.forEach {
                        Row(
                            Modifier.fillMaxWidth().clickable { onModeChange(it) }.padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = it == mode, onClick = { onModeChange(it) })
                            Text(it.label, color = ha.text)
                        }
                    }
                }
            }
        }
        item {
            HaCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("System", fontSize = 18.sp, color = ha.text)
                    if (isDefaultHome) {
                        OutlineButton("home-switch", "Anderen Startbildschirm wählen") { onAndroidSettings(Settings.ACTION_HOME_SETTINGS) }
                    } else {
                        OutlineButton("home-switch", "Als Startbildschirm festlegen", onRequestHome)
                    }
                    OutlineButton("cog", "Android-Einstellungen") { onAndroidSettings(Settings.ACTION_SETTINGS) }
                }
            }
        }
        val hidden = apps.filter { it.key in layout.hidden }
        if (hidden.isNotEmpty()) item {
            HaCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Ausgeblendete Apps", fontSize = 18.sp, color = ha.text)
                    hidden.forEach { app ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CardIcon(layout.image(app), 32.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(layout.label(app), Modifier.weight(1f), color = ha.text)
                            TextButton({ onUnhide(app.key) }) { Text("Einblenden") }
                        }
                    }
                }
            }
        }
    }
}
