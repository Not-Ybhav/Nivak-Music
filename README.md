<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" alt="NivakPlayer Logo" width="120" height="120" />

  <h1>NivakPlayer</h1>

  <p>
    A sleek, modern Android music player crafted to play your local library offline with hi-res audio support, fluid animations, synced word-by-word lyrics, and optional Telegram FLAC streaming.
  </p>

  <p>
    <img src="https://img.shields.io/badge/Platform-Android_8.0+_(API_26–35)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Platform" />
    <img src="https://img.shields.io/badge/Version-1.0.0-111216?style=for-the-badge" alt="Version" />
    <img src="https://img.shields.io/badge/APK_(arm64)-44.2_MB-2563EB?style=for-the-badge" alt="APK size arm64" />
    <img src="https://img.shields.io/badge/APK_(armeabi--v7a)-40.6_MB-4F46E5?style=for-the-badge" alt="APK size armeabi-v7a" />
    <img src="https://img.shields.io/badge/APK_(universal)-106.7_MB-6B7280?style=for-the-badge" alt="APK size universal" />
  </p>

  <p>
    <img src="https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
    <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
    <img src="https://img.shields.io/badge/Media3-ExoPlayer_1.5.1-FF6D00?style=flat-square" alt="Media3" />
    <img src="https://img.shields.io/badge/TDLib-MTProto_Streaming-26A5E4?style=flat-square&logo=telegram&logoColor=white" alt="TDLib" />
  </p>

  <p>
    <a href="https://github.com/Not-Ybhav/Nivak-Music/releases">
      <img src="https://img.shields.io/badge/Download_APK-Latest_Release-2563EB?style=for-the-badge&logo=github&logoColor=white" alt="Download APK" />
    </a>
  </p>
</div>

---

## Screenshots

<p align="center">
  <a href="https://ibb.co/V0wRbyhD"><img src="https://i.ibb.co/Q7DLhBqn/Screenshot-20261222-230802-Nivak-2.jpg" alt="NivakPlayer Screenshot 1" width="220" /></a>
  <a href="https://ibb.co/5XkRmm99"><img src="https://i.ibb.co/bjFKTT33/Screenshot-20261222-230809-Nivak-2.jpg" alt="NivakPlayer Screenshot 2" width="220" /></a>
  <a href="https://ibb.co/cSJBqzsw"><img src="https://i.ibb.co/5gT0ZqJk/Screenshot-20261222-230822-Nivak-2.jpg" alt="NivakPlayer Screenshot 3" width="220" /></a>
  <a href="https://ibb.co/Pvvtkb8M"><img src="https://i.ibb.co/zTTNdLwF/Screenshot-20261222-230827-Nivak-2.jpg" alt="NivakPlayer Screenshot 4" width="220" /></a>
  <a href="https://ibb.co/chK8dZCx"><img src="https://i.ibb.co/TMD057br/Screenshot-20261222-230833-Nivak-2.jpg" alt="NivakPlayer Screenshot 5" width="220" /></a>
  <a href="https://ibb.co/xtnhdRMq"><img src="https://i.ibb.co/RkX2dVCT/Screenshot-20261222-230849-Nivak-2.jpg" alt="NivakPlayer Screenshot 6" width="220" /></a>
  <a href="https://ibb.co/pvcQkzjG"><img src="https://i.ibb.co/JRVqS7j0/Screenshot-20261222-230901-Nivak-2.jpg" alt="NivakPlayer Screenshot 7" width="220" /></a>
</p>

---

## Features

### Local & Hi-Res Playback
- **Offline-first audio engine** powered by AndroidX Media3 (ExoPlayer + `MediaSessionService`) with background playback, lock-screen controls, Bluetooth/headset controls, and queue/position persistence.
- **Wide format support:** FLAC, ALAC, WAV, Opus, M4A/AAC, OGG, and MP3 with real binary header parsing and minimal **Audio Quality Badges** (`Standard`, `Enhanced`, `High`, `Hi-Res Lossless`).
- **AutoMix & Gapless Playback:** Seamless transitions with three blend styles — *Smooth Blend*, *Club Sweep*, and *Quick Cut* — plus hardware Equalizer, Bass Boost, Virtualizer, and Sleep Timer (*End of track* & fade-out).

