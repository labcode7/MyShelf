# MyShelf — 100% Local Cinema Video Player for Android

**MyShelf** turns local video files stored on your Android phone or SD card into a sleek, self-organizing personal cinema library — with **zero media servers, zero LAN shares, zero ads, and zero tracking**.

Built with **Kotlin**, **Jetpack Compose (Material 3)**, **Media3 (ExoPlayer)**, **Room**, and **Hilt**.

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
  <img src="docs/screenshots/05_player_pause_landscape.jpg" width="82%" alt="MyShelf Landscape Player Cinematic Pause" />
</p>

---

## Highlights

- **Apple-Inspired Frosted Glass UI (Light & Dark Mode):** Clean monochrome frosted surfaces that keep movie posters, wide backdrops, and cast thumbnails in full natural color.
- **Smart Local Library & Folder Scanning:** Fast asynchronous `MediaStore` + SAF folder scanning (`Scan Selected Folders Only` supported), dynamic genre/category chips (empty genres hidden automatically), and **Fix Match / IMDb Link (`tt...`)** manual override.
- **Cinema-Grade Video Player:**
  - True film aspect ratios in **Portrait** and **Full Landscape** with an **Orientation Lock** toggle.
  - Invisible touch gestures: left swipe = brightness, right swipe = smooth volume, horizontal swipe = seek, press-and-hold = `2.0x` fast-forward.
  - Full-bleed **Cinematic Pause** overlay with accessible compact seek/progress bar.
  - Automatic **Picture-in-Picture (PiP)** mini-player when leaving the app.
- **Multi-Source Subtitles + AI Auto-Sync (Gemini):**
  - Clean mobile subtitle rendering (no forced stroke) that lifts upward automatically above controls/pause bars.
  - **Subtitle Edit:** Text Size, Vertical Position (`Up`/`Down`), Dark Background Box toggle, and Text Color (`White`, `Yellow`, `Cyan`).
  - Built-in keyless sources (`Podnapisi`, `YIFY Subtitles`) plus optional `OpenSubtitles`, `SubDL`, and **Gemini AI Auto-Sync** to fix constant offsets and non-linear release drift.
- **Skip Intro & Skip Credits:** Pluggable provider architecture (`IntroDB` keyless community timestamps + optional Gemini AI fallback) with local Room caching.
- **Trakt.tv Scrobbling (PKCE OAuth):** Automatic watch progress scrobbling with offline Room queue sync.

---

## Download

Grab the latest APK from **[GitHub Releases](../../releases/latest)**.

---

## Building From Source

1. Clone the repository.
2. Copy `apikeys.properties.example` to `apikeys.properties` and add any optional API keys you want bundled at build time (`apikeys.properties` is git-ignored).
3. Run:
   ```bash
   ./gradlew :app:testDebugUnitTest :app:assembleDebug
   ```

## License

All rights reserved / Personal Open Release.
