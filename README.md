# ApexMedia v2.0.0 Pro

**ApexMedia** (`com.apexmedia.player`) is a standalone, offline-first, ad-free Android video and music player engineered with Kotlin, Jetpack Compose (Material 3 adaptive phone/foldable/tablet layouts), MVVM + UDF, Room v3, Hilt, Coroutines/Flow, and AndroidX Media3 (`ExoPlayer` + `MediaLibraryService`).

Designed to rival and surpass VLC, MX Player Pro, Poweramp, and MPV while staying ultra-lightweight (**4.1 MB ARM64 release APK**) and ultra-low battery.

## Key Capabilities (v2.0.0 Pro)

### Pro Video Cinema Engine (MX Pro + VLC + MPV)
- **Formats & Streams:** MP4, MKV, AVI, MOV, WebM, TS, FLV, 3GP, plus user-initiated HLS (`.m3u8`), DASH (`.mpd`), RTSP (`rtsp://`), and HTTP/HTTPS streams (strictly blocked when **Offline-Only Mode** is enabled).
- **Decoder Engine:** Hardware-accelerated MediaCodec playback (`AUTO` / `HARDWARE`) with automatic and manual software/FFmpeg fallback (`SOFTWARE`) via `ApexRenderersFactory`, `SoftwarePrioritizingMediaCodecSelector`, and `org.jellyfin.media3:media3-ffmpeg-decoder`.
- **Auto Display Refresh-Rate Match:** Matches 24/25/30/60fps cinema cadence on Android 11+ displays (`Surface.setFrameRate`).
- **Dual Subtitles + Search + Auto-Sync:** Primary bottom & secondary top subtitle overlays, full-text dialogue search & tap-to-jump, **One-Tap Auto-Sync**, embedded + external `.srt`/`.ass`/`.ssa`/`.vtt` parsing with BOM/auto & manual charsets (`UTF-8`, `UTF-16`, `Windows-1252`, `Windows-1256`, `ISO-8859-1`, `Shift-JIS`, `GBK`, `KOI8-R`), styling, and live delay sync.
- **Embedded Chapters & Storyboard Scrubbing:** Pure-Kotlin MP4 `chpl` + Matroska/MKV EBML chapter parser with seekbar ticks & chapter sheet, plus 5-frame storyboard filmstrip preview while scrubbing.
- **Binge-Watch Series Tools:** Smart Series Grouping (`S01E02`, `1x04`, `Ep 12`), per-series Auto-Skip Intro/Outro rules, and floating **"Up Next in 5s"** auto-play overlay.
- **Lossless A-B Clip & Audio Exporter:** Zero-reencode `MediaExtractor` + `MediaMuxer` export of A-B loops to `.mp4` or `.m4a`.
- **Gestures, Transform & Floating Playback:** Customizable left/right vertical swipes (Brightness / Volume up to 200% software boost / Seek / Speed), hold-to-custom-speed boost, pinch-to-zoom (`0.5x–4.0x`) & pan, frame step (`-1/+1`), mirror/flip/90° rotate & Night/Cinema/Vivid picture presets, frame screenshot capture, Stats for Nerds, Minimal HUD mode, Kids Lock (4-tap / long-press guard), Android PiP with `RemoteAction` controls, and **Draggable Floating In-App Mini Video Window**.

### Audiophile Music & Audiobook Studio (Poweramp + VLC)
- **Formats & Offload:** FLAC, ALAC, WAV, OGG, Opus, AAC, MP3 with gapless playback, ReplayGain peak-safe normalization, and **Hardware Audio Offload** when flat/neutral so the main CPU sleeps.
- **Parametric EQ & Pro DSP:** Touch-draggable 10-band Parametric EQ curve with per-band Q-factor (`0.5–4.0`), AutoEQ headphone targets (`Harman Target`, `Studio Reference`, `Warm IEM`, `Basshead`, `Airy Treble`), **Movie Night DRC** (soft-knee compressor), **BS2B Headphone Crossfeed**, **Skip Silence**, **Semitone Pitch Shifter (`-12..+12`)**, stereo balance, soft limiter, equal-power crossfade, and **Per-Device Auto-Switching DSP Profiles** (Speaker / Wired / Bluetooth / USB DAC).
- **Audiobook / Podcast Mode:** Auto-detects long-form audio (≥25 min or audiobook/podcast folders/genres) with `-30s/-15s/Play/+15s/+30s` transport, speed pill, Skip Silence, and chapter navigation.
- **Offline Metadata, Cover & Lyrics Editor:** Edit tags, pick custom cover art saved offline, and edit synced `.lrc` / plain lyrics without intrusive MediaStore write prompts.

