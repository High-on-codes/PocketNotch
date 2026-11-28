package io.github.highoncodes.pocketnotch.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import io.github.highoncodes.pocketnotch.CallInfo
import io.github.highoncodes.pocketnotch.NotchHub
import io.github.highoncodes.pocketnotch.NotifEvent
import io.github.highoncodes.pocketnotch.NowPlaying
import io.github.highoncodes.pocketnotch.Settings
import io.github.highoncodes.pocketnotch.audio.AudioTap
import io.github.highoncodes.pocketnotch.engine.ArtColor
import io.github.highoncodes.pocketnotch.engine.BeatEngine
import io.github.highoncodes.pocketnotch.engine.Spring
import io.github.highoncodes.pocketnotch.media.MediaMonitor
import io.github.highoncodes.pocketnotch.overlay.wings.CallWing
import io.github.highoncodes.pocketnotch.overlay.wings.FaceWing
import io.github.highoncodes.pocketnotch.overlay.wings.MusicWing
import io.github.highoncodes.pocketnotch.overlay.wings.NotifWing
import io.github.highoncodes.pocketnotch.overlay.wings.PlayerWing
import io.github.highoncodes.pocketnotch.overlay.wings.SleepWing
import io.github.highoncodes.pocketnotch.overlay.wings.TrackWing
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * The notch's brain: picks a wing, runs every spring, reacts to beats, drops, notifications and
 * calls, and draws. Everything is in screen pixels. [IslandView] draws the pill (the touchable
 * window) and [FxView] draws glow, shockwaves and particles (a click-through window behind it).
 */
class NotchModel(val context: Context, val tap: AudioTap, val beat: BeatEngine, val media: MediaMonitor) : NotchHub.Listener {
    val settings = Settings(context)
    val d = context.resources.displayMetrics.density
    fun dp(v: Float) = v * d

    // ---- Geometry (set by the service from the display and its cutout) ----
    var screenW = context.resources.displayMetrics.widthPixels.toFloat()
    var cx = screenW / 2
    var h0 = dp(30f)          // compact height
    var w0 = dp(124f)         // compact width
    var spread0 = dp(20f)     // eye spacing when compact
    var eyeY0 = dp(15f)
    var hole: RectF? = null   // camera cutout we wrap around, if any
    var contentTop = dp(14f)  // below the camera area, for expanded layouts

    fun setGeometry(screenWidth: Int, statusBar: Int, cutout: Rect?) {
        screenW = screenWidth.toFloat()
        val c = cutout?.let { RectF(it) }
        val centered = c != null && c.top <= dp(4f) && abs(c.centerX() - screenW / 2) < dp(48f) && c.width() < screenW * 0.4f
        if (centered) {
            hole = c
            cx = c.centerX()
            h0 = max(c.bottom + dp(5f), dp(26f))
            spread0 = c.width() + dp(20f)
            w0 = spread0 + dp(56f)
            eyeY0 = c.centerY()
            contentTop = c.bottom + dp(6f)
        } else {
            hole = null
            cx = screenW / 2
            h0 = max(dp(30f), statusBar * 0.95f)
            spread0 = dp(20f)
            w0 = dp(124f)
            eyeY0 = h0 / 2
            contentTop = dp(14f)
        }
    }

    // ---- Wings (features) ----
    val player = PlayerWing()
    val call = CallWing()
    val notif = NotifWing()
    val track = TrackWing()
    val music = MusicWing()
    val face = FaceWing()
    val sleep = SleepWing()
    /** Every feature the notch can show. Add new wings here. */
    val wings: List<Wing> = listOf(player, call, notif, track, music, sleep, face).sortedByDescending { it.priority }

    var wing: Wing = face; private set
    var contentWing: Wing = face; private set
    var contentAlpha = 1f; private set

    // ---- State ----
    var t = 0.0; private set
    var lastActivity = 0.0
    var expanded = false
    var expandedAt = 0.0
    var lastInteraction = 0.0
    var forcePlayerUntil = -1.0
    var hidden = false          // fullscreen app / landscape
    var fade = 1f; private set
    var screenOn = true

