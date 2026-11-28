package io.github.highoncodes.pocketnotch

import android.content.Context
import android.content.SharedPreferences

/** User toggles. Each feature "wing" has its own switch. */
class Settings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("pocketnotch", Context.MODE_PRIVATE)

    var enabled by flag("enabled", false)            // the notch should be running
    var audioReactive by flag("audio_reactive", true) // eyes groove to the real beat
    var notifications by flag("notifications", true)  // eyes react to notifications
    var calls by flag("calls", true)                  // active-call wing with a timer
    var trackCard by flag("track_card", true)         // show the cover when the track changes
    var hideFullscreen by flag("hide_fullscreen", true)
    var hideLandscape by flag("hide_landscape", true)
    var sleepWhenIdle by flag("sleep_when_idle", true)
    var startAtBoot by flag("start_at_boot", true)

    private fun flag(key: String, def: Boolean) = object : kotlin.properties.ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = prefs.getBoolean(key, def)
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Boolean) {
            prefs.edit().putBoolean(key, value).apply()
        }
    }

    fun registerChanges(l: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.registerOnSharedPreferenceChangeListener(l)
    fun unregisterChanges(l: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.unregisterOnSharedPreferenceChangeListener(l)
}
