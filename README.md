# ApexMedia v2.2.0 Pro

**ApexMedia** (`com.apexmedia.player`) is a standalone, offline-first, ad-free Android video and music player engineered with Kotlin, Jetpack Compose (Material 3 adaptive phone/foldable/tablet layouts), MVVM + UDF, Room v3, Hilt, Coroutines/Flow, and AndroidX Media3 (`ExoPlayer` + `MediaLibraryService`).

Designed to rival and surpass VLC, MX Player Pro, Poweramp, and MPV while staying ultra-lightweight (**~4.15 MB ARM64 release APK**), strictly privacy-first, and ultra-low battery.

## What's New in v2.2.0 Pro (3-Step Back Flow & Flagship UI Smoothness)

### 1. Deterministic 3-Step Back Flow & Instant Exit Confirmation
- **Tap 1 (Playing Media):** Minimizes the full-screen Video/Audio player smoothly into an edge-snapping Floating Mini-Video / Mini-Player Bar while media continues playing (open sheets/menus close first).
- **Tap 2 (Minimized Media):** Completely stops playback, saves resume position, closes the floating video & mini-player bar, and stops `ApexMediaSessionService`.
- **Tap 3 (Media Stopped):** Opens the **"Exit ApexMedia?"** confirmation dialog (*Yes, Exit* / *Stay*, with active transfer warnings). Pressing **Back** while the confirmation box is open also exits cleanly; tapping **Stay** keeps the app open.
- **Home Button Protection:** Leaving the app via Home still respects the explicit *Background Play & PiP on Home* setting (OFF by default).

### 2. Flagship Phone UI & 120Hz Smoothness Overhaul
- **Zero-Wrap Library Headers:** Redesigned the Videos header with a sleek ApexMedia brand badge, single-line title/stats, 2 uncluttered top actions (*Sort* + *Rescan*), a clearable pill search bar, and 4 clearly labeled Quick Tool pills (*Grid/List*, *Series*, *Stream*, *Stats*). Hardened Music, Folders, and Queue headers against wrapping on narrow screens and RTL locales.
- **Zero-Flicker Frame-0 Thumbnails:** Added synchronous RAM-cache lookup (`MediaMetadataExtractor.getCachedCardThumbnail`) + smooth 160ms fade-in so scrolling large libraries never flashes placeholder icons.
- **Silky Transitions & Immersive Video:** Smooth `Crossfade` tab switching, animated `MiniPlayerBar` with 1-tap Close (`×`), magnetic spring edge-snapping `FloatingMiniVideoWindow`, `remember`-stabilized list queries with `contentType` reuse, and immersive transient system bars inside Video Player.

## Key Capabilities Shipped in v2.1.0 Pro (Phase 1 Hardening)

### 2. Security, Privacy & Permanent Release Signing
- **Hardened Private Vault:** Per-user 16-byte random salt **PBKDF2-HMAC-SHA256 (120,000 iterations)** with automatic seamless upgrade from v2.0.0 hashes, progressive wrong-attempt lockout (3→15s, 5→60s, 7+→300s), and configurable auto-lock timer.
- **Encrypted Offline Backups:** Optional **AES-256-GCM** password-protected `.json` backups (`APEXENC1` envelope) alongside standard offline JSON backup/restore (Vault PIN hashes are never exported).
- **Hardened Wi-Fi Drop Server:** Requires a session **6-digit pairing code** (returns HTTP `403` on missing/wrong code), displays an offline-generated scannable **QR code**, routes uploads into a staging sandbox with per-file **Approve / Reject** review, and enforces an auto-stop countdown timer.
- **Cleartext HTTP Safeguards:** `network_security_config.xml` + explicit `CleartextHttpPolicy` warning banners whenever a user enters an unencrypted `http://` stream or LAN address.
- **Verified Self-Updater (`direct` flavor) & Play Store Compliance (`play` flavor):**
  - Dual product flavors: **`direct`** (GitHub Releases self-updater + `REQUEST_INSTALL_PACKAGES`) and **`play`** (Google Play compliant, zero `REQUEST_INSTALL_PACKAGES`, `ENABLE_SELF_UPDATER = false`).
  - Locked to official GitHub repository hosts, requires `SHA256SUMS.txt` digest match, verifies APK package name, `versionCode`, and permanent release signing certificate before triggering installation, and supports Stable/Beta channels, in-app Changelog, and Rollback.