    val nowPlaying: NowPlaying? get() = NotchHub.nowPlaying
    val playing get() = nowPlaying?.playing == true
    val activeCall: CallInfo? get() = if (settings.calls || NotchHub.demoCall != null) NotchHub.call else null

    var shownTrack: NowPlaying? = null
    var trackUntil = -1.0
    var notifEvent: NotifEvent? = null
    var notifAt = -10.0
    var notifUntil = -1.0

    // Shape springs
    val w = Spring(w0)
    val h = Spring(h0)
    val r = Spring(dp(15f))
    val bounce = Spring(0f, 210f, 14f)
    var shake = 0f

    // Eyes
    val eyeX = Spring(cx)
    val eyeY = Spring(eyeY0)
    val eyeSpread = Spring(spread0)
    val eyeScale = Spring(1.2f)
    val tilt = Spring(0f, 140f, 13f)
    var squish = 0f
    var lookX = 0f
    var lookY = 0f
    private var blink = 0f
    private var blinkStart = -1.0
    private var nextBlink = 2.0
    private var nextGlance = 6.0
    private var glance: Triple<Float, Float, Double>? = null
    val pose = EyePose()

    // Groove
    private var lastBeatCount = 0
    private var lastDropCount = 0
    var dropUntil = -1.0
    private var hueShift = 0f
    var tint = ArtColor.DEFAULT_TINT; private set

    // Particles & rings
    private enum class Kind { NOTE, CONFETTI, ZZZ }
    private class Particle(
        val kind: Kind, var x: Float, var y: Float, var vx: Float, var vy: Float,
        val color: Int, val spin: Float, val life: Float, val size: Float, val glyph: String,
    ) {
        var age = 0f
        var rot = 0f
    }

    private val particles = ArrayList<Particle>()
    private class Ring(var age: Float, val strength: Float, val color: Int)
    private val rings = ArrayList<Ring>()

    init {
        NotchHub.addListener(this)
    }

    fun dispose() = NotchHub.removeListener(this)

    // ---- Hub events ----

    override fun onTrackChanged(np: NowPlaying) {
        beat.resetListening()
        if (!settings.trackCard && NotchHub.demoPlaying == null) return
        shownTrack = np
        trackUntil = t + 4.2
        bounce.velocity += 160f
        lastActivity = t
    }

    override fun onNotification(e: NotifEvent) {
        if (!screenOn) return
        notifEvent = e
        notifAt = t
        notifUntil = t + 3.2
        bounce.velocity += 150f
        rings.add(Ring(0f, 0.7f, e.tint))
        lastActivity = t
    }

    override fun onCallChanged(call: CallInfo?) {
        bounce.velocity += 120f
        lastActivity = t
    }

    // ---- Derived ----

    /** Music is playing and we're in a wing that dances. */
    val grooving: Boolean
        get() = playing && beat.grooving && (wing === music || wing === track || wing === player || wing === notif)

    val glowTint: Int
        get() {
            if (hueShift < 0.001f) return tint
            val hyped = ArtColor.hue(ArtColor.hueOf(tint) + hueShift * 360f)
            return ArtColor.mix(tint, hyped, min(1f, hueShift * 4))
        }

    val islandRect: RectF
        get() {
            val ww = max(dp(40f), w.value)
            val hh = max(dp(16f), h.value + bounce.value * 0.6f * d)
            return RectF(cx - ww / 2 + shake, 0f, cx + ww / 2 + shake, hh)
        }

    /** Where the touchable window must be (screen px), or null when the notch shouldn't take touches. */
    fun windowRect(): RectF? {
        if (hidden || fade < 0.5f) return null
        val target = wing.size(this)
        val cur = islandRect
        val tw = max(target[0], cur.width()) + dp(20f)
        val th = max(target[1], cur.height()) + dp(12f)   // a small band under the pill is easier to hit
        return RectF(cx - tw / 2, 0f, cx + tw / 2, th)
    }

