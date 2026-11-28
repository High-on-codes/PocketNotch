package io.github.highoncodes.pocketnotch.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as SysSettings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import io.github.highoncodes.pocketnotch.Settings
import io.github.highoncodes.pocketnotch.overlay.NotchService
import kotlin.reflect.KMutableProperty0

/**
 * One screen: what the notch needs (each permission explained in plain words), a big start
 * button, the demo, and a switch for every feature.
 */
class MainActivity : Activity() {
    private lateinit var settings: Settings
    private lateinit var root: LinearLayout
    private val accent = Color.rgb(0xFF, 0x4D, 0x79)
    private val green = Color.rgb(0x34, 0xD3, 0x59)
    private val card = Color.rgb(0x18, 0x17, 0x20)
    private val dim = Color.rgb(0xA0, 0xA2, 0xAE)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        val scroll = ScrollView(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
        }
        scroll.addView(root)
        // Edge-to-edge (Android 15+): keep content clear of the status and navigation bars.
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val top: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                top = bars.top; bottom = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            v.setPadding(0, top, 0, bottom)
            insets
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun overlayOk() = SysSettings.canDrawOverlays(this)
    private fun notifAccessOk() = NotchService.notificationAccess(this)
    private fun micOk() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    private fun postOk() = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun render() {
        root.removeAllViews()
        root.addView(text("PocketNotch", 30f, Color.WHITE, bold = true))
        root.addView(text("A living notch for your phone. It vibes to your music, glances at notifications and keeps an eye on your calls.", 15f, dim).apply {
            setPadding(0, dp(6), 0, dp(18))
        })

        // ---- Start / stop ----
        val running = NotchService.running
        val ready = overlayOk()
        root.addView(bigButton(
            if (running) "Stop the notch" else "Start the notch",
            if (running) Color.rgb(0x33, 0x33, 0x3D) else accent,
        ) {
            if (NotchService.running) {
                settings.enabled = false
                NotchService.stop(this)
            } else if (!overlayOk()) {
                Toast.makeText(this, "First allow \"Display over other apps\" below.", Toast.LENGTH_LONG).show()
            } else {
                settings.enabled = true
                NotchService.start(this)
            }
            root.postDelayed({ render() }, 300)
        })
        root.addView(bigButton("✨ Show Off Demo", Color.rgb(0x2A, 0x24, 0x3A)) {
            if (!overlayOk()) {
                Toast.makeText(this, "First allow \"Display over other apps\" below.", Toast.LENGTH_LONG).show()
            } else {
                settings.enabled = true
                NotchService.start(this, NotchService.ACTION_DEMO)
                Toast.makeText(this, "Demo running for ~35 s. Look at the top of the screen!", Toast.LENGTH_SHORT).show()
                moveTaskToBack(true)
            }
        })
        if (!ready) root.addView(text("The notch needs at least the first permission to appear.", 13f, dim).apply { setPadding(dp(4), dp(8), 0, 0) })

        // ---- Permissions ----
        root.addView(header("Permissions"))
        root.addView(permissionCard(
            "Display over other apps", overlayOk(), required = true,
            "Lets PocketNotch draw the little notch at the top of your screen, over other apps.",
        ) {
            startActivity(Intent(SysSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        root.addView(permissionCard(
            "Notification access", notifAccessOk(), required = false,
            "Lets the notch see what's playing (song, artist, cover) and control it, glance at new " +
                "notifications, and show a timer during calls. Nothing is saved or sent anywhere.\n\n" +
                "If the switch is greyed out (\"Restricted setting\"): open App info, tap ⋮ in the corner, " +
                "choose \"Allow restricted settings\", then come back and try again. Android does this for apps " +
                "installed outside the Play Store.",
            extraLabel = "App info",
            extra = { startActivity(Intent(SysSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) },
        ) {
            startActivity(Intent(SysSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        root.addView(permissionCard(
            "Hear the beat (microphone)", micOk(), required = false,
            "Android files its audio visualizer under the microphone permission. PocketNotch uses it to " +
                "read the beat of whatever your phone is playing. It never opens the microphone, and it never " +
                "records or stores sound. Without it, the eyes still dance to a made-up beat.",
        ) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        })
        if (Build.VERSION.SDK_INT >= 33) {
            root.addView(permissionCard(
                "Show its status notification", postOk(), required = false,
                "Android requires a small \"PocketNotch is running\" notification to keep the notch alive. " +
                    "Allow it so you can stop the notch from there. You can hide it later in Android's settings.",
            ) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
            })
        }

        // ---- Features ----
        root.addView(header("Features"))
        root.addView(toggle("Groove to the real beat", "Use the audio visualizer for beats, tempo and drops.", settings::audioReactive))
        root.addView(toggle("React to notifications", "Eyes go wide and glance at the app's icon. Quiet during Do Not Disturb.", settings::notifications))
        root.addView(toggle("Call indicator", "Green call wing with a live timer. Tap it to return to the call.", settings::calls))
        root.addView(toggle("Show new tracks", "Cover, title and artist for a few seconds when the song changes.", settings::trackCard))
        root.addView(toggle("Hide in fullscreen", "Get out of the way of videos and games.", settings::hideFullscreen))
        root.addView(toggle("Hide in landscape", null, settings::hideLandscape))
        root.addView(toggle("Fall asleep when idle", "Eyes close after two quiet minutes.", settings::sleepWhenIdle))
        root.addView(toggle("Start after reboot", null, settings::startAtBoot))

        root.addView(text("How to use: tap the notch to open the player, tap outside to close it. Long-press it anytime for the player, even during a call.", 13f, dim).apply {
            setPadding(dp(4), dp(18), dp(4), 0)
        })
        root.addView(text("Privacy: PocketNotch has no internet permission. Nothing you play, receive or hear ever leaves your phone.", 13f, dim).apply {
            setPadding(dp(4), dp(10), dp(4), 0)
        })
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && micOk() && NotchService.running) {
            // Restart so the beat tap (and the microphone service type) picks up the new permission.
            NotchService.stop(this)
            root.postDelayed({ NotchService.start(this) }, 400)
        }
        render()
    }

    // ---- Little view helpers ----

    private fun text(s: String, sizeSp: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = sizeSp
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setLineSpacing(0f, 1.15f)
    }

    private fun header(s: String) = text(s.uppercase(), 12f, dim, bold = true).apply {
        letterSpacing = 0.12f
        setPadding(dp(4), dp(28), 0, dp(10))
    }

    private fun rounded(color: Int, radius: Int = 18) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun bigButton(label: String, color: Int, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 17f
        setTextColor(Color.WHITE)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        background = rounded(color, 28)
        stateListAnimator = null
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)).apply { topMargin = dp(10) }
        setOnClickListener { onClick() }
    }

    private fun permissionCard(
        title: String, granted: Boolean, required: Boolean, body: String,
        extraLabel: String? = null, extra: (() -> Unit)? = null, onAllow: () -> Unit,
    ): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(card)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(text(title, 16f, Color.WHITE, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(text(
            if (granted) "✓ Allowed" else if (required) "Needed" else "Optional",
            13f, if (granted) green else if (required) accent else dim, bold = true,
        ))
        box.addView(row)
        box.addView(text(body, 14f, dim).apply { setPadding(0, dp(6), 0, if (granted) 0 else dp(10)) })
        if (!granted) {
            val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            buttons.addView(smallButton("Allow", accent, onAllow))
            if (extraLabel != null && extra != null) buttons.addView(smallButton(extraLabel, Color.rgb(0x33, 0x33, 0x3D), extra).apply {
                (layoutParams as LinearLayout.LayoutParams).marginStart = dp(8)
            })
            box.addView(buttons)
        }
        return box
    }

    private fun smallButton(label: String, color: Int, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        setTextColor(Color.WHITE)
        background = rounded(color, 20)
        stateListAnimator = null
        minHeight = 0; minimumHeight = 0
        setPadding(dp(18), dp(8), dp(18), dp(8))
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40))
        setOnClickListener { onClick() }
    }

    @Suppress("DEPRECATION")
    private fun toggle(title: String, sub: String?, prop: KMutableProperty0<Boolean>): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(card)
            setPadding(dp(16), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(text(title, 15f, Color.WHITE, bold = true))
        if (sub != null) col.addView(text(sub, 13f, dim).apply { setPadding(0, dp(2), dp(8), 0) })
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val sw = Switch(this).apply {
            isChecked = prop.get()
            setOnCheckedChangeListener { _, on -> prop.set(on) }
        }
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        return row
    }
}
