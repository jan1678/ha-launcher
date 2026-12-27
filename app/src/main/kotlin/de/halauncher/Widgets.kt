package de.halauncher

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.UserManager
import android.util.SizeF
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import kotlin.math.ceil

/** Verwaltet die eingebetteten Android-Widgets. */
class Widgets(private val context: Context) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(context)

    val host: AppWidgetHost = object : AppWidgetHost(context, HOST_ID) {
        override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
            ScrollableWidgetView(context)
    }

    class Provider(val info: AppWidgetProviderInfo, val appName: String, val label: String)

    /** Alle Widgets aller Profile, nach App sortiert. */
    fun providers(): List<Provider> {
        val packages = context.packageManager
        return context.getSystemService(UserManager::class.java).userProfiles
            .flatMap { manager.getInstalledProvidersForProfile(it) }
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }
            .map { info ->
                val app = runCatching {
                    packages.getApplicationLabel(packages.getApplicationInfo(info.provider.packageName, 0)).toString()
                }.getOrDefault(info.provider.packageName)
                Provider(info, app, info.loadLabel(packages))
            }
            .sortedWith(compareBy({ it.appName.lowercase() }, { it.label.lowercase() }))
    }

    /** Der installierte Widget-Typ zu einer Angabe aus der Konfiguration. */
    fun provider(card: Card.Widget): AppWidgetProviderInfo? {
        val users = context.getSystemService(UserManager::class.java)
        val user = users.getUserForSerialNumber(card.user) ?: return null
        val component = ComponentName.unflattenFromString(card.provider) ?: return null
        return manager.getInstalledProvidersForProfile(user).firstOrNull { it.provider == component }
    }

    fun userSerial(info: AppWidgetProviderInfo): Long =
        context.getSystemService(UserManager::class.java).getSerialNumberForUser(info.profile)

    /** Die Android-Widget-Nummer der Karte, falls sie auf diesem Gerät eingerichtet ist. */
    fun boundInfo(card: Card.Widget, widgetId: Int?): AppWidgetProviderInfo? {
        val info = widgetId?.let(manager::getAppWidgetInfo) ?: return null
        return info.takeIf { it.provider == ComponentName.unflattenFromString(card.provider) }
    }

    /** Startgröße im Raster, abgeleitet aus der Mindestgröße des Widgets. */
    fun defaultCard(info: AppWidgetProviderInfo): Card.Widget {
        val density = context.resources.displayMetrics.density
        val fromMinimum = ceil((info.minHeight / density + 8) / 64).toInt()
        val rows = maxOf(fromMinimum, info.targetCellHeight * 2).coerceIn(MIN_ROWS, MAX_ROWS)
        val narrow = if (info.targetCellWidth > 0) info.targetCellWidth <= 2 else info.minWidth / density <= 180
        return Card.Widget(
            newId(), info.provider.flattenToShortString(), if (narrow) 6 else 12, rows, userSerial(info),
        )
    }

    fun delete(id: Int) = host.deleteAppWidgetId(id)

    fun resize(view: AppWidgetHostView, widthDp: Float, heightDp: Float) {
        view.updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
    }

    companion object {
        private const val HOST_ID = 1024
        const val MIN_ROWS = 1
        const val MAX_ROWS = 9
    }
}

/** Überlässt Wischgesten dem Widget, wenn es selbst eine scrollbare Liste enthält. */
@SuppressLint("ViewConstructor")
private class ScrollableWidgetView(context: Context) : AppWidgetHostView(context) {
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && scrollable(this)) {
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        return super.onInterceptTouchEvent(event)
    }

    private fun scrollable(view: View): Boolean =
        view.canScrollVertically(1) || view.canScrollVertically(-1) ||
            (view is ViewGroup && (0 until view.childCount).any { scrollable(view.getChildAt(it)) })
}