    val calm: Boolean
        get() = !playing && particles.isEmpty() && rings.isEmpty() && !expanded && wing === contentWing &&
            w.settled(wing.size(this)[0]) && h.settled(wing.size(this)[1]) && abs(bounce.value) < 0.5f &&
            NotchHub.demoPlaying == null && activeCall == null

    // ---- Frame ----

    fun tick(dt: Float) {
        t += dt
        if (playing) {
            if (settings.audioReactive && NotchHub.demoPlaying == null) tap.start()
            lastActivity = t
        }
        beat.fallbackBpm = if (playing && (!settings.audioReactive || tap.looksBlocked(playing))) 120.0 else null
        beat.update(dt)
        if (expanded && t - lastInteraction > 10 && t > forcePlayerUntil) collapse()
        if (expanded && nowPlaying == null) collapse()

        // Pick the wing.
        val next = wings.first { it.wants(this) }
        if (next !== wing) {
            if (wing === sleep) bounce.velocity += 120f
            wing = next
        }

        // Tint: from the album art; rainbow-shifts while hyped.
        val target = nowPlaying?.tint ?: ArtColor.DEFAULT_TINT
        tint = ArtColor.mix(tint, target, min(1f, dt * 3))
        hueShift = if (beat.hyped) hueShift + dt * 0.35f else hueShift * max(0f, 1 - dt * 2)

        // Beats & drops.
        val groove = grooving
        if (beat.beatCount != lastBeatCount) {
            lastBeatCount = beat.beatCount
            if (groove) onBeat()
        }
        if (beat.dropCount != lastDropCount) {
            lastDropCount = beat.dropCount
            if (playing) onDrop()
        }

        // Morph.
        val g = wing.size(this)
        val hype = if (beat.hyped) 1.6f else 1f
        val pulseW = if (groove) beat.beat * dp(if (wing === player) 3f else 7f) * hype else 0f
        val pulseH = if (groove) beat.beat * dp(if (wing === player) 1f else 2f) * hype else 0f
        w.step(g[0] + pulseW, dt)
        h.step(g[1] + pulseH, dt)
        r.step(g[2], dt)
        bounce.step(0f, dt)
        shake = if (beat.dropPulse > 0.3f && playing) (sin(t * 70) * dp(4f) * (beat.dropPulse - 0.3f)).toFloat() else 0f

        // Content cross-fade.
        if (contentWing !== wing) {
            contentAlpha -= dt * 9
            if (contentAlpha <= 0) {
                contentAlpha = 0f
                contentWing = wing
            }
        } else if (abs(w.value - g[0]) < dp(18f) && abs(h.value - g[1]) < dp(10f)) {
            contentAlpha = min(1f, contentAlpha + dt * 6)
        }

        // Hide for fullscreen apps / landscape.
        fade += ((if (hidden) 0f else 1f) - fade) * min(1f, dt * 8)

        updateEyes(dt, groove)
        updateParticles(dt)
    }

    private fun onBeat() {
        val hyped = beat.hyped
        bounce.velocity += if (wing === player) 25f else if (hyped) 130f else 60f
        val strong = beat.beatCount % 4 == 0 || beat.beatStrength > 1.4f || hyped
        if (strong) {
            spawnNotes(if (hyped) 2 else 1)
            rings.add(Ring(0f, if (hyped) 1f else 0.6f, glowTint))
        }
    }

    private fun onDrop() {
        dropUntil = t + 0.9
        bounce.velocity += 420f
        spawnNotes(12)
        burstConfetti(30)
        rings.add(Ring(0f, 1.6f, glowTint))
        rings.add(Ring(-0.12f, 1.2f, glowTint))
    }

    // ---- Touch (screen px) ----

    fun onTap(x: Float, y: Float) {
        lastInteraction = t
        lastActivity = t
        if (wing.onTap(this, x, y)) return
        if (nowPlaying != null) expand() else poke()
    }

    fun expand() {
        if (nowPlaying == null) return
        expanded = true
        expandedAt = t
        lastInteraction = t
        trackUntil = -1.0
    }

