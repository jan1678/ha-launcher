package de.halauncher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex

/** Die Apps eines Ordners: antippen startet, lange drücken öffnet das Menü, ziehen sortiert um. */
@Composable
fun FolderGrid(folder: Card.Folder, apps: List<AppEntry>, data: LayoutData, env: SheetEnvironment) {
    val drag = remember(folder.id) { DragState() }
    val haptic = LocalHapticFeedback.current
    val currentFolder by rememberUpdatedState(folder)
    val currentApps by rememberUpdatedState(apps)

    /** Die Schreibweise, unter der die App in diesem Ordner steht. */
    fun ref(key: String): String? {
        val app = currentApps.firstOrNull { it.key == key } ?: return null
        return currentFolder.apps.firstOrNull { it in app.refs }
    }

    LazyVerticalGrid(GridCells.Fixed(data.settings.iconsPerRow), Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
        items(apps, key = { it.key }) { app ->
            val dragged = drag.card == app.key
            fun menu() = env.show(Sheet.AppMenu(app.ref, null))
            Box(
                Modifier
                    .onGloballyPositioned { drag.bounds[app.key] = Rect(it.positionInRoot(), it.size.toSize()) }
                    .zIndex(if (dragged) 1f else 0f)
                    .graphicsLayer {
                        if (dragged) {
                            translationX = drag.offset.x
                            translationY = drag.offset.y
                            alpha = 0.85f
                        }
                    },
            ) {
                IconCell(
                    data.image(app), data.label(app), data.settings.iconsPerRow,
                    badge = env.badges[app.owner()] ?: 0,
                    modifier = Modifier.height(IconCellHeight).clip(CardShape)
                        .clickable { env.show(null); env.repository.launch(app) }
                        .pointerInput(app.key) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    drag.card = app.key
                                    drag.offset = Offset.Zero
                                },
                                onDrag = { change, amount -> change.consume(); drag.offset += amount },
                                onDragEnd = {
                                    if (drag.offset.getDistance() < viewConfiguration.touchSlop) menu()
                                    else {
                                        val from = ref(app.key)
                                        val to = drag.target()?.let(::ref)
                                        if (from != null && to != null) env.store.update { it.moveInFolder(currentFolder.id, from, to) }
                                    }
                                    drag.reset()
                                },
                                onDragCancel = { drag.reset() },
                            )
                        }
                        .semantics { onLongClick(tr("Menü", "Menu")) { menu(); true } },
                )
            }
        }
    }
}
