package io.github.highoncodes.pocketnotch.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import io.github.highoncodes.pocketnotch.NotchHub
import io.github.highoncodes.pocketnotch.NowPlaying
import io.github.highoncodes.pocketnotch.engine.ArtColor

/**
 * Android's active media sessions: the same source the lock screen and quick settings player
 * use, so it sees Spotify, YouTube, YouTube Music, browsers, podcast apps and more.
 * Needs notification access (that's how Android lets an app read other apps' media sessions).
 */
class MediaMonitor(private val context: Context) {
    private val msm = context.getSystemService(MediaSessionManager::class.java)
    private val component = ComponentName(context, NotchListenerService::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var key = ""
    private var art: Bitmap? = null
    private var artTint: Int? = null
    private var running = false

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { refresh() }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onSessionDestroyed() = refresh()
    }

    // Events are the fast path; a gentle poll is the safety net.
    private val poll = object : Runnable {
        override fun run() {
            refresh()
            if (running) main.postDelayed(this, 1500)
        }
    }

    fun start() {
        if (running) return
        running = true
        try {
            msm.addOnActiveSessionsChangedListener(sessionsListener, component, main)
        } catch (e: SecurityException) {
            Log.w("PocketNotch", "No notification access yet")
        }
        main.post(poll)
    }

    fun stop() {
        running = false
        main.removeCallbacks(poll)
        try {
            msm.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Throwable) {
        }
        controller?.unregisterCallback(callback)
        controller = null
    }

    private fun pick(): MediaController? {
        val sessions = try {
            msm.getActiveSessions(component)
        } catch (e: SecurityException) {
            return null
        }
        fun playing(c: MediaController) = c.playbackState?.state == PlaybackState.STATE_PLAYING
        // Stick with the current one while it plays, so two apps don't fight.
        controller?.let { cur -> if (playing(cur) && sessions.any { it.sessionToken == cur.sessionToken }) return cur }
        return sessions.firstOrNull { playing(it) } ?: sessions.firstOrNull()
    }

    fun refresh() {
        if (!running) return
        val c = pick()
        if (c?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = c
            c?.registerCallback(callback, main)
        }
        if (c == null) {
            NotchHub.publishNowPlaying(null, false)
            return
        }
        val md = c.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        if (title.isBlank() && artist.isBlank()) {
            NotchHub.publishNowPlaying(null, false)
            return
        }
        val pkg = c.packageName
        val appName = try {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Throwable) {
            pkg
        }
        val st = c.playbackState
        val np = NowPlaying(
            title = title,
            artist = artist,
            appName = appName,
            packageName = pkg,
            playing = st?.state == PlaybackState.STATE_PLAYING,
            durationMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0) ?: 0,
            positionMs = st?.position ?: 0,
            positionStamp = st?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
            speed = st?.playbackSpeed?.takeIf { it > 0 } ?: 1f,
            canSeek = (st?.actions ?: 0) and PlaybackState.ACTION_SEEK_TO != 0L,
            controller = c,
        )
        val newTrack = np.key != key
        if (newTrack) {
            key = np.key
            art = null
            artTint = null
        }
        // Art often arrives a moment after the title, so keep looking until we have it.
        if (art == null) {
            val bmp = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            if (bmp != null) {
                art = try {
                    val s = 256f / maxOf(bmp.width, bmp.height)
                    if (s < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true) else bmp
                } catch (_: Throwable) {
                    bmp
                }
                artTint = ArtColor.glowColor(art)
            }
        }
        np.art = art
        np.tint = artTint
        NotchHub.publishNowPlaying(np, newTrack)
    }

    // ---- Controls ----

    fun playPause() {
        val np = NotchHub.nowPlaying ?: return
        // Optimistic: flip the icon now, the real state follows a moment later.
        np.positionMs = np.position
        np.positionStamp = SystemClock.elapsedRealtime()
        np.playing = !np.playing
        val tc = np.controller?.transportControls ?: return
        if (np.playing) tc.play() else tc.pause()
    }

    fun next() = NotchHub.nowPlaying?.controller?.transportControls?.skipToNext()
    fun previous() = NotchHub.nowPlaying?.controller?.transportControls?.skipToPrevious()

    fun seek(fraction: Float) {
        val np = NotchHub.nowPlaying ?: return
        if (np.durationMs <= 0) return
        val target = (np.durationMs * fraction.coerceIn(0f, 1f)).toLong()
        np.positionMs = target
        np.positionStamp = SystemClock.elapsedRealtime()
        np.controller?.transportControls?.seekTo(target)
    }
}
