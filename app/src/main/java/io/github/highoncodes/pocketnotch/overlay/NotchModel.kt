package io.github.highoncodes.pocketnotch.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import io.github.highoncodes.pocketnotch.CallInfo
import io.github.highoncodes.pocketnotch.NotchHub
import io.github.highoncodes.pocketnotch.NotifEvent
import io.github.highoncodes.pocketnotch.NowPlaying
import io.github.highoncodes.pocketnotch.Trigger
import io.github.highoncodes.pocketnotch.audio.AudioTap
import io.github.highoncodes.pocketnotch.engine.ArtColor
import io.github.highoncodes.pocketnotch.engine.BeatEngine
import io.github.highoncodes.pocketnotch.engine.Spring
import io.github.highoncodes.pocketnotch.media.MediaMonitor
import io.github.highoncodes.pocketnotch.overlay.wings.CallWing
import io.github.highoncodes.pocketnotch.overlay.wings.ChargingWing
import io.github.highoncodes.pocketnotch.overlay.wings.FaceWing
import io.github.highoncodes.pocketnotch.overlay.wings.MusicWing
import io.github.highoncodes.pocketnotch.overlay.wings.NavWing
import io.github.highoncodes.pocketnotch.overlay.wings.NotifWing
import io.github.highoncodes.pocketnotch.overlay.wings.PlayerWing
import io.github.highoncodes.pocketnotch.overlay.wings.SleepWing
import io.github.highoncodes.pocketnotch.overlay.wings.TrackWing
import io.github.highoncodes.pocketnotch.prefs.IslandStyle
import io.github.highoncodes.pocketnotch.prefs.NotchPrefs
import io.github.highoncodes.pocketnotch.prefs.SettingsStore
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * The notch's brain: picks a wing, runs every spring, reacts to beats, drops, notifications,
 * calls and the phone itself, and draws. Everything is in screen pixels. [IslandView] draws the
 * pill (the touchable window) and [FxView] draws glow, shockwaves and particles behind it.
 *
 * @param preview true for the companion app's live preview: never touches the audio tap and fakes the beat.
 */
