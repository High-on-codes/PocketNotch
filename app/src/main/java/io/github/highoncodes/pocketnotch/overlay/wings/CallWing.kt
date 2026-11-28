package io.github.highoncodes.pocketnotch.overlay.wings

import android.app.ActivityOptions
import android.app.PendingIntent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import androidx.core.graphics.PathParser
import io.github.highoncodes.pocketnotch.overlay.EyePose
import io.github.highoncodes.pocketnotch.overlay.Mood
import io.github.highoncodes.pocketnotch.overlay.NotchModel
import io.github.highoncodes.pocketnotch.overlay.Wing
import kotlin.math.sin

/**
 * During a phone call: a green handset on the left, a live call timer on the right, and calm
 * eyes resting on the call. Tap to jump back to the in-call screen.
 * Detected from the dialer's ongoing call notification, so no phone permission is needed.
 */
class CallWing : Wing("call") {
    override val priority = 70
    private val green = Color.rgb(0x34, 0xD3, 0x59)
    private val handset: Path = PathParser.createPathFromPathData(
        "M6.62,10.79c1.44,2.83 3.76,5.14 6.59,6.59l2.2,-2.2c0.27,-0.27 0.67,-0.36 1.02,-0.24 1.12,0.37 2.33,0.57 3.57,0.57 " +
            "0.55,0 1,0.45 1,1V20c0,0.55 -0.45,1 -1,1 -9.39,0 -17,-7.61 -17,-17 0,-0.55 0.45,-1 1,-1h3.5c0.55,0 1,0.45 1,1 " +
            "0,1.25 0.2,2.45 0.57,3.57 0.11,0.35 0.03,0.74 -0.25,1.02l-2.2,2.2z"
    )

    override fun wants(m: NotchModel) = m.activeCall != null && !m.expanded
    override fun size(m: NotchModel) = floatArrayOf(m.w0 + m.dp(128f), m.h0, m.h0 / 2)

    override fun draw(c: Canvas, m: NotchModel, pill: RectF) {
        val call = m.activeCall ?: return
        val midY = m.eyeY0
        val cx = pill.left + m.dp(26f)
        val ringing = call.incoming || call.startedAtWallMs == null
        // A soft pulse behind the handset (faster while ringing).
        val pulse = ((sin(m.t * if (ringing) 9.0 else 3.0) + 1) / 2).toFloat()
        m.fill.color = Color.argb((40 + 60 * pulse).toInt(), 0x34, 0xD3, 0x59)
        c.drawCircle(cx, midY, m.dp(11f) + pulse * m.dp(2f), m.fill)
        // Handset glyph (24-unit material path, scaled to ~14dp), wiggling while ringing.
        val s = m.dp(14f) / 24f
        val mx = Matrix()
        mx.postTranslate(-12f, -12f)
        mx.postScale(s, s)
        if (ringing) mx.postRotate((sin(m.t * 28) * 12).toFloat())
        mx.postTranslate(cx, midY)
        val p = Path(handset)
        p.transform(mx)
        m.fill.color = green
        c.drawPath(p, m.fill)

        val label = if (ringing) "Incoming" else timer(call.startedAtWallMs!!)
        m.drawText(c, label, pill.right - m.dp(16f) - m.textWidth(label, 13f, true), midY + m.dp(4.5f), 13f, green, bold = true)
    }

    override fun eyes(m: NotchModel, pill: RectF, e: EyePose) {
        e.mood = Mood.CALM
        e.lookX = -0.7f
        e.lookY = 0.2f
        e.tint = Color.rgb(0xC8, 0xF5, 0xD3)
    }

    override fun glow(m: NotchModel): Pair<Int, Float> = green to (0.3f + 0.12f * sin(m.t * 3).toFloat())

    override fun onTap(m: NotchModel, x: Float, y: Float): Boolean {
        val pi = m.activeCall?.contentIntent ?: return true
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                // We hold "display over other apps", which lets us open the call screen from the overlay.
                val mode = if (Build.VERSION.SDK_INT >= 36) ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
                else @Suppress("DEPRECATION") ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                val opts = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(mode)
                pi.send(m.context, 0, null, null, null, null, opts.toBundle())
            } else {
                pi.send()
            }
        } catch (_: PendingIntent.CanceledException) {
        } catch (_: Throwable) {
        }
        return true
    }

    private fun timer(startWall: Long): String {
        val sec = ((System.currentTimeMillis() - startWall) / 1000).coerceAtLeast(0)
        val h = sec / 3600
        val mm = (sec / 60) % 60
        val ss = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, mm, ss) else "%d:%02d".format(mm, ss)
    }
}
