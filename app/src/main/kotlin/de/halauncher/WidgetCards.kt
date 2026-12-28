package de.halauncher

import android.appwidget.AppWidgetHostView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Ein Widget im Kartenrahmen; im Bearbeiten-Modus mit Werkzeugleiste darüber. */
@Composable
fun WidgetCell(
    widgets: Widgets,
    entry: Card.Widget,
    widgetId: Int?,
    edit: Boolean,
    onSetup: () -> Unit,
    dragModifier: Modifier,
    onChange: (Card) -> Unit,
    onShift: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    val ha = LocalHaColors.current
    val context = LocalContext.current
    val info = remember(widgetId, entry.provider) { widgets.boundInfo(entry, widgetId) }

    // Ein eingerichtetes Widget bringt seinen Hintergrund selbst mit, ein Kartenrahmen wäre doppelt.
    WidgetFrame(info == null || widgetId == null, Modifier.editOutline(edit)) {
        BoxWithConstraints(Modifier.fillMaxSize().clip(CardShape)) {
            val width = maxWidth.value
            val height = maxHeight.value
            if (info == null || widgetId == null) {
                // Aus der Konfiguration bekannt, aber auf diesem Gerät noch nicht eingerichtet.
                val provider = remember(entry.provider) { widgets.provider(entry) }
                Column(
                    Modifier.fillMaxSize().clickable(enabled = provider != null, onClick = onSetup),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    MdiIcon("widgets-outline", tint = if (provider != null) ha.primary else ha.secondaryText)
                    Text(
                        if (provider != null) tr("${provider.loadLabel(context.packageManager)} einrichten", "Set up ${provider.loadLabel(context.packageManager)}")
                        else tr("Widget-App nicht installiert: ${entry.provider.substringBefore('/')}", "Widget app not installed: ${entry.provider.substringBefore('/')}"),
                        color = ha.secondaryText, fontSize = 12.sp,
                    )
                }
            } else {
                key(widgetId) {
                    AndroidView(
                        factory = { widgets.host.createView(context, widgetId, info).apply { setPadding(0, 0, 0, 0) } },
                        update = { view: AppWidgetHostView -> widgets.resize(view, width, height) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (edit) {
                // Fängt Berührungen ab, damit beim Bearbeiten nichts im Widget ausgelöst wird.
                Box(Modifier.fillMaxSize().background(ha.card.copy(alpha = 0.9f)).then(dragModifier).clickable {}, contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row {
                            if (entry.rows > Widgets.MIN_ROWS) MdiButton("minus", tr("Niedriger", "Shorter"), { onChange(entry.copy(rows = entry.rows - 1)) })
                            if (entry.rows < Widgets.MAX_ROWS) MdiButton("plus", tr("Höher", "Taller"), { onChange(entry.copy(rows = entry.rows + 1)) })
                        }
                        Row {
                            MdiButton("arrow-expand-horizontal", tr("Halbe oder ganze Breite", "Half or full width"), { onChange(entry.copy(columns = if (entry.columns == 12) 6 else 12)) })
                        }
                        Row {
                            MdiButton("arrow-left", tr("Nach vorn", "Move forward"), { onShift(-1) })
                            MdiButton("arrow-right", tr("Nach hinten", "Move back"), { onShift(1) })
                            MdiButton("delete-outline", tr("Widget entfernen", "Remove widget"), onRemove)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetFrame(card: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    if (card) HaCard(modifier, content) else Box(modifier) { content() }
}

/** Auswahl wie der HA-Dialog „Karte hinzufügen“. */
@Composable
fun WidgetPicker(widgets: Widgets, onPick: (Widgets.Provider) -> Unit) {
    val ha = LocalHaColors.current
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val providers by produceState(emptyList<Widgets.Provider>(), widgets) {
        value = withContext(Dispatchers.Default) { widgets.providers() }
    }
    val shown = providers.filter { it.appName.contains(query.trim(), true) || it.label.contains(query.trim(), true) }

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(tr("${providers.size} Widgets durchsuchen", "Search ${providers.size} widgets")) },
            leadingIcon = { MdiIcon("magnify", tint = ha.secondaryText) },
            singleLine = true,
            shape = CardShape,
            modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { "${it.info.provider.flattenToString()}#${it.info.profile.hashCode()}" }) { provider ->
                // Vorschaubild erst laden, wenn der Eintrag sichtbar wird.
                val preview = remember(provider) {
                    val density = context.resources.displayMetrics.densityDpi
                    val drawable = provider.info.loadPreviewImage(context, density) ?: provider.info.loadIcon(context, density)
                    drawable?.let {
                        val scale = minOf(1f, 240f / maxOf(it.intrinsicWidth, it.intrinsicHeight, 1))
                        it.toBitmap(
                            (it.intrinsicWidth * scale).toInt().coerceAtLeast(1),
                            (it.intrinsicHeight * scale).toInt().coerceAtLeast(1),
                        ).asImageBitmap()
                    }
                }
                HaCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Row(Modifier.clickable { onPick(provider) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                            preview?.let { Image(it, contentDescription = null, modifier = Modifier.size(72.dp)) }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(provider.label, color = ha.text, fontWeight = FontWeight.Medium)
                            Text(provider.appName, color = ha.secondaryText, fontSize = 12.sp)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
