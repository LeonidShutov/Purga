# Forest Aura (Purga)

Purga is a free Android app that plays nature sounds (birds, water, forest ambiance, etc.). It is ad-free, lightweight, and supports multiple simultaneous sounds, customizable volume, sleep timer, and background playback.

## Project Structure

- `app/`: Main application module.
  - `src/main/java/com/leonidshutov/purga/`: Application source code.
    - `SoundManager.kt`: Singleton that manages sound loading, `MediaPlayer` instances, playback/pause/resume state, and the sleep timer.
    - `ButtonData.kt`: Data class for sound button state (player reference, position, volume, playing state, label).
    - `ForegroundService.kt`: Handles background sound playback and media notification controls using `SoundManager`.
    - `MainActivity.kt`: Main Compose UI entry point, lifecycle observer, sleep timer/settings dialogs, and `Modifier.verticalScrollbar`.
    - `MainViewModel.kt`: UI state wrapper delegating playback and timer actions to `SoundManager` and `SoundPreferences`.
    - `SoundPreferences.kt`: Manages active sound selection and `play_in_background` persistence.
    - `ThemeManager.kt`: Manages light/dark/system theme preference.
    - `LanguageManager.kt`: Manages persistent in-app locale selection (`system`, `en`, `ru`) and context wrapping.
    - `NotificationActionReceiver.kt`: Routes notification Play/Pause actions to `ForegroundService`.
    - `ui/theme/`: Material 3 theme, colors, and typography (`Theme.kt`, `Color.kt`, `Type.kt`).
  - `src/main/res/raw/`: Audio files for nature sounds and `keep.xml`.
  - `src/main/res/values*/strings.xml`: Localized strings (default/English and Russian).
- `build.gradle.kts`: Project-level build configuration.
- `app/build.gradle.kts`: App-level build configuration (includes root-relative `local.properties` release signing lookup).
- `gradle/wrapper/gradle-wrapper.properties`: Gradle wrapper configuration.

## Tech Stack

- **Language:** Kotlin 2.1.21
- **Build System:** Android Gradle Plugin (AGP) 8.8.0, Gradle 8.10.2
- **UI Framework:** Jetpack Compose (BOM 2025.07.00), Material 3, edge-to-edge
- **Architecture:** MVVM (`MainViewModel`) with `SoundManager` singleton
- **Background Work:** Foreground Service (`mediaPlayback`) for continuous audio playback
- **Dependency Injection:** Manual
- **Logging:** Timber 5.0.1
- **Java / JVM Target:** 21

## Guidelines & Standards

- **Android Versioning:**
  - `minSdk`: 29 (Android 10)
  - `targetSdk`: 35 (Android 15)
  - `compileSdk`: 35 (Android 15)
- **IDE / JDK Compatibility:** Android Studio 2024.2.2 (bundled JBR 21) supports up to AGP 8.8.0. When running `./gradlew` from a terminal with a newer system JDK (e.g., JDK 25), set `JAVA_HOME` to JBR 21 or JDK 17 because Gradle 8.10.2 does not run on JDK 25.
- **Coding Style:** Follow standard Kotlin and Compose best practices.
- **Naming Conventions:** Standard Android/Kotlin naming.

## Fixed Issues

- **Crash on Release Build:** Fixed by adding ProGuard rules for the `R` class and `keep.xml` for raw resources, plus root-relative keystore path resolution in `app/build.gradle.kts`.
- **Redundant MediaPlayer Initialization:** Refactored into `SoundManager` to ensure consistent state between UI and background service.
- **Wrong ViewModel usage in Service:** `MainViewModel` is no longer incorrectly instantiated in `ForegroundService`.
- **Playback, Volume, & Lifecycle Bugs:** Restored per-sound volume after `MediaPlayer.reset()`, preserved active sound selection on `stopAllPlayers` so Play/Resume works from UI and notification, preserved playback and sleep timer across configuration changes (`isChangingConfigurations`) and backgrounding, avoided notification ID collisions (foreground ID `1`, timer-end ID `2`), and switched notification actions to `ContextCompat.startForegroundService`.
- **Theme & Locale Persistence:** Added `LanguageManager` and `SoundManager.refreshLabels` so language choices persist across restarts and update sound labels; fixed `"system"` theme to follow `isSystemInDarkTheme()`.
- **Vertical Scrolling & Edge-to-Edge:** Added `verticalScroll` with a visible `Modifier.verticalScrollbar` indicator on `SoundGroups`, scrollable settings/dialogs, and `enableEdgeToEdge()` with safe-drawing insets.

## Development Tasks

1. **DONE:** Update project to follow current Android practices (Kotlin version, Compose compiler, etc.).
2. **DONE:** Investigate and fix the crash in release/distribution builds.
3. **DONE:** Fix playback/lifecycle/theme/locale bugs, upgrade dependencies to the latest AGP 8.8.0-compatible stack (`compileSdk = 35`, `targetSdk = 35`, Java 21, Kotlin 2.1.21, Compose BOM `2025.07.00`), and add vertical scrolling with a visible scrollbar indicator.
