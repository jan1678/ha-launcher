package de.halauncher

import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue


class MainActivity : ComponentActivity() {
    private var homePresses by mutableIntStateOf(0)
    private var isDefaultHome by mutableStateOf(false)
    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { updateRole() }

    // Ein Widget, das gerade gebunden oder eingerichtet wird.
    private var pendingWidget = AppWidgetManager.INVALID_APPWIDGET_ID
    // Leer, wenn eine vorhandene Karte aus der Konfiguration eingerichtet wird.
    private var pendingSection = ""
    private var pendingCard = ""

    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { launcher.sync.link(it) }
    }
    private val createFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/yaml")) { uri ->
        uri?.let { launcher.sync.link(it) }
    }
    private val launcher get() = application as LauncherApplication

    // Ab Android 17 braucht der Zugriff aufs Heimnetz eine eigene Erlaubnis.
    private var afterLocalNetwork: (() -> Unit)? = null
    private val localNetwork = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        afterLocalNetwork?.invoke()
        afterLocalNetwork = null
    }

    private val bindRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val info = widgets.manager.getAppWidgetInfo(pendingWidget)
        if (it.resultCode == RESULT_OK && info != null) configureOrPlace(info) else discardWidget()
    }

    private val widgets get() = (application as LauncherApplication).widgets

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            pendingWidget = it.getInt(KEY_WIDGET, AppWidgetManager.INVALID_APPWIDGET_ID)
            pendingSection = it.getString(KEY_SECTION, "")
            pendingCard = it.getString(KEY_CARD, "")
        }
        val app = application as LauncherApplication
        // Die Darstellung stand früher außerhalb der Konfiguration.
        val preferences = getSharedPreferences("settings", MODE_PRIVATE)
        preferences.getString("theme", null)?.let { stored ->
            ThemeMode.entries.firstOrNull { it.name == stored }?.let { mode ->
                app.layout.update { it.copy(settings = it.settings.copy(theme = mode)) }
            }
            preferences.edit().clear().apply()
        }
        updateRole()
        setContent {
            val settings = app.layout.data.settings
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            // Beim ersten Start die Startseite mit den Standard-Apps füllen.
            LaunchedEffect(app.apps.loaded) {
                if (app.apps.loaded && app.layout.isNew && app.layout.data.cards.isEmpty()) {
                    app.layout.update { LayoutData.default(app.apps.defaultFavorites()) }
                }
            }
            HaTheme(dark, settings.primaryColor, settings.accentColor) {
                LauncherApp(
                    repository = app.apps,
                    layout = app.layout,
                    widgets = app.widgets,
                    notifications = app.notifications,
                    widgetIds = app.bindings.ids,
                    sync = app.sync,
                    server = app.ha,
                    onLocalNetwork = { then ->
                        afterLocalNetwork = then
                        localNetwork.launch("android.permission.ACCESS_LOCAL_NETWORK")
                    },
                    onAddWidget = ::addWidget,
                    onSetupWidget = ::setupWidget,
                    onOpenFile = { openFile.launch(arrayOf("*/*")) },
                    onCreateFile = { createFile.launch("ha-launcher.yaml") },
                    homePresses = homePresses,
                    isDefaultHome = isDefaultHome,
                    onRequestHome = ::requestHomeRole,
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_WIDGET, pendingWidget)
        outState.putString(KEY_SECTION, pendingSection)
        outState.putString(KEY_CARD, pendingCard)
    }

    override fun onStart() {
        super.onStart()
        launcher.started++
        widgets.host.startListening()
        launcher.ha.start()
    }

    override fun onStop() {
        // Als Startbildschirm und als gewöhnliche App kann es zwei Instanzen geben. Verbindung und
        // Widgets gehören beiden und enden erst, wenn keine mehr sichtbar ist.
        if (--launcher.started == 0) {
            launcher.ha.stop()
            widgets.host.stopListening()
        }
        super.onStop()
    }

    private fun addWidget(sectionId: String, info: AppWidgetProviderInfo) {
        pendingSection = sectionId
        pendingCard = ""
        bind(info)
    }

    private fun setupWidget(card: Card.Widget) {
        val info = widgets.provider(card) ?: return
        pendingSection = ""
        pendingCard = card.id
        bind(info)
    }

    private fun bind(info: AppWidgetProviderInfo) {
        pendingWidget = widgets.host.allocateAppWidgetId()
        if (widgets.manager.bindAppWidgetIdIfAllowed(pendingWidget, info.profile, info.provider, null)) {
            configureOrPlace(info)
        } else {
            // Android fragt einmal, ob der Launcher Widgets erstellen darf.
            bindRequest.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidget)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile),
            )
        }
    }

    private fun configureOrPlace(info: AppWidgetProviderInfo) {
        val optional = AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL or
            AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE
        if (info.configure == null || info.widgetFeatures and optional == optional) {
            placeWidget()
            return
        }
        try {
            widgets.host.startAppWidgetConfigureActivityForResult(this, pendingWidget, 0, REQUEST_CONFIGURE, null)
        } catch (e: Exception) {
            Toast.makeText(this, tr("Das Widget lässt sich nicht einrichten", "The widget cannot be set up"), Toast.LENGTH_SHORT).show()
            discardWidget()
        }
    }

    // Der Widget-Host kennt nur diesen älteren Rückgabeweg.
    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CONFIGURE) {
            if (resultCode == RESULT_OK) placeWidget() else discardWidget()
        }
    }

    private fun placeWidget() {
        val info = widgets.manager.getAppWidgetInfo(pendingWidget) ?: return discardWidget()
        if (pendingSection.isEmpty()) {
            launcher.bindings.ids[pendingCard]?.let(widgets::delete)
            launcher.bindings.put(mapOf(pendingCard to pendingWidget))
        } else {
            val card = widgets.defaultCard(info)
            launcher.bindings.put(mapOf(card.id to pendingWidget))
            launcher.layout.update { it.addCard(pendingSection, card) }
        }
        pendingWidget = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    private fun discardWidget() {
        if (pendingWidget != AppWidgetManager.INVALID_APPWIDGET_ID) widgets.delete(pendingWidget)
        pendingWidget = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses++
    }

    override fun onResume() {
        super.onResume()
        updateRole()
        launcher.notifications.checkAccess()
        launcher.sync.onResume()
    }

    private fun updateRole() {
        val held = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        // Erst als Startbildschirm darf die App den privaten Bereich und Verknüpfungen sehen.
        if (held != isDefaultHome) launcher.apps.reload()
        isDefaultHome = held
    }

    private fun requestHomeRole() {
        roleRequest.launch(getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME))
    }

    private companion object {
        const val REQUEST_CONFIGURE = 1
        const val KEY_WIDGET = "pendingWidget"
        const val KEY_SECTION = "pendingSection"
        const val KEY_CARD = "pendingCard"
    }
}