    fun collapse() {
        expanded = false
        forcePlayerUntil = -1.0
    }

    fun poke() {
        happyUntil = t + 1.6
        bounce.velocity += 220f
    }

    var happyUntil = -1.0

    // ---- Eyes ----

    private fun updateEyes(dt: Float, groove: Boolean) {
        val isl = islandRect
        pose.x = cx; pose.y = eyeY0; pose.spread = spread0; pose.scale = 1.2f
        pose.lookX = 0f; pose.lookY = 0f; pose.mood = null; pose.tint = null
        // Idle glances around.
        if (t > nextGlance) {
            glance = Triple(Random.nextFloat() * 2 - 1, Random.nextFloat() * 0.8f, t + 1.1)
            nextGlance = t + 5 + Random.nextDouble() * 7
        }
        glance?.let { (gx, gy, until) -> if (t < until) { pose.lookX = gx; pose.lookY = gy } else glance = null }
        wing.eyes(this, isl, pose)

        var ey = pose.y
        var scale = pose.scale
        val hype = if (beat.hyped) 1.6f else 1f
        if (groove) {
            ey -= beat.beat * dp(3.4f) * hype                         // nod on the beat
            scale *= 1 + beat.beat * 0.08f * hype + if (t < dropUntil) 0.35f else 0f
            val side = if (beat.beatCount % 2 == 0) 1f else -1f       // sway each beat
            tilt.step(side * 0.14f * hype, dt)
            squish = beat.beat * hype
        } else {
            tilt.step(if (pose.mood == Mood.CURIOUS) 0.12f * pose.lookX else 0f, dt)
            squish *= max(0f, 1 - dt * 12)
            if (wing === sleep) ey += (sin(t * 1.6) * dp(0.8f)).toFloat()   // breathing
        }
        eyeX.step(pose.x + lookX * dp(3f), dt)
        eyeY.step(ey + lookY * dp(1.2f), dt)
        eyeSpread.step(pose.spread, dt)
        eyeScale.step(scale, dt)
        lookX += (pose.lookX - lookX) * min(1f, dt * 10)
        lookY += (pose.lookY - lookY) * min(1f, dt * 10)

        // Blinks.
        if (t > nextBlink && blinkStart < 0) blinkStart = t
        if (blinkStart >= 0) {
            val p = (t - blinkStart) / 0.14
            if (p >= 1) {
                blink = 0f; blinkStart = -1.0
                nextBlink = t + if (Random.nextFloat() < 0.2f) 0.22 else 2.5 + Random.nextDouble() * 3.5
            } else blink = sin(p * PI).toFloat()
        }
    }

    val mood: Mood
        get() {
            pose.mood?.let { return it }
            if (t < dropUntil && playing) return Mood.WIDE
            if (grooving) {
                // Vibing: shut in bliss most of the time, opening every couple of bars.
                return if (beat.hyped || beat.beatCount % 8 < 6) Mood.HAPPY else Mood.NORMAL
            }
            if (t < happyUntil) return Mood.HAPPY
            return Mood.NORMAL
        }

    private val white = Color.rgb(0xF7, 0xF7, 0xFA)
    val eyeTint: Int
        get() = pose.tint ?: when {
            wing === sleep -> Color.rgb(0xB8, 0xBC, 0xC8)
            playing -> ArtColor.mix(glowTint, white, 0.55f)
            else -> white
        }

    // ---- Particles ----

    private fun spawnNotes(count: Int) {
        val isl = islandRect
        repeat(count) {
            val side = if (Random.nextBoolean()) -1f else 1f
            val size = dp(11f + Random.nextFloat() * 6)
            particles.add(
                Particle(
                    Kind.NOTE, isl.centerX() + side * isl.width() * (0.2f + Random.nextFloat() * 0.25f), isl.bottom + dp(2f),
                    side * dp(15f + Random.nextFloat() * 40), dp(20f + Random.nextFloat() * 26),
                    glowTint, Random.nextFloat() * 3 - 1.5f, 1.8f, size, if (size > dp(14f)) "♫" else "♪",
                )
            )
        }
    }

