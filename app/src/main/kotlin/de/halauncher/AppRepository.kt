package de.halauncher

import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Process
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.os.Build
import android.content.IntentFilter
import android.content.IntentSender
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.LauncherUserInfo
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppEntry(
    val key: String,
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    val icon: ImageBitmap,
    val isSystem: Boolean,
    /** Schreibweisen in der Konfiguration, die bevorzugte zuerst. */
    val refs: List<String>,
) {
    val ref get() = refs.first()
}

/** Installierte Apps aller sichtbaren Profile, bleibt bei Installationen aktuell. */
class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var loading: Job? = null

    var apps by mutableStateOf(emptyList<AppEntry>())
        private set
    var loaded by mutableStateOf(false)
        private set

    /**
     * Der private Bereich, falls es ihn gibt und sein Zugang gezeigt werden soll. Seine Apps stehen
     * bewusst nicht in [apps]: So landen sie weder in der Suche noch in der Konfiguration.
     */
    class PrivateSpace(val user: UserHandle, val locked: Boolean, val apps: List<AppEntry>)

    var privateSpace by mutableStateOf<PrivateSpace?>(null)
        private set

    init {
        launcherApps.registerCallback(
            object : LauncherApps.Callback() {
                override fun onPackageAdded(packageName: String, user: UserHandle) = reload()
                override fun onPackageRemoved(packageName: String, user: UserHandle) = reload()
                override fun onPackageChanged(packageName: String, user: UserHandle) = reload()
                override fun onPackagesAvailable(names: Array<String>, user: UserHandle, replacing: Boolean) = reload()
                override fun onPackagesUnavailable(names: Array<String>, user: UserHandle, replacing: Boolean) = reload()
            },
            Handler(Looper.getMainLooper()),
        )
        val profileChanges = IntentFilter().apply {
            addAction(Intent.ACTION_PROFILE_ADDED)
            addAction(Intent.ACTION_PROFILE_REMOVED)
            addAction(Intent.ACTION_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_PROFILE_ACCESSIBLE)
            addAction(Intent.ACTION_PROFILE_INACCESSIBLE)
        }
        context.registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = reload()
            },
            profileChanges,
            Context.RECEIVER_NOT_EXPORTED,
        )
        reload()
    }

    fun isPrivate(user: UserHandle): Boolean = runCatching {
        launcherApps.getLauncherUserInfo(user)?.userType == UserManager.USER_TYPE_PROFILE_PRIVATE
    }.getOrDefault(false)

    /** Sperrt oder entsperrt den privaten Bereich; beim Entsperren fragt Android selbst nach. */
    fun setPrivateLocked(space: PrivateSpace, locked: Boolean) = safely {
        userManager.requestQuietModeEnabled(locked, space.user)
    }

    fun privateSpaceSettings(): IntentSender? =
        if (Build.VERSION.SDK_INT >= 36) runCatching { launcherApps.privateSpaceSettingsIntent }.getOrNull() else null

    fun openPrivateSpaceSettings(intent: IntentSender) = safely { context.startIntentSender(intent, null, 0, 0, 0) }

    private fun activities(user: UserHandle): List<AppEntry> {
        val serial = userManager.getSerialNumberForUser(user)
        val activities = launcherApps.getActivityList(null, user)
            .filter { it.componentName.packageName != context.packageName }
        val perPackage = activities.groupingBy { it.componentName.packageName }.eachCount()
        return activities.map { entry(it, serial, perPackage[it.componentName.packageName] == 1) }
    }

    private fun List<AppEntry>.byLabel() = sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })

    /** Kürzt eine ältere Angabe „paket/.Activity“ auf den Paketnamen, wenn er eindeutig ist. */
    fun currentRef(ref: String): String {
        val component = ComponentName.unflattenFromString(ref.substringBefore('#')) ?: return ref
        val serial = ref.substringAfter('#', "")
        val users = context.getSystemService(UserManager::class.java)
        val user = if (serial.isEmpty()) Process.myUserHandle() else {
            serial.toLongOrNull()?.let(users::getUserForSerialNumber) ?: return ref
        }
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        if (launcherApps.getActivityList(component.packageName, user).size != 1) return ref
        return component.packageName + if (serial.isEmpty()) "" else "#$serial"
    }

    /** Findet die App zu jeder Schreibweise, die in der Konfiguration stehen kann. */
    fun index(list: List<AppEntry>): Map<String, AppEntry> =
        HashMap<String, AppEntry>().apply { list.forEach { app -> app.refs.forEach { putIfAbsent(it, app) } } }

    fun reload() {
        loading?.cancel()
        loading = scope.launch {
            val (result, space) = withContext(Dispatchers.Default) {
                val (hidden, normal) = launcherApps.profiles.partition(::isPrivate)
                val space = hidden.firstOrNull()?.let { user ->
                    ensureActive()
                    val locked = userManager.isQuietModeEnabled(user)
                    // Man kann Android anweisen, den Zugang zum gesperrten Bereich zu verstecken.
                    val secret = Build.VERSION.SDK_INT >= 36 && locked && runCatching {
                        launcherApps.getLauncherUserInfo(user)?.userConfig
                            ?.getBoolean(LauncherUserInfo.PRIVATE_SPACE_ENTRYPOINT_HIDDEN) == true
                    }.getOrDefault(false)
                    if (secret) null else PrivateSpace(user, locked, if (locked) emptyList() else activities(user).byLabel())
                }
                normal.flatMap { ensureActive(); activities(it) }.byLabel() to space
            }
            apps = result
            privateSpace = space
            loaded = true
        }
    }

    private fun entry(info: LauncherActivityInfo, userSerial: Long, onlyActivity: Boolean): AppEntry {
        return AppEntry(
            key = "${info.componentName.flattenToShortString()}#$userSerial",
            label = info.label.toString(),
            component = info.componentName,
            user = info.user,
            icon = toBitmap(info.getBadgedIcon(0), framed = info.getIcon(0) !is AdaptiveIconDrawable),
            isSystem = info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0,
            refs = appRefs(
                info.componentName.packageName, info.componentName.flattenToShortString(), userSerial, onlyActivity,
            ),
        )
    }

    /** [framed]: alte, nicht anpassbare Icons bekommen einen weißen Kreis, damit alle gleich rund sind. */
    private fun toBitmap(drawable: Drawable, framed: Boolean = drawable !is AdaptiveIconDrawable): ImageBitmap {
        val size = (56 * context.resources.displayMetrics.density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        var inset = 0
        if (framed) {
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            // Bei 70 % liegen auch die Ecken eines quadratischen Icons noch im Kreis.
            inset = (size * 0.15f).toInt()
        }
        drawable.apply { setBounds(inset, inset, size - inset, size - inset) }.draw(canvas)
        return bitmap.asImageBitmap()
    }

    fun launch(app: AppEntry) = safely { launcherApps.startMainActivity(app.component, app.user, null, null) }

    class ShortcutEntry(val info: ShortcutInfo, val label: String, val icon: ImageBitmap?)

    /** Verknüpfungen gibt es nur, wenn der Launcher der Startbildschirm ist. */
    fun shortcuts(app: AppEntry): List<ShortcutEntry> = runCatching {
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(app.component.packageName)
            .setActivity(app.component)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
        launcherApps.getShortcuts(query, app.user).orEmpty().filter { it.isEnabled }.sortedBy { it.rank }.map(::shortcutEntry)
    }.getOrDefault(emptyList())

    /** Eine auf einer Ansicht abgelegte Verknüpfung. */
    fun shortcut(card: Card.Shortcut): ShortcutEntry? = runCatching {
        val query = LauncherApps.ShortcutQuery()
            .setPackage(card.packageName)
            .setShortcutIds(listOf(card.shortcutId))
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
            )
        val user = userManager.getUserForSerialNumber(card.user) ?: return null
        launcherApps.getShortcuts(query, user)?.firstOrNull()?.let(::shortcutEntry)
    }.getOrNull()

    private fun shortcutEntry(info: ShortcutInfo) = ShortcutEntry(
        info,
        (info.shortLabel ?: info.longLabel ?: info.id).toString(),
        launcherApps.getShortcutIconDrawable(info, context.resources.displayMetrics.densityDpi)?.let { toBitmap(it) },
    )

    fun userSerial(user: UserHandle) = userManager.getSerialNumberForUser(user)

    fun launchShortcut(info: ShortcutInfo) = safely { launcherApps.startShortcut(info, null, null) }

    fun openLink(url: String) = safely {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun launchShortcut(card: Card.Shortcut) = safely {
        val user = requireNotNull(userManager.getUserForSerialNumber(card.user))
        launcherApps.startShortcut(card.packageName, card.shortcutId, null, null, user)
    }

    /** Angeheftete Verknüpfungen bleiben erhalten, auch wenn die App sie nicht mehr anbietet. */
    fun pinShortcuts(before: LayoutData, after: LayoutData) {
        fun grouped(layout: LayoutData) = layout.cards.filterIsInstance<Card.Shortcut>()
            .groupBy({ it.packageName to it.user }, { it.shortcutId })
        val old = grouped(before)
        val new = grouped(after)
        (old.keys + new.keys).filter { old[it] != new[it] }.forEach { key ->
            runCatching {
                val user = userManager.getUserForSerialNumber(key.second) ?: return@forEach
                launcherApps.pinShortcuts(key.first, new[key].orEmpty().distinct(), user)
            }.onFailure { Log.w("HaLauncher", "Anheften fehlgeschlagen", it) }
        }
    }

    fun showInfo(app: AppEntry) = safely { launcherApps.startAppDetailsActivity(app.component, app.user, null, null) }

    /** Android zeigt selbst den Bestätigungsdialog. */
    fun uninstall(app: AppEntry) = safely {
        context.startActivity(
            Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.component.packageName, null))
                .putExtra(Intent.EXTRA_USER, app.user)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun openStore() = safely {
        context.startActivity(
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MARKET)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun openAndroidSettings(action: String = Settings.ACTION_SETTINGS) = safely {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Vorschlag für die erste Startseite: die Standard-Apps des Geräts. */
    fun defaultFavorites(): List<String> {
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
        )
        return intents.mapNotNull { intent ->
            val packageName = context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
            apps.firstOrNull { it.component.packageName == packageName }?.ref
        }.distinct()
    }

    private fun safely(action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            Log.w("HaLauncher", "Aktion fehlgeschlagen", e)
            Toast.makeText(context, tr("Das ließ sich nicht öffnen", "That could not be opened"), Toast.LENGTH_SHORT).show()
        }
    }
}
