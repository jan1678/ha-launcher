package de.halauncher

import android.app.Application
import java.io.File

class LauncherApplication : Application() {
    /** Anzahl sichtbarer Launcher-Instanzen. */
    var started = 0
    val apps by lazy { AppRepository(this) }
    val notifications by lazy { Notifications(this) }
    val widgets by lazy { Widgets(this) }
    val bindings by lazy { WidgetBindings(File(filesDir, "widgets.local")) }
    val layout by lazy {
        val store = LayoutStore(
            File(filesDir, "layout.yaml"), bindings,
            widgetProvider = { widgets.manager.getAppWidgetInfo(it)?.provider?.flattenToShortString() },
            appRef = apps::currentRef,
        )
        store.onEdit = { before, after ->
            // In der App entfernte Widgets beim System abmelden, Verknüpfungen anheften.
            (before.widgetCardIds - after.widgetCardIds).forEach { card ->
                bindings.ids[card]?.let(widgets::delete)
                bindings.remove(card)
            }
            apps.pinShortcuts(before, after)
            sync.onEdit()
            if (before.homeAssistant != after.homeAssistant) ha.restart()
        }
        store.onReplace = { before, after ->
            apps.pinShortcuts(before, after)
            if (before.homeAssistant != after.homeAssistant) ha.restart()
        }
        store
    }
    val ha: HaClient by lazy { HaClient(this, layout) }
    val sync: ConfigSync by lazy { ConfigSync(this, layout) }
}