    fun burstConfetti(count: Int) {
        val isl = islandRect
        val palette = intArrayOf(glowTint, 0xFFFFD14A.toInt(), 0xFF4AE3FF.toInt(), 0xFF9B6BFF.toInt(), 0xFF5BF28C.toInt(), 0xFFFF6BB5.toInt())
        repeat(count) {
            val a = PI * (0.05 + Random.nextDouble() * 0.9)
            val speed = dp(120f + Random.nextFloat() * 220)
            particles.add(
                Particle(
                    Kind.CONFETTI, isl.centerX() + (Random.nextFloat() - 0.5f) * isl.width() * 0.6f, isl.bottom - dp(4f),
                    (cos(a) * speed).toFloat(), (sin(a) * speed * 0.6).toFloat(),
                    palette[Random.nextInt(palette.size)], (Random.nextFloat() - 0.5f) * 18, 1.6f + Random.nextFloat() * 0.6f,
                    dp(4f + Random.nextFloat() * 4), "",
                )
            )
        }
    }

    private fun updateParticles(dt: Float) {
        if (wing === sleep && Random.nextFloat() < dt * 0.45f) {
            val isl = islandRect
            particles.add(Particle(Kind.ZZZ, isl.right - dp(8f), isl.bottom - dp(2f), dp(14f), dp(14f), Color.rgb(0xB8, 0xBC, 0xC8), 0f, 2.2f, dp(9f), "z"))
        }
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.age += dt
            when (p.kind) {
                Kind.CONFETTI -> { p.vy += dp(300f) * dt; p.vx *= 0.4f.pow(dt) }
                Kind.NOTE -> p.vx += (sin(p.age * 6.0) * dp(40f) * dt).toFloat()
                Kind.ZZZ -> p.vx = (sin(p.age * 3.0) * dp(12f)).toFloat()
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.rot += p.spin * dt
            if (p.age > p.life || p.y > dp(320f)) it.remove()
        }
        val ri = rings.iterator()
        while (ri.hasNext()) {
            val r = ri.next()
            r.age += dt
            if (r.age > 0.7f) ri.remove()
        }
    }

