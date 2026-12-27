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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Hell"), DARK("Dunkel") }

class MainActivity : ComponentActivity() {
    private var homePresses by mutableIntStateOf(0)
    private var isDefaultHome by mutableStateOf(false)
    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { updateRole() }

    // Ein Widget, das gerade gebunden oder eingerichtet wird.
    private var pendingWidget = AppWidgetManager.INVALID_APPWIDGET_ID
    private var pendingSection = ""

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
        }
        val app = application as LauncherApplication
        val preferences = getSharedPreferences("settings", MODE_PRIVATE)
        updateRole()
        setContent {
            var mode by remember {
                mutableStateOf(ThemeMode.entries.firstOrNull { it.name == preferences.getString("theme", null) } ?: ThemeMode.SYSTEM)
            }
            val dark = when (mode) {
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
            HaTheme(dark) {
                LauncherApp(
                    repository = app.apps,
                    layout = app.layout,
                    widgets = app.widgets,
                    notifications = app.notifications,
                    onAddWidget = ::addWidget,
                    mode = mode,
                    onModeChange = { mode = it; preferences.edit().putString("theme", it.name).apply() },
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
    }

    override fun onStart() {
        super.onStart()
        widgets.host.startListening()
    }

    override fun onStop() {
        widgets.host.stopListening()
        super.onStop()
    }

    private fun addWidget(sectionId: String, info: AppWidgetProviderInfo) {
        pendingSection = sectionId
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
            Toast.makeText(this, "Das Widget lässt sich nicht einrichten", Toast.LENGTH_SHORT).show()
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
        val layout = (application as LauncherApplication).layout
        val card = widgets.defaultCard(pendingWidget, info)
        layout.update { it.addCard(pendingSection, card) }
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
        (application as LauncherApplication).notifications.checkAccess()
    }

    private fun updateRole() {
        isDefaultHome = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
    }

    private fun requestHomeRole() {
        roleRequest.launch(getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME))
    }

    private companion object {
        const val REQUEST_CONFIGURE = 1
        const val KEY_WIDGET = "pendingWidget"
        const val KEY_SECTION = "pendingSection"
    }
}
