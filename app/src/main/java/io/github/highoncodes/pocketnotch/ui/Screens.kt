package io.github.highoncodes.pocketnotch.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.highoncodes.pocketnotch.overlay.NotchPreviewView
import io.github.highoncodes.pocketnotch.overlay.NotchService
import io.github.highoncodes.pocketnotch.prefs.EyeStyle
import io.github.highoncodes.pocketnotch.prefs.IslandStyle
import io.github.highoncodes.pocketnotch.prefs.SettingsStore
import kotlinx.coroutines.delay

@Composable
private fun Screen(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Text(title, color = NotchColors.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, color = NotchColors.dim, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp))
        Gap(8)
        content()
        Gap(24)
    }
}

/** The live preview: the real notch model running inside a pretend phone top. */
@Composable
fun Preview(height: Int = 150, draggable: Boolean = false, fakeMusic: Boolean = false) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, NotchColors.line, RoundedCornerShape(24.dp))
    ) {
        AndroidView(
            factory = { ctx -> NotchPreviewView(ctx, draggable) },
            update = { it.fakeMusic = fakeMusic },
            modifier = Modifier.fillMaxWidth().height(height.dp),
        )
    }
}

// ---------------------------------------------------------------- Home

@Composable
fun HomeScreen(refresh: Int, activity: MainActivity) {
    val ctx = LocalContext.current
    val prefs by SettingsStore.current.collectAsState()
    var running by remember { mutableStateOf(NotchService.running) }
    // Follow the real service state, but give a just-tapped switch a moment to take effect.
    var holdUntil by remember { mutableStateOf(0L) }
    LaunchedEffect(refresh) {
        while (true) {
            if (System.currentTimeMillis() > holdUntil) running = NotchService.running
            delay(400)
        }
    }

    Screen("PocketNotch", "A living notch for your phone.") {
        Preview()
        Gap(12)
        NotchCard {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (running) "The notch is on" else "The notch is off", color = NotchColors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (running) "Look at the top of your screen." else if (Perms.overlay(ctx)) "Turn it on to see it everywhere." else "Allow \"Display over other apps\" first.",
                        color = NotchColors.dim, fontSize = 13.sp,
                    )
                }
                Switch(
                    checked = running,
                    onCheckedChange = { on ->
                        holdUntil = System.currentTimeMillis() + 2500
                        if (on) {
                            if (!Perms.overlay(ctx)) {
                                Toast.makeText(ctx, "Allow \"Display over other apps\" first.", Toast.LENGTH_LONG).show()
                                Perms.fixOverlay(ctx)
                            } else {
                                SettingsStore.edit { it.copy(enabled = true) }
                                NotchService.start(ctx)
                                running = true
                            }
                        } else {
                            SettingsStore.edit { it.copy(enabled = false) }
                            NotchService.stop(ctx)
                            running = false
                        }
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = NotchColors.accent, checkedThumbColor = Color.White),
                )
            }
        }

        SectionTitle("Permission health")
        NotchCard {
            Column {
                Health(
                    "Display over other apps", Perms.overlay(ctx), required = true,
                    "Draws the notch at the top of your screen.", "Allow",
                ) { Perms.fixOverlay(ctx) }
                Divider()
                Health(
                    "Notification access", Perms.notifAccess(ctx), required = false,
                    "Music info and controls, notification glances, calls and navigation. If the switch is greyed out, " +
                        "open App info → ⋮ → \"Allow restricted settings\" first.",
                    "Allow", extra = "App info" to { Perms.appInfo(ctx) },
                ) { Perms.fixNotifAccess(ctx) }
                Divider()
                Health(
                    "Hear the beat", Perms.mic(ctx), required = false,
                    "Android files the audio visualizer under \"microphone\". It reads what your phone plays, " +
                        "never the mic, and records nothing.",
                    "Allow",
                ) { activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), MainActivity.REQ_MIC) }
                if (Build.VERSION.SDK_INT >= 33) {
                    Divider()
                    Health(
                        "Status notification", Perms.post(ctx), required = false,
                        "Android requires a small \"PocketNotch is running\" notification.", "Allow",
                    ) { activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), MainActivity.REQ_POST) }
                }
                Divider()
                Health(
                    "Run reliably", Perms.battery(ctx), required = false,
                    "So the phone doesn't close the island: in App info, open Battery and choose \"Unrestricted\".", "Open",
                ) { Perms.fixBattery(ctx) }
            }
        }
        if (prefs.enabled && !running && Perms.overlay(ctx)) {
            Gap(10)
            Text("The notch should be on but isn't running. Toggle it off and on again.", color = NotchColors.orange, fontSize = 13.sp)
        }
        SectionTitle("Tips")
        NotchCard {
            Column(Modifier.padding(16.dp)) {
                Tip("Tap the island", "(or just below it) to open the music player. Tap outside to close it.")
                Tip("Swipe left / right", "on or just below it for the previous / next song. Double-tap to play or pause.")
                Tip("Long-press", "opens the player any time, even during a call.")
                Tip("Look tab", "lets you drag the island to where you like it.")
            }
        }
    }
}