    // ---- Drawing ----

    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val black = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }

    /** Notch outline: flat top flush with the screen edge, little inverse "ears", round bottom. */
    fun shape(rc: RectF, radius: Float, ear: Float = dp(7f), out: Path = path): Path {
        val rr = max(2f, min(radius, min(rc.height() - 1, rc.width() / 2)))
        val s = ear
        out.reset()
        out.moveTo(rc.left - s, rc.top)
        out.cubicTo(rc.left - s * 0.2f, rc.top, rc.left, rc.top + s * 0.2f, rc.left, rc.top + s)
        out.lineTo(rc.left, rc.bottom - rr)
        out.cubicTo(rc.left, rc.bottom - rr * 0.45f, rc.left + rr * 0.45f, rc.bottom, rc.left + rr, rc.bottom)
        out.lineTo(rc.right - rr, rc.bottom)
        out.cubicTo(rc.right - rr * 0.45f, rc.bottom, rc.right, rc.bottom - rr * 0.45f, rc.right, rc.bottom - rr)
        out.lineTo(rc.right, rc.top + s)
        out.cubicTo(rc.right, rc.top + s * 0.2f, rc.right + s * 0.2f, rc.top, rc.right + s, rc.top)
        out.close()
        return out
    }

    private fun glowNow(): Pair<Int, Float> {
        wing.glow(this)?.let { return it }
        if (wing === sleep) return glowTint to 0f
        val i = if (playing) 0.35f + beat.bass * 0.5f + beat.beat * 0.35f + beat.dropPulse * 0.8f else 0f
        return glowTint to i
    }

    /** Glow, shockwaves and particles: the click-through window behind the pill. */
    fun drawFx(c: Canvas) {
        if (fade < 0.02f) return
        val isl = islandRect
        val (gc, intensity) = glowNow()
        val tmp = Path()
        if (intensity > 0.01f) {
            val layers = 9
            for (k in layers downTo 1) {
                val grow = k * dp(2.4f)
                val a = intensity * 0.085f * (1 - (k - 1) / layers.toFloat()).pow(1.6f) * fade
                fill.color = ArtColor.withAlpha(gc, a)
                c.drawPath(shape(RectF(isl.left - grow, isl.top, isl.right + grow, isl.bottom + grow), r.value + grow, dp(7f), tmp), fill)
            }
        }
        for (ring in rings) {
            if (ring.age < 0) continue
            val p = ring.age / 0.7f
            val grow = dp(4f) + p * dp(30f) * ring.strength
            stroke.color = ArtColor.withAlpha(ring.color, 0.6f * (1 - p).pow(2) * min(1f, ring.strength) * fade)
            stroke.strokeWidth = dp(2.2f) * (1 - p) + dp(0.4f)
            c.drawPath(shape(RectF(isl.left - grow, isl.top, isl.right + grow, isl.bottom + grow), r.value + grow, dp(7f), tmp), stroke)
        }
        for (p in particles) {
            val a = min(1f, 2 * (1 - p.age / p.life)) * fade
            when (p.kind) {
                Kind.NOTE, Kind.ZZZ -> {
                    c.save()
                    c.rotate(if (p.kind == Kind.NOTE) ((sin(p.age * 5.0) * 0.35 + p.spin * 0.2) * 57.3).toFloat() else 0f, p.x, p.y)
                    if (p.kind == Kind.NOTE) {
                        fill.shader = RadialGradient(p.x, p.y, p.size * 0.8f, ArtColor.withAlpha(p.color, 0.35f * a), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                        c.drawCircle(p.x, p.y, p.size * 0.8f, fill)
                        fill.shader = null
                    }
                    text.textSize = p.size
                    text.typeface = Typeface.DEFAULT_BOLD
                    text.color = ArtColor.withAlpha(if (p.kind == Kind.NOTE) ArtColor.mix(p.color, Color.WHITE, 0.3f) else p.color, a)
                    text.textAlign = Paint.Align.CENTER
                    c.drawText(p.glyph, p.x, p.y + p.size * 0.35f, text)
                    text.textAlign = Paint.Align.LEFT
                    c.restore()
                }
                Kind.CONFETTI -> {
                    c.save()
                    c.translate(p.x, p.y)
                    c.rotate(p.rot * 57.3f)
                    c.scale(1f, abs(cos(p.rot * 0.7f)) + 0.2f)
                    fill.color = ArtColor.withAlpha(p.color, a)
                    c.drawRect(-p.size / 2, -p.size * 0.35f, p.size / 2, p.size * 0.35f, fill)
                    c.restore()
                }
            }
        }
    }

    /** The pill, its content and the eyes: the touchable window. */
    fun drawIsland(c: Canvas) {
        if (fade < 0.02f) return
        val isl = islandRect
        val sc = c.saveLayerAlpha(null, (fade * 255).toInt())
        val p = shape(isl, r.value)
        c.drawPath(p, black)
        val (gc, intensity) = glowNow()
        if (intensity > 0.01f) {
            // Hairline rim lit by the music.
            stroke.color = ArtColor.withAlpha(gc, min(0.6f, intensity * 0.45f))
            stroke.strokeWidth = dp(1f)
            c.drawPath(shape(RectF(isl.left + dp(0.5f), isl.top - 1, isl.right - dp(0.5f), isl.bottom - dp(0.5f)), r.value - dp(0.5f), dp(7f), Path()), stroke)
        }
        c.save()
        c.clipPath(p)
        val ca = c.saveLayerAlpha(isl, (contentAlpha * 255).toInt())
        contentWing.draw(c, this, isl)
        c.restoreToCount(ca)
        drawEyes(c)
        c.restore()
        c.restoreToCount(sc)
    }

    private fun drawEyes(c: Canvas) {
        val s = eyeScale.value * d
        val ex = eyeX.value
        val ey = eyeY.value
        val spread = eyeSpread.value
        val tintE = eyeTint
        val m = mood
        c.save()
        if (abs(tilt.value) > 0.001f || squish > 0.01f) {
            // Head-nod sway and a squish on every beat.
            c.rotate(tilt.value * 57.2958f, ex, ey)
            c.scale(1 + squish * 0.14f, 1 - squish * 0.22f, ex, ey)
        }
        for (sgn in floatArrayOf(-1f, 1f)) {
            val x = ex + sgn * spread / 2
            // Soft glow behind each eye.
            val gr = (if (m == Mood.WIDE || m == Mood.CURIOUS) 9f else 7f) * s
            fill.shader = RadialGradient(x, ey, gr * 1.15f, ArtColor.withAlpha(tintE, 0.55f), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawCircle(x, ey, gr * 1.15f, fill)
            fill.shader = null
            stroke.color = tintE
            when (m) {
                Mood.CLOSED -> { stroke.strokeWidth = 1.7f * s; c.drawPath(arc(x, ey, 2.2f, -0.4f, s), stroke) }
                Mood.HAPPY -> { stroke.strokeWidth = 1.9f * s; c.drawPath(arc(x, ey, -4.2f, 1.6f, s), stroke) }
                else -> {
                    val open = max(0.12f, 1 - blink)
                    var ew = 5.2f * s
                    var eh = 8.4f * s * open
                    if (m == Mood.WIDE || m == Mood.CURIOUS) { ew = 6.6f * s; eh = 10f * s * open }
                    var top = ey - eh / 2
                    if (m == Mood.CALM) top = ey - eh * 0.1f          // relaxed, half-lidded
                    fill.color = tintE
                    val rr = RectF(x - ew / 2, top, x + ew / 2, ey + eh / 2)
                    c.drawRoundRect(rr, ew / 2, min(ew / 2, rr.height() / 2), fill)
                    if (rr.height() > 4 * d) {
                        // Tiny catch-light.
                        fill.color = ArtColor.withAlpha(Color.WHITE, 0.85f)
                        c.drawCircle(rr.left + ew * 0.32f, rr.top + rr.height() * 0.28f, 0.9f * s, fill)
                    }
                }
            }
        }
        c.restore()
    }

    /** The ^ / ‿ arc used for happy and closed eyes (same numbers as Notchling). */
    private fun arc(x: Float, y: Float, bulge: Float, yOff: Float, s: Float): Path {
        val p = Path()
        val y0 = y + yOff * d
        p.moveTo(x - 3.3f * s, y0)
        p.cubicTo(x - 1.7f * s, y0 + bulge * s, x + 1.7f * s, y0 + bulge * s, x + 3.3f * s, y0)
        return p
    }

    // ---- Text helpers for wings ----

    fun drawText(c: Canvas, s: String, x: Float, baseline: Float, sizeSp: Float, color: Int, bold: Boolean = false, maxWidth: Float = 0f, center: Boolean = false) {
        setFont(sizeSp, bold)
        text.color = color
        val str = if (maxWidth > 0) TextUtils.ellipsize(s, text, maxWidth, TextUtils.TruncateAt.END).toString() else s
        text.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        c.drawText(str, x, baseline, text)
        text.textAlign = Paint.Align.LEFT
    }

    fun textWidth(s: String, sizeSp: Float, bold: Boolean = false): Float {
        setFont(sizeSp, bold)
        return text.measureText(s)
    }

    private val boldFace = Typeface.create("sans-serif-medium", Typeface.BOLD)
    private val regularFace = Typeface.create("sans-serif", Typeface.NORMAL)

    /** Text follows the user's font size setting, capped so it still fits in the pill. */
    private fun setFont(sizeSp: Float, bold: Boolean) {
        val sp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, context.resources.displayMetrics)
        text.textSize = min(sp, sizeSp * d * 1.3f)
        text.typeface = if (bold) boldFace else regularFace
    }

    fun now() = SystemClock.elapsedRealtime()
}
