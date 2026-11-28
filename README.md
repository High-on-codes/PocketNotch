<h1 align="center">PocketNotch</h1>

<p align="center"><b>A living notch for Android.</b><br>
A little black island at the top of your phone that vibes to your music, glances at your
notifications and keeps an eye on your calls. It works with or without a camera cutout.</p>

<p align="center"><img src="docs/preview.svg" alt="PocketNotch: music, notification, call and player states" width="100%"></p>

## 📲 Install

1. **[Download PocketNotch.apk](https://github.com/High-on-codes/PocketNotch/releases/latest/download/PocketNotch.apk)** on your phone.
2. Open the downloaded file. Android will say something like *"For your security, your phone is not
   allowed to install unknown apps from this source"*. Tap **Settings**, turn on **Allow from this
   source**, go back, and tap **Install**.
   (This happens for every app that doesn't come from the Play Store. It's normal.)
3. If Google Play Protect pops up with *"Unsafe app blocked"* or *"App not scanned"*, tap
   **More details → Install anyway**. It does this because the app is new and not on the Play Store.
4. Open **PocketNotch**, allow **Display over other apps**, and tap **Start the notch**.
5. Try **✨ Show Off Demo** to see everything without playing anything.

### The permissions, in plain words

| Permission | Why | Needed? |
| --- | --- | --- |
| **Display over other apps** | To draw the notch at the top of your screen, over other apps. | Yes |
| **Notification access** | To see what's playing (song, artist, cover), control it, glance at new notifications, and show a timer during calls. | Recommended |
| **Microphone** | Android files its audio visualizer under "microphone". PocketNotch uses it to read the beat of what your phone is *playing*. It never opens the mic and never records anything. | Optional |
| **Notifications** (Android 13+) | For the small "PocketNotch is running" notification Android requires. | Optional |

> **"Restricted setting" / the Notification access switch is greyed out?** Android 13+ does this
> for apps installed from outside the Play Store. Open **Settings → Apps → PocketNotch**, tap the
> **⋮** menu in the top corner, choose **Allow restricted settings**, then try again. The app has an
> **App info** button that takes you straight there.

PocketNotch has **no internet permission**, so nothing you play, receive or hear can leave your phone.

## What it does

- **Fits your phone.** If you have a punch-hole or notch camera, the pill wraps around it with an eye on
  each side. If you don't, it sits at the top center.
- **Music.** When something plays (Spotify, YouTube, YouTube Music, SoundCloud, podcasts, anything with
  media controls), it grows wings with a note and a live equalizer, and the pill glows in a colour taken
  from the album art.
- **Grooves to the real beat.**
  - It finds bass onsets and the tempo.
  - The eyes nod, squish and sway on every beat, mostly closed in a happy `^ ^`.
  - Notes and a shockwave ring pop out on strong beats.
  - On a **drop** (quiet, then loud within ~3 s) the eyes go wide, the notch bounces and shakes, notes
    and confetti burst out, and the glow cycles through the rainbow for ~6 s of hype.
- **New track.** It shows the cover, title and artist for a few seconds.
- **The player.** Tap the notch to open the player:
  - album art, title and artist, with the source app and live BPM
  - a **seekable** progress bar
  - previous / play-pause / next and a volume slider
  - tap the cover to play or pause; tap outside the player to close it
- **Notifications.** When a notification arrives, the eyes go wide, then curious, and glance at the
  app's icon popping out of the notch, which glows in the icon's colour. This stays quiet during
  **Do Not Disturb** and for silent notifications.
- **Calls.** During a phone call there's a green call wing with a live timer, and the handset wiggles
  while it rings. Tap it to jump back to the call, or long-press for the music player.
- **Polite.**
  - It hides for fullscreen videos and games, and in landscape.
  - It falls asleep after two quiet minutes.
  - It slows its animation right down when nothing is happening, and stops completely when the screen
    is off.
- Every feature has its own switch in the app.

## Good to know

- **Beat detection on some phones.** Some manufacturers (some Xiaomi, Huawei and Samsung models) block
  apps from reading the audio output. On those phones the eyes dance to a simulated 120 BPM beat
  instead, and everything else works normally.
- **Status bar.** Android draws its status bar *above* every app overlay, so your clock and icons can
  sit on top of the notch's edges. Taps on the very top strip go to the status bar; tap the lower part
  of the notch instead.
- **Battery savers.** Some phones kill background apps aggressively. If the notch disappears, set
  PocketNotch's battery usage to **Unrestricted** in Settings → Apps → PocketNotch → Battery.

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
| Notch brain | `overlay/NotchModel.kt` | Springs for size, eyes, tilt and bounce; picks a wing; draws everything on a `Canvas` |
| Wings (features) | `overlay/wings/*.kt` | One class per feature: `MusicWing`, `TrackWing`, `NotifWing`, `CallWing`, `PlayerWing`, `FaceWing`, `SleepWing`. To add a feature, subclass `Wing` and register it in `NotchModel.wings` |
| Windows | `overlay/NotchService.kt` | Two `TYPE_APPLICATION_OVERLAY` windows: a small touchable one sized to the pill, and a click-through one at 80% opacity for glow and particles (Android 12+ only passes touches through overlays at or below that opacity) |
| Media | `media/MediaMonitor.kt` | `MediaSessionManager.getActiveSessions`: title, artist, art, position and controls. It prefers the session that's actually playing |
| Notifications and calls | `media/NotchListenerService.kt` | A `NotificationListenerService`. Calls are detected from the dialer's ongoing `CATEGORY_CALL` notification, so no phone permission is needed |
| Audio | `audio/AudioTap.kt` | `Visualizer` on the output mix (session 0): RMS, a <140 Hz bass level and 24 log-spaced FFT bands, with automatic gain |
| Groove | `engine/BeatEngine.kt` | Ported from WinNotch and Notchling. **Beat:** `bass > bassAvg·1.3 + 0.04` with a min gap of `max(0.24 s, period·0.55)`; tempo is the median interval. **Drop:** `energy > 0.3` and `> 2×` the quietest of the last 3 s, after 6 s of listening, at most one per 10 s |

## Sister projects

- **WinNotch**, the same idea for Windows: https://github.com/High-on-codes/WinNotch

## License

[MIT](LICENSE)
