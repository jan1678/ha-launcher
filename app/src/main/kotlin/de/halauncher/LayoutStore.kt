package de.halauncher

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Hält das Layout und speichert jede Änderung sofort in layout.yaml. */
class LayoutStore(private val file: File) {
    /** Meldung, falls die vorhandene Datei nicht gelesen werden konnte. */
    var problem: String? = null
        private set

    val isNew = !file.exists()

    var data by mutableStateOf(load())
        private set

    /** Wird nach jeder Änderung mit altem und neuem Stand aufgerufen. */
    var onChange: (LayoutData, LayoutData) -> Unit = { _, _ -> }

    private fun load(): LayoutData {
        if (!file.exists()) return LayoutData.default()
        val text = file.readText()
        return try {
            val layout = LayoutFile.decode(text)
            if (text.startsWith("version: 1")) {
                file.copyTo(File(file.parentFile, "layout.v1.yaml"), overwrite = true)
                write(layout)
            }
            layout
        } catch (e: Exception) {
            Log.e("HaLauncher", "layout.yaml nicht lesbar", e)
            val copy = File(file.parentFile, "layout.defekt-${System.currentTimeMillis()}.yaml")
            file.copyTo(copy)
            problem = "Das Layout war nicht lesbar und wurde als ${copy.name} gesichert."
            LayoutData.default()
        }
    }

    fun update(change: (LayoutData) -> LayoutData) {
        val before = data
        val after = change(before)
        if (after == before) return
        data = after
        write(after)
        onChange(before, after)
    }

    private fun write(layout: LayoutData) {
        val temp = File(file.path + ".tmp")
        temp.writeText(LayoutFile.encode(layout))
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}