@Composable
private fun Tip(bold: String, rest: String) {
    Row(Modifier.padding(vertical = 4.dp)) {
        Text("•  ", color = NotchColors.accent)
        Text(bold, color = NotchColors.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(" $rest", color = NotchColors.dim, fontSize = 14.sp)
    }
}

@Composable
private fun Health(title: String, ok: Boolean, required: Boolean, desc: String, action: String, extra: Pair<String, () -> Unit>? = null, onFix: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(if (ok) Ok else if (required) NotchColors.accent else NotchColors.orange)
            HGap(10)
            Text(title, color = NotchColors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Pill(if (ok) "Ready" else if (required) "Needed" else "Optional", if (ok) Ok else if (required) NotchColors.accent else NotchColors.dim)
        }
        if (!ok) {
            Text(desc, color = NotchColors.dim, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(start = 20.dp, top = 4.dp))
            Row(Modifier.padding(start = 20.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onFix, colors = ButtonDefaults.buttonColors(containerColor = NotchColors.accent)) { Text(action) }
                if (extra != null) OutlinedButton(onClick = extra.second) { Text(extra.first, color = NotchColors.text) }
            }
        }
    }
}

// ---------------------------------------------------------------- Features

@Composable
fun FeaturesScreen(onReactions: () -> Unit) {
    val ctx = LocalContext.current
    val p by SettingsStore.current.collectAsState()
    Screen("Features", "Turn each thing the notch does on or off. Changes apply instantly.") {
        SectionTitle("Music")
        NotchCard {
            Column {
                ToggleRow("Groove to the real beat", "Beats, tempo and drops from what's playing. Off = a made-up 120 BPM beat.", p.audioReactive) { v -> SettingsStore.edit { it.copy(audioReactive = v) } }
                Divider()
                ToggleRow("Show new tracks", "Cover, title and artist for a few seconds when the song changes.", p.trackCard) { v -> SettingsStore.edit { it.copy(trackCard = v) } }
                Divider()
                ToggleRow("Pill gestures", "Swipe left/right for previous/next, double-tap to play/pause.", p.gestures) { v -> SettingsStore.edit { it.copy(gestures = v) } }
                Divider()
                ToggleRow("Buzz on drops", "A tiny vibration when the beat drops.", p.hapticDrops) { v -> SettingsStore.edit { it.copy(hapticDrops = v) } }
                Divider()
                ToggleRow("Buzz on every beat", "Feel the rhythm. Uses a little more battery.", p.hapticBeats) { v -> SettingsStore.edit { it.copy(hapticBeats = v) } }
            }
        }
        SectionTitle("Phone")
        NotchCard {
            Column {
                ToggleRow("React to notifications", "Eyes go wide and glance at the app's icon. Quiet during Do Not Disturb.", p.notifications) { v -> SettingsStore.edit { it.copy(notifications = v) } }
                Row(
                    Modifier.fillMaxWidth().clickable { onReactions() }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Per-app reactions", color = NotchColors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("${p.reactions.size} apps · WhatsApp happy, Gmail squint, Instagram heart eyes…", color = NotchColors.dim, fontSize = 13.sp)
                    }
                    Text("›", color = NotchColors.dim, fontSize = 24.sp)
                }
                Divider()
                ToggleRow("Call indicator", "Green wing with a live call timer. Tap it to return to the call.", p.calls) { v -> SettingsStore.edit { it.copy(calls = v) } }
                Divider()
                ToggleRow("Navigation", "Next turn and distance from Google Maps or Waze, while navigating.", p.navigation) { v -> SettingsStore.edit { it.copy(navigation = v) } }
                Divider()
                ToggleRow("Charging", "Sparkly eyes and a battery that fills up when you plug in. Tired eyes under 20%.", p.charging) { v -> SettingsStore.edit { it.copy(charging = v) } }
                Divider()
                ToggleRow(
                    "Recording dots",
                    "Green dot while the camera is in use, orange for the microphone" + if (Build.VERSION.SDK_INT >= 35) ", red while the screen is recorded." else ". (Screen recording needs Android 15.)",
                    p.recordingDots,
                ) { v -> SettingsStore.edit { it.copy(recordingDots = v) } }
            }
        }
        SectionTitle("Personality")
        NotchCard {
            Column {
                ToggleRow("Moods", "Excited after a big drop session, bored after a long silence.", p.moods) { v -> SettingsStore.edit { it.copy(moods = v) } }
                Divider()
                ToggleRow("Shake reaction", "Shake your phone and the eyes go dizzy.", p.shake) { v -> SettingsStore.edit { it.copy(shake = v) } }
                Divider()
                ToggleRow("Nap when idle", "Eyes close after five quiet minutes.", p.sleepWhenIdle) { v -> SettingsStore.edit { it.copy(sleepWhenIdle = v) } }
                Divider()
                ToggleRow("Sleep schedule", "Dozes at night, yawns in the morning, wakes when you pick up the phone.", p.sleepSchedule) { v -> SettingsStore.edit { it.copy(sleepSchedule = v) } }
                if (p.sleepSchedule) {
                    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TimeButton(ctx, "Sleeps at", p.sleepStart) { m -> SettingsStore.edit { it.copy(sleepStart = m) } }
                        TimeButton(ctx, "Wakes at", p.sleepEnd) { m -> SettingsStore.edit { it.copy(sleepEnd = m) } }
                    }
                }
            }
        }
        SectionTitle("Behaviour")
        NotchCard {
            Column {
                ToggleRow("Hide in fullscreen", "Get out of the way of videos and games.", p.hideFullscreen) { v -> SettingsStore.edit { it.copy(hideFullscreen = v) } }
                Divider()
                ToggleRow("Hide in landscape", null, p.hideLandscape) { v -> SettingsStore.edit { it.copy(hideLandscape = v) } }
                Divider()
                ToggleRow("Start after reboot", null, p.startAtBoot) { v -> SettingsStore.edit { it.copy(startAtBoot = v) } }
            }
        }
    }
}

