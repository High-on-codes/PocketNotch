package io.github.highoncodes.pocketnotch.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings as SysSettings
import io.github.highoncodes.pocketnotch.prefs.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Bring the notch back after a reboot or an app update, if it was on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val s = SettingsStore.load(context)
                val boot = intent.action == Intent.ACTION_BOOT_COMPLETED
                if (s.enabled && (!boot || s.startAtBoot) && SysSettings.canDrawOverlays(context)) {
                    try {
                        NotchService.start(context)
                    } catch (_: Throwable) {
                        // Some phones refuse background starts; the user can open the app to start it.
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
