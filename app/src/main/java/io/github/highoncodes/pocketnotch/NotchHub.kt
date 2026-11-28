package io.github.highoncodes.pocketnotch

import android.app.PendingIntent
import android.graphics.Bitmap
import android.media.session.MediaController
import android.os.SystemClock
import io.github.highoncodes.pocketnotch.prefs.ReactionMood

/** What's playing, as far as the notch cares. */
class NowPlaying(
    val title: String,
    val artist: String,
    val appName: String,
    val packageName: String,
    var playing: Boolean,
    val durationMs: Long,
    var positionMs: Long,
    var positionStamp: Long = SystemClock.elapsedRealtime(),
    var speed: Float = 1f,
    var art: Bitmap? = null,
    var tint: Int? = null,
    val canSeek: Boolean = false,
    val controller: MediaController? = null,
) {
    val key get() = "$packageName|$title|$artist"

    val position: Long
        get() {
            var p = positionMs
            if (playing) p += ((SystemClock.elapsedRealtime() - positionStamp) * speed).toLong()
            return if (durationMs > 0) p.coerceIn(0, durationMs) else p.coerceAtLeast(0)
        }

    val progress get() = if (durationMs > 0) position.toFloat() / durationMs else 0f
}

/** A notification worth a glance, with the per-app reaction already resolved. */
class NotifEvent(
    val packageName: String,
    val appName: String,
    val icon: Bitmap?,
    val tint: Int,
    val title: String,
    val mood: ReactionMood = ReactionMood.CURIOUS,
)

/** A phone call (from the dialer's ongoing call notification). */
class CallInfo(
    val key: String,
    /** Wall-clock start of the call, or null while it's still ringing. */
    val startedAtWallMs: Long?,
    val incoming: Boolean,
    val contentIntent: PendingIntent?,
    val caller: String,
)

/** Turn-by-turn navigation (from Google Maps' / Waze's ongoing notification). */
class NavInfo(
    val key: String,
    val primary: String,     // usually the distance, e.g. "250 m"
    val secondary: String,   // usually the instruction / street
    val arrow: Bitmap?,
    val contentIntent: PendingIntent?,
)

/** One-shot reactions the companion app's Demo tab (and demo mode) can fire. */
enum class Trigger { CHARGING, SHAKE, DROP, SLEEP, YAWN, RECORDING }

/**
 * The tiny in-process message board between the pieces: the notification listener, the media
 * monitor, the system monitors and demo mode publish here; the notch overlay (and the app's live
 * preview) read and listen. Everything happens on the main thread.
 */
object NotchHub {
    interface Listener {
        fun onTrackChanged(np: NowPlaying) {}
        fun onNotification(e: NotifEvent) {}
        fun onCallChanged(call: CallInfo?) {}
        fun onTrigger(t: Trigger) {}
    }

    private val listeners = LinkedHashSet<Listener>()
    fun addListener(l: Listener) = listeners.add(l)
    fun removeListener(l: Listener) = listeners.remove(l)
    private fun each(f: (Listener) -> Unit) = listeners.toList().forEach(f)

    // ---- Media ----
    var realPlaying: NowPlaying? = null; private set
    var demoPlaying: NowPlaying? = null
    val nowPlaying: NowPlaying? get() = demoPlaying ?: realPlaying

    fun publishNowPlaying(np: NowPlaying?, newTrack: Boolean) {
        realPlaying = np
        if (newTrack && np != null && demoPlaying == null) each { it.onTrackChanged(np) }
    }

    fun publishDemoTrack(np: NowPlaying) {
        demoPlaying = np
        each { it.onTrackChanged(np) }
    }

    // ---- Notifications ----
    fun publishNotification(e: NotifEvent) = each { it.onNotification(e) }

    // ---- Calls ----
    var realCall: CallInfo? = null; private set
    var demoCall: CallInfo? = null; private set
    val call: CallInfo? get() = demoCall ?: realCall

    fun publishCall(c: CallInfo?) {
        realCall = c
        each { it.onCallChanged(call) }
    }

    fun publishDemoCall(c: CallInfo?) {
        demoCall = c
        each { it.onCallChanged(call) }
    }

    // ---- Navigation ----
    var realNav: NavInfo? = null
    var demoNav: NavInfo? = null
    val nav: NavInfo? get() = demoNav ?: realNav

    // ---- Recording indicators ----
    var cameraInUse = false
    var micInUse = false
    var screenRecorded = false
    var demoRecordingUntil = 0L
    val demoRecording get() = SystemClock.elapsedRealtime() < demoRecordingUntil

    // ---- Battery ----
    var batteryLevel = -1          // 0..100, -1 unknown
    var charging = false

    // ---- Triggers ----
    fun trigger(t: Trigger) {
        if (t == Trigger.RECORDING) demoRecordingUntil = SystemClock.elapsedRealtime() + 5000
        each { it.onTrigger(t) }
    }

    /** The notification listener is bound (notification access granted and connected). */
    var listenerConnected = false
    var onListenerConnected: (() -> Unit)? = null
}
