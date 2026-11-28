package io.github.highoncodes.pocketnotch.overlay.wings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.media.AudioManager
import io.github.highoncodes.pocketnotch.engine.ArtColor
import io.github.highoncodes.pocketnotch.overlay.EyePose
import io.github.highoncodes.pocketnotch.overlay.NotchModel
import io.github.highoncodes.pocketnotch.overlay.Wing
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Tap the notch: the full player. Art, title, artist, seekable progress, transport, volume, live BPM. */
class PlayerWing : Wing("player") {
    override val priority = 100
    private enum class Hit { NONE, PREV, PLAY, NEXT, PROGRESS, VOLUME, ART }

    private val hits = ArrayList<Pair<RectF, Hit>>()
    private var pressed = Hit.NONE
    private var scrubbing = false
    private var scrubFrac = 0f
    private val pressT = HashMap<Hit, Double>()

    override fun wants(m: NotchModel) = (m.expanded || m.t < m.forcePlayerUntil) && m.nowPlaying != null

    override fun size(m: NotchModel): FloatArray {
        val w = min(m.screenW - m.dp(16f), m.dp(360f))
        return floatArrayOf(w, m.contentPad + m.dp(158f), m.dp(if (m.island) 40f else 32f))
    }

    override fun eyes(m: NotchModel, pill: RectF, e: EyePose) {
        e.x = pill.right - m.dp(38f)
        e.y = m.contentTop + m.dp(16f)
        e.spread = m.dp(15f)
        e.scale = 1.3f
        e.lookX *= 0.4f
    }

