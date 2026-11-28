package io.github.highoncodes.pocketnotch.overlay.wings

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import io.github.highoncodes.pocketnotch.NotchHub
import io.github.highoncodes.pocketnotch.engine.ArtColor
import io.github.highoncodes.pocketnotch.overlay.EyePose
import io.github.highoncodes.pocketnotch.overlay.Mood
import io.github.highoncodes.pocketnotch.overlay.NotchModel
import io.github.highoncodes.pocketnotch.overlay.Wing
import kotlin.math.min
import kotlin.math.sin

/** Plugged in: sparkly eyes and a battery that fills up to the current level. */
class ChargingWing : Wing("charging") {
    override val priority = 65
    private val green = Color.rgb(0x34, 0xD3, 0x59)

    override fun wants(m: NotchModel) = m.t < m.chargeUntil && !m.expanded
    override fun size(m: NotchModel) = floatArrayOf(m.w0 + m.dp(110f), m.h0, m.h0 / 2)

    override fun draw(c: Canvas, m: NotchModel, pill: RectF) {
        val level = if (m.chargeDemoLevel >= 0) m.chargeDemoLevel else NotchHub.batteryLevel.coerceAtLeast(0)
        val midY = m.eyeY0
        // Bolt on the left.
        val bx = pill.left + m.dp(24f)
        val s = m.dp(1f)
        val bolt = Path().apply {
            moveTo(bx + 1.5f * s, midY - 7 * s); lineTo(bx - 4 * s, midY + 1 * s); lineTo(bx - 0.5f * s, midY + 1 * s)
            lineTo(bx - 1.5f * s, midY + 7 * s); lineTo(bx + 4 * s, midY - 1 * s); lineTo(bx + 0.5f * s, midY - 1 * s); close()
        }
        val glowA = 0.7f + 0.3f * sin(m.t * 6).toFloat()
        m.fill.color = ArtColor.withAlpha(Color.rgb(0xFF, 0xD6, 0x0A), glowA)
        c.drawPath(bolt, m.fill)

        // Battery on the right, filling up from empty to the level.
        val k = ((m.t - m.chargeAt) / 1.2).toFloat().coerceIn(0f, 1f)
        val eased = 1 - (1 - k) * (1 - k)
        val fillLevel = level / 100f * eased
        val bw = m.dp(26f)
        val bh = m.dp(12f)
        val right = pill.right - m.dp(16f)
        val body = RectF(right - bw, midY - bh / 2, right, midY + bh / 2)
        m.stroke.color = ArtColor.withAlpha(Color.WHITE, 0.55f)
        m.stroke.strokeWidth = m.dp(1.2f)
        c.drawRoundRect(body, m.dp(3f), m.dp(3f), m.stroke)
        m.fill.color = ArtColor.withAlpha(Color.WHITE, 0.55f)
        c.drawRoundRect(RectF(body.right + m.dp(1f), midY - m.dp(2.5f), body.right + m.dp(3f), midY + m.dp(2.5f)), m.dp(1f), m.dp(1f), m.fill)
        val inner = RectF(body.left + m.dp(2f), body.top + m.dp(2f), body.left + m.dp(2f) + (body.width() - m.dp(4f)) * fillLevel, body.bottom - m.dp(2f))
        m.fill.color = if (level <= 20) Color.rgb(0xFF, 0x45, 0x3A) else green
        c.drawRoundRect(inner, m.dp(1.5f), m.dp(1.5f), m.fill)
        val label = "${(level * eased).toInt()}%"
        m.drawText(c, label, body.left - m.dp(6f) - m.textWidth(label, 12f, true), midY + m.dp(4.2f), 12f, green, bold = true)
    }

    override fun eyes(m: NotchModel, pill: RectF, e: EyePose) {
        e.mood = Mood.STAR
        e.tint = Color.rgb(0xDD, 0xFF, 0xE5)
        e.lookX = 0.6f
    }

    override fun glow(m: NotchModel): Pair<Int, Float> = green to (0.55f - ((m.t - m.chargeAt) * 0.08).toFloat()).coerceAtLeast(0.2f)
}

/** Turn-by-turn navigation: the next turn arrow and distance from Google Maps / Waze. */
class NavWing : Wing("navigation") {
    override val priority = 60

    override fun wants(m: NotchModel) = m.p.navigation && NotchHub.nav != null && !m.expanded
    override fun size(m: NotchModel): FloatArray {
        val w = min(m.screenW - m.dp(24f), m.w0 + m.dp(150f))
        return floatArrayOf(w, m.h0, m.h0 / 2)
    }

    override fun draw(c: Canvas, m: NotchModel, pill: RectF) {
        val nav = NotchHub.nav ?: return
        val midY = m.eyeY0
        val size = min(m.dp(22f), pill.height() - m.dp(6f))
        val r = RectF(pill.left + m.dp(14f), midY - size / 2, pill.left + m.dp(14f) + size, midY + size / 2)
        val arrow = nav.arrow
        if (arrow != null && !arrow.isRecycled) {
            c.save()
            c.clipPath(Path().apply { addRoundRect(r, size * 0.25f, size * 0.25f, Path.Direction.CW) })
            c.drawBitmap(arrow, null, r, m.bitmapPaint)
            c.restore()
        } else {
            // A simple "turn" arrow when Maps gives no picture.
            m.stroke.color = Color.rgb(0x4F, 0x8C, 0xFF)
            m.stroke.strokeWidth = m.dp(2.2f)
            val p = Path().apply {
                moveTo(r.left + size * 0.3f, r.bottom - size * 0.1f); lineTo(r.left + size * 0.3f, r.top + size * 0.45f)
                quadTo(r.left + size * 0.3f, r.top + size * 0.25f, r.left + size * 0.55f, r.top + size * 0.25f); lineTo(r.right - size * 0.1f, r.top + size * 0.25f)
                moveTo(r.right - size * 0.3f, r.top + size * 0.05f); lineTo(r.right - size * 0.1f, r.top + size * 0.25f); lineTo(r.right - size * 0.3f, r.top + size * 0.45f)
            }
            c.drawPath(p, m.stroke)
        }
        val textRight = pill.right - m.dp(14f)
        val eyesRight = m.cx + m.spread0 / 2 + m.dp(12f)
        val tw = textRight - eyesRight
        val label = nav.primary.ifEmpty { nav.secondary }
        val shown = if (m.textWidth(label, 13f, true) > tw) label.take(14) else label
        m.drawText(c, shown, textRight - min(tw, m.textWidth(shown, 13f, true)), midY + m.dp(4.5f), 13f, Color.WHITE, bold = true, maxWidth = tw)
    }

    override fun eyes(m: NotchModel, pill: RectF, e: EyePose) {
        e.mood = Mood.CALM
        e.lookX = -0.8f
        e.lookY = 0.1f
    }

    override fun glow(m: NotchModel): Pair<Int, Float> = Color.rgb(0x4F, 0x8C, 0xFF) to 0.25f

    override fun onTap(m: NotchModel, x: Float, y: Float): Boolean {
        NotchHub.nav?.contentIntent?.let { send(m.context, it) }
        return true
    }

    companion object {
        /** Open a notification's tap target from the overlay (we hold "display over other apps"). */
        fun send(context: Context, pi: PendingIntent) {
            try {
                if (Build.VERSION.SDK_INT >= 34) {
                    val mode = if (Build.VERSION.SDK_INT >= 36) ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
                    else @Suppress("DEPRECATION") ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    pi.send(context, 0, null, null, null, null, ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(mode).toBundle())
                } else pi.send()
            } catch (_: Throwable) {
            }
        }
    }
}
