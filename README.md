<div align="center">

<img src="docs/icon.jpg" width="96" height="96" alt="MyShelf Icon" style="border-radius: 22px;" />

# MyShelf

### 100% Local Cinema Video Player for Android

Turn movies and TV shows stored on your Android phone or SD card into a sleek, self-organizing personal cinema library — with **zero media servers, zero LAN shares, zero ads, and zero tracking**.

[![Latest Release](https://img.shields.io/github/v/release/labcode7/MyShelf?style=flat-square&color=111111&label=Release)](https://github.com/labcode7/MyShelf/releases/latest)
[![Total Downloads](https://img.shields.io/github/downloads/labcode7/MyShelf/total?style=flat-square&color=2b2b2b&label=Downloads)](https://github.com/labcode7/MyShelf/releases/latest)
[![GitHub Stars](https://img.shields.io/github/stars/labcode7/MyShelf?style=flat-square&color=444444&label=Stars)](https://github.com/labcode7/MyShelf/stargazers)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/labcode7/MyShelf/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://github.com/labcode7/MyShelf)

[**Download Latest APK**](https://github.com/labcode7/MyShelf/releases/latest) • [**Landing Page**](https://labcode7.github.io/MyShelf/) • [**Report a Bug**](https://github.com/labcode7/MyShelf/issues)

</div>

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/01_home.jpg" width="18%" alt="MyShelf Home" />
  <img src="docs/screenshots/02_library.jpg" width="18%" alt="MyShelf Local Library" />
  <img src="docs/screenshots/03_details_movie.jpg" width="18%" alt="MyShelf Movie Details" />
  <img src="docs/screenshots/04_details_tv.jpg" width="18%" alt="MyShelf TV Show Details" />
  <img src="docs/screenshots/06_settings.jpg" width="18%" alt="MyShelf Settings" />
</p>

<p align="center">
  <img src="docs/screenshots/05_player_pause_landscape.jpg" width="84%" alt="MyShelf Landscape Player Cinematic Pause" />
</p>

---

## Why MyShelf?

Most modern cinema-style Android players force you to run a Jellyfin, Plex, or Emby server — while traditional offline players look like plain file managers. **MyShelf** bridges the gap: **everything lives 100% on your device**, yet feels like a native Apple TV / Material You streaming app.

| Feature | MyShelf |
| :--- | :--- |
| **100% Local & Offline-First** | Scans internal storage, SD cards, and user-selected SAF folders (`Scan Selected Folders Only` supported). Zero media servers or network shares. |
| **Apple-Inspired Frosted Glass UI** | Full **Light Mode** & **Dark Mode** with monochrome frosted glass surfaces that keep posters, wide backdrops, and cast thumbnails in full natural color. |
| **Smart Library & Fix Match** | Automatic filename parsing (`S02E03`, year, 4K HDR), dynamic genre filter chips (empty genres hidden automatically), and **Fix Match** by title/year or **IMDb link (`tt...`)**. |
| **Rich Media Details** | Dedicated wide backdrop covers, **IMDb** & **Rotten Tomatoes** ratings, playable **YouTube Trailers**, compact cast pills, and Netflix-style **Seasons & Episodes** browsing. |
| **Cinema-Grade Video Player** | Portrait & Full Landscape with true film aspect ratios, **Orientation Lock**, invisible touch gestures (brightness, smooth volume, seek, hold `2.0x`), full-bleed **Cinematic Pause** overlay with compact seek bar, and **PiP mini-player**. |
| **Multi-Source Subtitles + AI Auto-Sync** | Clean mobile subtitle rendering (no forced stroke) that lifts automatically above controls/pause bars, **Subtitle Edit** (size, position, dark box, color), built-in keyless sources (`Podnapisi`, `YIFY`), plus optional `OpenSubtitles`, `SubDL`, and **Gemini AI Auto-Sync** to fix constant offsets & non-linear release drift. |
| **Skip Intro & Skip Credits** | Pluggable `SkipSegmentProvider` (`IntroDB` keyless community timestamps + optional Gemini AI fallback) cached locally in Room. |
| **Trakt.tv Scrobbling (PKCE)** | Automatic real-time scrobbling (`start`, `pause`, `stop`, watched threshold) with offline Room queue sync. |

---

## Installation

1. Go to [**Releases**](https://github.com/labcode7/MyShelf/releases/latest) and download **`MyShelf-v1.1.0-public.apk`**.
2. Open the APK on your Android device (allow *Install unknown apps* if prompted).
3. Grant **Photos and videos -> Allow all** (or pick specific folders in **Settings -> Local Folders**) and tap **Scan Device**.

> **Privacy Note:** MyShelf contains **zero ads, zero analytics, and zero tracking**. Optional online features (TMDb metadata, subtitles, Trakt scrobbling, Gemini AI sync) only run when you use them, and all metadata is cached locally in Room.

---

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose (Material 3), Coil 3
- **Playback:** AndroidX Media3 (ExoPlayer) + Picture-in-Picture
- **Architecture:** MVVM + Clean Architecture, Hilt DI, Coroutines & Flow, Room Database, WorkManager
- **Networking:** Retrofit, OkHttp

---

## Building From Source

1. Clone the repository:
   ```bash
   git clone https://github.com/labcode7/MyShelf.git
   cd MyShelf
   ```
2. Copy `apikeys.properties.example` to `apikeys.properties` and add any optional API keys you want bundled at build time (`apikeys.properties` is git-ignored).
3. Build & run tests:
   ```bash
   ./gradlew :app:testDebugUnitTest :app:assembleDebug
   ```

---

<div align="center">
  If you enjoy <strong>MyShelf</strong>, consider giving it a ⭐ on GitHub!
</div>
