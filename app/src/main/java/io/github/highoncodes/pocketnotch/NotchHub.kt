package io.github.highoncodes.pocketnotch

import android.app.PendingIntent
import android.graphics.Bitmap
import android.media.session.MediaController
import android.os.SystemClock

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

/** A notification worth a glance. */
class NotifEvent(
    val packageName: String,
    val appName: String,
    val icon: Bitmap?,
    val tint: Int,
    val title: String,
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

/**
 * The tiny in-process message board between the pieces: the notification listener, the
 * media monitor and demo mode publish here; the notch overlay reads and listens.
 * Everything happens on the main thread.
 */
object NotchHub {
    interface Listener {
        fun onTrackChanged(np: NowPlaying) {}
        fun onNotification(e: NotifEvent) {}
        fun onCallChanged(call: CallInfo?) {}
    }

    private val listeners = LinkedHashSet<Listener>()
    fun addListener(l: Listener) = listeners.add(l)
    fun removeListener(l: Listener) = listeners.remove(l)

    /** Real media session (from MediaMonitor). */
    var realPlaying: NowPlaying? = null
        private set

    /** Demo overrides. */
    var demoPlaying: NowPlaying? = null
    var demoCall: CallInfo? = null

    val nowPlaying: NowPlaying? get() = demoPlaying ?: realPlaying

    var realCall: CallInfo? = null
        private set
    val call: CallInfo? get() = demoCall ?: realCall

    /** The notification listener is bound (notification access granted and connected). */
    var listenerConnected = false
    var onListenerConnected: (() -> Unit)? = null

    fun publishNowPlaying(np: NowPlaying?, newTrack: Boolean) {
        realPlaying = np
        if (newTrack && np != null && demoPlaying == null) listeners.toList().forEach { it.onTrackChanged(np) }
    }

    fun publishDemoTrack(np: NowPlaying) {
        demoPlaying = np
        listeners.toList().forEach { it.onTrackChanged(np) }
    }

    fun publishNotification(e: NotifEvent) = listeners.toList().forEach { it.onNotification(e) }

    fun publishCall(c: CallInfo?) {
        realCall = c
        listeners.toList().forEach { it.onCallChanged(call) }
    }

    fun publishDemoCall(c: CallInfo?) {
        demoCall = c
        listeners.toList().forEach { it.onCallChanged(call) }
    }
}
