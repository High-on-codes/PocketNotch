package io.github.highoncodes.pocketnotch

import android.app.Application
import io.github.highoncodes.pocketnotch.prefs.SettingsStore

class PocketNotchApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(this)
    }
}
