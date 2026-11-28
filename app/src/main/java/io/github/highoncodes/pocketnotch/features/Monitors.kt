package io.github.highoncodes.pocketnotch.features

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import io.github.highoncodes.pocketnotch.NotchHub
import java.util.function.Consumer
import kotlin.math.sqrt

/** Battery level and charger plug-ins. */
class BatteryMonitor(private val context: Context, private val onPlugIn: () -> Unit) {
    private var wasCharging: Boolean? = null
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = update(i)
    }

    fun start() {
        val sticky = context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        sticky?.let { update(it) }
    }

    fun stop() {
        try { context.unregisterReceiver(receiver) } catch (_: Throwable) {}
    }

    private fun update(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        if (level >= 0) NotchHub.batteryLevel = level * 100 / scale
        NotchHub.charging = plugged
        val before = wasCharging
        wasCharging = plugged
        if (before == false && plugged) onPlugIn()
    }
}

/**
 * Camera / microphone / screen-recording indicators, using only public APIs:
 * - Camera: CameraManager availability callbacks (a camera "becomes unavailable" while any app uses it). Android 8+.
 * - Microphone: AudioManager recording callbacks. Since Android 10 these report every app's active recordings.
 * - Screen recording: Android 15+ tells an app when its own windows are being recorded, so we hear about it
 *   because the notch is on screen.
 * Android does not let normal apps watch other apps' AppOps, so this is the most that's possible without root.
 */
class RecordingMonitor(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val cams = HashSet<String>()
    private var started = false

    private val camCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraUnavailable(cameraId: String) { cams.add(cameraId); NotchHub.cameraInUse = cams.isNotEmpty() }
        override fun onCameraAvailable(cameraId: String) { cams.remove(cameraId); NotchHub.cameraInUse = cams.isNotEmpty() }
    }

    private val micCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
            NotchHub.micInUse = !configs.isNullOrEmpty()
        }
    }

    private var screenCallback: Consumer<Int>? = null

    fun start() {
        if (started) return
        started = true
        try {
            context.getSystemService(CameraManager::class.java).registerAvailabilityCallback(camCallback, main)
        } catch (_: Throwable) {}
        try {
            val am = context.getSystemService(AudioManager::class.java)
            am.registerAudioRecordingCallback(micCallback, main)
            NotchHub.micInUse = am.activeRecordingConfigurations.isNotEmpty()
        } catch (_: Throwable) {}
        if (Build.VERSION.SDK_INT >= 35) {
            try {
                val wm = context.getSystemService(WindowManager::class.java)
                val cb = Consumer<Int> { state -> NotchHub.screenRecorded = state == WindowManager.SCREEN_RECORDING_STATE_VISIBLE }
                val initial = wm.addScreenRecordingCallback(context.mainExecutor, cb)
                NotchHub.screenRecorded = initial == WindowManager.SCREEN_RECORDING_STATE_VISIBLE
                screenCallback = cb
            } catch (_: Throwable) {}
        }
    }

    fun stop() {
        if (!started) return
        started = false
        try { context.getSystemService(CameraManager::class.java).unregisterAvailabilityCallback(camCallback) } catch (_: Throwable) {}
        try { context.getSystemService(AudioManager::class.java).unregisterAudioRecordingCallback(micCallback) } catch (_: Throwable) {}
        if (Build.VERSION.SDK_INT >= 35) {
            screenCallback?.let { cb -> try { context.getSystemService(WindowManager::class.java).removeScreenRecordingCallback(cb) } catch (_: Throwable) {} }
        }
        screenCallback = null
        cams.clear()
        NotchHub.cameraInUse = false
        NotchHub.micInUse = false
        NotchHub.screenRecorded = false
    }
}

/** A firm shake (a few strong jolts within a second). Light listener, only while the screen is on. */
class ShakeDetector(private val context: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val sm = context.getSystemService(SensorManager::class.java)
    private val jolts = ArrayDeque<Long>()
    private var lastShake = 0L
    private var running = false

    fun start() {
        if (running) return
        val acc = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        running = sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        if (!running) return
        running = false
        sm?.unregisterListener(this)
    }

    override fun onSensorChanged(e: SensorEvent) {
        val g = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]) / SensorManager.GRAVITY_EARTH
        if (g < 2.4f) return
        val now = SystemClock.elapsedRealtime()
        jolts.addLast(now)
        while (jolts.isNotEmpty() && now - jolts.first() > 900) jolts.removeFirst()
        if (jolts.size >= 3 && now - lastShake > 2000) {
            lastShake = now
            jolts.clear()
            onShake()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

/** Tiny vibrations for beats and drops (off by default). */
class Haptics(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun buzz(strong: Boolean) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            val effect = if (Build.VERSION.SDK_INT >= 29) {
                VibrationEffect.createPredefined(if (strong) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_TICK)
            } else {
                VibrationEffect.createOneShot(if (strong) 40 else 12, if (strong) 255 else 80)
            }
            v.vibrate(effect)
        } catch (_: Throwable) {}
    }
}