- **Zero-Telemetry Local Diagnostics:** In-memory ring buffer + capped 256 KB disk crash/warning log with automatic PII/secret redaction and user-initiated SAF export.

### 3. Localization (English, Urdu RTL, Arabic RTL), Accessibility & System Integration
- **Full EN / UR / AR Localization:** ~165 UI strings localized across English (`values/`), Urdu (`values-ur/`, RTL), and Arabic (`values-ar/`, RTL) with live in-app locale and layout-direction switching.
- **TalkBack Accessibility:** **0** missing (`null`) icon `contentDescription`s across the entire UI (locked by an automated regression test), plus Large Controls Mode and tactile haptic feedback toggle.
- **First-Run Onboarding & System Surfaces:** Guided first-run setup with transparent permission rationale, Quick Settings Tile (`ApexQuickPlayTileService`), 4 static launcher shortcuts (`shortcuts.xml`), and both Compact (4×1) and Large (4×2) zero-polling home screen widgets.

### 4. Performance, Battery & Modular Architecture
- **ART Baseline Profile:** Curated `baseline-prof.txt` + `androidx.profileinstaller` compiled into both `direct` and `play` release APKs for faster cold startup and smooth scroll jank reduction.
- **Bounded Memory & Disk Caches:** Strict **32 MB / 400-file LRU disk thumbnail cache** with one-tap cache cleanup, `onTrimMemory`/`onLowMemory` cache trimming, and Room SQLite pagination (`getMediaPaged` / `countMedia`).
- **Modular Codebase:** Decomposed large screens and controllers into focused modules (`PlaybackController` + `PlaybackSidecarHelper`, `VideoPlayerScreen` + `VideoPlayerSheets`, `VideosLibraryScreen` + `MusicLibraryScreen`).

---

## Core Capabilities (v2.0.0 Pro + v2.1.0 Pro)

### Pro Video Cinema Engine (MX Pro + VLC + MPV)
- **Formats & Streams:** MP4, MKV, AVI, MOV, WebM, TS, FLV, 3GP, plus user-initiated HLS (`.m3u8`), DASH (`.mpd`), RTSP (`rtsp://`), and HTTP/HTTPS streams (strictly blocked when **Offline-Only Mode** is enabled).
- **Decoder Engine:** Hardware-accelerated MediaCodec playback (`AUTO` / `HARDWARE`) with automatic and manual software/FFmpeg fallback (`SOFTWARE`) via `ApexRenderersFactory`, `SoftwarePrioritizingMediaCodecSelector`, and `org.jellyfin.media3:media3-ffmpeg-decoder`.
- **Auto Display Refresh-Rate Match:** Matches 24/25/30/60fps cinema cadence on Android 11+ displays (`Surface.setFrameRate`).
- **Dual Subtitles + Search + Auto-Sync:** Primary bottom & secondary top subtitle overlays, full-text dialogue search & tap-to-jump, **One-Tap Auto-Sync**, embedded + external `.srt`/`.ass`/`.ssa`/`.vtt` parsing with BOM/auto & manual charsets (`UTF-8`, `UTF-16`, `Windows-1252`, `Windows-1256`, `ISO-8859-1`, `Shift-JIS`, `GBK`, `KOI8-R`), Urdu/Arabic RTL cue support, styling, and live delay sync.
- **Embedded Chapters & Storyboard Scrubbing:** Pure-Kotlin MP4 `chpl` + Matroska/MKV EBML chapter parser with seekbar ticks & chapter sheet, plus 5-frame storyboard filmstrip preview while scrubbing.
- **Binge-Watch Series Tools:** Smart Series Grouping (`S01E02`, `1x04`, `Ep 12`), per-series Auto-Skip Intro/Outro rules, and floating **"Up Next in 5s"** auto-play overlay.
- **Lossless A-B Clip & Audio Exporter:** Zero-reencode `MediaExtractor` + `MediaMuxer` export of A-B loops to `.mp4` or `.m4a`.
- **Gestures, Transform & Floating Playback:** Customizable left/right vertical swipes (Brightness / Volume up to 200% software boost / Seek / Speed), hold-to-custom-speed boost, pinch-to-zoom (`0.5x–4.0x`) & pan, frame step (`-1/+1`), mirror/flip/90° rotate & Night/Cinema/Vivid picture presets, frame screenshot capture, Stats for Nerds, Minimal HUD mode, Kids Lock (4-tap / long-press guard), Android PiP with `RemoteAction` controls, and **Draggable Floating In-App Mini Video Window**.

