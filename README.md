# Nyapaw WhatsApp

⚠️ AI slop detected. Use at your own risk. XD

**Cleaning up WhatsApp shouldn't be complicated!**

Tired of digging through WhatsApp folders just to find and delete unwanted media?

Nyapaw WhatsApp makes it easier!

Just scan your WhatsApp media, pick what you don't need, and clean it up. No need to browse through complicated folders or deal with confusing file managers.

**Scan. Select. Clean. That's it!**

Simple, right? That's exactly how it should be.

> Nyapaw WhatsApp is not affiliated with WhatsApp or Meta. It only looks at the WhatsApp media folders you give it access to.

## Screenshots

| Home | Clean tab | Clean tab with media selected |
| :---: | :---: | :---: |
| <img src="docs/screenshots/01-home.jpg" alt="Nyapaw WhatsApp home screen with the Scan button" width="240"> | <img src="docs/screenshots/02-clean.jpg" alt="Nyapaw WhatsApp Clean tab showing WhatsApp media categories" width="240"> | <img src="docs/screenshots/03-clean-selected.jpg" alt="Nyapaw WhatsApp Clean tab with the clean action visible after selecting media" width="240"> |

## Features

- **A tidy view of your media.** Images, videos, audio, voice notes, documents, stickers, GIFs, statuses, and more are grouped into the folders WhatsApp already uses. Folders with nothing in them don't show up.
- **Received and sent, separated.** Media folders that have both are split into **Received** and **Sent** sections. You can sort by date or by size.
- **Take a peek before you choose.** Tap a photo, video, audio file, PDF, or supported text document to preview it in the app. Other file types can be opened with an app on your phone.
- **Pick exactly what goes.** A new scan starts with nothing selected. Tick individual files, use **Select all** in a category, or use the Clean tab's **Select all** to mark everything. The Clean action appears once you've picked at least one file.
- **Review before cleaning.** The final screen shows how many files you're removing and how much space you'll free. Files you leave unchecked are kept. Nothing is deleted until you confirm.
- **Scan again whenever you like.** A fresh scan rebuilds the list and resets your selection, so you can do another pass.
- **English and Indonesian.** The app follows your phone's language out of the box, and you can switch between English and Indonesian in the top-left control. It also follows your system's light or dark theme and remembers your choice if you change it.

## Installation

### Just want the app?

Grab the latest APK from the [latest GitHub Release](https://github.com/notarice/Nyapaw-WhatsApp/releases/latest).

1. Download the release APK on your Android device.
2. Open the downloaded file.
3. If Android asks, allow installation from your browser or file manager (unknown sources).
4. Install the app, then open Nyapaw WhatsApp and tap **Broom Icon**.

### Build it yourself

If you're a developer or prefer to build from source:

1. Install the build tools:
   - JDK 17
   - Android SDK platform 34 and build-tools 34.0.0
   - Android NDK 26.1.10909125
   - Rust with `cargo-ndk` and the Android targets `aarch64-linux-android`, `armv7-linux-androideabi`, and `x86_64-linux-android`
2. From the project root, run:

   ```bash
   ./gradlew :app:assembleDebug
   ```

   On Windows, use:

   ```powershell
   .\gradlew.bat :app:assembleDebug
   ```

   If Gradle can't find your SDK, set `ANDROID_HOME` to your Android SDK folder first.
3. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Copy it to your phone and install it. You may need to allow installs from your file manager or unknown sources.

If you use Android Studio, you can also open the project and run the **app** configuration.

## Requirements

- **Android 8.0 (API 26) or newer.** The app is built against Android 14 (API 34).
- **A supported device ABI:** `arm64-v8a`, `armeabi-v7a`, or `x86_64`.
- **Access to your WhatsApp media.** On Android 10 and newer, the app uses Android's system folder picker. On Android 8 and 9, it asks for storage permission.
- **Your media in a standard WhatsApp folder**, such as `Android/media/com.whatsapp` or the legacy `WhatsApp` folder.
- **No root and no account needed.** Some document types may need another app installed to preview them.

## Privacy

Nyapaw WhatsApp is designed to keep your media on your phone.

- **No internet permission.** The app doesn't request Internet access, so it can't upload your media or usage anywhere.
- **No accounts, ads, analytics, or trackers.** There's nothing to sign in to and no telemetry to send.
- **Only WhatsApp media.** It scans supported media files in recognized WhatsApp media folders. Chats, databases, backups, caches, and unrelated folders are skipped.
- **You stay in control.** A new scan starts with every file kept. Files are removed only after you tick them and confirm the review screen.
- **Local previews and cleanup.** Previews and deletion run on your phone. On Android 8 and 9, the storage permission is broader, but the app still limits itself to its known WhatsApp media folders.

## Credits

- **NotArice**: Yes, it's me
- **Special Thanks:** Tanuki and Manogamika