    override fun draw(c: Canvas, m: NotchModel, pill: RectF) {
        hits.clear()
        val np = m.nowPlaying ?: return
        val tint = m.glowTint
        val top = m.contentTop

        // Background visualizer: the spectrum rising faintly from the bottom edge.
        val spec = m.beat.spectrum
        val bw = (pill.width() - m.dp(36f)) / spec.size
        for (i in spec.indices) {
            val bh = max(0f, (spec[i] - 0.2f) / 0.8f) * m.dp(44f)
            if (bh < 1) continue
            m.fill.color = ArtColor.withAlpha(tint, 0.09f + 0.08f * spec[i])
            val x = pill.left + m.dp(18f) + i * bw
            c.drawRoundRect(RectF(x + 1, pill.bottom - bh, x + bw - m.dp(2.5f), pill.bottom + m.dp(4f)), m.dp(2f), m.dp(2f), m.fill)
        }

        // Art (tap = play/pause), breathing with the beat.
        val art = RectF(pill.left + m.dp(16f), top, pill.left + m.dp(88f), top + m.dp(72f))
        val k = if (m.grooving) m.beat.beat * 0.03f else 0f
        val ins = art.width() * -k / 2
        Art.draw(c, m, np.art, RectF(art.left + ins, art.top + ins, art.right - ins, art.bottom - ins), m.dp(16f))
        hits.add(art to Hit.ART)

        val tx = art.right + m.dp(14f)
        val tw = pill.right - m.dp(74f) - tx
        m.drawText(c, np.title, tx, top + m.dp(20f), 16f, Color.WHITE, bold = true, maxWidth = tw)
        m.drawText(c, np.artist, tx, top + m.dp(40f), 12.5f, LIGHT, maxWidth = tw + m.dp(40f))

        // Chips: source app and live tempo.
        var chipX = tx
        if (np.appName.isNotEmpty()) chipX = chip(c, m, np.appName, chipX, top + m.dp(50f), GRAY, 0f, pill.right - m.dp(12f))
        if (m.beat.tempoLocked && m.beat.grooving && !m.beat.simulated) {
            chipX = chip(c, m, "♪ ${m.beat.bpm.roundToInt()} BPM", chipX, top + m.dp(50f), ArtColor.mix(tint, Color.WHITE, 0.3f), m.beat.beat, pill.right - m.dp(12f))
        }
        if (m.beat.hyped) chip(c, m, "⚡ DROP", chipX, top + m.dp(50f), Color.rgb(0xFF, 0xB0, 0x40), m.beat.beat, pill.right - m.dp(12f))

        // Progress.
        val py = top + m.dp(90f)
        val bar = RectF(pill.left + m.dp(18f), py, pill.right - m.dp(18f), py + m.dp(4f))
        val frac = if (scrubbing) scrubFrac else np.progress
        val thick = if (scrubbing) m.dp(6f) else m.dp(4f)
        val barR = RectF(bar.left, bar.centerY() - thick / 2, bar.right, bar.centerY() + thick / 2)
        m.fill.color = ArtColor.withAlpha(Color.WHITE, 0.16f)
        c.drawRoundRect(barR, thick / 2, thick / 2, m.fill)
        if (np.durationMs > 0) {
            val fillR = RectF(barR.left, barR.top, barR.left + max(thick, barR.width() * frac), barR.bottom)
            m.fill.shader = LinearGradient(fillR.left, 0f, fillR.right, 0f, ArtColor.mix(tint, Color.WHITE, 0.25f), tint, Shader.TileMode.CLAMP)
            c.drawRoundRect(fillR, thick / 2, thick / 2, m.fill)
            m.fill.shader = null
            if (scrubbing) {
                m.fill.color = Color.WHITE
                c.drawCircle(fillR.right, barR.centerY(), m.dp(7f), m.fill)
            }
            if (np.canSeek) hits.add(RectF(bar.left - m.dp(8f), py - m.dp(14f), bar.right + m.dp(8f), py + m.dp(16f)) to Hit.PROGRESS)
            val pos = if (scrubbing) (np.durationMs * frac).toLong() else np.position
            m.drawText(c, fmt(pos), bar.left, py + m.dp(18f), 10f, GRAY)
            val rem = "-" + fmt(np.durationMs - pos)
            m.drawText(c, rem, bar.right - m.textWidth(rem, 10f), py + m.dp(18f), 10f, GRAY)
        }

        // Transport.
        val cy = top + m.dp(128f)
        val cx = pill.centerX()
        button(c, m, Hit.PREV, cx - m.dp(62f), cy, m.dp(18f), false) { x, y -> skipGlyph(c, m, x, y, -1f) }
        button(c, m, Hit.PLAY, cx, cy, m.dp(22f), true) { x, y -> if (np.playing) pauseGlyph(c, m, x, y) else playGlyph(c, m, x, y) }
        button(c, m, Hit.NEXT, cx + m.dp(62f), cy, m.dp(18f), false) { x, y -> skipGlyph(c, m, x, y, 1f) }

        // Volume (media stream).
        val am = m.context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxV = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val v = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxV
        val vol = RectF(pill.right - m.dp(76f), cy - m.dp(3f), pill.right - m.dp(20f), cy + m.dp(3f))
        if (vol.left > cx + m.dp(86f)) {
            m.fill.color = ArtColor.withAlpha(Color.WHITE, 0.16f)
            c.drawRoundRect(vol, m.dp(3f), m.dp(3f), m.fill)
            m.fill.color = if (pressed == Hit.VOLUME) Color.WHITE else LIGHT
            c.drawRoundRect(RectF(vol.left, vol.top, vol.left + max(m.dp(6f), vol.width() * v), vol.bottom), m.dp(3f), m.dp(3f), m.fill)
            hits.add(RectF(vol.left - m.dp(10f), cy - m.dp(16f), vol.right + m.dp(10f), cy + m.dp(16f)) to Hit.VOLUME)
        }

        // Beat dots: one lights per beat in the bar.
        if (m.beat.grooving && cx - m.dp(86f) > pill.left + m.dp(64f)) {
            for (i in 0 until 4) {
                val on = m.beat.beatCount % 4 == i
                val rr = if (on) m.dp(3.4f) + m.beat.beat * m.dp(1.6f) else m.dp(2.4f)
                m.fill.color = if (on) tint else ArtColor.withAlpha(Color.WHITE, 0.22f)
                c.drawCircle(pill.left + m.dp(26f) + i * m.dp(12f), cy, rr, m.fill)
            }
        }
    }

    private fun chip(c: Canvas, m: NotchModel, label: String, x: Float, y: Float, color: Int, pulse: Float, limit: Float): Float {
        val w = m.textWidth(label, 10f, true) + m.dp(14f)
        if (x + w > limit) return x
        val r = RectF(x, y, x + w, y + m.dp(18f))
        m.fill.color = ArtColor.withAlpha(color, 0.14f + pulse * 0.12f)
        c.drawRoundRect(r, m.dp(9f), m.dp(9f), m.fill)
        m.drawText(c, label, x + m.dp(7f), y + m.dp(12.5f), 10f, color, bold = true)
        return r.right + m.dp(6f)
    }

