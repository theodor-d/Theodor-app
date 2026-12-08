# Theodor 1.0-dev

Android development source, based on the approved Theodor mobile prototype and the Fluffy Head V5.1 web controller. Uses Java 17 and AndroidX WebKit to host the existing HTML/JavaScript in an Android WebView, with a native GATT bridge. Package ID: `com.theodor.protogen`.

**This archive contains source, not a compiled or signed APK.** Android SDK and Gradle were unavailable in the build environment; native compilation, installation, Android permission behavior, actual Bluetooth, embedded YouTube and audio capture remain unverified. The GitHub Actions workflow is provided for building and has not been executed. A debug APK is suitable for local testing, not distribution.

## Build on Windows or Linux

1. Extract the archive. Install Android Studio, Android SDK Platform 35 and Build Tools 35.0.0. Use JDK 17, or Android Studio's compatible bundled JDK.
2. Install Gradle 8.9 or choose that installed Gradle distribution in Android Studio's Gradle settings. AGP is pinned to 8.7.3. Open the extracted `Theodor_Android` directory as an existing Gradle project. Allow Gradle to download dependencies.
3. From the project directory, with `ANDROID_HOME` set (or an Android Studio generated `local.properties`), run `gradle :app:assembleDebug`. Optionally generate the wrapper locally first with `gradle wrapper --gradle-version 8.9`, then run `gradlew.bat :app:assembleDebug` on Windows or `./gradlew :app:assembleDebug` on Linux. No Gradle wrapper binary is bundled.
4. The result should be `app/build/outputs/apk/debug/app-debug.apk` if the native build succeeds. You can also use Android Studio's Build APK(s) action. Install on your own Android device for testing, grant Nearby Devices and optionally microphone/notification permissions. The app targets API 34 and requires Android 8.0 or newer.

Alternative: commit this project (including the hidden `.github` directory) to a GitHub repository you control. Run the manually triggered **Build Theodor debug APK** workflow from Actions. A successful build uploads the APK as the `Theodor-debug` artifact. GitHub may need to download tools/dependencies; check the build logs. This workflow is untested here.

## First use

- Keep your existing V5 ESP32 firmware, wiring and panel mapping. No OTA or firmware update is included. Close the old browser controller before connecting. The native scan filters the firmware service UUID `2f7c0001-a1b2-4cc3-8dde-123456789abc`.
- Export your old face presets to JSON first. Import them under Saved. App storage is separate from your browser. The original V2 scene schema is supported, with strict 256-bit validation for each of the three boards. Malformed scenes are rejected/skipped rather than silently truncated. Existing panel-only presets in the bundled controller's storage are retained but managed in that controller.
- Tap a face name to apply all boards. Restore-last-face is initially off; selecting a face enables it. Verify rotation with the panel editor before using the face. Use the Reference face to try the mouth animation.
- Live has 35 scenes. Use firmware playback for existing scenes, or turn it off for app-side streaming. Imported `.theodor` packs are JSON (v1, 96x8, 1–600 frames, each a 768-character binary string, FPS and loop options). Importing new effects does not require reflashing. Import files are data only, not executable code. Streaming is best-effort and can be slower than the selected preview FPS. Existing FRAME commands update boards sequentially, not atomically.
- Music supports local files and playlists. Selected files are copied into browser-managed IndexedDB within the app; this consumes storage and is subject to WebView quota. Face presets, animation packs, settings and favourites persist in localStorage. Export important data before uninstalling. Local music uses Web Audio analysis and remaining-time commands. Voice requests microphone access and streams a 64x8 mouth, leaving the third board alone. Audio sync requires the V5 overlay firmware. Keep the app in the foreground; the visualiser is not a background service.
- The Games and Hardware Test screens open the included V5.1 controller, rebranded as Theodor, using native BLE. YouTube / YouTube Music playback is also in that controller, using embedded playback and microphone analysis when supported. Reconnect after entering it. Android WebView may block embedding for some videos; direct internal playback capture is not included. Use the controller's home button to return. Existing firmware animations, games, countdown and boot sequence are unchanged.
- Notification settings provide event notification hooks for connection, connection loss, local track start, voice capture and exports. Enable notifications in Settings. They are not a MediaSession or foreground service. Haptic feedback is optional.

## Scope and known limitations

Implemented in source: approved blue design and original icon, native BLE scan/connect/disconnect, serial-compatible commands and notification reception, file picker and JSON export, full-face loading, local playlists, app-side frame playback, custom animation capture/import/export, foreground microphone and local file analysis, text modes, themes, event notifications, original controller access. App implementation uses Java rather than Kotlin to minimize dependencies.

Not implemented: automatic BLE reconnection, background BLE/audio service, lock-screen media controls, Quick Settings tile, native playback capture of other apps, automated backup rotation, favourite-face pinning, and a selectable boot face beyond last-face restore. Notification countdown-completion is not wired. No firmware change, OTA, binary transport or onboard animation pack storage. The detailed game and diagnostic pages remain in the bundled controller rather than native screens; the legacy controller keeps its original styling. Live streaming uses the existing text protocol. No promises of screen-off operation.

## Verification performed in the authoring environment

`node --check` passed for both embedded scripts and the bridge. `node tests/frontend-smoke.cjs` passed: 16 workspace render functions with mock DOM, 35 motion frame outputs, 32/64-wide packet encodings, countdown dimensions, simulated native command handoffs, and settings serialization. Browser launch was attempted but navigation was blocked by environment policy. This test does not verify actual DOM interactions, IndexedDB persistence, media playback, Android GATT, Android compilation, or hardware output. Test those on a real device before treating this as production-ready.