@Composable
private fun TimeButton(ctx: Context, label: String, minutes: Int, onPick: (Int) -> Unit) {
    OutlinedButton(onClick = {
        TimePickerDialog(ctx, { _, h, m -> onPick(h * 60 + m) }, minutes / 60, minutes % 60, android.text.format.DateFormat.is24HourFormat(ctx)).show()
    }) {
        Text("$label  ", color = NotchColors.dim, fontSize = 13.sp)
        Text("%02d:%02d".format(minutes / 60, minutes % 60), color = NotchColors.text, fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------- Look

@Composable
fun LookScreen() {
    val p by SettingsStore.current.collectAsState()
    var music by remember { mutableStateOf(true) }
    Screen("Look", "Make it yours. Drag the island in the preview to move it.") {
        Preview(height = 190, draggable = true, fakeMusic = music)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Preview with music", color = NotchColors.dim, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Switch(checked = music, onCheckedChange = { music = it }, colors = SwitchDefaults.colors(checkedTrackColor = NotchColors.accent))
        }

        SectionTitle("Shape")
        Chips(listOf("Dynamic Island" to IslandStyle.ISLAND, "Classic notch" to IslandStyle.NOTCH), p.style) { v -> SettingsStore.edit { it.copy(style = v) } }
        Gap(6)
        Text(
            if (p.style == IslandStyle.ISLAND) "A floating black capsule, like on iPhone. On phones with a punch-hole camera, the camera sits inside it."
            else "Hangs from the top edge of the screen with little curved ears.",
            color = NotchColors.dim, fontSize = 13.sp,
        )

        SectionTitle("Eyes")
        Chips(listOf("Capsule" to EyeStyle.CAPSULE, "Round" to EyeStyle.ROUND, "Slim" to EyeStyle.BAR), p.eyeStyle) { v -> SettingsStore.edit { it.copy(eyeStyle = v) } }

        SectionTitle("Glow")
        NotchCard {
            Column {
                ToggleRow("Glow", "The coloured halo around the pill (from the album art).", p.glow) { v -> SettingsStore.edit { it.copy(glow = v) } }
                LabeledSlider("Intensity", p.glowIntensity, 0.2f..1.6f, enabled = p.glow) { v -> SettingsStore.edit { it.copy(glowIntensity = v) } }
            }
        }

        SectionTitle("Size and position")
        NotchCard {
            Column {
                LabeledSlider("Size", p.size, 0.8f..1.3f) { v -> SettingsStore.edit { it.copy(size = v) } }
                ToggleRow("Snap to camera", "Center on the punch-hole camera so it sits inside the island.", p.snapToCamera) { v -> SettingsStore.edit { it.copy(snapToCamera = v) } }
                LabeledSlider("Left ↔ right", p.offsetX, -1f..1f, hint = "up to ¼ of the screen") { v -> SettingsStore.edit { it.copy(offsetX = v) } }
                LabeledSlider("Up ↕ down", p.offsetY, 0f..1f, hint = "within the top strip", enabled = p.style == IslandStyle.ISLAND) { v -> SettingsStore.edit { it.copy(offsetY = v) } }
                Row(Modifier.padding(start = 16.dp, bottom = 12.dp)) {
                    OutlinedButton(onClick = { SettingsStore.edit { it.copy(offsetX = 0f, offsetY = 0f, size = 1f) } }) {
                        Text("Reset position", color = NotchColors.text)
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> Chips(options: List<Pair<String, T>>, selected: T, onPick: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (label, v) ->
            FilterChip(
                selected = v == selected, onClick = { onPick(v) }, label = { Text(label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NotchColors.accent.copy(alpha = 0.2f), selectedLabelColor = NotchColors.accent,
                    labelColor = NotchColors.text,
                ),
            )
        }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, hint: String? = null, enabled: Boolean = true, onChange: (Float) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = if (enabled) NotchColors.text else NotchColors.dim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (hint != null) Text(hint, color = NotchColors.dim, fontSize = 12.sp)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range, enabled = enabled,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = NotchColors.accent, inactiveTrackColor = NotchColors.line),
        )
    }
}

// ---------------------------------------------------------------- Demo

@Composable
fun DemoScreen(activity: MainActivity) {
    val ctx = LocalContext.current
    fun fire(what: String?) {
        if (!Perms.overlay(ctx)) {
            Toast.makeText(ctx, "Allow \"Display over other apps\" on the Home tab first.", Toast.LENGTH_LONG).show()
            return
        }
        SettingsStore.edit { it.copy(enabled = true) }
        if (what == null) NotchService.start(ctx, NotchService.ACTION_DEMO)
        else NotchService.start(ctx, NotchService.ACTION_TRIGGER, what)
    }
    Screen("Demo", "Show it off. Everything plays on the real notch and in the preview.") {
        Preview(height = 170)
        Gap(14)
        Button(
            onClick = {
                fire(null)
                Toast.makeText(ctx, "Demo running for ~40 s. Look at the top of the screen!", Toast.LENGTH_SHORT).show()
                activity.moveTaskToBack(true)
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NotchColors.accent),
        ) { Text("✨  Show Off Demo", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        SectionTitle("One reaction at a time")
        val items = listOf(
            "🔔" to ("Notification" to "notification"), "📞" to ("Call" to "call"),
            "⚡" to ("Charging" to "charging"), "💫" to ("Shake" to "shake"),
            "🎉" to ("Drop" to "drop"), "🧭" to ("Navigation" to "navigation"),
            "🔴" to ("Recording" to "recording"), "😴" to ("Sleep" to "sleep"),
            "🥱" to ("Yawn" to "yawn"), "🎵" to ("Music" to "music"),
        )
        items.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (emoji, pair) ->
                    val (label, what) = pair
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(NotchColors.card)
                            .border(1.dp, NotchColors.line, RoundedCornerShape(18.dp))
                            .clickable { fire(what) }
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(emoji, fontSize = 22.sp)
                            Text(label, color = NotchColors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- About

@Composable
fun AboutScreen() {
    val ctx = LocalContext.current
    val version = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?" } catch (_: Throwable) { "?" }
    }
    Screen("About") {
        NotchCard {
            Column(Modifier.padding(18.dp)) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(NotchColors.glow).padding(horizontal = 14.dp, vertical = 6.dp)) {
                    Text("PocketNotch $version", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Gap(10)
                Text("A living notch for Android: it vibes to your music, glances at notifications, keeps an eye on calls, and has a personality of its own.", color = NotchColors.text, fontSize = 14.sp, lineHeight = 19.sp)
            }
        }
        SectionTitle("Privacy")
        NotchCard {
            Column(Modifier.padding(18.dp)) {
                Text(
                    "PocketNotch has no internet permission. Nothing you play, receive or hear can leave your phone. " +
                        "The audio visualizer reads the beat of what your phone plays; it never uses the microphone and never records. " +
                        "Notifications are only used to draw a glance for a few seconds and are never stored.",
                    color = NotchColors.dim, fontSize = 14.sp, lineHeight = 19.sp,
                )
            }
        }
        SectionTitle("Open source")
        NotchCard {
            Column {
                Link(ctx, "Privacy policy", "Nothing is collected or sent anywhere", "https://github.com/High-on-codes/PocketNotch/blob/main/PRIVACY.md")
                Divider()
                Link(ctx, "Source code on GitHub", "github.com/High-on-codes/PocketNotch", "https://github.com/High-on-codes/PocketNotch")
                Divider()
                Link(ctx, "WinNotch", "The same idea for Windows", "https://github.com/High-on-codes/WinNotch")
                Divider()
                Text("MIT License · © 2026 noaman", color = NotchColors.dim, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Composable
private fun Link(ctx: Context, title: String, sub: String, url: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Throwable) {} }
            .padding(16.dp)
    ) {
        Text(title, color = NotchColors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(sub, color = NotchColors.accent, fontSize = 13.sp)
    }
}