    private inline fun button(c: Canvas, m: NotchModel, hit: Hit, x: Float, y: Float, radius: Float, filled: Boolean, glyph: (Float, Float) -> Unit) {
        hits.add(RectF(x - radius - m.dp(6f), y - radius - m.dp(6f), x + radius + m.dp(6f), y + radius + m.dp(6f)) to hit)
        val since = m.t - (pressT[hit] ?: -10.0)
        val s = if (pressed == hit) 0.86f else if (since < 0.25) (0.86f + 0.14f * (since / 0.25).toFloat()) else 1f
        c.save()
        c.scale(s, s, x, y)
        if (filled) {
            m.fill.color = Color.WHITE
            c.drawCircle(x, y, radius, m.fill)
        } else if (pressed == hit) {
            m.fill.color = ArtColor.withAlpha(Color.WHITE, 0.12f)
            c.drawCircle(x, y, radius, m.fill)
        }
        glyph(x, y)
        c.restore()
    }

    private fun playGlyph(c: Canvas, m: NotchModel, x: Float, y: Float) {
        val d = m.d
        val p = Path().apply { moveTo(x - 5 * d, y - 8 * d); lineTo(x + 9 * d, y); lineTo(x - 5 * d, y + 8 * d); close() }
        m.fill.color = Color.BLACK
        m.stroke.color = Color.BLACK; m.stroke.strokeWidth = 2.5f * d
        c.drawPath(p, m.fill); c.drawPath(p, m.stroke)
    }

    private fun pauseGlyph(c: Canvas, m: NotchModel, x: Float, y: Float) {
        val d = m.d
        m.fill.color = Color.BLACK
        c.drawRoundRect(RectF(x - 6.5f * d, y - 8 * d, x - 1.9f * d, y + 8 * d), 1.6f * d, 1.6f * d, m.fill)
        c.drawRoundRect(RectF(x + 1.9f * d, y - 8 * d, x + 6.5f * d, y + 8 * d), 1.6f * d, 1.6f * d, m.fill)
    }

    private fun skipGlyph(c: Canvas, m: NotchModel, x: Float, y: Float, dir: Float) {
        val d = m.d
        m.fill.color = Color.WHITE
        m.stroke.color = Color.WHITE; m.stroke.strokeWidth = 2f * d
        for (off in floatArrayOf(-7f, 0f)) {
            val p = Path().apply {
                moveTo(x + dir * off * d, y - 6.5f * d); lineTo(x + dir * (off + 8) * d, y); lineTo(x + dir * off * d, y + 6.5f * d); close()
            }
            c.drawPath(p, m.fill); c.drawPath(p, m.stroke)
        }
    }

    // ---- Touch ----

    private fun hitAt(x: Float, y: Float): Hit = hits.lastOrNull { it.first.contains(x, y) }?.second ?: Hit.NONE

    private fun fraction(h: Hit, x: Float): Float {
        val r = hits.firstOrNull { it.second == h }?.first ?: return 0f
        val inset = r.width() * 0.04f + 1
        return ((x - r.left - inset) / (r.width() - 2 * inset)).coerceIn(0f, 1f)
    }

    override fun onDown(m: NotchModel, x: Float, y: Float): Boolean {
        pressed = hitAt(x, y)
        if (pressed == Hit.PROGRESS) { scrubbing = true; scrubFrac = fraction(Hit.PROGRESS, x) }
        if (pressed == Hit.VOLUME) setVolume(m, fraction(Hit.VOLUME, x))
        return pressed != Hit.NONE
    }

    override fun onMove(m: NotchModel, x: Float, y: Float) {
        m.lastInteraction = m.t
        if (scrubbing) scrubFrac = fraction(Hit.PROGRESS, x)
        if (pressed == Hit.VOLUME) setVolume(m, fraction(Hit.VOLUME, x))
    }

    override fun onUp(m: NotchModel, x: Float, y: Float) {
        m.lastInteraction = m.t
        val at = hitAt(x, y)
        if (scrubbing) m.media.seek(scrubFrac)
        else if (pressed != Hit.NONE && at == pressed) {
            pressT[pressed] = m.t
            when (pressed) {
                Hit.PLAY, Hit.ART -> { m.media.playPause(); m.bounce.velocity += 40f }
                Hit.NEXT -> m.media.next()
                Hit.PREV -> m.media.previous()
                else -> {}
            }
        }
        scrubbing = false
        pressed = Hit.NONE
    }

    private fun setVolume(m: NotchModel, f: Float) {
        val am = m.context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxV = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, (f * maxV).roundToInt(), 0)
    }

    private fun fmt(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }
}
