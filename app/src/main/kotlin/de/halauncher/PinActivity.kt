package de.halauncher

import android.appwidget.AppWidgetManager
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Eine andere App bittet darum, eine Verknüpfung oder ein Widget auf den Startbildschirm zu legen. */
class PinActivity : ComponentActivity() {
    private val launcher get() = application as LauncherApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = getSystemService(LauncherApps::class.java).getPinItemRequest(intent)
        if (request == null || !request.isValid) return finish()
        val shortcut = request.shortcutInfo
        val widget = request.getAppWidgetProviderInfo(this)
        val user = shortcut?.userHandle ?: widget?.profile ?: return finish()
        // Apps aus dem privaten Bereich gehören nicht in die Konfiguration, die in Drive liegen kann.
        if (launcher.apps.isPrivate(user)) {
            Toast.makeText(this, tr("Aus dem privaten Bereich lässt sich nichts anheften", "Nothing can be pinned from the private space"), Toast.LENGTH_LONG).show()
            return finish()
        }
        val name = shortcut?.let { (it.shortLabel ?: it.longLabel ?: it.id).toString() }
            ?: widget!!.loadLabel(packageManager)

        fun pin(section: String) {
            val accepted = if (shortcut != null) {
                val serial = launcher.apps.userSerial(user)
                request.accept().also { ok ->
                    if (ok) launcher.layout.update {
                        it.addCard(section, Card.Shortcut(newId(), shortcut.`package`, shortcut.id, serial, name))
                    }
                }
            } else {
                val widgets = launcher.widgets
                val id = widgets.host.allocateAppWidgetId()
                val extras = Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, id) }
                request.accept(extras).also { ok ->
                    if (ok) {
                        val card = widgets.defaultCard(widget!!)
                        launcher.bindings.put(mapOf(card.id to id))
                        launcher.layout.update { it.addCard(section, card) }
                    } else widgets.delete(id)
                }
            }
            val message = if (accepted) tr("$name hinzugefügt", "$name added") else tr("Das Anheften hat nicht geklappt", "Pinning failed")
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            finish()
        }

        val data = launcher.layout.data
        setContent {
            val dark = when (data.settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            HaTheme(dark, data.settings.primaryColor, data.settings.accentColor) {
                AlertDialog(
                    onDismissRequest = ::finish,
                    title = { Text(tr("„$name“ hinzufügen", "Add “$name”")) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            // Die Startseite zuerst.
                            (listOf(data.startPage) + (data.pages - data.startPage)).forEach { page ->
                                page.views.forEach { view ->
                                    view.sections.forEach { section ->
                                        Text(
                                            "${page.title} › ${view.title} › ${section.title}",
                                            Modifier.fillMaxWidth().clickable { pin(section.id) }.padding(vertical = 12.dp),
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(::finish) { Text(tr("Abbrechen", "Cancel")) } },
                )
            }
        }
    }
}