class NotchModel(
    val context: Context,
    val tap: AudioTap,
    val beat: BeatEngine,
    val media: MediaMonitor,
    val preview: Boolean = false,
) : NotchHub.Listener {
    val d = context.resources.displayMetrics.density
    fun dp(v: Float) = v * d
    val p: NotchPrefs get() = SettingsStore.prefs

    /** Set by the service: a tiny vibration (strong = drop). */
    var haptic: ((strong: Boolean) -> Unit)? = null

    // ---- Geometry ----
    var screenW = context.resources.displayMetrics.widthPixels.toFloat()
    /** Status bar height. Android draws the status bar above every app overlay and takes touches there. */
    var statusBar = dp(28f); private set
    private var cutout: RectF? = null
    var cx = screenW / 2; private set
    var top = dp(8f); private set            // the pill's top edge (0 for the classic notch)
    var h0 = dp(32f); private set            // compact height
    var w0 = dp(120f); private set           // compact width
    var spread0 = dp(20f); private set       // eye spacing when compact
    var eyeY0 = dp(24f); private set         // eyes' centre line when compact
    var contentTop = dp(22f); private set    // where expanded content starts (below the camera)
    val contentPad get() = contentTop - top
    var hole: RectF? = null; private set     // camera cutout we wrap around, if any
    val island get() = p.style == IslandStyle.ISLAND
    private var geomKey = ""

    fun setGeometry(screenWidth: Int, statusBarPx: Int, cut: RectF?) {
        screenW = screenWidth.toFloat()
        statusBar = statusBarPx.toFloat()
        cutout = cut
        geomKey = ""
    }

    /** Recompute placement from the display + Look settings (cheap; re-run when they change). */
    private fun layoutGeometry() {
        val s = p
        val key = "$screenW|$statusBar|$cutout|${s.style}|${s.size}|${s.snapToCamera}|${s.offsetX}|${s.offsetY}"
        if (key == geomKey) return
        geomKey = key
        val c = cutout
        val centered = c != null && c.top < dp(40f) && abs(c.centerX() - screenW / 2) < screenW * 0.3f && c.width() < screenW * 0.4f
        val offX = s.offsetX.coerceIn(-1f, 1f) * screenW / 4      // up to a quarter of the screen
        val offY = s.offsetY.coerceIn(0f, 1f) * dp(80f)
        if (c != null && centered && s.snapToCamera) {
            // Wrap the punch-hole: camera inside the pill, an eye on each side.
            hole = c
            spread0 = c.width() + dp(20f) * s.size
            w0 = spread0 + dp(58f) * s.size
            if (island) {
                top = max(0f, c.top - dp(5f)) + offY
                h0 = max(dp(30f) * s.size, c.height() + dp(10f))
            } else {
                top = 0f
                h0 = max(c.bottom + dp(5f), dp(26f))
            }
            cx = c.centerX() + offX
            eyeY0 = if (island) top + h0 / 2 else c.centerY()
            contentTop = if (island) top + h0 - dp(2f) else c.bottom + dp(6f)
        } else {
            hole = null
            w0 = dp(120f) * s.size
            spread0 = dp(20f) * s.size
            if (island) {
                top = dp(8f) + offY
                h0 = dp(32f) * s.size
            } else {
                top = 0f
                h0 = max(dp(30f) * s.size, statusBar * 0.95f)
            }
            cx = screenW / 2 + offX
            eyeY0 = top + h0 / 2
            contentTop = top + dp(16f)
        }
        cx = cx.coerceIn(dp(70f), screenW - dp(70f))
    }

    // ---- Wings (features) ----
    val player = PlayerWing()
    val call = CallWing()
    val notif = NotifWing()
    val charging = ChargingWing()
    val nav = NavWing()
    val track = TrackWing()
    val music = MusicWing()
    val face = FaceWing()
    val sleep = SleepWing()
    /** Every feature the notch can show. Add new wings here. */
    val wings: List<Wing> = listOf(player, call, notif, charging, nav, track, music, sleep, face).sortedByDescending { it.priority }

    var wing: Wing = face; private set
    var contentWing: Wing = face; private set
    var contentAlpha = 1f; private set

    // ---- State ----
    var t = 0.0; private set
    var lastActivity = 0.0
    var expanded = false
    var lastInteraction = 0.0
    var forcePlayerUntil = -1.0
    var hidden = false          // fullscreen app / landscape
    var fade = 1f; private set
    var screenOn = true

    /** The app's preview can pretend something is playing. */
    var previewTrack: NowPlaying? = null
    val nowPlaying: NowPlaying? get() = previewTrack ?: NotchHub.nowPlaying
    val playing get() = nowPlaying?.playing == true
    val activeCall: CallInfo? get() = if (p.calls || NotchHub.demoCall != null) NotchHub.call else null

    var shownTrack: NowPlaying? = null
    var trackUntil = -1.0
    var notifEvent: NotifEvent? = null
    var notifAt = -10.0
    var notifUntil = -1.0
    var chargeUntil = -1.0
    var chargeAt = -10.0
    var chargeDemoLevel = -1

    // Sleep / wake / moods
    var lastWake = 0.0
    var forceSleepUntil = -1.0
    var night = false; private set
    private var nightCheck = -10.0
    private var yawnedToday = -1
    var yawnStart = -10.0; private set
    var dizzyUntil = -1.0
    var dizzyStart = -10.0; private set
    private var hypeSeconds = 0.0
    var excitedUntil = -1.0
    var happyUntil = -1.0

    // Gesture feedback
    var flashGlyph = ""; private set
    var flashUntil = -1.0; private set

    // Shape springs
    val w = Spring(w0)
    val h = Spring(h0)
    val r = Spring(dp(16f))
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
    var blink = 0f; private set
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
    private val eyes = EyeRenderer(this)

    init {
        NotchHub.addListener(this)
        layoutGeometry()
        w.snap(w0); h.snap(h0); eyeX.snap(cx); eyeY.snap(eyeY0); eyeSpread.snap(spread0)
    }

    fun dispose() = NotchHub.removeListener(this)

    // ---- Hub events ----

    override fun onTrackChanged(np: NowPlaying) {
        beat.resetListening()
        if (!p.trackCard && NotchHub.demoPlaying == null) return
        shownTrack = np
        trackUntil = t + 4.2
        bounce.velocity += 160f
        lastActivity = t
    }

    override fun onNotification(e: NotifEvent) {
        if (!screenOn && !preview) return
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

    override fun onTrigger(t: Trigger) {
        when (t) {
            Trigger.CHARGING -> onPlugIn(demoLevel = 76)
            Trigger.SHAKE -> onShake()
            Trigger.DROP -> onDrop()
            Trigger.SLEEP -> { forceSleepUntil = this.t + 8; lastActivity = this.t - 1000 }
            Trigger.YAWN -> yawn()
            Trigger.RECORDING -> bounce.velocity += 80f
        }
    }

    /** Charger connected. */
    fun onPlugIn(demoLevel: Int = -1) {
        if (!p.charging && demoLevel < 0) return
        chargeDemoLevel = demoLevel
        chargeAt = t
        chargeUntil = t + 4
        bounce.velocity += 180f
        lastActivity = t
        wake()
    }

    /** The phone was shaken. */
    fun onShake() {
        dizzyStart = t
        dizzyUntil = t + 1.6
        bounce.velocity += 200f
        lastActivity = t
    }

    /** Screen turned on / phone unlocked. */
    fun onWake() {
        lastWake = t
        lastActivity = t
        val cal = Calendar.getInstance()
        val minutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val day = cal.get(Calendar.DAY_OF_YEAR)
        // Morning: the first wake within 3 h after the sleep schedule ends gets a big yawn.
        if (p.sleepSchedule && p.moods && yawnedToday != day) {
            val since = ((minutes - p.sleepEnd) + 1440) % 1440
            if (since < 180) {
                yawnedToday = day
                yawn()
            }
        }
    }

    fun yawn() {
        yawnStart = t
        lastActivity = t
    }

    fun wake() {
        forceSleepUntil = -1.0
        lastWake = t
    }

    // ---- Derived ----

    /** Music is playing and we're in a wing that dances. */
    val grooving: Boolean
        get() = playing && beat.grooving && (wing === music || wing === track || wing === player || wing === notif || wing === nav)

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
            return RectF(cx - ww / 2 + shake, top, cx + ww / 2 + shake, top + hh)
        }

    /** Where the touchable window must be (screen px), or null when the notch shouldn't take touches. */
    fun windowRect(): RectF? {
        if (hidden || fade < 0.5f) return null
        val target = wing.size(this)
        val cur = islandRect
        val tw = max(target[0], cur.width()) + dp(20f)
        val th = top + max(target[1], cur.height()) + dp(12f)   // a small band under the pill is easier to hit
        return RectF(cx - tw / 2, 0f, cx + tw / 2, th)
    }

    val calm: Boolean
        get() = !playing && particles.isEmpty() && rings.isEmpty() && !expanded && wing === contentWing &&
            w.settled(wing.size(this)[0]) && h.settled(wing.size(this)[1]) && abs(bounce.value) < 0.5f &&
            NotchHub.demoPlaying == null && activeCall == null && t > dizzyUntil && t - yawnStart > 3 &&
            t > flashUntil && !recordingVisible

    val recordingVisible get() = p.recordingDots && (NotchHub.cameraInUse || NotchHub.micInUse || NotchHub.screenRecorded || NotchHub.demoRecording)

    val lowBattery get() = NotchHub.batteryLevel in 0..20 && !NotchHub.charging

    // ---- Frame ----

    fun tick(dt: Float) {
        t += dt
        layoutGeometry()
        if (playing) {
            if (!preview && p.audioReactive && NotchHub.demoPlaying == null) tap.start()
            lastActivity = t
        }
        beat.fallbackBpm = if (playing && (preview || !p.audioReactive || tap.looksBlocked(playing))) 120.0 else null
        beat.update(dt)
        if (expanded && t - lastInteraction > 10 && t > forcePlayerUntil) collapse()
        if (expanded && nowPlaying == null) collapse()

        // Night schedule (checked every few seconds).
        if (t - nightCheck > 5) {
            nightCheck = t
            night = p.sleepSchedule && inSchedule()
        }

        // Moods: a long hype leaves it excited for a while.
        if (beat.hyped && playing) {
            hypeSeconds += dt
            if (hypeSeconds > 10 && p.moods) excitedUntil = t + 60
        } else if (!playing) hypeSeconds = max(0.0, hypeSeconds - dt * 0.2)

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
        shake = when {
            beat.dropPulse > 0.3f && playing -> (sin(t * 70) * dp(4f) * (beat.dropPulse - 0.3f)).toFloat()
            t < dizzyUntil -> (sin(t * 40) * dp(2.5f) * ((dizzyUntil - t) / 1.6)).toFloat()
            else -> 0f
        }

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

    private fun inSchedule(): Boolean {
        val cal = Calendar.getInstance()
        val m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val s = p.sleepStart
        val e = p.sleepEnd
        return if (s <= e) m in s until e else m >= s || m < e
    }

    private fun onBeat() {
        val hyped = beat.hyped
        bounce.velocity += if (wing === player) 25f else if (hyped) 130f else 60f
        val strong = beat.beatCount % 4 == 0 || beat.beatStrength > 1.4f || hyped
        if (strong) {
            spawnNotes(if (hyped) 2 else 1)
            rings.add(Ring(0f, if (hyped) 1f else 0.6f, glowTint))
        }
        if (p.hapticBeats) haptic?.invoke(false)
    }

    fun onDrop() {
        dropUntil = t + 0.9
        bounce.velocity += 420f
        spawnNotes(12)
        burstConfetti(30)
        rings.add(Ring(0f, 1.6f, glowTint))
        rings.add(Ring(-0.12f, 1.2f, glowTint))
        if (p.hapticDrops || p.hapticBeats) haptic?.invoke(true)
        lastActivity = t
    }

    // ---- Touch (screen px) ----

    fun onTap(x: Float, y: Float) {
        lastInteraction = t
        lastActivity = t
        wake()
        if (wing.onTap(this, x, y)) return
        if (nowPlaying != null) expand() else poke()
    }

    /** Pill gestures: swipe left = previous, swipe right = next, double-tap = play/pause. */
    fun onGesture(kind: String) {
        lastInteraction = t
        lastActivity = t
        if (nowPlaying == null) { poke(); return }
        when (kind) {
            "next" -> { media.next(); flash("»"); lookX = 1f; bounce.velocity += 90f }
            "previous" -> { media.previous(); flash("«"); lookX = -1f; bounce.velocity += 90f }
            "playpause" -> { media.playPause(); flash(if (playing) "▶" else "❚❚"); bounce.velocity += 120f }
        }
    }

    private fun flash(glyph: String) {
        flashGlyph = glyph
        flashUntil = t + 0.7
    }

    fun expand() {
        if (nowPlaying == null) return
        expanded = true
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

    // ---- Eyes ----

    private fun updateEyes(dt: Float, groove: Boolean) {
        val isl = islandRect
        pose.x = cx; pose.y = eyeY0; pose.spread = spread0; pose.scale = 1.2f * min(1.25f, p.size)
        pose.lookX = 0f; pose.lookY = 0f; pose.mood = null; pose.tint = null
        // Idle glances around (more often when bored).
        if (t > nextGlance) {
            glance = Triple(Random.nextFloat() * 2 - 1, Random.nextFloat() * 0.8f, t + 1.1)
            nextGlance = t + if (bored) 1.5 + Random.nextDouble() * 2.5 else 5 + Random.nextDouble() * 7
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
            val wobble = if (t < dizzyUntil) (sin(t * 18) * 0.25).toFloat() else 0f
            tilt.step(wobble + if (pose.mood == Mood.CURIOUS) 0.12f * pose.lookX else 0f, dt)
            squish *= max(0f, 1 - dt * 12)
            if (wing === sleep) ey += (sin(t * 1.6) * dp(0.8f)).toFloat()   // breathing
        }
        eyeX.step(pose.x + lookX * dp(3f), dt)
        eyeY.step(ey + lookY * dp(1.2f), dt)
        eyeSpread.step(pose.spread, dt)
        eyeScale.step(scale, dt)
        lookX += (pose.lookX - lookX) * min(1f, dt * 10)
        lookY += (pose.lookY - lookY) * min(1f, dt * 10)

        // Blinks (slower when tired or bored).
        if (t > nextBlink && blinkStart < 0) blinkStart = t
        if (blinkStart >= 0) {
            val slow = lowBattery || bored
            val dur = if (slow) 0.3 else 0.14
            val q = (t - blinkStart) / dur
            if (q >= 1) {
                blink = 0f; blinkStart = -1.0
                nextBlink = t + if (Random.nextFloat() < 0.2f) 0.22 else if (slow) 1.6 + Random.nextDouble() * 2 else 2.5 + Random.nextDouble() * 3.5
            } else blink = sin(q * PI).toFloat()
        }
    }

    /** No music, no notifications, no touches for a minute: bored. */
    val bored get() = p.moods && !playing && t - lastActivity > 60 && wing === face

    val mood: Mood
        get() {
            if (t < dizzyUntil) return Mood.DIZZY
            if (t - yawnStart < 2.6) return Mood.YAWN
            pose.mood?.let { return it }
            if (t < dropUntil && playing) return Mood.WIDE
            if (grooving) {
                // Vibing: shut in bliss most of the time, opening every couple of bars.
                return if (beat.hyped || beat.beatCount % 8 < 6) Mood.HAPPY else Mood.NORMAL
            }
            if (t < happyUntil) return Mood.HAPPY
            if (lowBattery) return Mood.TIRED
            if (p.moods && t < excitedUntil) return Mood.EXCITED
            if (bored) return Mood.BORED
            return Mood.NORMAL
        }

    private val white = Color.rgb(0xF7, 0xF7, 0xFA)
    val eyeTint: Int
        get() = pose.tint ?: when {
            wing === sleep -> Color.rgb(0xB8, 0xBC, 0xC8)
            t < dizzyUntil -> Color.rgb(0xD9, 0xC8, 0xFF)
            playing -> ArtColor.mix(glowTint, white, 0.55f)
            lowBattery -> Color.rgb(0xC9, 0xC9, 0xC9)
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
            val q = it.next()
            q.age += dt
            when (q.kind) {
                Kind.CONFETTI -> { q.vy += dp(300f) * dt; q.vx *= 0.4f.pow(dt) }
                Kind.NOTE -> q.vx += (sin(q.age * 6.0) * dp(40f) * dt).toFloat()
                Kind.ZZZ -> q.vx = (sin(q.age * 3.0) * dp(12f)).toFloat()
            }
            q.x += q.vx * dt
            q.y += q.vy * dt
            q.rot += q.spin * dt
            if (q.age > q.life || q.y > dp(400f)) it.remove()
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
    /** Images (album art, app icons, map arrows) always draw fully opaque. */
    val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val black = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }

    /**
     * The outline. Island: a floating capsule / rounded card, like the Dynamic Island.
     * Notch: flat top flush with the screen edge, little inverse "ears", round bottom.
     */
    fun shape(rc: RectF, radius: Float, out: Path = path, grow: Float = 0f): Path {
        out.reset()
        if (island) {
            val rr = max(2f, min(radius, min(rc.height() / 2, rc.width() / 2)))
            out.addRoundRect(rc, rr, rr, Path.Direction.CW)
            return out
        }
        val rr = max(2f, min(radius, min(rc.height() - 1, rc.width() / 2)))
        val s = dp(7f) + grow * 0.2f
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

    /** The pill grown by [g] on every side (only sideways and down for the classic notch). */
    private fun grown(isl: RectF, g: Float) =
        RectF(isl.left - g, if (island) isl.top - g else isl.top, isl.right + g, isl.bottom + g)

    private fun glowNow(): Pair<Int, Float> {
        val base = wing.glow(this) ?: if (wing === sleep) glowTint to 0f
        else if (playing) glowTint to (0.35f + beat.bass * 0.5f + beat.beat * 0.35f + beat.dropPulse * 0.8f)
        else if (t < dizzyUntil) Color.rgb(0xB3, 0x8C, 0xFF) to 0.4f
        else glowTint to 0f
        if (!p.glow) return base.first to 0f
        return base.first to base.second * p.glowIntensity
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
                val g = k * dp(2.4f)
                val a = intensity * 0.085f * (1 - (k - 1) / layers.toFloat()).pow(1.6f) * fade
                fill.color = ArtColor.withAlpha(gc, a)
                c.drawPath(shape(grown(isl, g), r.value + g, tmp, g), fill)
            }
        }
        for (ring in rings) {
            if (ring.age < 0) continue
            val q = ring.age / 0.7f
            val g = dp(4f) + q * dp(30f) * ring.strength
            stroke.color = ArtColor.withAlpha(ring.color, 0.6f * (1 - q).pow(2) * min(1f, ring.strength) * fade)
            stroke.strokeWidth = dp(2.2f) * (1 - q) + dp(0.4f)
            c.drawPath(shape(grown(isl, g), r.value + g, tmp, g), stroke)
        }
        for (q in particles) {
            val a = min(1f, 2 * (1 - q.age / q.life)) * fade
            when (q.kind) {
                Kind.NOTE, Kind.ZZZ -> {
                    c.save()
                    c.rotate(if (q.kind == Kind.NOTE) ((sin(q.age * 5.0) * 0.35 + q.spin * 0.2) * 57.3).toFloat() else 0f, q.x, q.y)
                    if (q.kind == Kind.NOTE) {
                        fill.shader = RadialGradient(q.x, q.y, q.size * 0.8f, ArtColor.withAlpha(q.color, 0.35f * a), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                        c.drawCircle(q.x, q.y, q.size * 0.8f, fill)
                        fill.shader = null
                    }
                    text.textSize = q.size
                    text.typeface = Typeface.DEFAULT_BOLD
                    text.color = ArtColor.withAlpha(if (q.kind == Kind.NOTE) ArtColor.mix(q.color, Color.WHITE, 0.3f) else q.color, a)
                    text.textAlign = Paint.Align.CENTER
                    c.drawText(q.glyph, q.x, q.y + q.size * 0.35f, text)
                    text.textAlign = Paint.Align.LEFT
                    c.restore()
                }
                Kind.CONFETTI -> {
                    c.save()
                    c.translate(q.x, q.y)
                    c.rotate(q.rot * 57.3f)
                    c.scale(1f, abs(cos(q.rot * 0.7f)) + 0.2f)
                    fill.color = ArtColor.withAlpha(q.color, a)
                    c.drawRect(-q.size / 2, -q.size * 0.35f, q.size / 2, q.size * 0.35f, fill)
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
        val outline = shape(isl, r.value)
        c.drawPath(outline, black)
        val (gc, intensity) = glowNow()
        if (intensity > 0.01f) {
            // Hairline rim lit by the music.
            stroke.color = ArtColor.withAlpha(gc, min(0.6f, intensity * 0.45f))
            stroke.strokeWidth = dp(1f)
            val inset = RectF(isl.left + dp(0.5f), if (island) isl.top + dp(0.5f) else isl.top - 1, isl.right - dp(0.5f), isl.bottom - dp(0.5f))
            c.drawPath(shape(inset, r.value - dp(0.5f), Path()), stroke)
        }
        c.save()
        c.clipPath(outline)
        val ca = c.saveLayerAlpha(isl, (contentAlpha * 255).toInt())
        contentWing.draw(c, this, isl)
        c.restoreToCount(ca)
        if (t < flashUntil) drawFlash(c, isl)
        eyes.draw(c)
        drawRecordingDots(c, isl)
        c.restore()
        c.restoreToCount(sc)
    }

    /** A quick glyph when a gesture skips or pauses, drifting in the swipe direction. */
    private fun drawFlash(c: Canvas, isl: RectF) {
        val k = ((flashUntil - t) / 0.7).toFloat().coerceIn(0f, 1f)
        val dx = when (flashGlyph) { "»" -> dp(10f) * (1 - k); "«" -> -dp(10f) * (1 - k); else -> 0f }
        val x = if (flashGlyph == "«") isl.left + dp(24f) + dx else if (flashGlyph == "»") isl.right - dp(24f) + dx else isl.left + dp(24f)
        drawText(c, flashGlyph, x, eyeY0 + dp(5f), 14f, ArtColor.withAlpha(Color.WHITE, k), bold = true, center = true)
    }

    /** Small coloured dots while the camera (green), microphone (orange) or screen recording (red) is in use. */
    private fun drawRecordingDots(c: Canvas, isl: RectF) {
        if (!p.recordingDots) return
        val demo = NotchHub.demoRecording
        val colors = ArrayList<Int>(3)
        if (NotchHub.cameraInUse || demo) colors.add(Color.rgb(0x34, 0xD3, 0x59))
        if (NotchHub.micInUse || demo) colors.add(Color.rgb(0xFF, 0x9F, 0x0A))
        if (NotchHub.screenRecorded || demo) colors.add(Color.rgb(0xFF, 0x45, 0x3A))
        if (colors.isEmpty()) return
        val compact = isl.height() < dp(52f)
        val x = isl.right - if (compact) dp(9f) else dp(16f)
        val y0 = if (compact) isl.centerY() else isl.top + dp(14f)
        val gap = dp(6.5f)
        val pulse = 0.75f + 0.25f * sin(t * 4).toFloat()
        colors.forEachIndexed { i, col ->
            val y = y0 + (i - (colors.size - 1) / 2f) * gap
            fill.color = ArtColor.withAlpha(col, pulse)
            c.drawCircle(x, y, dp(2.5f), fill)
        }
    }

    // ---- Text helpers for wings ----

    private val boldFace = Typeface.create("sans-serif-medium", Typeface.BOLD)
    private val regularFace = Typeface.create("sans-serif", Typeface.NORMAL)

    /** Text follows the user's font size setting, capped so it still fits in the pill. */
    private fun setFont(sizeSp: Float, bold: Boolean) {
        val sp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, context.resources.displayMetrics)
        text.textSize = min(sp, sizeSp * d * 1.3f)
        text.typeface = if (bold) boldFace else regularFace
    }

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
}
