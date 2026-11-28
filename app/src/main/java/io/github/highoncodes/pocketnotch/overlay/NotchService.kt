package io.github.highoncodes.pocketnotch.overlay

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings as SysSettings
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.highoncodes.pocketnotch.NotchHub
import io.github.highoncodes.pocketnotch.R
import io.github.highoncodes.pocketnotch.features.BatteryMonitor
import io.github.highoncodes.pocketnotch.features.Haptics
import io.github.highoncodes.pocketnotch.features.RecordingMonitor
import io.github.highoncodes.pocketnotch.features.ShakeDetector
import io.github.highoncodes.pocketnotch.prefs.SettingsStore
import io.github.highoncodes.pocketnotch.audio.AudioTap
import io.github.highoncodes.pocketnotch.engine.BeatEngine
import io.github.highoncodes.pocketnotch.features.DemoMode
import io.github.highoncodes.pocketnotch.media.MediaMonitor
import io.github.highoncodes.pocketnotch.ui.MainActivity
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Keeps the notch alive: two overlay windows, a frame loop, the audio tap and the media monitor.
 * Runs as a foreground service with a small ongoing notification, as Android requires.
 */
class NotchService : Service() {
    companion object {
        const val ACTION_STOP = "io.github.highoncodes.pocketnotch.STOP"
        const val ACTION_DEMO = "io.github.highoncodes.pocketnotch.DEMO"
        const val ACTION_TRIGGER = "io.github.highoncodes.pocketnotch.TRIGGER"
        const val EXTRA_WHAT = "what"
        private const val CHANNEL = "notch"
        private const val NOTIF_ID = 1
        @Volatile var running = false; private set

        fun start(context: Context, action: String? = null, what: String? = null) {
            val i = Intent(context, NotchService::class.java).setAction(action)
            if (what != null) i.putExtra(EXTRA_WHAT, what)
            ContextCompat.startForegroundService(context, i)
        }

        fun stop(context: Context) = context.stopService(Intent(context, NotchService::class.java))

        fun notificationAccess(context: Context) =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }

