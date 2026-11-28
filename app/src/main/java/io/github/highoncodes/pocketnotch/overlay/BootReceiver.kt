package io.github.highoncodes.pocketnotch.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings as SysSettings
import io.github.highoncodes.pocketnotch.Settings

/** Bring the notch back after a reboot or an app update, if it was on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val s = Settings(context)
        val boot = intent.action == Intent.ACTION_BOOT_COMPLETED
        if (!s.enabled || (boot && !s.startAtBoot)) return
        if (!SysSettings.canDrawOverlays(context)) return
        try {
            NotchService.start(context)
        } catch (_: Throwable) {
            // Some phones refuse background starts; the user can open the app to start it.
        }
    }
}
