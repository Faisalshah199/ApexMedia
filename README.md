# ApexMedia

**ApexMedia** (`com.apexmedia.player`) is a standalone, offline-first, ad-free Android video and music player built with Kotlin, Jetpack Compose (Material 3 adaptive layouts), MVVM + UDF, Room, Hilt, Coroutines/Flow, and AndroidX Media3 (`ExoPlayer` + `MediaLibraryService`).

## Key Capabilities

### Video Player (MX + VLC + MPV Parity)
- **Formats & Streams:** MP4, MKV, AVI, MOV, WebM, TS, FLV, 3GP, plus user-initiated HLS (`.m3u8`), DASH (`.mpd`), RTSP (`rtsp://`), and HTTP/HTTPS streams (blocked cleanly when **Strict Offline-Only Mode** is toggled on).
- **Decoder Engine:** Hardware-accelerated MediaCodec playback (`AUTO` / `HARDWARE`) with automatic and manual software/FFmpeg fallback (`SOFTWARE`) using `ApexRenderersFactory`, `SoftwarePrioritizingMediaCodecSelector`, and `org.jellyfin.media3:media3-ffmpeg-decoder`.
- **Multi-Audio & Sync:** Live audio track switching and sample-accurate per-track audio sync offset (`-5000ms` to `+5000ms`) via `AudioDelayProcessor`, persisted per file and per track in Room.
- **Subtitles:** Embedded tracks and external `.srt`, `.ass`/`.ssa`, `.vtt` via `SubtitleParserEngine`, supporting BOM/auto charset detection and manual encoding selection (`UTF-8`, `UTF-16`, `Windows-1252`, `Windows-1256`, `ISO-8859-1`, `Shift-JIS`, `GBK`, `KOI8-R`), font/size/position/outline/opacity customization, and real-time sync delay (`-10s` to `+10s`).
- **Gestures & Controls:** Left vertical drag (brightness), right vertical drag (volume), horizontal drag (scrub with throttled frame thumbnail preview & signed delta), pinch-to-zoom (`0.5x–4.0x`) & clamped pan, double-tap seek, two-stage accidental-tap-guarded lock screen overlay, orientation lock, PiP with `RemoteAction` controls, background audio-only mode (disables video track cleanly), AB loop, variable speed (`0.25x–4.0x` with pitch correction), frame step (`-1/+1`), and per-file resume position.

### Music Player (Poweramp + VLC Parity)
- **Formats & Continuity:** FLAC, ALAC, WAV, OGG, Opus, AAC, MP3 with gapless playback and ReplayGain normalization (`ReplayGainEngine` with peak anti-clipping).
- **Library & Lyrics:** Songs, Albums, Artists, Genres, Folders, Playlists, Favorites, Recently Played, Most Played, instant SQL search, offline embedded artwork extraction (`MediaMetadataExtractor`), and synced `.lrc` karaoke + plain lyrics (`LrcLyricsParser`).
- **Audio DSP Pipeline:** Real-time 10-band biquad Parametric/Graphic EQ (`ApexDspAudioProcessor`, `31Hz–16kHz`, 9 presets + Custom), preamp, stereo balance, soft limiter, platform `BassBoost` & `Virtualizer` (`PlatformAudioEffectsController`), equal-power crossfade (`0s–12s`, auto-bypassed for gapless albums & AB loops), and sleep timer with 10-second fade-out.

### Scoped Storage, File Browser & System Integration
- **Storage:** `MediaStore` + persisted Android SAF tree folders (`DocumentFile`), incremental `dateModified`/`size` indexing (`IncrementalIndexer`), cross-table orphan cleanup, hidden-file toggle, sort/filter, and batch Rename / Delete (with SAF/MediaStore confirmation) / Share (`FileProvider`).
- **Unified Session:** Single `PlaybackController` + `SwapSafeForwardingPlayer` backing `ApexMediaSessionService` (`MediaLibraryService`) for lock-screen/notification controls, Bluetooth AVRCP metadata, Android Auto browse tree (`MEDIA_PLAY_FROM_SEARCH` + browsable categories), noisy disconnect pause, and strict opt-in **Resume on Connect (OFF by default)**.

## Codec & Privacy Disclosure
- **Zero Telemetry / Zero Ads:** No analytics, ad SDKs, crash-reporting trackers, or background network calls are included.
- **Included Open-Source Software Decoders:** Native FFmpeg audio decoding is provided via `org.jellyfin.media3:media3-ffmpeg-decoder:1.6.1+2` (GPLv3) covering FLAC, ALAC, Opus, Vorbis, AC3, E-AC3, DTS, TrueHD, WMA, MP3, and AAC, paired with Android's built-in software `MediaCodec` (`c2.android.*`/`OMX.google.*`) fallback for video codecs.
- **Excluded Proprietary Blobs:** Proprietary vendor hardware blobs (e.g., Dolby Vision profile layers, Widevine/PlayReady DRM binaries) are intentionally excluded.

## Building & Release Signing

```bash
# Run full unit, combinatorial matrix, Robolectric Compose UI, and Lint verification
./gradlew testDebugUnitTest assembleDebugAndroidTest lintDebug

# Build R8-minified release APKs (universal + arm64-v8a / armeabi-v7a / x86_64 splits)
./gradlew assembleRelease
```

Release signing is read from gitignored `keystore.properties` or environment variables (`APEX_KEYSTORE_PATH`, `APEX_KEYSTORE_PASSWORD`, `APEX_KEY_ALIAS`, `APEX_KEY_PASSWORD`). If omitted, `assembleRelease` produces unsigned release APKs rather than silently substituting a debug key.

See [`docs/TEST_MATRIX.md`](docs/TEST_MATRIX.md) for the complete 133-vector Feature Combination Test Matrix and verification report.
