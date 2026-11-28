package io.github.highoncodes.pocketnotch.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Notch shape: a floating Dynamic-Island-style capsule, or the classic notch hanging from the edge. */
enum class IslandStyle { ISLAND, NOTCH }

/** How the eyes are drawn. */
enum class EyeStyle { CAPSULE, ROUND, BAR }

/** Eye expressions a per-app reaction can use. */
enum class ReactionMood(val label: String) {
    CURIOUS("Curious"), HAPPY("Happy"), WIDE("Surprised"), SQUINT("Squint"), HEART("Heart eyes"), CALM("Calm"), STAR("Starry")
}

/** How the eyes react to a notification from one app. tint == null: take the colour from the app icon. */
data class Reaction(val mood: ReactionMood, val tint: Int? = null)

/** Every user setting, as one immutable snapshot the overlay reads each frame. */
data class NotchPrefs(
    val enabled: Boolean = false,
    // Features
    val audioReactive: Boolean = true,
    val notifications: Boolean = true,
    val calls: Boolean = true,
    val trackCard: Boolean = true,
    val charging: Boolean = true,
    val navigation: Boolean = true,
    val recordingDots: Boolean = true,
    val sleepSchedule: Boolean = true,
    val sleepStart: Int = 23 * 60,      // minutes after midnight
    val sleepEnd: Int = 7 * 60,
    val sleepWhenIdle: Boolean = true,
    val shake: Boolean = true,
    val moods: Boolean = true,
    val gestures: Boolean = true,
    val hapticDrops: Boolean = false,
    val hapticBeats: Boolean = false,
    val hideFullscreen: Boolean = true,
    val hideLandscape: Boolean = true,
    val startAtBoot: Boolean = true,
    // Look
    val style: IslandStyle = IslandStyle.ISLAND,
    val eyeStyle: EyeStyle = EyeStyle.CAPSULE,
    val glow: Boolean = true,
    val glowIntensity: Float = 1f,       // 0.2 .. 1.6
    val size: Float = 1f,                // 0.8 .. 1.3
    val snapToCamera: Boolean = true,    // center on the punch-hole camera when there is one
    val offsetX: Float = 0f,             // -1..1 = up to a quarter of the screen width left/right
    val offsetY: Float = 0f,             // 0..1 = up to 80dp down from the default spot
    // Per-app notification reactions (package name -> reaction)
    val reactions: Map<String, Reaction> = DEFAULT_REACTIONS,
)

