package io.github.highoncodes.pocketnotch.overlay.wings

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.RectF
import io.github.highoncodes.pocketnotch.engine.ArtColor
import io.github.highoncodes.pocketnotch.overlay.EyePose
import io.github.highoncodes.pocketnotch.overlay.Mood
import io.github.highoncodes.pocketnotch.overlay.NotchModel
import io.github.highoncodes.pocketnotch.overlay.Wing
import io.github.highoncodes.pocketnotch.prefs.ReactionMood
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** At rest: just the pill and the eyes. */
class FaceWing : Wing("face") {
    override val priority = 0
    override fun wants(m: NotchModel) = true
    override fun size(m: NotchModel) = floatArrayOf(m.w0, m.h0, m.h0 / 2)
    override fun draw(c: Canvas, m: NotchModel, pill: RectF) {}
}

/** After two quiet minutes the eyes close and a little z drifts up. */
class SleepWing : Wing("sleep") {
    override val priority = 5
    override fun wants(m: NotchModel): Boolean {
        if (m.t < m.forceSleepUntil) return true
        if (m.playing || m.activeCall != null || m.expanded) return false
        // Night schedule: doze unless the phone was just picked up / unlocked.
        if (m.night && m.t - m.lastWake > 45 && m.t - m.lastActivity > 45) return true
        // Any time: after five quiet minutes.
        return m.p.sleepWhenIdle && m.t - m.lastActivity > 300
    }
    override fun size(m: NotchModel) = floatArrayOf(m.w0 - m.dp(14f), m.h0 - m.dp(3f), (m.h0 - m.dp(3f)) / 2)
    override fun draw(c: Canvas, m: NotchModel, pill: RectF) {}
    override fun eyes(m: NotchModel, pill: RectF, e: EyePose) {
        e.mood = Mood.CLOSED
        e.lookX = 0f; e.lookY = 0f
        e.scale = 1.05f
    }
}

/** Music playing: a bobbing note on the left, a live equalizer on the right. */
class MusicWing : Wing("music") {
    override val priority = 20
    private val eq = FloatArray(5)

    override fun wants(m: NotchModel) = m.playing
    override fun size(m: NotchModel) = floatArrayOf(m.w0 + m.dp(104f), m.h0, m.h0 / 2)

    override fun draw(c: Canvas, m: NotchModel, pill: RectF) {
        val tint = m.glowTint
        val midY = m.eyeY0
        drawNote(c, m, pill.left + m.dp(24f), midY, tint)
        drawEqualizer(c, m, pill.right - m.dp(40f), midY, tint, eq)
    }

    override fun eyes(m: NotchModel, pill: RectF, e: EyePose) {
        e.lookX *= 0.5f
    }

    companion object {
        fun drawNote(c: Canvas, m: NotchModel, x: Float, y: Float, color: Int) {
            val bob = if (m.grooving) -m.beat.beat * m.dp(2.5f) else (sin(m.t * 3) * m.dp(0.8f)).toFloat()
            c.save()
            c.rotate(m.tilt.value * 57.3f * 0.6f, x, y)
            m.drawText(c, "♪", x, y + m.dp(5.5f) + bob, 15f, color, bold = true, center = true)
            c.restore()
        }

        /** Five bars from the real spectrum (or a gentle wobble when there's no signal). */
        fun drawEqualizer(c: Canvas, m: NotchModel, left: Float, midY: Float, color: Int, eq: FloatArray) {
            val spec = m.beat.spectrum
            val live = spec[2] + spec[6] + spec[10] > 0.05f
            val pick = intArrayOf(1, 4, 8, 12, 17)
            m.fill.color = color
            val height = m.dp(14f)
            for (i in eq.indices) {
                val v = if (live) {
                    val b = pick[i]
                    ((max(spec[b], spec[min(spec.size - 1, b + 1)]) - 0.25f) / 0.6f).coerceIn(0.12f, 1f)
                } else {
                    val ph = m.t * (5.2 + i * 1.3) + i * 1.7
                    (0.25 + 0.6 * abs(sin(ph) * cos(ph * 0.37 + i))).toFloat()
                }
                eq[i] += (v - eq[i]) * 0.5f
                val bh = max(m.dp(3f), height * eq[i])
                val x = left + i * m.dp(5.2f)
                c.drawRoundRect(RectF(x, midY - bh / 2, x + m.dp(3f), midY + bh / 2), m.dp(1.5f), m.dp(1.5f), m.fill)
            }
        }
    }
}

/** New track: the cover, title and artist for a few seconds. */
class TrackWing : Wing("track") {
    override val priority = 40
    override fun wants(m: NotchModel) = m.t < m.trackUntil && m.shownTrack != null

    override fun size(m: NotchModel): FloatArray {
        val w = min(m.screenW - m.dp(16f), max(m.w0 + m.dp(40f), m.dp(330f)))
        return floatArrayOf(w, m.contentPad + m.dp(66f), m.dp(if (m.island) 34f else 28f))
    }

    override fun draw(c: Canvas, m: NotchModel, pill: RectF) {
        val np = m.shownTrack ?: m.nowPlaying ?: return
        val art = RectF(pill.left + m.dp(14f), m.contentTop, pill.left + m.dp(66f), m.contentTop + m.dp(52f))
        Art.draw(c, m, np.art, art, m.dp(12f))
        val tx = art.right + m.dp(12f)
        val tw = pill.right - m.dp(64f) - tx
        m.drawText(c, if (np.appName.isEmpty()) "Now playing" else "Now playing · ${np.appName}", tx, art.top + m.dp(12f), 10.5f, GRAY, maxWidth = tw)
        m.drawText(c, np.title, tx, art.top + m.dp(31f), 15f, Color.WHITE, bold = true, maxWidth = tw)
        m.drawText(c, np.artist, tx, art.top + m.dp(48f), 12f, LIGHT, maxWidth = tw)
    }

