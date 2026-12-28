package de.halauncher

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

private val RowHeight = 52.dp

/**
 * „Seitenleiste bearbeiten“ wie in Home Assistant: am Griff ziehen ändert die Reihenfolge, das Auge
 * blendet aus. Die Startseite bleibt immer sichtbar. Übernommen wird erst mit „Speichern“.
 */
@Composable
fun SidebarEditor(pages: List<Page>, startPage: String, onSave: (List<Page>) -> Unit, onClose: () -> Unit) {
    val colors = LocalHaColors.current
    var order by remember { mutableStateOf(pages) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val rowPixels = with(LocalDensity.current) { RowHeight.toPx() }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("Seitenleiste bearbeiten", "Edit sidebar")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                order.forEach { page ->
                    key(page.id) {
                        val visible = !page.hidden || page.id == startPage
                        val tint = if (visible) colors.text else colors.secondaryText.copy(alpha = 0.6f)
                        Row(
                            Modifier.fillMaxWidth().height(RowHeight)
                                .zIndex(if (dragged == page.id) 1f else 0f)
                                .graphicsLayer { translationY = if (dragged == page.id) offset else 0f },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(40.dp).semantics { contentDescription = tr("${page.title} verschieben", "Move ${page.title}") }
                                    .pointerInput(page.id) {
                                        fun end() {
                                            dragged = null
                                            offset = 0f
                                        }
                                        detectDragGestures(
                                            onDragStart = { dragged = page.id; offset = 0f },
                                            onDragEnd = ::end,
                                            onDragCancel = ::end,
                                        ) { change, amount ->
                                            change.consume()
                                            offset += amount.y
                                            val from = order.indexOfFirst { it.id == page.id }
                                            val step = when {
                                                offset > rowPixels / 2 && from < order.lastIndex -> 1
                                                offset < -rowPixels / 2 && from > 0 -> -1
                                                else -> 0
                                            }
                                            if (step != 0) {
                                                order = order.shifted(order[from], step)
                                                offset -= step * rowPixels
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) { MdiIcon("drag-horizontal-variant", tint = colors.secondaryText) }
                            Spacer(Modifier.width(8.dp))
                            MdiIcon(page.icon, tint = tint)
                            Spacer(Modifier.width(16.dp))
                            Text(
                                if (page.id == startPage) tr("${page.title} (Startseite)", "${page.title} (start page)") else page.title,
                                Modifier.weight(1f), color = tint, maxLines = 1,
                            )
                            if (page.id != startPage) {
                                MdiButton(
                                    if (visible) "eye" else "eye-off",
                                    "${page.title} ${if (visible) "ausblenden" else "einblenden"}",
                                    { order = order.map { if (it.id == page.id) it.copy(hidden = !it.hidden) else it } },
                                    colors.secondaryText,
                                )
                            }
                        }
                    }
                }
                Text(tr("Zum Verschieben am Griff ziehen.", "Drag the handle to reorder."), Modifier.padding(top = 8.dp), color = colors.secondaryText)
            }
        },
        confirmButton = { TextButton({ onSave(order); onClose() }) { Text(tr("Speichern", "Save")) } },
        dismissButton = { TextButton(onClose) { Text(tr("Abbrechen", "Cancel")) } },
    )
}