val DEFAULT_REACTIONS: Map<String, Reaction> = mapOf(
    "com.whatsapp" to Reaction(ReactionMood.HAPPY, 0xFF25D366.toInt()),
    "com.whatsapp.w4b" to Reaction(ReactionMood.HAPPY, 0xFF25D366.toInt()),
    "org.telegram.messenger" to Reaction(ReactionMood.HAPPY, 0xFF2AABEE.toInt()),
    "com.google.android.apps.messaging" to Reaction(ReactionMood.CURIOUS, 0xFF4F8CFF.toInt()),
    "com.samsung.android.messaging" to Reaction(ReactionMood.CURIOUS, 0xFF4F8CFF.toInt()),
    "com.instagram.android" to Reaction(ReactionMood.HEART, 0xFFFF3D8B.toInt()),
    "com.google.android.gm" to Reaction(ReactionMood.SQUINT, 0xFFEA4335.toInt()),
    "com.microsoft.office.outlook" to Reaction(ReactionMood.SQUINT, 0xFF0F78D4.toInt()),
    "com.Slack" to Reaction(ReactionMood.WIDE, 0xFFE01E5A.toInt()),
    "com.discord" to Reaction(ReactionMood.HAPPY, 0xFF5865F2.toInt()),
    "com.snapchat.android" to Reaction(ReactionMood.WIDE, 0xFFFFFC00.toInt()),
    "com.twitter.android" to Reaction(ReactionMood.CURIOUS, 0xFFE7E9EA.toInt()),
    "com.google.android.calendar" to Reaction(ReactionMood.WIDE, 0xFF4285F4.toInt()),
    "com.spotify.music" to Reaction(ReactionMood.STAR, 0xFF1DB954.toInt()),
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pocketnotch")

/**
 * Settings live in DataStore. [current] is an always-up-to-date snapshot, so the overlay can read
 * settings every frame and react to changes instantly, with no restarts.
 */
object SettingsStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val state = MutableStateFlow(NotchPrefs())
    val current: StateFlow<NotchPrefs> = state
    val prefs: NotchPrefs get() = state.value
    @Volatile var loaded = false; private set
    private var app: Context? = null

    private object K {
        val enabled = booleanPreferencesKey("enabled")
        val audioReactive = booleanPreferencesKey("audio_reactive")
        val notifications = booleanPreferencesKey("notifications")
        val calls = booleanPreferencesKey("calls")
        val trackCard = booleanPreferencesKey("track_card")
        val charging = booleanPreferencesKey("charging")
        val navigation = booleanPreferencesKey("navigation")
        val recordingDots = booleanPreferencesKey("recording_dots")
        val sleepSchedule = booleanPreferencesKey("sleep_schedule")
        val sleepStart = intPreferencesKey("sleep_start")
        val sleepEnd = intPreferencesKey("sleep_end")
        val sleepWhenIdle = booleanPreferencesKey("sleep_when_idle")
        val shake = booleanPreferencesKey("shake")
        val moods = booleanPreferencesKey("moods")
        val gestures = booleanPreferencesKey("gestures")
        val hapticDrops = booleanPreferencesKey("haptic_drops")
        val hapticBeats = booleanPreferencesKey("haptic_beats")
        val hideFullscreen = booleanPreferencesKey("hide_fullscreen")
        val hideLandscape = booleanPreferencesKey("hide_landscape")
        val startAtBoot = booleanPreferencesKey("start_at_boot")
        val style = stringPreferencesKey("style")
        val eyeStyle = stringPreferencesKey("eye_style")
        val glow = booleanPreferencesKey("glow")
        val glowIntensity = floatPreferencesKey("glow_intensity")
        val size = floatPreferencesKey("size")
        val snapToCamera = booleanPreferencesKey("snap_to_camera")
        val offsetX = floatPreferencesKey("offset_x")
        val offsetY = floatPreferencesKey("offset_y")
        val reactions = stringPreferencesKey("reactions")
    }

    /** Call once from Application.onCreate. */
    fun init(context: Context) {
        if (app != null) return
        app = context.applicationContext
        scope.launch {
            context.applicationContext.dataStore.data.collect { p ->
                state.value = read(p)
                loaded = true
            }
        }
    }

    /** Suspend until the first value is loaded (for boot-time decisions). */
    suspend fun load(context: Context): NotchPrefs {
        init(context)
        return read(context.applicationContext.dataStore.data.first())
    }

    /** Change settings: `SettingsStore.edit { it.copy(calls = false) }`. Applied in memory at once, saved in the background. */
    fun edit(transform: (NotchPrefs) -> NotchPrefs) {
        val next = transform(state.value)
        state.value = next
        val ctx = app ?: return
        scope.launch { ctx.dataStore.edit { write(it, next) } }
    }

    private fun read(p: Preferences): NotchPrefs {
        val d = NotchPrefs()
        return NotchPrefs(
            enabled = p[K.enabled] ?: d.enabled,
            audioReactive = p[K.audioReactive] ?: d.audioReactive,
            notifications = p[K.notifications] ?: d.notifications,
            calls = p[K.calls] ?: d.calls,
            trackCard = p[K.trackCard] ?: d.trackCard,
            charging = p[K.charging] ?: d.charging,
            navigation = p[K.navigation] ?: d.navigation,
            recordingDots = p[K.recordingDots] ?: d.recordingDots,
            sleepSchedule = p[K.sleepSchedule] ?: d.sleepSchedule,
            sleepStart = p[K.sleepStart] ?: d.sleepStart,
            sleepEnd = p[K.sleepEnd] ?: d.sleepEnd,
            sleepWhenIdle = p[K.sleepWhenIdle] ?: d.sleepWhenIdle,
            shake = p[K.shake] ?: d.shake,
            moods = p[K.moods] ?: d.moods,
            gestures = p[K.gestures] ?: d.gestures,
            hapticDrops = p[K.hapticDrops] ?: d.hapticDrops,
            hapticBeats = p[K.hapticBeats] ?: d.hapticBeats,
            hideFullscreen = p[K.hideFullscreen] ?: d.hideFullscreen,
            hideLandscape = p[K.hideLandscape] ?: d.hideLandscape,
            startAtBoot = p[K.startAtBoot] ?: d.startAtBoot,
            style = p[K.style]?.let { runCatching { IslandStyle.valueOf(it) }.getOrNull() } ?: d.style,
            eyeStyle = p[K.eyeStyle]?.let { runCatching { EyeStyle.valueOf(it) }.getOrNull() } ?: d.eyeStyle,
            glow = p[K.glow] ?: d.glow,
            glowIntensity = p[K.glowIntensity] ?: d.glowIntensity,
            size = p[K.size] ?: d.size,
            snapToCamera = p[K.snapToCamera] ?: d.snapToCamera,
            offsetX = p[K.offsetX] ?: d.offsetX,
            offsetY = p[K.offsetY] ?: d.offsetY,
            reactions = p[K.reactions]?.let { decodeReactions(it) } ?: d.reactions,
        )
    }

    private fun write(p: androidx.datastore.preferences.core.MutablePreferences, s: NotchPrefs) {
        p[K.enabled] = s.enabled
        p[K.audioReactive] = s.audioReactive
        p[K.notifications] = s.notifications
        p[K.calls] = s.calls
        p[K.trackCard] = s.trackCard
        p[K.charging] = s.charging
        p[K.navigation] = s.navigation
        p[K.recordingDots] = s.recordingDots
        p[K.sleepSchedule] = s.sleepSchedule
        p[K.sleepStart] = s.sleepStart
        p[K.sleepEnd] = s.sleepEnd
        p[K.sleepWhenIdle] = s.sleepWhenIdle
        p[K.shake] = s.shake
        p[K.moods] = s.moods
        p[K.gestures] = s.gestures
        p[K.hapticDrops] = s.hapticDrops
        p[K.hapticBeats] = s.hapticBeats
        p[K.hideFullscreen] = s.hideFullscreen
        p[K.hideLandscape] = s.hideLandscape
        p[K.startAtBoot] = s.startAtBoot
        p[K.style] = s.style.name
        p[K.eyeStyle] = s.eyeStyle.name
        p[K.glow] = s.glow
        p[K.glowIntensity] = s.glowIntensity
        p[K.size] = s.size
        p[K.snapToCamera] = s.snapToCamera
        p[K.offsetX] = s.offsetX
        p[K.offsetY] = s.offsetY
        p[K.reactions] = encodeReactions(s.reactions)
    }

    private fun encodeReactions(m: Map<String, Reaction>): String {
        val o = JSONObject()
        for ((pkg, r) in m) {
            o.put(pkg, JSONObject().put("mood", r.mood.name).apply { r.tint?.let { put("tint", it) } })
        }
        return o.toString()
    }

    private fun decodeReactions(s: String): Map<String, Reaction>? = try {
        val o = JSONObject(s)
        val out = LinkedHashMap<String, Reaction>()
        for (k in o.keys()) {
            val r = o.getJSONObject(k)
            val mood = runCatching { ReactionMood.valueOf(r.getString("mood")) }.getOrDefault(ReactionMood.CURIOUS)
            out[k] = Reaction(mood, if (r.has("tint")) r.getInt("tint") else null)
        }
        out
    } catch (_: Throwable) {
        null
    }
}
