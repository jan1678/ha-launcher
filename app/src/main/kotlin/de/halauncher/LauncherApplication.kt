package de.halauncher

import android.app.Application
import java.io.File

class LauncherApplication : Application() {
    val apps by lazy { AppRepository(this) }
    val notifications by lazy { Notifications(this) }
    val widgets by lazy { Widgets(this) }
    val layout by lazy {
        LayoutStore(File(filesDir, "layout.yaml")).also { store ->
            store.onChange = { before, after ->
                // Entfernte Widgets beim System abmelden, Verknüpfungen anheften.
                (before.widgetIds - after.widgetIds).forEach(widgets::delete)
                apps.pinShortcuts(before, after)
            }
        }
    }
}
