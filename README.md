# Purga (Forest Aura)

Purga is a free, open-source, ad-free Android app for mixing nature sounds, ambient soundscapes, and your own audio files offline. Whether you want to relax, focus, fall asleep, or soothe a baby, Purga keeps everything simple, calm, and lightweight.

---

## Download

[![Latest Release](https://img.shields.io/github/v/release/LeonidShutov/Purga?label=GitHub%20Release&color=2e7d32)](https://github.com/LeonidShutov/Purga/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

- **Direct APK (signed):** [Download latest release from GitHub Releases](https://github.com/LeonidShutov/Purga/releases/latest) *(SHA-256 checksum included)*
- **Auto-updates via Obtainium:** Add `https://github.com/LeonidShutov/Purga` in [Obtainium](https://obtainium.imranr.dev/)
- **F-Droid:** [Accepted into F-Droid](https://f-droid.org/packages/com.leonidshutov.purga.app/) *(initial build publishing soon — reproducible builds, auto-updated from tags)*
- **Google Play:** Release in progress

---

## Features

- **48 Built-In Full-Length Sounds (8 Categories)**:
  - **Rain**: Summer Rain, Rain on Puddle, Rain on Tent, Rain on Car Roof, Rain on Windshield
  - **Water**: Beach Waves, Forest Stream, Marsh, Mountain Stream, Ocean Waves, Pebble Shore, Riverside, Sea Cliffs
  - **Forest**: Bonfire, Forest Edge, Night Forest, Rainforest, Wind in Trees
  - **Weather**: Blizzard, Blizzard 2, Heavy Rain, Rain & Storm, Thunder, Wind Outside, Winter Wind
  - **Birds**: Barn Owl, Birds, Birds 2, Birds 3, Canada Geese, Dawn Chorus, Evening Birds, Parrots, Seagulls
  - **Animals**: Cicadas, Frogs, Humpback Whale, Night Crickets, Whales & Dolphins
  - **Cozy & Ambience**: Coffee Shop, Fireplace, Purring Cat, Train Ride, Wind Chimes
  - **Noise**: White Noise, Pink Noise, Fan, Soft AC Hum
- **Layered Mixing, Volume & Stereo Balance**: Combine multiple sounds at once with independent volume, master volume, and left/right stereo panning per sound.
- **Favorites, Saved Mixes & Presets**: Star favorite sounds for 1-tap playback, save your own custom mixes, try 5 built-in starter presets, or tap **Random Mix** for a quick combo.
- **Custom MP3 / Audio Import ("My Sounds")**: Import your own audio files into private app storage (zero storage permissions required), rename/delete them, and mix them with built-in sounds.
- **Sleep Timer with Fade-In / Fade-Out**: Preset or custom durations with memory of your last custom timer, soft fade-out/fade-in options, and quick **`+15 min`** buttons in the app and notification.
- **Background Playback & Media Controls**: Keeps playing when minimized or with the screen off (cleanly stops when you swipe the app closed), respects audio focus and headphone disconnect, and shows a rich `MediaStyle` notification with Play/Pause/Stop/`+15 min` controls.
- **Home Screen Widget, Quick Settings Tile & Search**: Toggle playback from the Quick Settings shade or home screen widget, and filter sounds instantly with the search bar.
- **Backup & Restore**: Export/import favorites, mixes, volumes, stereo balance, and master volume as a local JSON file via the system file picker.
- **Themes & Languages**: Full-bleed forest green light/dark/system themes and in-app English / Russian language switching.
- **Free Forever**: No ads, no subscriptions, no analytics, and 100% offline.

---

## Inspired by Aura Windows App

Purga (meaning *Blizzard* in Russian) is inspired by **Aura by Alexander Glazkov**, a classic Windows app for playing nature sounds.

---

## Building and Installation

### Prerequisites

- Android Studio (latest version recommended) with JDK 21
- Android SDK (API level 29 / Android 10 minimum, `targetSdk 36`, `compileSdk 37.1`)

### Steps

1. **Clone the repository:**
   ```bash
   git clone https://github.com/LeonidShutov/Purga.git
   cd Purga
   ```
2. **Build debug APK or release bundle:**
   ```bash
   ./gradlew assembleDebug
   ./gradlew bundleRelease
   ```
   Release signing reads `signing.storeFile`, `signing.storePassword`, `signing.keyAlias`, and `signing.keyPassword` from `local.properties` (never committed).

---

## Sound Credits & Licensing

All 48 bundled audio tracks are stored as 48 kbps VBR Opus (`.ogg`) files (**294 minutes / 4.9 hours total**, **94 MB**, 47 of 48 tracks 3–35 minutes long), using verified CC0 and public-domain field recordings (BigSoundBank, Radio Aporee, Freesound CC0, NOAA, U.S. National Park Service, and Wikimedia Commons) plus 2 original 5-minute White/Pink noise tracks. See [SOUND_CREDITS.md](SOUND_CREDITS.md) for the full source list, licenses, and durations.

## Privacy Policy

Purga collects zero personal data and includes no ads or trackers. Read the full [Privacy Policy](PRIVACY.md).

## License

Purga is licensed under the GNU General Public License v3.0. See [LICENSE](LICENSE) for details.

## Contributing

Contributions are welcome! Please keep the app simple, offline-first, and distraction-free. Fork the repo, create a branch, and open a pull request.