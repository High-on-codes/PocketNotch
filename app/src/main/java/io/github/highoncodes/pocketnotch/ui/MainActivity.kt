package io.github.highoncodes.pocketnotch.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings as SysSettings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import io.github.highoncodes.pocketnotch.overlay.NotchService

/** The companion app: everything about the notch in one place. */
class MainActivity : ComponentActivity() {
    /** Bumped on resume / permission results so screens re-read permission state. */
    private val refresh = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Light status/navigation bar icons on our dark background.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            NotchTheme { App(refresh.intValue, this) }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh.intValue++
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_MIC && Perms.mic(this) && NotchService.running) {
            // Restart so the beat tap (and the microphone service type) picks up the new permission.
            NotchService.stop(this)
            window.decorView.postDelayed({ NotchService.start(this) }, 400)
        }
        refresh.intValue++
    }

    companion object {
        const val REQ_MIC = 1
        const val REQ_POST = 2
    }
}

enum class Tab(val label: String, val icon: String) {
    HOME("Home", "◉"), FEATURES("Features", "✦"), LOOK("Look", "◐"), DEMO("Demo", "✨"), ABOUT("About", "ⓘ")
}

@Composable
fun App(refresh: Int, activity: MainActivity) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var reactions by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = NotchColors.bg,
        bottomBar = {
            NavigationBar(containerColor = NotchColors.card) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t && !reactions,
                        onClick = { tab = t; reactions = false },
                        icon = { Text(t.icon, fontSize = 18.sp) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NotchColors.accent, selectedTextColor = NotchColors.accent,
                            indicatorColor = NotchColors.accent.copy(alpha = 0.16f),
                            unselectedIconColor = NotchColors.dim, unselectedTextColor = NotchColors.dim,
                        ),
                    )
                }
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().background(NotchColors.bg).padding(inner)) {
            when {
                reactions -> ReactionsScreen(onBack = { reactions = false })
                tab == Tab.HOME -> HomeScreen(refresh, activity)
                tab == Tab.FEATURES -> FeaturesScreen(onReactions = { reactions = true })
                tab == Tab.LOOK -> LookScreen()
                tab == Tab.DEMO -> DemoScreen(activity)
                tab == Tab.ABOUT -> AboutScreen()
            }
        }
    }
}

/** Permission checks and the Settings screens that fix them. */
object Perms {
    fun overlay(c: Context) = SysSettings.canDrawOverlays(c)
    fun notifAccess(c: Context) = NotchService.notificationAccess(c)
    fun mic(c: Context) = c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun post(c: Context) = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    fun battery(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    fun fixOverlay(c: Context) = c.startActivity(Intent(SysSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}")))
    fun fixNotifAccess(c: Context) = c.startActivity(Intent(SysSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    fun appInfo(c: Context) = c.startActivity(Intent(SysSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}")))

    /** Opens the app's own settings, where Battery → "Unrestricted" keeps the island alive (no special permission needed). */
    fun fixBattery(c: Context) {
        try {
            c.startActivity(Intent(SysSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}")))
        } catch (_: Throwable) {
            c.startActivity(Intent(SysSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}

val Ok = Color(0xFF34D359)