### 10 Player Themes & Fluid Motion
- **Customizable Player Styles:** *Immersive*, *Retro*, *Supernova*, *Flat*, *Heads Up*, *Cassette*, *Old Skool*, *Super Minimal*, *Vinyl Studio*, and *Minimal OLED* — all with live previews in Settings.
- **Track Change Transitions:** *Shatter*, *Color Loose*, and *Slide Next (Classic)* synced across manual skips and automatic track changes.
- **7 Progress Bar Styles:** *Standard*, *Linear*, *Wavy*, *Waveform*, *Equalizer*, *Heartbeat*, and *Oscilloscope*.
- **Full Theme Engine:** Dark, Light, and System modes paired with 6 accent palettes (*Chrome*, *Warm Stone*, *Midnight*, *Crimson*, *Emerald*, *Amber*) plus optional Material You dynamic color.
- **Polished Micro-Interactions:** Fluid floating navigation bar, frosted-glass context menus, tactile haptics, animated artwork support, landscape layouts, and optional max refresh rate lock.

### Synced Word-by-Word Lyrics
- **5 Lyrics Animation Styles:** *Minimal*, *Chase*, *Bubble*, *Centered*, and *Timeline*.
- **4 Lyrics Backgrounds:** *Animated Gradient*, *Gradient*, *Solid Color*, and *Pure Black* (AMOLED), smoothly adapting to each song's artwork.
- **Multi-Source Fetching & Local `.lrc`:** Automatic fetching with race-condition-safe caching across BetterLyrics, LyricsPlus, LrcRed, BetterLyrics Portato, and LRCLIB — plus embedded tags and local `.lrc` import.

### Home, Search & Library
- **Home & Speed Dial:** Clean greeting header, 3-row **Speed Dial** with a central random-song trigger, on-device Mixes for You, Favorite Artists, and Recently Played/Added.
- **Instant Fuzzy Search:** Pure-Kotlin trigram inverted index with typo tolerance and diacritics normalization, built for large libraries.
- **Glassmorphic Library:** Liked Music, Favorites, custom playlists with persistent artwork, smart artist grouping (one playlist per artist), folder include/exclude controls, and drag-to-reorder / swipe-to-remove Queue.

### Optional Telegram FLAC Streaming (TDLib)
- Connect your own Telegram API credentials (`API ID` / `API Hash`) right in **Settings → Streaming** to stream large lossless FLAC files directly via native **TDLib (MTProto)** with chunked range seeking — no 20 MB Bot API file size limit.
- Scans Saved Messages and public/private channels, extracts embedded thumbnails (with a rotating vinyl disc fallback when missing), saves scanned channels as standalone playlists in your Library, and flags lossless/fake-lossless tracks.

---

## Downloads & APK Variants

| Variant | Size | Recommended For |
|---|---:|---|
| `app-arm64-v8a-debug.apk` | **~44.2 MB** | Modern 64-bit Android phones *(recommended)* |
| `app-armeabi-v7a-debug.apk` | **~40.6 MB** | Older 32-bit Android phones |
| `app-universal-debug.apk` | **~106.7 MB** | All architectures (including x86/x86_64 emulators) |

> APKs are distributed via **GitHub Releases**. The universal APK is larger because it bundles TDLib native libraries (`libtdjni.so`) for all four CPU architectures; the split APKs include only the one your phone needs.

---

## Build from Source

1. Open the `NivakPlayer/` folder in **Android Studio Ladybug (2024.2+)** or newer.
2. Select **JDK 17+** as the Gradle JDK.
3. Wait for Gradle sync to download dependencies.
4. Connect a device running **Android 8.0 (API 26)** or higher and click **Run** (or build via Gradle: `assembleDebug` / `testDebugUnitTest`).

---

## Credits & Inspiration

- UI/UX look, feel, lyrics animations, player aesthetics, and interaction polish inspired by [**Obsidian Music**](https://github.com/Varun7009/Obsidian-Music).
- Telegram streaming concept and API integration approach inspired by [**BitChord Morphe Patches**](https://github.com/Hexclyde/bitchord-morphe-patches).