### Audiophile Music & Audiobook Studio (Poweramp + VLC)
- **Formats & Offload:** FLAC, ALAC, WAV, OGG, Opus, AAC, MP3 with gapless playback, ReplayGain peak-safe normalization, and **Hardware Audio Offload** when flat/neutral so the main CPU sleeps.
- **Parametric EQ & Pro DSP:** Touch-draggable 10-band Parametric EQ curve with per-band Q-factor (`0.5–4.0`), AutoEQ headphone targets (`Harman Target`, `Studio Reference`, `Warm IEM`, `Basshead`, `Airy Treble`), **Movie Night DRC** (soft-knee compressor), **BS2B Headphone Crossfeed**, **Skip Silence**, **Semitone Pitch Shifter (`-12..+12`)**, stereo balance, soft limiter, equal-power crossfade, and **Per-Device Auto-Switching DSP Profiles** (Speaker / Wired / Bluetooth / USB DAC).
- **Audiobook / Podcast Mode:** Auto-detects long-form audio (≥25 min or audiobook/podcast folders/genres) with `-30s/-15s/Play/+15s/+30s` transport, speed pill, Skip Silence, and chapter navigation.
- **Offline Metadata, Cover & Lyrics Editor:** Edit tags, pick custom cover art saved offline, and edit synced `.lrc` / plain lyrics without intrusive MediaStore write prompts.

## Codec, Privacy & Licensing Disclosure
- **Zero Telemetry / Zero Ads:** No analytics, ad SDKs, crash-reporting trackers, or background network calls. See [`PRIVACY.md`](PRIVACY.md).
- **License & Source Offer:** Distributed under GPL-3.0-or-later (matching bundled FFmpeg audio decoder). See [`LICENSE`](LICENSE) and F-Droid metadata in `fastlane/metadata/android/en-US/`.
- **Open-Source Decoders:** Native FFmpeg audio decoding via `org.jellyfin.media3:media3-ffmpeg-decoder:1.6.1+2` (GPLv3) covering FLAC, ALAC, Opus, Vorbis, AC3, E-AC3, DTS, TrueHD, WMA, MP3, and AAC, paired with Android software `MediaCodec` video fallback. Proprietary vendor blobs (Dolby Vision profile layers, Widevine/PlayReady DRM) are excluded.
- **Official Release Signing Certificate (SHA-256):** `85:4A:4E:44:B0:C2:BE:F2:10:51:B2:2A:B9:E4:75:88:BD:84:34:49:C1:EB:89:44:CA:02:37:61:40:B7:8B:16`

## Building & Verification

```bash
# Run all 71 unit, DSP, Room migration, fuzz, RTL/accessibility, 157-vector combinatorial, and Lint checks
./gradlew testDirectDebugUnitTest assembleDirectDebugAndroidTest lintDirectDebug lintDirectRelease lintPlayRelease

# Build signed R8-minified Direct APKs (arm64-v8a / armeabi-v7a / x86_64 / universal, with self-updater)
./gradlew assembleDirectRelease

# Build signed R8-minified Google Play APK (zero REQUEST_INSTALL_PACKAGES)
./gradlew assemblePlayRelease
```

Release signing reads from gitignored `keystore.properties` or environment variables (`APEX_KEYSTORE_PATH`, `APEX_KEYSTORE_PASSWORD`, `APEX_KEY_ALIAS`, `APEX_KEY_PASSWORD`).

See [`docs/TEST_MATRIX.md`](docs/TEST_MATRIX.md) for the full Feature Combination Test Matrix, v2.1.0 security/RTL/fuzz verification report, and resolved defects.
