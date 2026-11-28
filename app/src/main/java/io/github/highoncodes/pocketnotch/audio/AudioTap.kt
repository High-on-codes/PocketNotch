package io.github.highoncodes.pocketnotch.audio

import android.media.audiofx.Visualizer
import android.os.SystemClock
import android.util.Log
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Listens to what the phone is playing through Android's audio Visualizer on the output mix
 * (session 0). Android files this under the RECORD_AUDIO permission, but it only sees the
 * phone's own output. It never opens the microphone, and nothing is recorded or stored: each
 * snapshot is reduced to a loudness, a bass level and a few spectrum bands, then thrown away.
 *
 * Some manufacturers block or zero out session 0. [usable] goes false then, and the beat engine
 * falls back to a simulated beat. Nothing here is ever allowed to crash the app.
 */
class AudioTap {
    companion object {
        const val BANDS = 24
        private const val TAG = "PocketNotch"
    }

    private var viz: Visualizer? = null
    private var samplingHz = 44100f
    private var captureSize = 1024

    /** Raw values, normalised so loud music sits near 1 (automatic gain). */
    var rawLevel = 0f; private set
    var rawBass = 0f; private set
    val bands = FloatArray(BANDS)

    private var lastData = 0L
    private var lastNonZero = 0L
    private var startedAt = 0L
    private var peakLevel = 0.05f
    private var peakBass = 0.05f
    private var failed = false

    val running get() = viz != null

    /** True while real audio data is arriving. */
    val hasSignal get() = running && SystemClock.elapsedRealtime() - lastNonZero < 1500

    /** Running, but music has been playing for a while and the visualizer only gives silence. */
    fun looksBlocked(musicPlaying: Boolean): Boolean {
        if (failed) return true
        if (!running || !musicPlaying) return false
        val now = SystemClock.elapsedRealtime()
        return now - startedAt > 3500 && now - lastNonZero > 3500
    }

    fun start() {
        if (viz != null || failed) return
        try {
            val v = Visualizer(0)
            v.enabled = false
            val range = Visualizer.getCaptureSizeRange()
            captureSize = min(1024, range[1]).coerceAtLeast(range[0])
            v.captureSize = captureSize
            v.scalingMode = Visualizer.SCALING_MODE_NORMALIZED
            samplingHz = v.samplingRate / 1000f
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(vz: Visualizer?, waveform: ByteArray?, rate: Int) {
                    waveform?.let { onWave(it) }
                }

                override fun onFftDataCapture(vz: Visualizer?, fft: ByteArray?, rate: Int) {
                    fft?.let { onFft(it) }
                }
            }, Visualizer.getMaxCaptureRate(), true, true)
            v.enabled = true
            viz = v
            startedAt = SystemClock.elapsedRealtime()
        } catch (t: Throwable) {
            // No permission, or the manufacturer blocks the global output mix.
            Log.w(TAG, "Visualizer unavailable: ${t.message}")
            failed = true
            stop()
        }
    }

    fun stop() {
        try {
            viz?.enabled = false
        } catch (_: Throwable) {
        }
        try {
            viz?.release()
        } catch (_: Throwable) {
        }
        viz = null
        rawLevel = 0f
        rawBass = 0f
        bands.fill(0f)
    }

    /** After the user grants the permission, let start() try again. */
    fun resetFailure() {
        failed = false
    }

    private fun onWave(w: ByteArray) {
        var sum = 0.0
        var any = false
        for (b in w) {
            val x = ((b.toInt() and 0xFF) - 128) / 128.0
            if (x != 0.0) any = true
            sum += x * x
        }
        val rms = sqrt(sum / max(1, w.size)).toFloat()
        val now = SystemClock.elapsedRealtime()
        lastData = now
        if (any && rms > 0.004f) lastNonZero = now
        peakLevel = max(rms, max(0.02f, peakLevel * 0.996f))
        rawLevel = min(1f, rms / peakLevel)
    }

    private fun onFft(f: ByteArray) {
        val n = f.size / 2
        if (n < 4) return
        val binHz = samplingHz / captureSize
        fun mag(k: Int): Float {
            if (k <= 0 || k >= n) return 0f
            return hypot(f[2 * k].toFloat(), f[2 * k + 1].toFloat()) / 128f
        }
        // Bass: everything under ~140 Hz (kick drum and bass line).
        val bassTop = max(1, (140f / binHz).toInt())
        var bass = 0f
        for (k in 1..bassTop) bass += mag(k)
        bass /= bassTop
        peakBass = max(bass, max(0.02f, peakBass * 0.996f))
        rawBass = min(1f, bass / peakBass)

        // 24 log-spaced bands, 40 Hz .. 16 kHz, -60..0 dB mapped to 0..1.
        for (b in 0 until BANDS) {
            val lo = 40.0 * (16000.0 / 40.0).pow(b.toDouble() / BANDS)
            val hi = 40.0 * (16000.0 / 40.0).pow((b + 1).toDouble() / BANDS)
            val i0 = (lo / binHz).toInt().coerceIn(1, n - 1)
            val i1 = (hi / binHz).toInt().coerceIn(i0 + 1, n)
            var peak = 0f
            for (k in i0 until i1) peak = max(peak, mag(k))
            val db = 20 * log10(peak + 1e-6f) + b * 0.6f
            bands[b] = ((db + 60f) / 60f).coerceIn(0f, 1f)
        }
    }
}
