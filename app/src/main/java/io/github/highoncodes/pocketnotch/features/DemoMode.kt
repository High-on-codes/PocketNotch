package io.github.highoncodes.pocketnotch.features

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.highoncodes.pocketnotch.CallInfo
import io.github.highoncodes.pocketnotch.NotchHub
import io.github.highoncodes.pocketnotch.NavInfo
import io.github.highoncodes.pocketnotch.NotifEvent
import io.github.highoncodes.pocketnotch.Trigger
import io.github.highoncodes.pocketnotch.prefs.ReactionMood
import io.github.highoncodes.pocketnotch.prefs.SettingsStore
import io.github.highoncodes.pocketnotch.NowPlaying
import io.github.highoncodes.pocketnotch.engine.ArtColor
import io.github.highoncodes.pocketnotch.overlay.NotchModel

/**
 * "Show Off Demo": a fake 124 BPM track with a build-up and a drop, a fake notification, a fake
 * phone call, charging and a shake, so the notch can be shown off with nothing playing. About 42 seconds.
 */
class DemoMode(private val context: Context, private val model: NotchModel) {
    private val main = Handler(Looper.getMainLooper())
    private var running = false

    fun start() {
        stop()
        running = true
        val art = cover()
        val np = NowPlaying(
            title = "Neon Afterglow",
            artist = "PocketNotch · Demo Mix",
            appName = "Demo",
            packageName = context.packageName,
            playing = true,
            durationMs = 214_000,
            positionMs = 41_000,
            positionStamp = SystemClock.elapsedRealtime(),
            art = art,
            tint = ArtColor.glowColor(art),
            canSeek = true,
        )
        model.beat.simulatedBpm = 124.0
        model.beat.resetListening()
        NotchHub.publishDemoTrack(np)

        // Timeline (s): 0 track · 8 build-up, drop at 11 · 16 notification · 20 call rings, 22 answered · 27 ends ·
        // 28 charging · 33 shake · 36 player · 42 end.
        at(8.0) { model.beat.simulateDrop(3.0) }
        at(16.0) { fakeNotification() }
        at(20.0) { fakeCall(ringSeconds = 2.0, talkSeconds = 5.0) }
        at(28.0) { NotchHub.trigger(Trigger.CHARGING) }
        at(33.0) { NotchHub.trigger(Trigger.SHAKE) }
        at(36.0) { model.forcePlayerUntil = model.t + 6 }
        at(42.0) { stop() }
    }

    /** One reaction at a time, from the companion app's Demo tab. */
    fun single(what: String) {
        when (what) {
            "notification" -> fakeNotification()
            "call" -> fakeCall(ringSeconds = 2.0, talkSeconds = 6.0)
            "navigation" -> {
                NotchHub.demoNav = NavInfo("demo", "250 m", "Turn right onto Main St", null, null)
                main.postDelayed({ NotchHub.demoNav = null }, 8000)
            }
            "music" -> start()
            else -> runCatching { Trigger.valueOf(what.uppercase()) }.getOrNull()?.let { NotchHub.trigger(it) }
        }
    }

    private fun fakeNotification() {
        val icon = bubbleIcon()
        val reaction = SettingsStore.prefs.reactions["com.whatsapp"]
        NotchHub.publishNotification(
            NotifEvent("com.whatsapp", "Messages", icon, reaction?.tint ?: (ArtColor.glowColor(icon) ?: Color.CYAN), "Hey! 👋",
                reaction?.mood ?: ReactionMood.HAPPY)
        )
    }

    private fun fakeCall(ringSeconds: Double, talkSeconds: Double) {
        NotchHub.publishDemoCall(CallInfo("demo", null, true, null, "Demo call"))
        main.postDelayed({ NotchHub.publishDemoCall(CallInfo("demo", System.currentTimeMillis(), false, null, "Demo call")) }, (ringSeconds * 1000).toLong())
        main.postDelayed({ NotchHub.publishDemoCall(null) }, ((ringSeconds + talkSeconds) * 1000).toLong())
    }

    fun stop() {
        main.removeCallbacksAndMessages(null)
        NotchHub.demoNav = null
        if (!running) return
        running = false
        model.beat.simulatedBpm = null
        NotchHub.demoPlaying = null
        if (NotchHub.demoCall != null) NotchHub.publishDemoCall(null)
    }

    private fun at(seconds: Double, block: () -> Unit) {
        main.postDelayed({ if (running) block() }, (seconds * 1000).toLong())
    }

    /** A synthwave-ish cover drawn on the fly: sunset gradient, sun, grid. */
    private fun cover(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, size.toFloat(), Color.rgb(0x2B, 0x0B, 0x5E), Color.rgb(0xFF, 0x2E, 0x88), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        val horizon = size * 0.62f
        c.save()
        c.clipRect(0f, 0f, size.toFloat(), horizon)
        p.shader = LinearGradient(0f, size * 0.28f, 0f, horizon, Color.rgb(0xFF, 0xE0, 0x5A), Color.rgb(0xFF, 0x4F, 0x9A), Shader.TileMode.CLAMP)
        c.drawCircle(size / 2f, size * 0.58f, 78f, p)
        c.restore()
        p.shader = null
        p.color = Color.rgb(0x14, 0x05, 0x2E)
        c.drawRect(0f, horizon, size.toFloat(), size.toFloat(), p)
        p.color = Color.argb(200, 0xFF, 0x3D, 0xC8)
        p.strokeWidth = 1.6f
        for (i in 0..6) {
            val y = horizon + Math.pow(i / 6.0, 1.8).toFloat() * size * 0.38f
            c.drawLine(0f, y, size.toFloat(), y, p)
        }
        for (i in -6..6) c.drawLine(size / 2f + i * 8, horizon, size / 2f + i * 60, size.toFloat(), p)
        return bmp
    }

    /** A chat-bubble app icon for the fake notification. */
    private fun bubbleIcon(): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), Color.rgb(0x3D, 0xE0, 0xFF), Color.rgb(0x2B, 0x7B, 0xFF), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 26f, 26f, p)
        p.shader = null
        p.color = Color.WHITE
        c.drawRoundRect(RectF(20f, 24f, 76f, 62f), 18f, 18f, p)
        c.drawPath(Path().apply { moveTo(30f, 58f); lineTo(26f, 74f); lineTo(44f, 60f); close() }, p)
        return bmp
    }
}
