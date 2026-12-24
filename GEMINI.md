# Forest Aura (Purga)

Purga is a free Android app that plays nature sounds (birds, water, forest ambiance, etc.). It is ad-free, lightweight, and supports multiple simultaneous sounds, customizable volume, sleep timer, and background playback.

## Project Structure

- `app/`: Main application module.
  - `src/main/java/com/leonidshutov/purga/`: Application source code.
    - `SoundManager.kt`: Singleton managing the sound catalog (built-in + custom), lazy `ExoPlayer` instances with per-sound stereo panning, saved mixes & presets, random mix generator, favorites, master volume, fade-in/fade-out, audio focus mode, safe volume updates, JSON backup/restore, and sleep timer.
    - `StereoPanAudioProcessor.kt`: Lightweight Media3 16-bit PCM stereo panning processor and `StereoPanMath` clamped unity-gain stereo balance helper.
    - `SavedMixModels.kt`: Data models and JSON codec (`SavedMixCodec`) for saved mixes and full backup export/import.
    - `CustomSoundRepository.kt`: SAF-based importer storing custom MP3/audio files inside app-internal storage (`filesDir/custom_sounds/`) with rename/delete support.
    - `SleepTimerUtils.kt`: Pure overflow-safe sleep timer validation, duration conversion, remaining-time math, fade-out multiplier, and formatting helpers.
    - `ButtonData.kt`: Data class for sound button UI state (stable key, position, volume, stereo pan, playing/favorite state, custom flag).
    - `ForegroundService.kt`: Handles background playback and platform `MediaSession` + `Notification.MediaStyle` controls (Play/Pause, Stop, +15 min timer).
    - `PurgaTileService.kt`: Quick Settings tile (`TileService`) to toggle Purga playback from the notification shade.
    - `PurgaWidgetProvider.kt`: Lightweight `RemoteViews` home screen widget with Play/Pause, Play Favorites, and tap-to-open controls.
    - `MainActivity.kt`: Slim edge-to-edge activity entry point hosting `ui/MainScreen.kt` and theme/locale setup.
    - `ui/`: Modular Compose UI screens and components (`MainScreen.kt`, `SoundComponents.kt`, `SettingsScreen.kt`, `Dialogs.kt`, `ActiveMixSheet.kt`).
    - `MainViewModel.kt`: UI state wrapper delegating playback, stereo pan, saved mixes, random mix, favorites, custom sounds, backup/restore, volume, settings, and timer actions.
    - `SoundPreferences.kt`: Persists active sounds, favorites, per-sound volumes/pans, saved mixes, master volume, fade duration, last custom timer, mix-with-other-apps, auto-resume, keep-screen-on, and background playback.
    - `ThemeManager.kt`: Manages light/dark/system theme preference.
    - `LanguageManager.kt`: Manages persistent in-app locale selection (`system`, `en`, `ru`) and context wrapping.
    - `NotificationActionReceiver.kt`: Routes notification Play/Pause/Stop/+15 min actions to `ForegroundService`.
    - `ui/theme/`: Material 3 theme, forest colors, and typography (`Theme.kt`, `Color.kt`, `Type.kt`).
  - `src/main/res/raw/`: 48 full-length nature/ambience/noise audio files (48 kbps VBR Opus `.ogg`, ~107 MB total) and `keep.xml`.
  - `src/main/res/values*/strings.xml`: Localized strings (default English and Russian).
- `SOUND_CREDITS.md`: Licensing/attribution list for CC0 BigSoundBank field recordings and generated White/Pink noise tracks.
- `build.gradle.kts`: Project-level build configuration.
- `app/build.gradle.kts`: App-level build configuration (includes root-relative `local.properties` release signing lookup).
- `gradle/wrapper/gradle-wrapper.properties`: Gradle wrapper configuration.

## Tech Stack

- **Language:** Kotlin 2.5.0
- **Build System:** Android Gradle Plugin (AGP) 9.5.3 (built-in Kotlin), Gradle 9.9.4
- **UI Framework:** Jetpack Compose (BOM 2026.12.00), Material 3 1.5.0, edge-to-edge
- **Architecture:** MVVM (`MainViewModel`) with `SoundManager` singleton
- **Background Work:** Foreground Service (`mediaPlayback`) for continuous audio playback
- **Dependency Injection:** Manual
- **Logging:** Timber 5.0.1
- **Java / JVM Target:** 21

## Guidelines & Standards

