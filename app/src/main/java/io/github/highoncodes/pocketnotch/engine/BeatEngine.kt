package io.github.highoncodes.pocketnotch.engine

import io.github.highoncodes.pocketnotch.audio.AudioTap
import java.util.ArrayDeque
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Turns loudness into a groove: beats (bass onsets), a tempo estimate and beat drops.
 * Ported from Notchling/WinNotch. Call [update] once per frame on the main thread.
 */
class BeatEngine(private val tap: AudioTap) {
    var level = 0f; private set          // smoothed loudness 0..1
    var beat = 0f; private set           // 1 on a beat, decays
    var bass = 0f; private set           // smoothed low end 0..1
    var beatCount = 0; private set       // increments on each beat
    var period = 0.5; private set        // seconds per beat
    var energy = 0f; private set         // short-term loudness (~0.3 s)
    var dropPulse = 0f; private set      // 1 right after a drop, decays
    var dropCount = 0; private set
    var beatStrength = 0f; private set
    val hyped get() = clock < hypeUntil
    val bpm get() = 60.0 / max(0.25, period)
    val tempoLocked get() = intervals.size >= 4
    val spectrum = FloatArray(AudioTap.BANDS)

    /** Demo mode: synthesize a steady kick at this tempo instead of listening. */
    var simulatedBpm: Double? = null

    /** Set by the owner: the visualizer is blocked here, so groove to a made-up beat. */
    var fallbackBpm: Double? = null

    /** The beat is invented (demo or fallback), not heard. */
    val simulated get() = simulatedBpm != null || fallbackBpm != null

    /** Something to groove to. */
    val grooving get() = (tap.running || simulated) && energy > 0.08f

    private var average = 0f
    private var bassAvg = 0f
    private var longEnergy = 0f
    private var clock = 0.0
    private var lastBeat = -10.0
    private var lastDrop = -100.0
    private var hypeUntil = 0.0
    private val intervals = ArrayList<Double>()
    private var simNextBeat = 0.0
    private var simDropAt: Double? = null
    private var listened = 0.0
    private var sampleTimer = 0.0
    private val recent = ArrayDeque<Float>()
    private val rawBands = FloatArray(AudioTap.BANDS)

    fun update(dt: Float) {
        clock += dt
        val lvlIn: Float
        val bassIn: Float
        val bpmSim = simulatedBpm ?: fallbackBpm
        if (bpmSim != null) {
            // Synthetic kick drum: a sharp transient on every beat over a steady bed.
            val p = 60.0 / bpmSim
            if (clock >= simNextBeat) simNextBeat = clock + p
            val since = (p - (simNextBeat - clock)).toFloat()
            val kick = exp(-since * 14f)
            val d = simDropAt
            val building = d != null && clock < d && clock > d - 3
            val dropped = d != null && clock >= d
            val quiet = if (building) 0.35f else 1f
            val boost = if (dropped) 1.6f else 1f
            lvlIn = (0.32f + 0.4f * kick) * quiet * boost
            bassIn = (0.15f + 0.75f * kick) * quiet * boost
            for (i in rawBands.indices) {
                val f = i.toFloat() / rawBands.size
                val shape = 0.85f - f * 0.45f + 0.15f * sin(clock.toFloat() * (3 + i) + i)
                val punch = kick * (1 - f) * 0.5f
                rawBands[i] = ((shape * 0.55f + punch + Random.nextFloat() * 0.12f) * quiet * (if (dropped) 1.25f else 1f)).coerceIn(0f, 1f)
            }
            if (d != null && clock > d + 8) simDropAt = null
        } else if (tap.running) {
            lvlIn = tap.rawLevel
            bassIn = tap.rawBass
            System.arraycopy(tap.bands, 0, rawBands, 0, rawBands.size)
        } else {
            level += (0 - level) * min(1f, dt * 6)
            bass += (0 - bass) * min(1f, dt * 6)
            energy += (0 - energy) * min(1f, dt * 3)
            beat = max(0f, beat - dt * 4)
            dropPulse = max(0f, dropPulse - dt * 1.5f)
            for (i in spectrum.indices) spectrum[i] *= 0.85f
            return
        }

        // Spectrum: fast attack, slow fall, like a real meter.
        for (i in spectrum.indices) {
            val v = rawBands[i]
            spectrum[i] += (v - spectrum[i]) * min(1f, dt * (if (v > spectrum[i]) 28 else 7))
        }

        level += (lvlIn - level) * min(1f, dt * (if (lvlIn > level) 30 else 8))
        bass += (bassIn - bass) * min(1f, dt * (if (bassIn > bass) 40 else 10))
        average += (level - average) * min(1f, dt * 1.5f)
        bassAvg += (bass - bassAvg) * min(1f, dt * 2.2f)

        // Beats: a bass onset well above the recent bass average.
        val sinceBeat = clock - lastBeat
        val minGap = max(0.24, period * 0.55)
        if (bass > bassAvg * 1.3f + 0.04f && sinceBeat > minGap) {
            if (sinceBeat < 1.2) {
                intervals.add(sinceBeat)
                if (intervals.size > 10) intervals.removeAt(0)
                val sorted = intervals.sorted()
                period = sorted[sorted.size / 2]
            }
            beatStrength = ((bass - bassAvg) / max(0.05f, bassAvg)).coerceIn(0f, 3f)
            lastBeat = clock
            beatCount++
            beat = 1f
        }
        beat = max(0f, beat - dt * 5)

        // Drops: short-term energy suddenly far above the longer-term average.
        energy += (level - energy) * min(1f, dt * 4)
        longEnergy += (level - longEnergy) * min(1f, dt * 0.3f)
        listened += dt
        sampleTimer += dt
        if (sampleTimer > 0.1) {
            sampleTimer = 0.0
            recent.addLast(energy)
            if (recent.size > 30) recent.removeFirst()   // last ~3 s
        }
        val quietest = recent.minOrNull() ?: energy
        // A drop = a real quiet -> loud swing within ~3 s, after we've heard enough to judge.
        if (listened > 6 && energy > 0.3f && energy > quietest * 2.0f && energy > longEnergy * 1.35f &&
            clock - lastDrop > 10
        ) {
            lastDrop = clock
            dropCount++
            dropPulse = 1f
            hypeUntil = clock + 6
        }
        dropPulse = max(0f, dropPulse - dt * 1.5f)
    }

    /** Demo: go quiet for 3 s then slam into a drop. */
    fun simulateDrop(inSeconds: Double = 3.0) {
        simDropAt = clock + inSeconds
    }

    /** Forget listening history, e.g. when a new track starts. */
    fun resetListening() {
        listened = 0.0
        recent.clear()
        intervals.clear()
    }
}