    override fun eyes(m: NotchModel, pill: RectF, e: EyePose) {
        e.x = pill.right - m.dp(34f)
        e.y = m.contentTop + m.dp(26f)
        e.spread = m.dp(15f)
        e.scale = 1.35f
        e.lookX = -1f; e.lookY = 0.3f   // admire the cover
    }

    override fun onTap(m: NotchModel, x: Float, y: Float): Boolean {
        m.expand()
        return true
    }
}

/** A notification arrived: the eyes go wide, then curious, and look at the app's icon. */
class NotifWing : Wing("notification") {
    override val priority = 50
    override fun wants(m: NotchModel) = m.t < m.notifUntil && m.notifEvent != null && !m.expanded

    override fun size(m: NotchModel): FloatArray {
        val w = if (m.playing) m.w0 + m.dp(104f) else m.w0 + m.dp(84f)
        return floatArrayOf(w, m.h0, m.h0 / 2)
    }

    override fun draw(c: Canvas, m: NotchModel, pill: RectF) {
        val e = m.notifEvent ?: return
        val midY = m.eyeY0
        if (m.playing) MusicWing.drawNote(c, m, pill.left + m.dp(24f), midY, m.glowTint)
        // The app icon, popping in with a little overshoot.
        val age = (m.t - m.notifAt).toFloat()
        val pop = if (age < 0.35f) 0.6f + 0.4f * sin(age / 0.35f * 1.9f) / sin(1.9f) else 1f
        val size = m.dp(20f) * pop
        val cx = pill.right - m.dp(26f)
        m.fill.shader = android.graphics.RadialGradient(cx, midY, size * 1.3f, ArtColor.withAlpha(e.tint, 0.55f), Color.TRANSPARENT, android.graphics.Shader.TileMode.CLAMP)
        c.drawCircle(cx, midY, size * 1.3f, m.fill)
        m.fill.shader = null
        val r = RectF(cx - size / 2, midY - size / 2, cx + size / 2, midY + size / 2)
        val icon = e.icon
        if (icon != null) {
            c.save()
            val clip = Path().apply { addRoundRect(r, size * 0.3f, size * 0.3f, Path.Direction.CW) }
            c.clipPath(clip)
            c.drawBitmap(icon, null, r, m.bitmapPaint)
            c.restore()
        } else {
            m.fill.color = e.tint
            c.drawRoundRect(r, size * 0.3f, size * 0.3f, m.fill)
        }
    }

    override fun eyes(m: NotchModel, pill: RectF, e: EyePose) {
        val age = m.t - m.notifAt
        // A quick surprise, then the app's own reaction (editable per app in the companion app).
        e.mood = if (age < 0.6) Mood.WIDE else when (m.notifEvent?.mood) {
            ReactionMood.HAPPY -> Mood.HAPPY
            ReactionMood.WIDE -> Mood.WIDE
            ReactionMood.SQUINT -> Mood.SQUINT
            ReactionMood.HEART -> Mood.HEART
            ReactionMood.CALM -> Mood.CALM
            ReactionMood.STAR -> Mood.STAR
            else -> Mood.CURIOUS
        }
        e.lookX = 1f
        e.lookY = 0.1f
        e.tint = ArtColor.mix(m.notifEvent?.tint ?: Color.WHITE, Color.WHITE, 0.55f)
    }

    override fun glow(m: NotchModel): Pair<Int, Float> {
        val age = (m.t - m.notifAt).toFloat()
        return (m.notifEvent?.tint ?: ArtColor.DEFAULT_TINT) to max(0.2f, 0.75f - age * 0.25f)
    }
}

internal val GRAY = Color.rgb(0x9A, 0x9C, 0xA6)
internal val LIGHT = Color.rgb(0xC9, 0xCB, 0xD3)

/** Album art with a coloured shadow, cropped to fill (video thumbnails are 16:9). */
internal object Art {
    fun draw(c: Canvas, m: NotchModel, bmp: android.graphics.Bitmap?, r: RectF, radius: Float) {
        val tint = m.glowTint
        for (k in 3 downTo 1) {
            m.fill.color = ArtColor.withAlpha(tint, 0.07f + if (m.grooving) m.beat.beat * 0.05f else 0f)
            c.drawRoundRect(RectF(r.left - k * m.dp(2f), r.top - k * m.dp(1.5f), r.right + k * m.dp(2f), r.bottom + k * m.dp(2.5f)), radius + k * m.dp(2f), radius + k * m.dp(2f), m.fill)
        }
        c.save()
        c.clipPath(Path().apply { addRoundRect(r, radius, radius, Path.Direction.CW) })
        if (bmp != null && !bmp.isRecycled) {
            val s = max(r.width() / bmp.width, r.height() / bmp.height)
            val w = bmp.width * s
            val h = bmp.height * s
            c.drawBitmap(bmp, null, RectF(r.centerX() - w / 2, r.centerY() - h / 2, r.centerX() + w / 2, r.centerY() + h / 2), m.bitmapPaint)
        } else {
            m.fill.shader = android.graphics.LinearGradient(r.left, r.top, r.right, r.bottom,
                ArtColor.mix(tint, Color.BLACK, 0.2f), ArtColor.mix(tint, Color.BLACK, 0.75f), android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(r, m.fill)
            m.fill.shader = null
            m.drawText(c, "♫", r.centerX(), r.centerY() + r.height() * 0.15f, r.height() / m.d * 0.42f, Color.argb(220, 255, 255, 255), bold = true, center = true)
        }
        c.restore()
    }
}
