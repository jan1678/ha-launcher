package de.halauncher

import android.app.PendingIntent
import android.app.RemoteInput

class NoteAction(val title: String, val intent: PendingIntent, val inputs: List<RemoteInput> = emptyList())

/** Eine Benachrichtigung, auf das Nötige reduziert. */
data class Note(
    val key: String,
    val packageName: String,
    val user: Long,
    val group: String,
    val isSummary: Boolean,
    val title: String,
    val text: String,
    val time: Long,
    val clearable: Boolean,
    val ongoing: Boolean,
    val countsForBadge: Boolean,
    val autoCancel: Boolean = false,
    val open: PendingIntent? = null,
    val actions: List<NoteAction> = emptyList(),
) {
    /** Passt zum Schlüssel einer App: Paket und Profil. */
    val owner get() = "$packageName#$user"
}

fun AppEntry.owner() = "${component.packageName}#${key.substringAfterLast('#')}"

/** Gruppenzusammenfassungen entfallen, solange die einzelnen Einträge vorhanden sind. */
fun withoutRedundantSummaries(notes: List<Note>): List<Note> {
    val groupsWithChildren = notes.filterNot { it.isSummary }.map { it.group }.toSet()
    return notes.filterNot { it.isSummary && it.group in groupsWithChildren }
}

/** Zähler je App; dauerhafte Meldungen wie Musikwiedergabe zählen nicht. */
fun badgeCounts(notes: List<Note>): Map<String, Int> =
    notes.filter { it.countsForBadge && !it.ongoing }.groupingBy { it.owner }.eachCount()
