package io.github.highoncodes.pocketnotch.media

import android.app.Notification
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.highoncodes.pocketnotch.CallInfo
import io.github.highoncodes.pocketnotch.NotchHub
import io.github.highoncodes.pocketnotch.NotifEvent
import io.github.highoncodes.pocketnotch.Settings
import io.github.highoncodes.pocketnotch.engine.ArtColor

/**
 * Notification access gives us three things: other apps' media sessions (see MediaMonitor),
 * new notifications for the eyes to glance at, and the dialer's ongoing-call notification for
 * the call wing. Nothing is stored or sent anywhere; only the app icon, app name and title of
 * a new notification are used, for a few seconds, to draw the glance.
 */
class NotchListenerService : NotificationListenerService() {
    private val seen = HashSet<String>()

    override fun onListenerConnected() {
        NotchHub.listenerConnected = true
        NotchHub.onListenerConnected?.invoke()
        // A call may already be in progress.
        try {
            activeNotifications?.forEach { if (isCall(it)) publishCall(it) }
        } catch (_: Throwable) {
        }
    }

    override fun onListenerDisconnected() {
        NotchHub.listenerConnected = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        try {
            if (isCall(sbn)) {
                if (Settings(this).calls) publishCall(sbn)
                return
            }
            if (!worthAGlance(sbn)) return
            if (!Settings(this).notifications) return
            val pm = packageManager
            val info = pm.getApplicationInfo(sbn.packageName, 0)
            val appName = pm.getApplicationLabel(info).toString()
            val icon = ArtColor.toBitmap(pm.getApplicationIcon(info), 96)
            val tint = ArtColor.glowColor(icon) ?: ArtColor.DEFAULT_TINT
            val title = sbn.notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            NotchHub.publishNotification(NotifEvent(sbn.packageName, appName, icon, tint, title))
        } catch (_: Throwable) {
            // Never let a weird notification take the notch down.
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        val cur = NotchHub.realCall ?: return
        if (sbn.key == cur.key) NotchHub.publishCall(null)
    }

    private fun isCall(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        return n.category == Notification.CATEGORY_CALL && (sbn.isOngoing || n.flags and Notification.FLAG_ONGOING_EVENT != 0)
    }

    private fun publishCall(sbn: StatusBarNotification) {
        val n = sbn.notification
        val extras = n.extras
        var incoming = false
        if (Build.VERSION.SDK_INT >= 34) {
            val type = extras?.getInt(Notification.EXTRA_CALL_TYPE, 0) ?: 0
            incoming = type == Notification.CallStyle.CALL_TYPE_INCOMING || type == Notification.CallStyle.CALL_TYPE_SCREENING
        }
        // Dialers show a chronometer counting from the call start in `when`.
        val chrono = extras?.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false) == true
        val start = when {
            incoming -> null
            chrono && n.`when` > 0 -> n.`when`
            else -> NotchHub.realCall?.takeIf { it.key == sbn.key }?.startedAtWallMs ?: System.currentTimeMillis()
        }
        val caller = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        NotchHub.publishCall(CallInfo(sbn.key, start, incoming, n.contentIntent, caller))
    }

    /** New, alerting, non-media, non-ongoing notifications from other apps, outside Do Not Disturb. */
    private fun worthAGlance(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        if (sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        // Silent updates to a notification we've already seen (progress, edits) don't count.
        val seenBefore = !seen.add(sbn.key)
        if (seen.size > 200) seen.clear()
        if (seenBefore && n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0) return false
        if (n.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true) return false
        if (n.category == Notification.CATEGORY_TRANSPORT || n.category == Notification.CATEGORY_PROGRESS ||
            n.category == Notification.CATEGORY_SERVICE || n.category == Notification.CATEGORY_SYSTEM
        ) return false
        // Respect Do Not Disturb.
        if (currentInterruptionFilter > INTERRUPTION_FILTER_ALL) return false
        val ranking = Ranking()
        if (currentRanking?.getRanking(sbn.key, ranking) == true) {
            if (!ranking.matchesInterruptionFilter()) return false
            if (ranking.importance < android.app.NotificationManager.IMPORTANCE_DEFAULT) return false
        }
        return true
    }
}