    private lateinit var wm: WindowManager
    private lateinit var tap: AudioTap
    private lateinit var beat: BeatEngine
    private lateinit var media: MediaMonitor
    private lateinit var model: NotchModel
    private lateinit var battery: BatteryMonitor
    private lateinit var recording: RecordingMonitor
    private lateinit var shaker: ShakeDetector
    private lateinit var haptics: Haptics
    private lateinit var demo: DemoMode
    private var island: IslandView? = null
    private var fx: FxView? = null
    private var islandLp: WindowManager.LayoutParams? = null
    private var lastFrameNanos = 0L
    private var looping = false
    private var statusBarVisible = true
    private var landscape = false
    private var throttle = 0

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            if (!looping) return
            val dt = if (lastFrameNanos == 0L) 1f / 60 else ((now - lastFrameNanos) / 1e9f).coerceIn(0f, 0.05f)
            // When nothing is happening, draw at ~15 fps to save battery.
            val calm = model.calm
            throttle = if (calm) (throttle + 1) % 4 else 0
            if (!calm || throttle == 0 || lastFrameNanos == 0L) {
                lastFrameNanos = now
                tickFrame(if (calm) min(dt * 1f, 0.1f) else dt)
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> { model.screenOn = false; stopLoop(); tap.stop(); shaker.stop() }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> { model.screenOn = true; model.onWake(); startLoop() }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        SettingsStore.init(this)
        wm = getSystemService(WindowManager::class.java)
        tap = AudioTap()
        beat = BeatEngine(tap)
        media = MediaMonitor(this)
        model = NotchModel(this, tap, beat, media)
        demo = DemoMode(this, model)
        haptics = Haptics(this)
        model.haptic = { strong -> haptics.buzz(strong) }
        battery = BatteryMonitor(this) { model.onPlugIn() }
        recording = RecordingMonitor(this)
        shaker = ShakeDetector(this) { if (SettingsStore.prefs.shake) model.onShake() }
        goForeground()
        if (!SysSettings.canDrawOverlays(this)) {
            Log.w("PocketNotch", "No overlay permission")
            stopSelf()
            return
        }
        addWindows()
        if (notificationAccess(this)) media.start()
        NotchHub.onListenerConnected = { media.start() }
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT)
        })
        val pm = getSystemService(PowerManager::class.java)
        model.screenOn = pm.isInteractive
        battery.start()
        landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        startLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                SettingsStore.edit { it.copy(enabled = false) }
                stopSelf()
            }
            ACTION_DEMO -> if (::demo.isInitialized) demo.start()
            ACTION_TRIGGER -> if (::demo.isInitialized) demo.single(intent.getStringExtra(EXTRA_WHAT) ?: "")
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        looping = false
        try { unregisterReceiver(screenReceiver) } catch (_: Throwable) {}
        if (::demo.isInitialized) demo.stop()
        if (::battery.isInitialized) battery.stop()
        if (::recording.isInitialized) recording.stop()
        if (::shaker.isInitialized) shaker.stop()
        if (::media.isInitialized) media.stop()
        if (::tap.isInitialized) tap.stop()
        if (::model.isInitialized) model.dispose()
        NotchHub.onListenerConnected = null
        removeWindows()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        fx?.requestApplyInsets()
    }

    // ---- Foreground notification ----

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Notch running", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Keeps the notch on screen. You can hide this notification in Android's settings."
                setShowBadge(false)
            }
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, NotchService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notch_small)
            .setContentTitle("PocketNotch is running")
            .setContentText("Tap to open settings")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .setOngoing(true)
            .build()
        val mic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or if (mic) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
                startForeground(NOTIF_ID, n, type)
            } catch (t: Throwable) {
                // Microphone type can't start from the background (e.g. at boot): run without it.
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            }
        } else if (Build.VERSION.SDK_INT >= 30) {
            try {
                startForeground(NOTIF_ID, n, if (mic) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
            } catch (t: Throwable) {
                startForeground(NOTIF_ID, n)
            }
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    // ---- Windows ----

    private fun baseParams(touchable: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        flags = if (touchable) flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        else flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0; y = 0
            if (Build.VERSION.SDK_INT >= 30) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                setFitInsetsTypes(0)
            } else if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            title = if (touchable) "PocketNotch" else "PocketNotch FX"
        }
    }

    private fun addWindows() {
        // Effects window: full width, click-through. On Android 12+ touches only pass through an
        // overlay whose opacity is at most the system's "obscuring" limit (0.8 by default).
        val fxLp = baseParams(false).apply {
            height = (320 * resources.displayMetrics.density).toInt()
            alpha = if (Build.VERSION.SDK_INT >= 31) {
                min(0.8f, getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch)
            } else 0.9f
        }
        val f = FxView(this, model)
        f.setOnApplyWindowInsetsListener { _, insets -> onInsets(insets); insets }
        // The pill window: only as big as the pill, centered on it.
        val isl = IslandView(this, model)
        val lp = baseParams(true).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            width = model.w0.toInt() + (20 * resources.displayMetrics.density).toInt()
            height = model.h0.toInt() + (12 * resources.displayMetrics.density).toInt()
        }
        try {
            wm.addView(f, fxLp)
            wm.addView(isl, lp)
            fx = f
            island = isl
            islandLp = lp
        } catch (t: Throwable) {
            Log.w("PocketNotch", "Couldn't add overlay: ${t.message}")
            stopSelf()
        }
    }

    private fun removeWindows() {
        island?.let { try { wm.removeView(it) } catch (_: Throwable) {} }
        fx?.let { try { wm.removeView(it) } catch (_: Throwable) {} }
        island = null
        fx = null
    }

    private fun onInsets(insets: WindowInsets) {
        val dm = resources.displayMetrics
        val cut = Cutout.topHole(insets, dm.heightPixels)
        val statusBar: Int
        if (Build.VERSION.SDK_INT >= 30) {
            statusBar = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            statusBarVisible = insets.isVisible(WindowInsets.Type.statusBars())
        } else {
            @Suppress("DEPRECATION")
            statusBar = insets.systemWindowInsetTop.takeIf { it > 0 } ?: resources.getIdentifier("status_bar_height", "dimen", "android")
                .let { if (it > 0) resources.getDimensionPixelSize(it) else (24 * dm.density).toInt() }
            statusBarVisible = true
        }
        model.setGeometry(dm.widthPixels, statusBar, if (landscape) null else cut)
    }

    // ---- Frame loop ----

    private fun startLoop() {
        if (looping || island == null) return
        looping = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun stopLoop() {
        looping = false
    }

    private fun tickFrame(dt: Float) {
        val p = SettingsStore.prefs
        model.hidden = (p.hideFullscreen && !statusBarVisible) || (p.hideLandscape && landscape)
        // Optional monitors follow their switches live.
        if (p.recordingDots) recording.start() else recording.stop()
        if (p.shake && model.screenOn) shaker.start() else shaker.stop()
        if (!model.playing && tap.running && NotchHub.demoPlaying == null) tap.stop()   // save battery while paused
        model.tick(dt)
        island?.checkLongPress()
        layoutIsland()
        island?.invalidate()
        fx?.invalidate()
    }

    /**
     * Keep the touchable window just around the pill. Its size follows only the wing's target size
     * (with room for beat pulses and bounces), never the per-beat wobble: resizing a window shows the
     * old frame for a moment, so it should happen only when the island changes state. Grow at once;
     * shrink once the pill has reached its new size.
     */
    private fun layoutIsland() {
        val v = island ?: return
        val lp = islandLp ?: return
        val touchable = model.windowRect() != null
        val target = model.wing.size(model)
        val wantW = (target[0] + model.dp(40f)).toInt()
        // The status bar sits above every overlay and takes the touches there, so always reach a
        // comfortable strip below it: tap or swipe just under the island on any phone.
        val wantH = max(model.top + target[1] + model.dp(20f), model.statusBar + model.dp(24f)).toInt()
        var w = lp.width
        var h = lp.height
        if (wantW > w || wantH > h) {
            w = max(w, wantW); h = max(h, wantH)
        } else if (abs(model.w.value - target[0]) < model.dp(12f) && abs(model.h.value - target[1]) < model.dp(8f)) {
            w = wantW; h = wantH
        }
        val x = (model.cx - model.screenW / 2).toInt()
        var flags = lp.flags
        flags = if (touchable) flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv() else flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        if (w != lp.width || h != lp.height || x != lp.x || flags != lp.flags) {
            lp.width = w; lp.height = h; lp.x = x; lp.flags = flags
            try { wm.updateViewLayout(v, lp) } catch (_: Throwable) {}
        }
    }

}