- **Android Versioning:**
  - `minSdk`: 29 (Android 10)
  - `targetSdk`: 36 (Android 16 — meets Google Play's August 31, 2026 requirement)
  - `compileSdk`: 37.1 (required by Compose BOM 2026.12.00)
- **IDE / JDK Compatibility:** Use JDK 21 (or compatible JBR for Android Studio with AGP 9.5.x).
- **Coding Style:** Follow standard Kotlin and Compose best practices.
- **Naming Conventions:** Standard Android/Kotlin naming.

## Fixed Issues

- **Crash on Release Build:** Fixed by adding ProGuard rules for the `R` class and `keep.xml` for raw resources, plus root-relative keystore path resolution in `app/build.gradle.kts`.
- **Redundant MediaPlayer Initialization:** Refactored into `SoundManager` to ensure consistent state between UI and background service.
- **Wrong ViewModel usage in Service:** `MainViewModel` is no longer incorrectly instantiated in `ForegroundService`.
- **Playback, Volume, & Lifecycle Bugs:** Restored per-sound volume after `MediaPlayer.reset()`, preserved active sound selection on `stopAllPlayers` so Play/Resume works from UI and notification, preserved playback and sleep timer across configuration changes (`isChangingConfigurations`) and backgrounding, avoided notification ID collisions (foreground ID `1`, timer-end ID `2`), and switched notification actions to `ContextCompat.startForegroundService`.
- **Theme & Locale Persistence:** Added `LanguageManager` and `SoundManager.refreshLabels` so language choices persist across restarts and update sound labels; fixed `"system"` theme to follow `isSystemInDarkTheme()`.
- **Vertical Scrolling & Edge-to-Edge:** Added `verticalScroll` with a visible `Modifier.verticalScrollbar` indicator on `SoundGroups`, scrollable settings/dialogs, and `enableEdgeToEdge()` with safe-drawing insets.
- **Material 3 1.5.0 Deprecations & Play Compliance:** Migrated `ListItem` to trailing `content` lambda and `Slider` to `SliderState`; bumped `targetSdk` to `36` (Android 16), added explicit `android:exported="false"` on internal receiver/service, and disabled Play App Bundle language splitting (`bundle.language.enableSplit = false`) so in-app EN/RU switching works in Play installs.
- **Bug Audit Fixes:** Persisted active sounds by stable `fileName` keys instead of `R.raw` IDs; switched `SoundManager` to lazy `ExoPlayer` lifecycle with safe `setVolume`; hardened `ForegroundService` (`START_NOT_STICKY`, detach on pause, guarded `startForeground`); fixed sleep timer `Int` overflow, Doze drift (`elapsedRealtime`), `H:MM:SS` formatting, and cancellation on manual stop; gave dark/light themes distinct forest palettes and safe `Activity` unwrapping; added `BackHandler` for settings, `rememberSaveable` for group expansion, empty-Play toast, localized RU/channel/accessibility strings, and monochrome `ic_notification`.
- **On-Device Media Playback & Notification Fixes:** Migrated multi-sound playback to Media3 `ExoPlayer` `1.11.2` (with audio offload disabled so adding a second sound mixes cleanly without interrupting the first, `WAKE_MODE_LOCAL`, and gapless looping); added central `AudioManager.AudioFocusRequest` (pauses other music players, handles transient loss & ducking) and `ACTION_AUDIO_BECOMING_NOISY` pause on headphone disconnect; upgraded `ForegroundService` to platform `MediaSession` + `Notification.MediaStyle` showing live sound names, pluralized count/timer subtitle, forest artwork, Play/Pause/Stop controls, lock-screen media controls, and reliable tap-to-open (`singleTop` + `setSessionActivity`); replaced the sleep timer calendar icon with `ic_sleep_timer.xml`.
- **Pause-Last-Sound Persistence Fix:** Guarded `savePlayingSounds(activeKeys)` in `pauseSound()` and player error/catch handlers so pausing the final active sound individually preserves it for close/reopen/Play.
- **Stop Playback on App Close (Keep Background Playback):** Updated `ForegroundService.onTaskRemoved()` and `ObserveLifecycle` `ON_DESTROY` (`activity.isFinishing && !isChangingConfigurations`) so swiping the app away from Recents or exiting it stops playback (while saving active sounds for next launch/Play), clears the notification, and cancels the timer — while pressing Home, switching apps, locking the screen, or rotating still keeps playing when *Play sounds in background* is enabled.

## Development Tasks

1. **DONE:** Update project to follow current Android practices (Kotlin version, Compose compiler, etc.).
2. **DONE:** Investigate and fix the crash in release/distribution builds.
3. **DONE:** Fix playback/lifecycle/theme/locale bugs and add vertical scrolling with a visible scrollbar indicator.
4. **DONE:** Upgrade to Gradle 9.9.4, AGP 9.5.3 (built-in Kotlin), Kotlin Compose plugin 2.5.0, Compose BOM 2026.12.00, `compileSdk = 37.1`, `targetSdk = 36`, latest AndroidX dependencies, fix Material 3 1.5.0 deprecation warnings, and validate Google Play compliance.
5. **DONE:** Fix all audited bugs, add `SleepTimerUtilsTest`, clean duplicate/template resources, and update `README.md`.
6. **DONE:** Fix device-tested bugs (audio focus, multi-sound mixing stutter via ExoPlayer, sleep timer icon, `MediaSession` + `MediaStyle` notification with tap-to-open).
7. **DONE:** Full-bleed forest green cloud-wind-snowflake icon + matching notification artwork/icons, `+15 min` notification timer action, Favorites + Play Favorites, Custom MP3 import ("My Sounds"), sticky Now Playing bar + Active Mix sheet, active category badges, persistent per-sound volumes, master volume, fade-in/fade-out, mix-with-other-apps toggle, auto-resume, keep-screen-on, and About/Privacy section.
8. **DONE:** Fix `pauseSound` persistence bug, add Saved Mixes & starter presets, Quick Settings tile (`PurgaTileService`), in-app `+15 min` timer pill & last custom timer memory, per-sound stereo panning (`StereoPanAudioProcessor`), Random/"Surprise Me" mix, home screen widget (`PurgaWidgetProvider`), sound search/filter bar, SAF JSON backup export/import, split `MainActivity.kt` into `ui/` components, remove unused legacy PNGs, and add `StereoPanMathTest`. (Bedtime reminder intentionally omitted.)
9. **DONE:** Re-encode all 21 existing full-length tracks to 48 kbps VBR Opus `.ogg` (`143.9 MB → 73.3 MB`), expand library to 48 sounds across 8 sections (added Rain, Cozy & Ambience, Noise; 25 CC0 BigSoundBank recordings + generated stereo White/Pink noise, no Brown noise, Barn Owl under Birds, Lake Sounds grouped under Water), add *Rainy Tent* & *Fireside Evening* presets, EN/RU labels, `keep.xml` rules, and `SOUND_CREDITS.md`.
10. **DONE:** Pre-release polish for `v0.3` (`versionCode = 5`): excluded `custom_sounds/` from cloud Auto Backup (`backup_rules.xml`, `data_extraction_rules.xml`), updated `PRIVACY.md` and `README.md`, and added in-app *Sound Credits* link in Settings.
11. **DONE:** Added GitHub Actions workflows (`.github/workflows/ci.yml` for PR/push lint, test, and debug APK; `.github/workflows/release.yml` for tagged `v*` signed APK + SHA-256 GitHub Releases and signed Play `.aab` workflow artifacts).
12. **DONE:** Added Fastlane store metadata under `fastlane/metadata/android/{en-US,ru-RU}/` (titles, short/full descriptions, `changelogs/5.txt`, 512×512 `icon.png`, and `phoneScreenshots/` placeholder) ready for F-Droid/IzzyOnDroid and Google Play.
13. **DONE:** Published signed `v0.3` GitHub Release, added download links/badges to `README.md`, created 1024×500 `featureGraphic.png`, uploaded 6 phone screenshots, and drafted `fdroid/com.leonidshutov.purga.yml` for F-Droid submission (main F-Droid has no APK size limit; IzzyOnDroid caps at 30 MB).
14. **DONE:** Prepared `v0.3.1` (`versionCode = 6`) for F-Droid reproducible builds: disabled `dependenciesInfo` (`includeInApk = false`, `includeInBundle = false`), switched `signingConfigs.getByName("release")` → `findByName("release")` (safe when F-Droid strips `signingConfigs`), and added `changelogs/6.txt` (EN/RU).
15. **DONE:** Switched `applicationId` to `com.leonidshutov.purga.app` (keeping Kotlin `namespace = "com.leonidshutov.purga"`), updated `PRIVACY.md` contact email to `leonidshutov81@gmail.com`, updated `ExampleInstrumentedTest`, bumped to `v0.3.2` (`versionCode = 7`), added `changelogs/7.txt`, and renamed F-Droid metadata recipe to `fdroid/com.leonidshutov.purga.app.yml`.
