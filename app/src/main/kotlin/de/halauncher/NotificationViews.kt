package de.halauncher

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun age(time: Long) =
    DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

@Composable
fun NotificationsScreen(notifications: Notifications, apps: List<AppEntry>, layout: LayoutData) {
    val ha = LocalHaColors.current
    val owners = remember(apps) { apps.associateBy { it.owner() } }
    var replyTo by remember { mutableStateOf<NoteAction?>(null) }

    if (!notifications.accessGranted) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            HaCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(tr("Benachrichtigungszugriff fehlt", "Notification access missing"), fontSize = 18.sp, color = ha.text)
                    Text(
                        tr("Damit Zähler und Meldungen erscheinen, muss HA Launcher in den Android-Einstellungen ", "For badges and messages to appear, HA Launcher needs to be allowed ") +
                            tr("freigegeben werden. Die Inhalte bleiben auf dem Gerät und werden nicht gespeichert.", "in the Android settings. The contents stay on the device and are not stored."),
                        color = ha.secondaryText,
                    )
                    OutlineButton("bell-cog", tr("Zugriff erlauben", "Allow access")) { notifications.openAccessSettings() }
                }
            }
        }
        return
    }
    if (notifications.notes.isEmpty()) {
        Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            MdiIcon("bell-check-outline", size = 48.dp, tint = ha.secondaryText)
            Spacer(Modifier.height(8.dp))
            Text(tr("Keine Benachrichtigungen", "No notifications"), color = ha.secondaryText)
        }
        return
    }

    val (ongoing, current) = notifications.notes.partition { it.ongoing }
    val groups = current.groupBy { it.owner }.map { (owner, notes) -> owner to notes } +
        if (ongoing.isEmpty()) emptyList() else listOf("ongoing" to ongoing)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (current.any { it.clearable }) item {
            OutlineButton("notification-clear-all", tr("Alle entfernen", "Clear all")) { notifications.dismissAll() }
        }
        groups.forEach { (owner, notes) ->
            item(key = "head-$owner") {
                val app = owners[owner]
                Row(Modifier.padding(top = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (owner != "ongoing" && app != null) CardIcon(layout.image(app), 24.dp)
                    else MdiIcon(if (owner == "ongoing") "autorenew" else "android", size = 24.dp, tint = ha.secondaryText)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (owner == "ongoing") tr("Laufend", "Ongoing") else app?.let(layout::label) ?: notes.first().packageName,
                        fontSize = 16.sp, fontWeight = FontWeight.Medium, color = ha.text,
                    )
                }
            }
            items(notes, key = { it.key }) { note ->
                val state = rememberSwipeToDismissBoxState()
                SwipeToDismissBox(
                    state = state,
                    backgroundContent = {},
                    enableDismissFromStartToEnd = note.clearable,
                    enableDismissFromEndToStart = note.clearable,
                    onDismiss = { notifications.dismiss(note) },
                ) {
                    NoteCard(note, notifications, onReply = { replyTo = it })
                }
            }
        }
    }

    replyTo?.let { action ->
        LauncherDialog(Dialog.Name(action.title.ifEmpty { tr("Antworten", "Reply") }, "") { text ->
            if (text.isNotEmpty()) notifications.reply(action, text)
        }) { replyTo = null }
    }
}

@Composable
private fun NoteCard(note: Note, notifications: Notifications, onReply: (NoteAction) -> Unit) {
    val ha = LocalHaColors.current
    HaCard(Modifier.fillMaxWidth()) {
        Column(Modifier.clickable { notifications.open(note) }.padding(start = 16.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(note.title, fontWeight = FontWeight.Medium, color = ha.text)
                    if (note.text.isNotEmpty()) {
                        Text(note.text, fontSize = 14.sp, color = ha.secondaryText, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                    Text(age(note.time), fontSize = 12.sp, color = ha.secondaryText)
                }
                if (note.clearable) {
                    MdiButton("clock-outline", tr("Eine Stunde zurückstellen", "Snooze for one hour"), { notifications.snooze(note) }, ha.secondaryText)
                    MdiButton("close", tr("Benachrichtigung entfernen", "Dismiss notification"), { notifications.dismiss(note) }, ha.secondaryText)
                }
            }
            if (note.actions.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    note.actions.forEach { action ->
                        TextButton({ if (action.inputs.isEmpty()) notifications.act(action) else onReply(action) }) {
                            Text(action.title)
                        }
                    }
                }
            }
        }
    }
}

/** Karte für die Startseite mit den neuesten Meldungen. */
@Composable
fun NotificationsCard(notifications: Notifications, apps: List<AppEntry>, layout: LayoutData) {
    val ha = LocalHaColors.current
    val owners = remember(apps) { apps.associateBy { it.owner() } }
    val latest = notifications.notes.filterNot { it.ongoing }.take(3)

    HaCard(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.Center) {
            if (latest.isEmpty()) {
                Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
                    MdiIcon("bell-outline", tint = ha.secondaryText)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (notifications.accessGranted) tr("Keine Benachrichtigungen", "No notifications") else tr("Benachrichtigungszugriff fehlt", "Notification access missing"),
                        color = ha.secondaryText,
                    )
                }
            }
            latest.forEach { note ->
                val app = owners[note.owner]
                Row(
                    Modifier.fillMaxWidth().height(56.dp).clickable { notifications.open(note) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (app != null) CardIcon(layout.image(app), 32.dp)
                    else MdiIcon("bell-outline", size = 32.dp, tint = ha.secondaryText)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(note.title, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = ha.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(note.text, fontSize = 12.sp, lineHeight = 16.sp, color = ha.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
