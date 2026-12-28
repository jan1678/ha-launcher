package de.halauncher

import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Stand der Benachrichtigungen für die Oberfläche. Nichts davon wird gespeichert. */
class Notifications(private val context: Context) {
    private val component = ComponentName(context, NotificationService::class.java)

    var notes by mutableStateOf(emptyList<Note>())
        private set
    var badges by mutableStateOf(emptyMap<String, Int>())
        private set
    var accessGranted by mutableStateOf(false)
        private set

    var service: NotificationService? = null

    fun publish(all: List<Note>) {
        notes = withoutRedundantSummaries(all).sortedByDescending { it.time }
        badges = badgeCounts(notes)
    }

    fun checkAccess() {
        accessGranted = context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(component)
        if (!accessGranted) publish(emptyList())
        else if (service == null) NotificationListenerService.requestRebind(component)
    }

    /** Die Freigabe erteilt nur der Nutzer selbst, in den Android-Einstellungen. */
    fun openAccessSettings() {
        context.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun open(note: Note) {
        val intent = note.open ?: return
        if (send(intent) && note.autoCancel) dismiss(note)
    }

    fun act(action: NoteAction) {
        send(action.intent)
    }

    fun reply(action: NoteAction, text: String) {
        val results = Bundle()
        action.inputs.forEach { results.putCharSequence(it.resultKey, text) }
        val fill = Intent()
        RemoteInput.addResultsToIntent(action.inputs.toTypedArray(), fill, results)
        send(action.intent, fill)
    }

    fun dismiss(note: Note) {
        if (note.clearable) service?.cancelNotification(note.key)
    }

    fun dismissAll() {
        val keys = notes.filter { it.clearable }.map { it.key }
        if (keys.isNotEmpty()) service?.cancelNotifications(keys.toTypedArray())
    }

    fun snooze(note: Note) {
        service?.snoozeNotification(note.key, 60 * 60 * 1000L)
    }

    private fun send(intent: PendingIntent, fill: Intent? = null): Boolean = try {
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 36) ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
        else ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
        val options = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(mode).toBundle()
        intent.send(context, 0, fill, null, null, null, options)
        true
    } catch (e: PendingIntent.CanceledException) {
        Log.w("HaLauncher", "Benachrichtigung nicht mehr gültig", e)
        Toast.makeText(context, tr("Die Benachrichtigung ist nicht mehr gültig", "The notification is no longer valid"), Toast.LENGTH_SHORT).show()
        false
    }
}

class NotificationService : NotificationListenerService() {
    private val target get() = (application as LauncherApplication).notifications

    override fun onListenerConnected() {
        target.service = this
        refresh()
    }

    override fun onListenerDisconnected() {
        target.service = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification) = refresh()
    override fun onNotificationRankingUpdate(rankingMap: RankingMap) = refresh()

    private fun refresh() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val ranking = currentRanking
        val users = getSystemService(UserManager::class.java)
        val apps = (application as LauncherApplication).apps
        target.publish(
            // Meldungen aus dem privaten Bereich bleiben in der Systemleiste.
            active.filter { it.packageName != packageName && !apps.isPrivate(it.user) }.mapNotNull { sbn ->
                val rank = Ranking().also { ranking.getRanking(sbn.key, it) }
                toNote(sbn, users.getSerialNumberForUser(sbn.user), rank.canShowBadge())
            },
        )
    }

    private fun toNote(sbn: StatusBarNotification, user: Long, showsBadge: Boolean): Note? {
        val notification = sbn.notification
        val extras = notification.extras
        val title = (extras.getCharSequence(Notification.EXTRA_TITLE_BIG) ?: extras.getCharSequence(Notification.EXTRA_TITLE))
            ?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        val isSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
        if (title.isEmpty() && text.isEmpty()) return null
        return Note(
            key = sbn.key,
            packageName = sbn.packageName,
            user = user,
            group = sbn.groupKey,
            isSummary = isSummary,
            title = title,
            text = text,
            time = notification.`when`.takeIf { it > 0 } ?: sbn.postTime,
            clearable = sbn.isClearable,
            ongoing = sbn.isOngoing,
            countsForBadge = showsBadge,
            autoCancel = notification.flags and Notification.FLAG_AUTO_CANCEL != 0,
            open = notification.contentIntent,
            actions = notification.actions.orEmpty().mapNotNull { action ->
                val intent = action.actionIntent ?: return@mapNotNull null
                val inputs = action.remoteInputs.orEmpty().filter { it.allowFreeFormInput }
                NoteAction(action.title?.toString().orEmpty(), intent, inputs)
            },
        )
    }
}
