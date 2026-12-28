package de.halauncher

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private fun File.writeAtomically(text: String) {
    val temp = File("$path.tmp")
    temp.writeText(text)
    Files.move(temp.toPath(), toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
}

/** Welche Android-Widget-Nummer zu welcher Widget-Karte gehört. Bleibt auf dem Gerät. */
class WidgetBindings(private val file: File) {
    var ids by mutableStateOf(load())
        private set

    private fun load(): Map<String, Int> = if (!file.exists()) emptyMap() else file.readLines().mapNotNull { line ->
        val number = line.substringAfterLast('=').toIntOrNull()
        if (number == null) null else line.substringBeforeLast('=') to number
    }.toMap()

    fun put(entries: Map<String, Int>) = save(ids + entries)

    fun remove(cardId: String) = save(ids - cardId)

    private fun save(new: Map<String, Int>) {
        ids = new
        file.writeAtomically(new.entries.joinToString("") { "${it.key}=${it.value}\n" })
    }
}

/**
 * Hält die Konfiguration. Der Text der Datei bleibt so erhalten, wie er geladen wurde (samt
 * Kommentaren); erst eine Änderung in der App schreibt ihn neu.
 */
class LayoutStore(
    private val file: File,
    private val bindings: WidgetBindings,
    private val widgetProvider: (Int) -> String?,
    private val appRef: (String) -> String,
) {
    /** Meldung, falls die vorhandene Datei nicht gelesen werden konnte. */
    var problem: String? = null
        private set

    val isNew = !file.exists()

    var text = ""
        private set

    var data by mutableStateOf(load())
        private set

    /** Nach Änderungen in der App, mit altem und neuem Stand. */
    var onEdit: (LayoutData, LayoutData) -> Unit = { _, _ -> }

    /** Nach dem Übernehmen einer Datei von außen. */
    var onReplace: (LayoutData, LayoutData) -> Unit = { _, _ -> }

    private fun load(): LayoutData {
        if (!file.exists()) {
            val layout = LayoutData.default()
            text = LayoutFile.encode(layout)
            return layout
        }
        val stored = file.readText()
        return try {
            val decoded = LayoutFile.decode(stored, widgetProvider, appRef)
            if (decoded.version == 2) {
                file.copyTo(File(file.parentFile, "layout.v2.yaml"), overwrite = true)
                bindings.put(decoded.widgetIds)
                text = LayoutFile.encode(decoded.layout)
                file.writeAtomically(text)
            } else {
                text = stored
            }
            decoded.layout
        } catch (e: Exception) {
            Log.e("HaLauncher", "layout.yaml nicht lesbar", e)
            val copy = File(file.parentFile, "layout.defekt-${System.currentTimeMillis()}.yaml")
            file.copyTo(copy)
            problem = tr("Die Konfiguration war nicht lesbar und wurde als ${copy.name} gesichert.", "The configuration could not be read and was saved as ${copy.name}.")
            LayoutData.default().also { text = LayoutFile.encode(it) }
        }
    }

    /** Änderung aus der App. */
    fun update(change: (LayoutData) -> LayoutData) {
        val before = data
        val after = change(before)
        if (after == before) return
        text = LayoutFile.encode(after)
        file.writeAtomically(text)
        data = after
        onEdit(before, after)
    }

    /**
     * Übernimmt eine Datei von außen (Drive oder Editor). Wirft [ConfigError], dann bleibt alles
     * wie es war. Widget-Zuordnungen bleiben erhalten, damit ein Zurücknehmen möglich ist.
     */
    fun replace(newText: String) {
        val decoded = LayoutFile.decode(newText, widgetProvider, appRef)
        if (file.exists()) file.copyTo(File(file.parentFile, "layout.vorher.yaml"), overwrite = true)
        bindings.put(decoded.widgetIds)
        text = if (decoded.version == 3) newText else LayoutFile.encode(decoded.layout)
        file.writeAtomically(text)
        val before = data
        data = decoded.layout
        onReplace(before, data)
    }
}
