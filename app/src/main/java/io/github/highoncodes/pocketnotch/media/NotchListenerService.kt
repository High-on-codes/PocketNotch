package io.github.highoncodes.pocketnotch.media

import android.app.Notification
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.highoncodes.pocketnotch.CallInfo
import io.github.highoncodes.pocketnotch.NotchHub
import io.github.highoncodes.pocketnotch.NotifEvent
import io.github.highoncodes.pocketnotch.NavInfo
import io.github.highoncodes.pocketnotch.prefs.ReactionMood
import io.github.highoncodes.pocketnotch.prefs.SettingsStore
import io.github.highoncodes.pocketnotch.engine.ArtColor

/**
 * Notification access gives us: other apps' media sessions (see MediaMonitor), new
 * notifications for the eyes to glance at, the dialer's ongoing-call notification for the call
 * wing, and Google Maps' / Waze's navigation notification for the turn-by-turn wing. Nothing is stored or sent anywhere; only the app icon, app name and title of
 * a new notification are used, for a few seconds, to draw the glance.
 */
class NotchListenerService : NotificationListenerService() {
    private val seen = HashSet<String>()

    override fun onListenerConnected() {
        NotchHub.listenerConnected = true
        NotchHub.onListenerConnected?.invoke()
        // A call may already be in progress.
        try {
            activeNotifications?.forEach {
                if (isCall(it)) publishCall(it)
                if (isNav(it)) publishNav(it)
            }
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
                publishCall(sbn)
                return
            }
            if (isNav(sbn)) {
                publishNav(sbn)
                return
            }
            if (!worthAGlance(sbn)) return
            val prefs = SettingsStore.prefs
            if (!prefs.notifications) return
            val pm = packageManager
            val info = pm.getApplicationInfo(sbn.packageName, 0)
            val appName = pm.getApplicationLabel(info).toString()
            val icon = ArtColor.toBitmap(pm.getApplicationIcon(info), 96)
            // Per-app reaction (editable in the app); otherwise curious, tinted from the icon.
            val reaction = prefs.reactions[sbn.packageName]
            val tint = reaction?.tint ?: ArtColor.glowColor(icon) ?: ArtColor.DEFAULT_TINT
            val title = sbn.notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            NotchHub.publishNotification(NotifEvent(sbn.packageName, appName, icon, tint, title, reaction?.mood ?: ReactionMood.CURIOUS))
        } catch (_: Throwable) {
            // Never let a weird notification take the notch down.
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        if (NotchHub.realCall?.key == sbn.key) NotchHub.publishCall(null)
        if (NotchHub.realNav?.key == sbn.key) NotchHub.realNav = null
    }

    private val navApps = setOf("com.google.android.apps.maps", "com.waze", "com.google.android.apps.mapslite", "com.here.app.maps")

    /** Turn-by-turn: Maps / Waze post an ongoing notification (category "navigation" on newer Android). */
    private fun isNav(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        val ongoing = sbn.isOngoing || n.flags and Notification.FLAG_ONGOING_EVENT != 0
        if (!ongoing) return false
        if (Build.VERSION.SDK_INT >= 31 && n.category == Notification.CATEGORY_NAVIGATION) return true
        return sbn.packageName in navApps && n.category != Notification.CATEGORY_TRANSPORT &&
            n.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) != true
    }

    /** Best effort: Maps puts the distance in the title, the instruction in the text and the turn arrow as the large icon. */
    private fun publishNav(sbn: StatusBarNotification) {
        val n = sbn.notification
        val title = n.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = n.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        val arrow = try {
            n.getLargeIcon()?.loadDrawable(this)?.let { ArtColor.toBitmap(it, 72) }
        } catch (_: Throwable) {
            null
        }
        NotchHub.realNav = NavInfo(sbn.key, title, text, arrow, n.contentIntent)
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
