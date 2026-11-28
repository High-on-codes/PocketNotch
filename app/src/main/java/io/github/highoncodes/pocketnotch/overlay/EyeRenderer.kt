package io.github.highoncodes.pocketnotch.overlay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import io.github.highoncodes.pocketnotch.engine.ArtColor
import io.github.highoncodes.pocketnotch.prefs.EyeStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Draws the two glowing eyes in every mood and eye style. */
class EyeRenderer(private val m: NotchModel) {

    fun draw(c: Canvas) {
        val d = m.d
        val s = m.eyeScale.value * d
        val ex = m.eyeX.value
        val ey = m.eyeY.value
        val spread = m.eyeSpread.value
        val tint = m.eyeTint
        val mood = m.mood
        c.save()
        if (abs(m.tilt.value) > 0.001f || m.squish > 0.01f) {
            // Head-nod sway and a squish on every beat.
            c.rotate(m.tilt.value * 57.2958f, ex, ey)
            c.scale(1 + m.squish * 0.14f, 1 - m.squish * 0.22f, ex, ey)
        }
        for (sgn in floatArrayOf(-1f, 1f)) {
            val x = ex + sgn * spread / 2
            glow(c, x, ey, s, tint, mood)
            m.stroke.color = tint
            m.fill.color = tint
            when (mood) {
                Mood.CLOSED -> { m.stroke.strokeWidth = 1.7f * s; c.drawPath(arc(x, ey, 2.2f, -0.4f, s), m.stroke) }
                Mood.HAPPY -> { m.stroke.strokeWidth = 1.9f * s; c.drawPath(arc(x, ey, -4.2f, 1.6f, s), m.stroke) }
                Mood.YAWN -> {
                    // Squeezed shut: "> <".
                    m.stroke.strokeWidth = 1.7f * s
                    val p = Path()
                    p.moveTo(x - sgn * 3f * s, ey - 2.6f * s); p.lineTo(x + sgn * 2.2f * s, ey); p.lineTo(x - sgn * 3f * s, ey + 2.6f * s)
                    c.drawPath(p, m.stroke)
                }
                Mood.HEART -> heart(c, x, ey + 0.5f * s, 4.6f * s * pulse(1.2f))
                Mood.STAR -> star(c, x, ey, 5.2f * s * pulse(0.9f), (m.t * 1.2).toFloat())
                Mood.DIZZY -> spiral(c, x, ey, 4.4f * s, (m.t * 9 * sgn).toFloat())
                else -> open(c, x, ey, s, sgn, mood)
            }
        }
        if (mood == Mood.YAWN) {
            // A little "o" mouth that opens and closes.
            val k = ((m.t - m.yawnStart) / 2.6).toFloat().coerceIn(0f, 1f)
            val open = sin(k * PI).toFloat()
            val mw = 3.2f * s
            val mh = (1.2f + 4.5f * open) * s
            val my = ey + 6.5f * s
            m.fill.color = ArtColor.withAlpha(tint, 0.9f)
            c.drawOval(RectF(ex - mw / 2, my - mh / 2, ex + mw / 2, my + mh / 2), m.fill)
        }
        c.restore()
    }

    private fun pulse(speed: Float) = 1f + 0.08f * sin(m.t * 6 * speed).toFloat()

    private fun glow(c: Canvas, x: Float, y: Float, s: Float, tint: Int, mood: Mood) {
        val big = mood == Mood.WIDE || mood == Mood.CURIOUS || mood == Mood.EXCITED || mood == Mood.STAR || mood == Mood.HEART
        val gr = (if (big) 9f else 7f) * s * 1.15f
        m.fill.shader = RadialGradient(x, y, gr, ArtColor.withAlpha(tint, if (mood == Mood.TIRED || mood == Mood.BORED) 0.35f else 0.55f), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, gr, m.fill)
        m.fill.shader = null
    }

