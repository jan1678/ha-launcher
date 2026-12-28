package de.halauncher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface Sheet {
    data class AppMenu(val app: String, val cardId: String?) : Sheet
    data class CardMenu(val cardId: String) : Sheet
    data class OpenFolder(val cardId: String) : Sheet
    data class FolderApps(val cardId: String) : Sheet
    data class AddCard(val sectionId: String) : Sheet
    data class PickApp(val sectionId: String) : Sheet
    data class PickWidget(val sectionId: String) : Sheet
    data class ChooseSection(val title: String, val onPick: (String) -> Unit) : Sheet
    data class PickIcon(val onPick: (String) -> Unit) : Sheet
    data class SectionMenu(val sectionId: String) : Sheet
    data class ViewMenu(val viewId: String) : Sheet
    data class PageMenu(val pageId: String) : Sheet
    data class Entity(val entity: String) : Sheet
    data class PickEntity(val sectionId: String) : Sheet
    data object PickDashboard : Sheet
    data class PickHistory(val sectionId: String) : Sheet
    /** Aktionsknopf anlegen ([cardId] leer) oder seine Aktion ändern. */
    data class PickActionEntity(val sectionId: String, val cardId: String? = null) : Sheet
    data class PickAction(val sectionId: String, val cardId: String?, val entity: String, val title: String) : Sheet
    data object ImportDashboard : Sheet
    data class ImportView(val path: String, val title: String, val icon: String) : Sheet
}

sealed interface Dialog {
    data class Name(val title: String, val initial: String, val onOk: (String) -> Unit) : Dialog
    data class Confirm(val title: String, val text: String, val ok: String = tr("Löschen", "Delete"), val onOk: () -> Unit) : Dialog
}

@Composable
fun SheetTitle(title: String) {
    Text(title, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 20.sp, color = LocalHaColors.current.text)
}

@Composable
fun SheetAction(icon: String, label: String, trailing: @Composable () -> Unit = {}, onClick: () -> Unit) {
    val ha = LocalHaColors.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MdiIcon(icon, tint = ha.secondaryText)
        Spacer(Modifier.width(24.dp))
        Text(label, Modifier.weight(1f), color = ha.text)
        trailing()
    }
}

/** Menüinhalt, der bei vielen Einträgen scrollt. */
@Composable
fun SheetMenu(title: String, content: @Composable () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        SheetTitle(title)
        content()
    }
}

@Composable
fun IconPicker(onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val assets = LocalContext.current.assets
    val names = remember { Mdi.load(assets); Mdi.names }
    val shown = remember(query) { names.filter { it.contains(query.trim().lowercase()) }.take(300) }

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(tr("Symbol suchen (englisch)", "Search icons")) },
            singleLine = true,
            shape = CardShape,
            modifier = Modifier.fillMaxWidth(),
        )
        LazyVerticalGrid(GridCells.Fixed(6), Modifier.weight(1f)) {
            items(shown, key = { it }) { name -> MdiButton(name, name, { onPick(name) }) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun LauncherDialog(dialog: Dialog, onClose: () -> Unit) {
    when (dialog) {
        is Dialog.Name -> {
            var text by remember(dialog) { mutableStateOf(dialog.initial) }
            AlertDialog(
                onDismissRequest = onClose,
                title = { Text(dialog.title) },
                text = { OutlinedTextField(text, { text = it }, singleLine = true) },
                confirmButton = { TextButton({ onClose(); dialog.onOk(text.trim()) }) { Text("OK") } },
                dismissButton = { TextButton(onClose) { Text(tr("Abbrechen", "Cancel")) } },
            )
        }
        is Dialog.Confirm -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text(dialog.title) },
            text = { Text(dialog.text) },
            confirmButton = { TextButton({ onClose(); dialog.onOk() }) { Text(dialog.ok) } },
            dismissButton = { TextButton(onClose) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}
