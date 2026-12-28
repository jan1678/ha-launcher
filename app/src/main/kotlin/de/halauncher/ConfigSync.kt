package de.halauncher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.DateUtils
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Gleicht die Konfiguration mit einer Datei ab, die über die Android-Dateiauswahl gewählt wurde,
 * etwa in Google Drive.
 */
class ConfigSync(private val context: Context, private val store: LayoutStore) {
    private val preferences = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private val lock = Mutex()
    private var delayed: Job? = null
    private var lastCheck = 0L

    var fileName by mutableStateOf(preferences.getString(KEY_NAME, null))
        private set
    var status by mutableStateOf("")
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** Beide Seiten wurden geändert; der Nutzer muss entscheiden. */
    var conflict by mutableStateOf(false)
        private set

    private val uri: Uri? get() = preferences.getString(KEY_URI, null)?.let(Uri::parse)

    init {
        showLastSync()
    }

    fun link(uri: Uri) {
        val read = Intent.FLAG_GRANT_READ_URI_PERMISSION
        val write = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(uri, read or write)
        } catch (e: SecurityException) {
            Log.w("HaLauncher", "Kein dauerhafter Zugriff", e)
            error = tr("Für diese Datei lässt sich kein dauerhafter Zugriff speichern.", "Lasting access to this file cannot be saved.")
            return
        }
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull() ?: tr("Konfigurationsdatei", "Configuration file")
        preferences.edit().clear().putString(KEY_URI, uri.toString()).putString(KEY_NAME, name).apply()
        fileName = name
        sync()
    }

    fun unlink() {
        delayed?.cancel()
        uri?.let {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
        preferences.edit().clear().apply()
        fileName = null
        conflict = false
        error = null
        status = ""
    }

    /** Beim Zurückkehren zum Launcher, mit Mindestabstand. */
    fun onResume() {
        if (System.currentTimeMillis() - lastCheck > 30_000) sync()
    }

    /** Kurz nach einer Änderung in der App, damit nicht jeder Schritt einzeln hochgeladen wird. */
    fun onEdit() {
        if (fileName == null || !store.data.settings.autoSync) return
        delayed?.cancel()
        delayed = scope.launch {
            delay(4_000)
            sync()
        }
    }

    fun sync() = run { decideAndApply() }

    /** Konflikt auflösen oder bewusst eine Richtung erzwingen. */
    fun takeRemote() = run { pull(read()) }

    fun takeLocal() = run { push() }

    private fun run(block: suspend () -> Unit) {
        if (uri == null) return
        lastCheck = System.currentTimeMillis()
        scope.launch {
            lock.withLock {
                status = tr("Abgleich läuft …", "Syncing …")
                try {
                    block()
                } catch (e: ConfigError) {
                    error = tr("Datei in Drive nicht übernommen. ${e.message}", "File in Drive not applied. ${e.message}")
                } catch (e: Exception) {
                    Log.w("HaLauncher", "Abgleich fehlgeschlagen", e)
                    error = tr("Die Datei ist gerade nicht erreichbar.", "The file cannot be reached right now.")
                }
                showLastSync()
            }
        }
    }

    private suspend fun decideAndApply() {
        val remote = read()
        val local = store.text
        val action = decideSync(preferences.getString(KEY_BASE, null), preferences.getString(KEY_PREVIOUS, null), local, remote)
        when (action) {
            SyncAction.NONE -> {
                if (remote == local) remember(local)
                conflict = false
                error = null
            }
            SyncAction.PULL -> pull(remote)
            SyncAction.PUSH -> push()
            SyncAction.CONFLICT -> conflict = true
        }
    }

    private fun pull(remote: String) {
        store.replace(remote)
        remember(remote)
        conflict = false
        error = null
    }

    private suspend fun push() {
        val target = requireNotNull(uri)
        val content = store.text
        withContext(Dispatchers.IO) {
            requireNotNull(context.contentResolver.openOutputStream(target, "wt")).use { it.write(content.toByteArray()) }
        }
        remember(content)
        conflict = false
        error = null
    }

    private suspend fun read(): String {
        val source = requireNotNull(uri)
        return withContext(Dispatchers.IO) {
            // Bittet den Anbieter, seinen Zwischenspeicher zu erneuern.
            runCatching { context.contentResolver.refresh(source, null, null) }
            requireNotNull(context.contentResolver.openInputStream(source)).use { input ->
                val bytes = input.readNBytes(MAX_BYTES + 1)
                if (bytes.size > MAX_BYTES) throw ConfigError(null, tr("Die Datei ist zu groß.", "The file is too large."))
                String(bytes)
            }
        }
    }

    private fun remember(content: String) {
        val hash = hashOf(content)
        val old = preferences.getString(KEY_BASE, null)
        val edit = preferences.edit().putString(KEY_BASE, hash).putLong(KEY_TIME, System.currentTimeMillis())
        if (old != null && old != hash) edit.putString(KEY_PREVIOUS, old)
        edit.apply()
    }

    private fun showLastSync() {
        val time = preferences.getLong(KEY_TIME, 0)
        status = if (time == 0L) tr("Noch nicht abgeglichen", "Not synced yet") else tr("Zuletzt abgeglichen: ", "Last synced: ") + DateUtils.getRelativeTimeSpanString(
            time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
        )
    }

    private companion object {
        const val KEY_URI = "uri"
        const val KEY_NAME = "name"
        const val KEY_BASE = "base"
        const val KEY_PREVIOUS = "previous"
        const val KEY_TIME = "time"
        const val MAX_BYTES = 1_000_000
    }
}