### Library, Privacy Vault, LAN / Wi-Fi Drop, Theme Studio & Self-Updater
- **Smart Library & Insights:** Cinema Hero Spotlight Banner, Smart Playlists (Lossless, Feature Movies, Unwatched, Short Clips, Top Played, Recently Added), Offline Library Insights dashboard, and gesture-driven swipe mini-player (swipe up to expand, left/right to skip).
- **Biometric & PIN Private Media Vault:** Zero-bloat native Android API 28+ `BiometricPrompt` + salted SHA-256 PIN vault hiding locked folders & files across all queries until unlocked for the session.
- **LAN / NAS & Temporary Wi-Fi Drop:** Built-in WebDAV (`PROPFIND`) & HTTP directory browser plus an on-demand local Wi-Fi drag-and-drop upload server (0% background drain when stopped).
- **Theme Studio & Event-Driven AppWidget:** 6 presets including **True OLED Black (`#000000`)** and Android 12+ Material You, HUD glass opacity slider, compact list density, and a zero-polling home screen widget (`updatePeriodMillis="0"`).
- **Full Offline JSON Backup & Restore:** One-tap SAF export/import of settings, playlists, bookmarks, DSP profiles, series rules, streams, and LAN shares (never exports Vault PIN hash).
- **One-Tap GitHub Releases Self-Updater:** Built into Settings with SemVer checking, automatic ABI asset selection, SHA-256 verification against `SHA256SUMS.txt`, and direct `FileProvider` APK installer trigger.

### Ultra-Low Battery & Lightweight Core
- Event-driven main-looper playback ticker (starts only while playing; slows to 250ms in Low-Battery Guard `≤15%` or Power Saver; zero idle wake locks).
- Hardware Audio Offload + 0% FFT CPU & GPU visualizer animation gating when paused, in Eco Guard, in Hardware Offload, or off-screen.
- Persistent WebP disk thumbnail cache (`cacheDir/apex_thumbs/`), R8 full-mode shrinking, resource shrinking, and zero `appcompat` bloat (**4.1 MB / 320 entries ARM64 APK**).

## Codec & Privacy Disclosure
- **Zero Telemetry / Zero Ads:** No analytics, ad SDKs, crash-reporting trackers, or background network calls. All network features (streams, LAN, Wi-Fi Drop, update checks) are strictly user-initiated and blocked in Offline-Only Mode.
- **Open-Source Decoders:** Native FFmpeg audio decoding via `org.jellyfin.media3:media3-ffmpeg-decoder:1.6.1+2` (GPLv3) covering FLAC, ALAC, Opus, Vorbis, AC3, E-AC3, DTS, TrueHD, WMA, MP3, and AAC, paired with Android software `MediaCodec` video fallback. Proprietary vendor blobs (Dolby Vision profile layers, Widevine/PlayReady DRM) are excluded.

## Building & Verification

```bash
# Run full 55-test unit, DSP, Room v3, 157-vector combinatorial matrix, Robolectric Compose UI, and Lint suite
./gradlew testDebugUnitTest assembleDebugAndroidTest lintDebug lintRelease

# Build signed R8-minified release APKs (arm64-v8a / armeabi-v7a / x86_64 / universal)
./gradlew assembleRelease
```

Release signing reads from gitignored `keystore.properties` or environment variables (`APEX_KEYSTORE_PATH`, `APEX_KEYSTORE_PASSWORD`, `APEX_KEY_ALIAS`, `APEX_KEY_PASSWORD`).

See [`docs/TEST_MATRIX.md`](docs/TEST_MATRIX.md) for the full 157-vector Feature Combination Test Matrix and verification report.
