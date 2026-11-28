# Publishing PocketNotch on Google Play

Everything you need to paste into the Play Console is below, in the order the Console asks for it.

## 0. Files

| What | Where |
| --- | --- |
| App bundle to upload | `release/PocketNotch-1.0.0.aab` (rebuild any time with `scripts/build-play-bundle.sh`) |
| Upload key + password | `~/PocketNotch-signing/` (**back this folder up**, never commit it) |
| App icon 512×512 | `docs/play/icon-512.png` |
| Feature graphic 1024×500 | `docs/play/feature-graphic-1024x500.png` |
| Phone screenshots (7) | `docs/play/screenshots/` |
| Privacy policy URL | https://github.com/High-on-codes/PocketNotch/blob/main/PRIVACY.md |

## 1. Create the app

Play Console → **Create app**
- App name: **PocketNotch**
- Default language: English (United States)
- App or game: **App**
- Free or paid: **Free**
- Tick the declarations → **Create app**

## 2. Store listing (Grow → Store presence → Main store listing)

**App name** (30 max)
```
PocketNotch: Dynamic Island
```

**Short description** (80 max)
```
A living Dynamic Island with glowing eyes that dances to your music.
```

**Full description** (4000 max)
```
PocketNotch turns the top of your screen into a living Dynamic Island: a little black island with two glowing eyes that reacts to everything your phone does.

♪ DANCES TO YOUR MUSIC
Play anything – Spotify, YouTube, YouTube Music, SoundCloud, podcasts – and the island grows wings with a live equalizer and glows in the colours of the album art. It listens to the beat: the eyes nod and sway in time, notes float out on strong beats, and when the beat drops, the island bounces, bursts into confetti and goes rainbow.

▶ YOUR MUSIC AT A GLANCE
See the cover, title and artist when a song changes. Tap the island for a full player with a seekable progress bar, previous / play-pause / next and volume. Swipe left or right to skip, double-tap to pause.

🔔 NOTICES YOUR NOTIFICATIONS
When a message arrives, the eyes go wide and glance at the app's icon. Choose a different reaction for every app: happy for WhatsApp, heart eyes for Instagram, a squint for work email. Quiet during Do Not Disturb.

📞 CALLS, ⚡ CHARGING AND 🧭 DIRECTIONS
A green call wing with a live timer. Sparkly eyes and a filling battery when you plug in, tired eyes when the battery is low. The next turn from Google Maps or Waze while you navigate. Small dots while the camera or microphone is in use.

😴 A PERSONALITY OF ITS OWN
It naps when nothing is happening, dozes at night and yawns in the morning, gets dizzy when you shake your phone, stays excited after a big music session and gets bored when it's quiet for too long.

🎨 MAKE IT YOURS
Dynamic Island or classic notch, three eye styles, glow colour strength, size, and position: drag it anywhere along the top. On phones with a punch-hole camera, the camera sits right inside the island.

🔒 PRIVATE BY DESIGN
PocketNotch has no internet permission. Nothing you play, receive or hear ever leaves your phone. No ads, no accounts, no tracking. Free and open source.

Permissions, in plain words:
• Display over other apps – to draw the island.
• Notification access (optional) – for song info and controls, notification glances, calls and directions.
• Microphone (optional) – Android files its audio visualizer under "microphone". PocketNotch uses it to feel the beat of what your phone is playing. It never records anything.
```

**Graphics**: upload the icon, feature graphic and the 7 phone screenshots (they're 1080×1920, which Play accepts for phones; you can reuse them for 7" and 10" tablets).

**Category**: Personalization · **Tags**: Personalization, Music & Audio, Tools
**Contact details**: your email (required), website: https://github.com/High-on-codes/PocketNotch

## 3. App content (Policy → App content)

- **Privacy policy**: https://github.com/High-on-codes/PocketNotch/blob/main/PRIVACY.md
- **App access**: All functionality is available without special access (no login).
- **Ads**: No, my app does not contain ads.
- **Content rating**: run the questionnaire. Category *Utility, Productivity, Communication, or Other*. Answer **No** to everything (no violence, sexual content, gambling, user-generated content, sharing of location, purchases). Expected result: Everyone / PEGI 3.
- **Target audience**: 13 and over (pick 13–15, 16–17, 18+). Don't include under-13 – it pulls in the Families policy for no benefit.
- **News app**: No. **Government app**: No. **Financial features**: none. **Health**: none.
- **Data safety**:
  - Does your app collect or share any of the required user data types? **No.**
  - (Because the app has no internet permission, nothing can be collected or shared.)
  - Is all of the user data collected by your app encrypted in transit? Not applicable (nothing collected).
  - Do you provide a way for users to request that their data is deleted? Not applicable.
- **Foreground service permissions** (Play asks because of Android 14+ service types):
  - **Special use** – "Shows a floating island overlay at the top of the screen that reacts to music, notifications, calls and charging. The overlay must stay on screen while the user uses other apps, which requires a foreground service. The user turns it on and off in the app and from the ongoing notification."
  - **Microphone** – "Used only with the audio Visualizer on the device's own output mix to detect the beat of the music the phone is playing, so the island's eyes can move in time. Nothing is recorded, stored or sent; the app has no internet permission. The user can switch this off ('Groove to the real beat') or deny the microphone permission."
  - Play may ask for a short video: screen-record the app turning the island on and running the **Demo** tab's Show Off Demo, upload it unlisted to YouTube, and paste the link.

## 4. Testing, then production

- **New personal developer account?** Google requires a **closed test with at least 12 testers for 14 days** before you can publish to production. Create a closed testing track, upload the .aab there, add 12+ testers' Google emails (friends, a Google Group), and share the opt-in link. After 14 days, apply for production access in the dashboard.
- **Organization account**: you can go straight to production.

Release steps (Testing → Closed testing, or Production):
1. **Create new release** → accept **Play App Signing** (Google keeps the app signing key; you keep the upload key).
2. Upload `release/PocketNotch-1.0.0.aab`.
3. Release name: `1.0.0` · Release notes: `First release: a living Dynamic Island with music, notifications, calls, charging, navigation and moods.`
4. **Review release** → **Start rollout**.

Review usually takes a few days for a new app.

## 5. Later updates

Bump the version, then run `scripts/build-play-bundle.sh 1.0.1 11` (version name, version code; the code must always go up) and upload the new .aab.
