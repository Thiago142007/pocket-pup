# Pocket Pup — Android Companion Pet App

An installable native Android pet app featuring your custom little furry character! She can live inside her cozy sunlit bedroom **and** wander right across your Android home screen and other apps as an interactive floating screen pet.

## Ready-to-Install APK
- **`dist/PocketPup.apk`** (signed v2/v3, ~1.6 MB, Android 8.0 – 16 / `minSdk 26`, `targetSdk 34`)

## Install on Your Android Phone
1. Copy `dist/PocketPup.apk` to your phone (or install directly over USB with ADB):
   ```bash
   adb install -r dist/PocketPup.apk
   ```
2. If installing directly on the phone, tap the `.apk` file and allow **Install unknown apps** when prompted.
3. Open **Pocket Pup**!

## Features
- **Floating Screen Pet Overlay** — Tap **Bring to Screen** and allow **Display over other apps**. She walks, hops, blinks, breathes, chats with toggleable speech bubbles, sleeps with floating `Zzz`s, and reacts to gravity when dragged and tossed!
  - **Tap**: Headpat with rosy blush, floating hearts, XP, and gentle haptics.
  - **Drag & Flick**: Pick her up and toss her anywhere on your screen.
  - **Double-tap**: Opens a compact floating quick menu (**Treat**, **Play**, **Nap**, **Room**, **✕ Hide**).
  - **Notification Actions**: Persistent low-priority notification with quick **Treat**, **Nap/Wake**, and **Hide** buttons.
- **Cozy In-App Companion Room** — Full-screen illustrated bedroom with ambient dust motes, interactive **bone treats**, a **bouncy toy ball**, nighttime **Nap mode**, tap-to-rename badge, and level-up celebrations.
- **Home Screen Widget** — Add **Pocket Pup Home** from your Android launcher's widget picker to check her mood/bars and give quick **Pet** or **Treat** actions right from your home screen.
- **Customization Sheet (⚙)** — Adjust floating pet size (`68–160 dp`), roaming behavior (**Stay Put**, **Chill**, **Playful**), speech bubbles, and gentle haptics.

## Rebuild from Source
No Gradle sync required — builds cleanly in seconds with the Android SDK:
```bash
./build_apk.sh
```
Requires Android SDK `build-tools/35.0.0`, `platforms/android-34`, Java 11+, and Python 3.