    /** Open eyes: capsule / round / bar, with lids for squint, tired, bored and calm. */
    private fun open(c: Canvas, x: Float, ey: Float, s: Float, sgn: Float, mood: Mood) {
        val open = max(0.12f, 1 - m.blink)
        var ew = 5.2f * s
        var eh = 8.4f * s
        when (m.p.eyeStyle) {
            EyeStyle.ROUND -> { ew = 7.2f * s; eh = 7.2f * s }
            EyeStyle.BAR -> { ew = 3.6f * s; eh = 9.6f * s }
            EyeStyle.CAPSULE -> {}
        }
        if (mood == Mood.WIDE || mood == Mood.CURIOUS || mood == Mood.EXCITED) { ew *= 1.27f; eh *= 1.19f }
        if (mood == Mood.SQUINT) eh *= 0.36f
        eh *= open
        val rect = RectF(x - ew / 2, ey - eh / 2, x + ew / 2, ey + eh / 2)
        // Lids: how much of the eye is hidden from the top, and the slant (droopy outer corners).
        val (lid, slant) = when (mood) {
            Mood.TIRED -> 0.42f to 1.1f * sgn * m.d
            Mood.BORED -> 0.5f to 0f
            Mood.CALM -> 0.35f to 0f
            else -> 0f to 0f
        }
        c.save()
        if (lid > 0) {
            val lp = Path()
            val topY = rect.top + rect.height() * lid
            lp.moveTo(rect.left - 3 * m.d, topY - slant)
            lp.lineTo(rect.right + 3 * m.d, topY + slant)
            lp.lineTo(rect.right + 3 * m.d, rect.bottom + 6 * m.d)
            lp.lineTo(rect.left - 3 * m.d, rect.bottom + 6 * m.d)
            lp.close()
            c.clipPath(lp)
        }
        val rx = ew / 2
        c.drawRoundRect(rect, rx, min(rx, rect.height() / 2), m.fill)
        c.restore()
        if (rect.height() > 4 * m.d && lid == 0f) {
            // Catch-lights (two little sparkles when excited).
            m.fill.color = ArtColor.withAlpha(Color.WHITE, 0.85f)
            c.drawCircle(rect.left + ew * 0.32f, rect.top + rect.height() * 0.28f, 0.9f * s, m.fill)
            if (mood == Mood.EXCITED) c.drawCircle(rect.left + ew * 0.62f, rect.top + rect.height() * 0.62f, 0.55f * s, m.fill)
        }
    }

    /** The ^ / ‿ arc used for happy and closed eyes (same numbers as Notchling). */
    private fun arc(x: Float, y: Float, bulge: Float, yOff: Float, s: Float): Path {
        val p = Path()
        val y0 = y + yOff * m.d
        p.moveTo(x - 3.3f * s, y0)
        p.cubicTo(x - 1.7f * s, y0 + bulge * s, x + 1.7f * s, y0 + bulge * s, x + 3.3f * s, y0)
        return p
    }

    private fun heart(c: Canvas, x: Float, y: Float, r: Float) {
        val p = Path()
        p.moveTo(x, y + r * 0.9f)
        p.cubicTo(x - r * 1.3f, y + r * 0.1f, x - r * 0.9f, y - r * 1.1f, x, y - r * 0.35f)
        p.cubicTo(x + r * 0.9f, y - r * 1.1f, x + r * 1.3f, y + r * 0.1f, x, y + r * 0.9f)
        p.close()
        c.drawPath(p, m.fill)
    }

    /** A four-pointed sparkle. */
    private fun star(c: Canvas, x: Float, y: Float, r: Float, rot: Float) {
        val p = Path()
        for (i in 0 until 8) {
            val a = rot * 0.3f + i * PI.toFloat() / 4
            val rr = if (i % 2 == 0) r else r * 0.32f
            val px = x + cos(a) * rr
            val py = y + sin(a) * rr
            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        p.close()
        c.drawPath(p, m.fill)
    }

    private fun spiral(c: Canvas, x: Float, y: Float, r: Float, rot: Float) {
        val p = Path()
        val turns = 2.2f
        val steps = 40
        for (i in 0..steps) {
            val k = i / steps.toFloat()
            val a = rot + k * turns * 2 * PI.toFloat()
            val rr = r * k
            val px = x + cos(a) * rr
            val py = y + sin(a) * rr
            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        m.stroke.strokeWidth = 1.3f * m.d
        c.drawPath(p, m.stroke)
    }
}
