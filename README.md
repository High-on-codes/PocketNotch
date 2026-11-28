<h1 align="center">PocketNotch</h1>

<p align="center"><b>A living Dynamic Island for Android.</b><br>
A little black island at the top of your phone with two glowing eyes. It vibes to your music,
glances at your notifications, keeps an eye on calls, charging and navigation, and has moods of its
own. It works with or without a camera hole, and you can put it wherever you like.</p>

<p align="center"><img src="docs/preview.svg" alt="PocketNotch: music, notification, call and player states" width="100%"></p>

<details>
<summary><b>Real screenshots</b> (Android 17 emulator, Pixel 8)</summary>

The Show Off Demo, frame by frame: track card, music wings, the drop, a notification glance, an incoming call and the call timer.

<img src="docs/emulator-demo.png" alt="PocketNotch running the demo on an Android emulator" width="100%">

The companion app: Look (before and after dragging the island), Features and About.

<img src="docs/emulator-app.png" alt="PocketNotch companion app screens" width="100%">
</details>

## 📲 Install

1. **[Download PocketNotch.apk](https://github.com/High-on-codes/PocketNotch/releases/latest/download/PocketNotch.apk)** on your phone.
2. Open the downloaded file. Android will say something like *"For your security, your phone is not
   allowed to install unknown apps from this source"*. Tap **Settings**, turn on **Allow from this
   source**, go back, and tap **Install**.
   (This happens for every app that doesn't come from the Play Store. It's normal.)
3. If Google Play Protect pops up with *"Unsafe app blocked"* or *"App not scanned"*, tap
   **More details → Install anyway**. It does this because the app is new and not on the Play Store.
4. Open **PocketNotch**. On the **Home** tab, fix the items in the permission checklist (at least
   **Display over other apps**), then flip the switch to turn the island on.
5. Open the **Demo** tab and tap **✨ Show Off Demo** to see everything without playing anything.

### The permissions, in plain words

| Permission | Why | Needed? |
| --- | --- | --- |
| **Display over other apps** | To draw the island at the top of your screen, over other apps. | Yes |
| **Notification access** | Song, artist, cover and controls; notification glances; the call timer; Google Maps / Waze directions. | Recommended |
| **Microphone** | Android files its audio visualizer under "microphone". PocketNotch uses it to read the beat of what your phone is *playing*. It never opens the mic and never records anything. | Optional |
| **Notifications** (Android 13+) | For the small "PocketNotch is running" notification Android requires. | Optional |
| **Unrestricted battery** | So the phone doesn't close the island in the background. | Recommended |

The app's **Home** tab shows a permission checklist with a button that fixes each item.

> **"Restricted setting" / the Notification access switch is greyed out?** Android 13+ does this
> for apps installed from outside the Play Store. Open **Settings → Apps → PocketNotch**, tap the
> **⋮** menu in the top corner, choose **Allow restricted settings**, then try again. The app has an
> **App info** button that takes you straight there.

PocketNotch has **no internet permission**, so nothing you play, receive or hear can leave your phone.

## The app

Opening PocketNotch gives you a companion app for everything about the island:

- **Home:** a live preview, the on/off switch, and a permission health checklist.
- **Features:** a switch and a short description for every feature, including the sleep-schedule hours.
- **Per-app reactions:** pick any app, then choose how the eyes react to its notifications and in what
  colour. The defaults are WhatsApp happy, Gmail squint, Instagram heart eyes and Spotify starry.
- **Look:**
  - shape: **Dynamic Island** (floating capsule) or **Classic notch** (hangs from the edge)
  - eye style: capsule, round or slim
  - glow on/off and intensity
  - size
  - **position:** drag the island in the preview, or use the sliders (left/right up to a quarter of
    the screen, up/down within the top strip), and **snap to camera** to center it on the punch-hole
- **Demo:** the Show Off Demo, plus a button for each reaction (notification, call, charging, shake,
  drop, navigation, recording dots, sleep, yawn, music).
- **About:** the version, links and the privacy note.

## What it does

- **Fits your phone.** By default the island centers on your punch-hole camera so the camera sits
  *inside* it, with an eye on each side, like on an iPhone. Without a camera hole it floats at the top
  center. You can move it either way.
- **Music.** Whenever something plays (Spotify, YouTube, YouTube Music, SoundCloud, podcasts, anything
  with media controls), the island grows wings with a note and a live equalizer, and glows in a colour
  taken from the album art.
- **Grooves to the real beat.**
  - It finds bass onsets and the tempo.
  - The eyes nod, squish and sway on every beat, mostly closed in a happy `^ ^`.
  - Notes and a shockwave ring pop out on strong beats.
  - On a **drop** the eyes go wide, the island bounces and shakes, and notes and confetti burst out,
    followed by ~6 s of rainbow hype. There's an optional tiny vibration on drops or on every beat
    (off by default).
- **The player.** Tap the island (or just below it) to open it:
  - cover art, title and artist, with the source app and live BPM
  - a seekable progress bar
  - previous / play-pause / next and a volume slider
- **Gestures.** Swipe the island left or right for the previous or next song, and **double-tap** to
  play or pause, without opening the player. Long-press opens the player any time.
- **Notifications.** The eyes react with a quick surprise, then the app's own **per-app reaction**
  (happy, heart eyes, squint, starry, and so on) while its icon pops out of the island. It stays quiet
  during Do Not Disturb and for silent notifications.
- **Calls.** A green call wing with a live timer, and the handset wiggles while it rings. Tap it to go
  back to the call.
- **Navigation.** While Google Maps or Waze is navigating, the island shows the next turn arrow and the
  distance. Tap it to open the map.
- **Charging.** Plug in and the eyes turn into sparkles while a battery fills up to your level. At 20%
  or less (not charging) the eyes droop and look tired.
- **Recording dots.** A soft dot appears while the camera (green) or microphone (orange) is in use, and
  while the screen is being recorded (red, Android 15+).
- **Personality.**
  - Shake the phone and the eyes go dizzy with spirals.
  - After a long hype session it stays excited for a while.
  - After a long silence it gets bored and looks around.
  - It naps when idle, and follows a **sleep schedule** (23:00 to 07:00 by default): it dozes at night
    with floating *z*'s, wakes when you pick the phone up, and yawns in the morning.
- **Polite.** It hides for fullscreen videos and games and in landscape, slows its animation right down
  when nothing is happening, and stops completely when the screen is off.

## Good to know

- **Beat detection on some phones.** Some manufacturers (some Xiaomi, Huawei and Samsung models) block
  apps from reading the audio output. On those phones the eyes dance to a simulated 120 BPM beat
  instead, and everything else works.
- **Status bar.** Android draws its status bar *above* every app overlay and takes the touches in that
  strip. On phones whose status bar is as tall as the island, **tap or swipe just below the island**:
  PocketNotch keeps a touch area about 24dp under the status bar for exactly that. The clock and
  icons can also sit over the island's edges.
- **What the recording dots can see.** Android doesn't let normal apps watch other apps' permission use
  directly, so PocketNotch uses the public signals:
  - **camera:** any app opening a camera, Android 8+
  - **microphone:** active recordings from any app, Android 10+
  - **screen recording:** only when the recording includes the island itself, Android 15+
- **Navigation** reads Google Maps' / Waze's ongoing notification. If an update changes that
  notification, the wing may show less, or hide itself.
- **Battery savers.** Some phones kill background apps aggressively. Use the "Run reliably" item on the
  Home tab, or set PocketNotch's battery usage to **Unrestricted**.

## Build from source

You need JDK 17 and the Android SDK (Android Studio has both).

```bash
git clone https://github.com/High-on-codes/PocketNotch.git
cd PocketNotch
./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`. Install it with `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

### Releases and signing

GitHub Actions builds a release APK on every push and attaches `PocketNotch.apk` to every `v*` tag's
release. To sign releases with your own key, add these repository secrets: `KEYSTORE_BASE64` (your
`.jks` file, base64-encoded), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. **Without them,
the APK is signed with a throwaway debug key.** It installs fine, but an update signed with a
different key won't install over it, so set up the key before you ship updates to people.

## How it works

| Piece | File | Notes |
| --- | --- | --- |
| Island brain | `overlay/NotchModel.kt` | Springs for size, eyes, tilt and bounce; picks a wing; moods, sleep schedule, gestures and triggers; draws everything on a `Canvas` |
| Eyes | `overlay/EyeRenderer.kt` | Every expression (happy, wide, curious, squint, heart, star, dizzy, tired, bored, yawn, excited...) in three eye styles |
| Wings (features) | `overlay/wings/*.kt` | One class per feature: `MusicWing`, `TrackWing`, `NotifWing`, `CallWing`, `NavWing`, `ChargingWing`, `PlayerWing`, `FaceWing`, `SleepWing`. To add a feature, subclass `Wing` and register it in `NotchModel.wings` |
| Windows | `overlay/NotchService.kt` | Two `TYPE_APPLICATION_OVERLAY` windows: a small touchable one sized to the island, and a click-through one at 80% opacity for glow and particles (Android 12+ only passes touches through overlays at or below that opacity) |
| Media | `media/MediaMonitor.kt` | `MediaSessionManager.getActiveSessions`: title, artist, art, position and controls |
| Notifications, calls, navigation | `media/NotchListenerService.kt` | A `NotificationListenerService`. Calls come from the dialer's ongoing `CATEGORY_CALL` notification and directions from Maps' / Waze's navigation notification, so no phone or location permission is needed |
| System monitors | `features/Monitors.kt` | Battery (`ACTION_BATTERY_CHANGED`), camera (`CameraManager` availability), microphone (`AudioRecordingCallback`), screen recording (`addScreenRecordingCallback`, API 35), shake (accelerometer, screen on only), haptics |
| Audio | `audio/AudioTap.kt` | `Visualizer` on the output mix (session 0): RMS, a <140 Hz bass level and 24 log-spaced FFT bands, with automatic gain |
| Groove | `engine/BeatEngine.kt` | Ported from WinNotch and Notchling. **Beat:** `bass > bassAvg·1.3 + 0.04` with a min gap of `max(0.24 s, period·0.55)`; tempo is the median interval. **Drop:** `energy > 0.3` and `> 2×` the quietest of the last 3 s, after 6 s of listening, at most one per 10 s |
| Settings | `prefs/SettingsStore.kt` | DataStore, mirrored into an in-memory snapshot the overlay reads every frame, so changes in the app apply instantly |
| Companion app | `ui/*.kt` | Jetpack Compose. The live preview (`overlay/NotchPreviewView.kt`) runs the real island model inside the app |

## Sister projects

- **WinNotch**, the same idea for Windows: https://github.com/High-on-codes/WinNotch

## License

[MIT](LICENSE)
