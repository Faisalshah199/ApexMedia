# ApexMedia — Feature Combination Test Matrix

This document maps every required ApexMedia capability and combinatorial interaction matrix to its automated JUnit/Robolectric/Compose test suite, verification status, defects discovered during execution, and applied fixes.

## Verification Summary (v2.2.0 Pro — 73 Automated Tests, 157 Combinatorial Vectors, 0 Failures, 0 Lint Errors)

| Suite | Class | Tests | Status | Scope |
|---|---|---:|---|---|
| Subtitle Engine | `SubtitleParserEngineTest` | 5 | **PASS** | `.srt`, `.ass`/`.ssa`, `.vtt`, auto BOM & manual encodings (`UTF-8`, `Windows-1252`, `Windows-1256`), live ±delay cue lookup |
| Lyrics Engine | `LrcLyricsParserTest` | 2 | **PASS** | Synced `.lrc` multi-timestamp expansion, `[offset:]`, metadata tags, binary-search active line, plain fallback |
| DSP & Audio Sync | `DspAndAudioDelayProcessorTest` | 7 | **PASS** | Real 48kHz PCM-16 sine waves through 10-band biquad EQ, stereo balance, soft limiter, 200% volume boost, 24-band PCM spectrum analyzer, ReplayGain peak limiting, sample-accurate positive/negative `AudioDelayProcessor`, equal-power `CrossfadeController` + sleep fade |
| Queue & AB Loop | `QueueAndAbLoopMathTest` | 3 | **PASS** | AB loop bounds/guards, Play Next, drag-reorder active pointer tracking, Fisher-Yates shuffle keeping active track at index 0, frame step (24/30fps), zoom/pan clamping |
| Storage & Room v3 | `IncrementalIndexerAndRoomTest` | 3 | **PASS** | In-memory SQLite Room v3 DAOs, incremental `dateModified`/`size` diffing preserving user state, orphan cleanup across `media_items`/`track_preferences`/`playlist_tracks`/`bookmarks`, SAF tree mount/unmount, saved streams, hidden-file toggle, instant search |
| ViewModels | `LibraryViewModelTest` | 1 | **PASS** | `SavedStateHandle` persistence across process death, multi-select, sort orders, instant search |
| Service & Controller | `MediaLibraryServiceLifecycleTest` | 5 | **PASS** | `SwapSafeForwardingPlayer`, unified `PlaybackController` HW↔SW decoder hot-swap, PiP/Background Audio mode transitions, hold-to-2x speed, 200% boost, video mirror/flip/rotate/Night preset, offline-only guard, two-stage accidental-tap lock guard, real `ApexMediaSessionService` lifecycle, Android Auto browse tree (`NODE_ROOT`), `ACTION_AUDIO_BECOMING_NOISY` |
| Adaptive Compose UI | `MediaSessionAndUiRobolectricTest` | 7 | **PASS** | Compact (bottom bar) vs Expanded (rail + split queue), Settings `resumeOnConnect` default OFF, `AudioPlayerScreen` synced lyrics + live spectrum visualizer cycling + 10-band EQ sheet, `FileBrowserScreen` folder-first + hidden toggle, `VideoPlayerScreen` background audio + two-stage lock overlay, Continue Watching & grid toggle |
| v2.0.0 Pro Engines | `ApexProEnginesV2Test` | 10 | **PASS** | Movie Night DRC PCM compression, BS2B Headphone Crossfeed PCM channel bleed, Hardware Audio Offload bypass & 0% FFT CPU gate, Subtitle full-text search & One-Tap Auto-Sync math, binary MP4 `chpl` + Matroska/MKV EBML chapter parser, Smart Series Grouper & Next-Episode, full Offline JSON Backup/Restore (stripping Vault PIN hash), GitHub Releases Self-Updater (SemVer/ABI/SHA-256), LAN WebDAV XML & HTTP index parser, Vault SHA-256 PIN + Room v3 visibility isolation, Smart Playlists, Insights, Semitone pitch math & Audiobook candidate detection |
| v2.0.0 Pro Compose UI | `ApexProUiV2RobolectricTest` | 6 | **PASS** | Touch Parametric EQ curve + AutoEQ Harman Target + DRC/Crossfeed switches + Per-Device Profile save, Audiobook transport bar + HW Offload badge + Offline Metadata Editor sheet, Theme Studio (True OLED Black) + Battery Core + Backup/Restore + Self-Updater card, File Browser 4-mode tabs (Local/Vault/LAN/Wi-Fi Drop), Cinema Hero Banner + Series Grouped view + Insights dialog, Dual Subtitles + Up Next countdown + Floating Mini-Video + Chapters sheet |
| v2.1–v2.2 Back & Security | `BackAndSecurityV21Test` | 6 | **PASS** | Deterministic 3-step `BackAndQuitPolicy` (Tap 1 minimize playing media, Tap 2 stop completely, Tap 3 exit confirmation, Back-on-dialog exits immediately, Home BG opt-in & transfer warnings), PBKDF2-HMAC-SHA256 (120k iter) Vault PIN + legacy upgrade + progressive lockout, AES-256-GCM encrypted backup round-trip & tamper rejection, `WifiDropServer` 6-digit pairing auth (403 rejection) + staging approval queue + auto-stop, `CleartextHttpPolicy` warnings, locked GitHub updater host/cert/checksum validation, PII-redacted `AppDiagnosticsLog` |
| v2.1.0 Migration & Fuzz | `MigrationAndFuzzTest` | 3 | **PASS** | Real SQLite Room v1→v2→v3 schema migration preserving user data, malformed subtitle/LRC/chapter binary fuzzing (zero uncaught crashes), malformed WebDAV XML / HTTP index / URL parser fuzzing + Room pagination & 32 MB LRU thumbnail cache pruning |
| v2.1–v2.2 RTL, Header & Dialog UI | `RtlAndAccessibilityV21Test` | 9 | **PASS** | Urdu (`ur-ldrtl`) and Arabic (`ar-ldrtl`) Compose RTL layout & string rendering, Urdu/Arabic subtitle rendering (`Windows-1256` + `UTF-8`), narrow 360dp phone header & 4 quick-tool pills layout test, Exit confirmation dialog Stay/Confirm/Back-exits verification, First-Run Onboarding dialog, Network Stream `http://` warning sheet, and static regression guard verifying **0** `contentDescription = null` across `app/src/main/java/` |
| Combinatorial Matrices | `FeatureCombinationMatrixTest` | 6 (157 vectors) | **PASS** | Matrix A (36), Matrix B (36), Matrix C (27), Matrix D (9), Matrix E (24 v2.0.0 Power/DSP/Theme/Vault), Matrix X (25 IPOG pairwise vectors across 11 dimensions with 0 missing pairs) |
| Instrumentation APK | `ApexInstrumentationTest` | 2 | **COMPILED (`app-direct-debug-androidTest.apk`)** | On-device Compose UI navigation & Settings verification (VM lacks `/dev/kvm` for emulator boot; compiled cleanly via `assembleDirectDebugAndroidTest`) |
| Lint & Play Compliance | `lintDirectDebug`, `lintDirectRelease`, `lintPlayRelease` | 3 variants | **PASS (0 errors)** | Zero Lint errors across all 3 variants; `aapt2 dump permissions` confirms `direct` has `REQUEST_INSTALL_PACKAGES` (1) and `play` has **0** `REQUEST_INSTALL_PACKAGES` |

## Defects Found & Fixed During Verification

| Severity | Finding | Root Cause | Fix Applied & Re-verified |
|---|---|---|---|
| **P0** | `ExoPlayerImpl.verifyApplicationThread` threw `IllegalStateException` during `PlaybackController` playback tick | Coroutine `delay(100L)` resumed on `kotlinx.coroutines.DefaultExecutor` instead of Android Main Looper | Replaced coroutine polling loop with a Main-Looper `Handler` `tickerRunnable` (`mainHandler.postDelayed`) cleanly removed on `release()` |
| **P0** | `ExoPlayerImpl.verifyApplicationThread` threw `IllegalStateException` in `applyHardwareOffloadPolicy()` after Room I/O suspension | `loadPreferencesAndSidecarsFor()` resumed off main looper under unconfined test dispatchers and mutated `exoPlayer.trackSelectionParameters` directly | Added explicit `Looper.myLooper() != Looper.getMainLooper()` main-handler guards to both `applyHardwareOffloadPolicy()` and `applyPlaybackParameters()` |
| **P0** | Pressing Back in Video/Audio player could trigger PiP auto-enter or keep background service alive when Background Play was OFF (v2.1.0 audit) | No hierarchical `BackHandler` in player/main screens and unconditional PiP auto-enter while playing | Implemented `BackAndQuitPolicy`, `PlaybackController.stopAndSaveResume()`, hierarchical `BackHandler`s, `QuitApexMediaDialog`, Notification Stop button, and `ApexMediaSessionService.onTaskRemoved()` teardown |
| **P0** | Wi-Fi Drop accepted unauthenticated uploads from anyone on the same LAN, and Vault PIN used fast single-pass SHA-256 (v2.1.0 audit) | No pairing token or approval staging in `WifiDropServer`; fast SHA-256 without attempt backoff in `VaultAuthHelper` | Added 6-digit pairing code (HTTP 403 enforcement), QR code canvas, staging approval queue & auto-stop timer; upgraded Vault PIN to PBKDF2-HMAC-SHA256 (120k iterations, random 16-byte salt) + progressive lockout + auto-lock |
| **P1** | `SeriesGrouper.findNextEpisode()` wrapped the final episode of a series back to Episode 1 | When the final episode had no higher season/episode match, execution fell through to alphabetical folder sorting | Returned `null` directly when `currentInfo != null` and the episode is the last entry in `sameSeries`; kept alphabetical fallback strictly for non-series videos |
| **P1** | `AudioSpectrumVisualizer` ran a continuous 60/120 Hz `rememberInfiniteTransition` even while paused, in Eco Guard, or during Hardware Audio Offload | `rememberInfiniteTransition()` was instantiated unconditionally outside playback/energy checks | Gated `rememberInfiniteTransition()` behind `if (isPlaying && !hasLiveEnergy)` and paused visualizer animations during Hardware Offload and open modal sheets for 0% idle GPU draw |
| **P1** | `OfflineMetadataEditorDialog` & `NetworkStreamDialog` triggered Compose Material 3 `AlertDialog` remeasure / Robolectric idle hangs | Nested `OutlinedTextField`s inside `AlertDialog` intrinsic text container caused repeated focus/measure passes | Upgraded both dialogs to `ModalBottomSheet` (`skipPartiallyExpanded = true`), resolving layout loops and improving keyboard usability |
| **P1** | 26 icon buttons had `contentDescription = null`, degrading TalkBack accessibility (v2.1.0 audit) | Decorative `null` descriptions placed on interactive `IconButton` children | Replaced all 26 with localized TalkBack labels across EN/UR/AR and added a static regression test in `RtlAndAccessibilityV21Test` enforcing 0 occurrences |
| **P1** | `ApexQuickPlayTileService` triggered Android Lint `StartActivityAndCollapseDeprecated` error on API 34+ | Direct call to deprecated `startActivityAndCollapse(Intent)` without API 34 `PendingIntent` branch | Used `startActivityAndCollapse(PendingIntent)` on API 34+ (`UPSIDE_DOWN_CAKE`) with isolated `@SuppressLint` fallback helper for API 26–33 |
| **P1** | `androidx.biometric:1.1.0` added ~360 transitive `appcompat` XML entries to release APKs | `androidx.biometric` pulls in `androidx.appcompat:1.2.0` | Replaced with zero-dependency native Android API 28+ `android.hardware.biometrics.BiometricPrompt` (isolated in `@RequiresApi(P)` helper for zero `NewApi` Lint errors on `minSdk = 26`) + PBKDF2 PIN fallback, keeping ARM64 release APK at 4.15 MB / 324 entries |
| **P1** | `LibraryViewModel` re-subscribed all Room DAOs on unrelated settings edits (e.g., DSP/EQ changes) | `settingsFlow.flatMapLatest { MutableStateFlow(it.showHiddenFiles) }` emitted a new inner flow on every `AppSettings` mutation | Replaced with `settingsFlow.map { it.showHiddenFiles }.distinctUntilChanged()` |
| **P1** | Android Auto voice search & Android 14 scoped storage Lint compliance gaps | Missing `MEDIA_PLAY_FROM_SEARCH` intent filter, API 27 cutout mode in base `values/themes.xml`, missing `READ_MEDIA_VISUAL_USER_SELECTED`, missing PiP `setSourceRectHint`, missing `ContextCompat.registerReceiver` flag | Added `MEDIA_PLAY_FROM_SEARCH`, moved cutout mode to `values-v27/themes.xml`, added `READ_MEDIA_VISUAL_USER_SELECTED`, added PiP `sourceRectHint`, switched all receivers to `ContextCompat.registerReceiver(..., RECEIVER_NOT_EXPORTED)` |
| **P2** | `ModalBottomSheet` clipped lower EQ/subtitle controls on compact screens | Default Material 3 sheet opened in partially-expanded half-height state | Configured `rememberModalBottomSheetState(skipPartiallyExpanded = true)` in `AudioPlayerScreen` and `VideoPlayerScreen` |

## Exhaustive Automated Combinatorial Matrix (157 Vectors — All PASS)

| Tag | Matrix | Combination | Status | Verification Notes |
|---|---|---|---|---|
| `MATRIX-A-01` | Matrix A (Video Engine) | HARDWARE × None × Single × FIT | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=None, zoom=1.0 |
| `MATRIX-A-02` | Matrix A (Video Engine) | HARDWARE × None × Single × FILL | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=None, zoom=1.0 |
| `MATRIX-A-03` | Matrix A (Video Engine) | HARDWARE × None × Single × ZOOM | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=None, zoom=2.2 |
| `MATRIX-A-04` | Matrix A (Video Engine) | HARDWARE × None × Multi+Delay(+200ms) × FIT | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=None, zoom=1.0 |
| `MATRIX-A-05` | Matrix A (Video Engine) | HARDWARE × None × Multi+Delay(+200ms) × FILL | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=None, zoom=1.0 |
| `MATRIX-A-06` | Matrix A (Video Engine) | HARDWARE × None × Multi+Delay(+200ms) × ZOOM | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=None, zoom=2.2 |
| `MATRIX-A-07` | Matrix A (Video Engine) | HARDWARE × SRT × Single × FIT | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=SRT, zoom=1.0 |
| `MATRIX-A-08` | Matrix A (Video Engine) | HARDWARE × SRT × Single × FILL | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=SRT, zoom=1.0 |
| `MATRIX-A-09` | Matrix A (Video Engine) | HARDWARE × SRT × Single × ZOOM | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=SRT, zoom=2.2 |
| `MATRIX-A-10` | Matrix A (Video Engine) | HARDWARE × SRT × Multi+Delay(+200ms) × FIT | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=SRT, zoom=1.0 |
| `MATRIX-A-11` | Matrix A (Video Engine) | HARDWARE × SRT × Multi+Delay(+200ms) × FILL | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=SRT, zoom=1.0 |
| `MATRIX-A-12` | Matrix A (Video Engine) | HARDWARE × SRT × Multi+Delay(+200ms) × ZOOM | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=SRT, zoom=2.2 |
| `MATRIX-A-13` | Matrix A (Video Engine) | HARDWARE × ASS × Single × FIT | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=ASS, zoom=1.0 |
| `MATRIX-A-14` | Matrix A (Video Engine) | HARDWARE × ASS × Single × FILL | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=ASS, zoom=1.0 |
| `MATRIX-A-15` | Matrix A (Video Engine) | HARDWARE × ASS × Single × ZOOM | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=ASS, zoom=2.2 |
| `MATRIX-A-16` | Matrix A (Video Engine) | HARDWARE × ASS × Multi+Delay(+200ms) × FIT | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=ASS, zoom=1.0 |
| `MATRIX-A-17` | Matrix A (Video Engine) | HARDWARE × ASS × Multi+Delay(+200ms) × FILL | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=ASS, zoom=1.0 |
| `MATRIX-A-18` | Matrix A (Video Engine) | HARDWARE × ASS × Multi+Delay(+200ms) × ZOOM | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=ASS, zoom=2.2 |
| `MATRIX-A-19` | Matrix A (Video Engine) | SOFTWARE × None × Single × FIT | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=None, zoom=1.0 |
| `MATRIX-A-20` | Matrix A (Video Engine) | SOFTWARE × None × Single × FILL | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=None, zoom=1.0 |
| `MATRIX-A-21` | Matrix A (Video Engine) | SOFTWARE × None × Single × ZOOM | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=None, zoom=2.2 |
| `MATRIX-A-22` | Matrix A (Video Engine) | SOFTWARE × None × Multi+Delay(+200ms) × FIT | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=None, zoom=1.0 |
| `MATRIX-A-23` | Matrix A (Video Engine) | SOFTWARE × None × Multi+Delay(+200ms) × FILL | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=None, zoom=1.0 |
| `MATRIX-A-24` | Matrix A (Video Engine) | SOFTWARE × None × Multi+Delay(+200ms) × ZOOM | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=None, zoom=2.2 |
| `MATRIX-A-25` | Matrix A (Video Engine) | SOFTWARE × SRT × Single × FIT | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=SRT, zoom=1.0 |
| `MATRIX-A-26` | Matrix A (Video Engine) | SOFTWARE × SRT × Single × FILL | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=SRT, zoom=1.0 |
| `MATRIX-A-27` | Matrix A (Video Engine) | SOFTWARE × SRT × Single × ZOOM | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=SRT, zoom=2.2 |
| `MATRIX-A-28` | Matrix A (Video Engine) | SOFTWARE × SRT × Multi+Delay(+200ms) × FIT | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=SRT, zoom=1.0 |
| `MATRIX-A-29` | Matrix A (Video Engine) | SOFTWARE × SRT × Multi+Delay(+200ms) × FILL | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=SRT, zoom=1.0 |
| `MATRIX-A-30` | Matrix A (Video Engine) | SOFTWARE × SRT × Multi+Delay(+200ms) × ZOOM | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=SRT, zoom=2.2 |
| `MATRIX-A-31` | Matrix A (Video Engine) | SOFTWARE × ASS × Single × FIT | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=ASS, zoom=1.0 |
| `MATRIX-A-32` | Matrix A (Video Engine) | SOFTWARE × ASS × Single × FILL | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=ASS, zoom=1.0 |
| `MATRIX-A-33` | Matrix A (Video Engine) | SOFTWARE × ASS × Single × ZOOM | **PASS** | Verified RenderersFactory, PCM delay=0 ms, sub=ASS, zoom=2.2 |
| `MATRIX-A-34` | Matrix A (Video Engine) | SOFTWARE × ASS × Multi+Delay(+200ms) × FIT | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=ASS, zoom=1.0 |
| `MATRIX-A-35` | Matrix A (Video Engine) | SOFTWARE × ASS × Multi+Delay(+200ms) × FILL | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=ASS, zoom=1.0 |
| `MATRIX-A-36` | Matrix A (Video Engine) | SOFTWARE × ASS × Multi+Delay(+200ms) × ZOOM | **PASS** | Verified RenderersFactory, PCM delay=200 ms, sub=ASS, zoom=2.2 |
| `MATRIX-B-01` | Matrix B (Modes & Orientation) | NORMAL × 0.5x × PORTRAIT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-02` | Matrix B (Modes & Orientation) | NORMAL × 0.5x × LANDSCAPE | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-03` | Matrix B (Modes & Orientation) | NORMAL × 0.5x × LOCKED_CURRENT | **PASS** | LockGuard=true, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-04` | Matrix B (Modes & Orientation) | NORMAL × 1.0x × PORTRAIT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-05` | Matrix B (Modes & Orientation) | NORMAL × 1.0x × LANDSCAPE | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-06` | Matrix B (Modes & Orientation) | NORMAL × 1.0x × LOCKED_CURRENT | **PASS** | LockGuard=true, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-07` | Matrix B (Modes & Orientation) | NORMAL × 2.0x × PORTRAIT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-08` | Matrix B (Modes & Orientation) | NORMAL × 2.0x × LANDSCAPE | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-09` | Matrix B (Modes & Orientation) | NORMAL × 2.0x × LOCKED_CURRENT | **PASS** | LockGuard=true, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-10` | Matrix B (Modes & Orientation) | PIP × 0.5x × PORTRAIT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-11` | Matrix B (Modes & Orientation) | PIP × 0.5x × LANDSCAPE | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-12` | Matrix B (Modes & Orientation) | PIP × 0.5x × LOCKED_CURRENT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-13` | Matrix B (Modes & Orientation) | PIP × 1.0x × PORTRAIT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-14` | Matrix B (Modes & Orientation) | PIP × 1.0x × LANDSCAPE | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-15` | Matrix B (Modes & Orientation) | PIP × 1.0x × LOCKED_CURRENT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-16` | Matrix B (Modes & Orientation) | PIP × 2.0x × PORTRAIT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-17` | Matrix B (Modes & Orientation) | PIP × 2.0x × LANDSCAPE | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-18` | Matrix B (Modes & Orientation) | PIP × 2.0x × LOCKED_CURRENT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-19` | Matrix B (Modes & Orientation) | BACKGROUND_AUDIO × 0.5x × PORTRAIT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-20` | Matrix B (Modes & Orientation) | BACKGROUND_AUDIO × 0.5x × LANDSCAPE | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-21` | Matrix B (Modes & Orientation) | BACKGROUND_AUDIO × 0.5x × LOCKED_CURRENT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-22` | Matrix B (Modes & Orientation) | BACKGROUND_AUDIO × 1.0x × PORTRAIT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-23` | Matrix B (Modes & Orientation) | BACKGROUND_AUDIO × 1.0x × LANDSCAPE | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-24` | Matrix B (Modes & Orientation) | BACKGROUND_AUDIO × 1.0x × LOCKED_CURRENT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-25` | Matrix B (Modes & Orientation) | BACKGROUND_AUDIO × 2.0x × PORTRAIT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-26` | Matrix B (Modes & Orientation) | BACKGROUND_AUDIO × 2.0x × LANDSCAPE | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-27` | Matrix B (Modes & Orientation) | BACKGROUND_AUDIO × 2.0x × LOCKED_CURRENT | **PASS** | LockGuard=false, ABLoop=false, FrameStep=15042 |
| `MATRIX-B-28` | Matrix B (Modes & Orientation) | AB_LOOP × 0.5x × PORTRAIT | **PASS** | LockGuard=false, ABLoop=true, FrameStep=15042 |
| `MATRIX-B-29` | Matrix B (Modes & Orientation) | AB_LOOP × 0.5x × LANDSCAPE | **PASS** | LockGuard=false, ABLoop=true, FrameStep=15042 |
| `MATRIX-B-30` | Matrix B (Modes & Orientation) | AB_LOOP × 0.5x × LOCKED_CURRENT | **PASS** | LockGuard=true, ABLoop=true, FrameStep=15042 |
| `MATRIX-B-31` | Matrix B (Modes & Orientation) | AB_LOOP × 1.0x × PORTRAIT | **PASS** | LockGuard=false, ABLoop=true, FrameStep=15042 |
| `MATRIX-B-32` | Matrix B (Modes & Orientation) | AB_LOOP × 1.0x × LANDSCAPE | **PASS** | LockGuard=false, ABLoop=true, FrameStep=15042 |
| `MATRIX-B-33` | Matrix B (Modes & Orientation) | AB_LOOP × 1.0x × LOCKED_CURRENT | **PASS** | LockGuard=true, ABLoop=true, FrameStep=15042 |
| `MATRIX-B-34` | Matrix B (Modes & Orientation) | AB_LOOP × 2.0x × PORTRAIT | **PASS** | LockGuard=false, ABLoop=true, FrameStep=15042 |
| `MATRIX-B-35` | Matrix B (Modes & Orientation) | AB_LOOP × 2.0x × LANDSCAPE | **PASS** | LockGuard=false, ABLoop=true, FrameStep=15042 |
| `MATRIX-B-36` | Matrix B (Modes & Orientation) | AB_LOOP × 2.0x × LOCKED_CURRENT | **PASS** | LockGuard=true, ABLoop=true, FrameStep=15042 |
| `MATRIX-C-01` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT × Speaker × Off | **PASS** | EnvGain=1.00, DSP_RMS=0.209, Duck=1.0 |
| `MATRIX-C-02` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT × Speaker × Preset_Rock | **PASS** | EnvGain=1.00, DSP_RMS=0.277, Duck=1.0 |
| `MATRIX-C-03` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT × Speaker × Custom+Crossfade(6s) | **PASS** | EnvGain=0.71, DSP_RMS=0.174, Duck=1.0 |
| `MATRIX-C-04` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT × Wired × Off | **PASS** | EnvGain=1.00, DSP_RMS=0.209, Duck=1.0 |
| `MATRIX-C-05` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT × Wired × Preset_Rock | **PASS** | EnvGain=1.00, DSP_RMS=0.277, Duck=1.0 |
| `MATRIX-C-06` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT × Wired × Custom+Crossfade(6s) | **PASS** | EnvGain=0.71, DSP_RMS=0.174, Duck=1.0 |
| `MATRIX-C-07` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT × BT_Disconnect × Off | **PASS** | EnvGain=1.00, DSP_RMS=0.209, Duck=1.0 |
| `MATRIX-C-08` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT × BT_Disconnect × Preset_Rock | **PASS** | EnvGain=1.00, DSP_RMS=0.277, Duck=1.0 |
| `MATRIX-C-09` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT × BT_Disconnect × Custom+Crossfade(6s) | **PASS** | EnvGain=0.71, DSP_RMS=0.174, Duck=1.0 |
| `MATRIX-C-10` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT_CAN_DUCK × Speaker × Off | **PASS** | EnvGain=1.00, DSP_RMS=0.209, Duck=0.2 |
| `MATRIX-C-11` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT_CAN_DUCK × Speaker × Preset_Rock | **PASS** | EnvGain=1.00, DSP_RMS=0.277, Duck=0.2 |
| `MATRIX-C-12` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT_CAN_DUCK × Speaker × Custom+Crossfade(6s) | **PASS** | EnvGain=0.71, DSP_RMS=0.174, Duck=0.2 |
| `MATRIX-C-13` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT_CAN_DUCK × Wired × Off | **PASS** | EnvGain=1.00, DSP_RMS=0.209, Duck=0.2 |
| `MATRIX-C-14` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT_CAN_DUCK × Wired × Preset_Rock | **PASS** | EnvGain=1.00, DSP_RMS=0.277, Duck=0.2 |
| `MATRIX-C-15` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT_CAN_DUCK × Wired × Custom+Crossfade(6s) | **PASS** | EnvGain=0.71, DSP_RMS=0.174, Duck=0.2 |
| `MATRIX-C-16` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT_CAN_DUCK × BT_Disconnect × Off | **PASS** | EnvGain=1.00, DSP_RMS=0.209, Duck=0.2 |
| `MATRIX-C-17` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT_CAN_DUCK × BT_Disconnect × Preset_Rock | **PASS** | EnvGain=1.00, DSP_RMS=0.277, Duck=0.2 |
| `MATRIX-C-18` | Matrix C (Focus, Routing & DSP) | LOSS_TRANSIENT_CAN_DUCK × BT_Disconnect × Custom+Crossfade(6s) | **PASS** | EnvGain=0.71, DSP_RMS=0.174, Duck=0.2 |
| `MATRIX-C-19` | Matrix C (Focus, Routing & DSP) | GAIN × Speaker × Off | **PASS** | EnvGain=1.00, DSP_RMS=0.209, Duck=1.0 |
| `MATRIX-C-20` | Matrix C (Focus, Routing & DSP) | GAIN × Speaker × Preset_Rock | **PASS** | EnvGain=1.00, DSP_RMS=0.277, Duck=1.0 |
| `MATRIX-C-21` | Matrix C (Focus, Routing & DSP) | GAIN × Speaker × Custom+Crossfade(6s) | **PASS** | EnvGain=0.71, DSP_RMS=0.174, Duck=1.0 |
| `MATRIX-C-22` | Matrix C (Focus, Routing & DSP) | GAIN × Wired × Off | **PASS** | EnvGain=1.00, DSP_RMS=0.209, Duck=1.0 |
| `MATRIX-C-23` | Matrix C (Focus, Routing & DSP) | GAIN × Wired × Preset_Rock | **PASS** | EnvGain=1.00, DSP_RMS=0.277, Duck=1.0 |
| `MATRIX-C-24` | Matrix C (Focus, Routing & DSP) | GAIN × Wired × Custom+Crossfade(6s) | **PASS** | EnvGain=0.71, DSP_RMS=0.174, Duck=1.0 |
| `MATRIX-C-25` | Matrix C (Focus, Routing & DSP) | GAIN × BT_Disconnect × Off | **PASS** | EnvGain=1.00, DSP_RMS=0.209, Duck=1.0 |
| `MATRIX-C-26` | Matrix C (Focus, Routing & DSP) | GAIN × BT_Disconnect × Preset_Rock | **PASS** | EnvGain=1.00, DSP_RMS=0.277, Duck=1.0 |
| `MATRIX-C-27` | Matrix C (Focus, Routing & DSP) | GAIN × BT_Disconnect × Custom+Crossfade(6s) | **PASS** | EnvGain=0.71, DSP_RMS=0.174, Duck=1.0 |
| `MATRIX-D-01` | Matrix D (Storage & Lifecycle) | MEDIA_STORE × ConfigChange | **PASS** | SavedStateHandle & Room round-trip preserved URI, pos=45s, speed=1.5x, delays |
| `MATRIX-D-02` | Matrix D (Storage & Lifecycle) | MEDIA_STORE × ProcessDeath_SavedState | **PASS** | SavedStateHandle & Room round-trip preserved URI, pos=45s, speed=1.5x, delays |
| `MATRIX-D-03` | Matrix D (Storage & Lifecycle) | MEDIA_STORE × LowMemory_Trim | **PASS** | SavedStateHandle & Room round-trip preserved URI, pos=45s, speed=1.5x, delays |
| `MATRIX-D-04` | Matrix D (Storage & Lifecycle) | SAF_TREE × ConfigChange | **PASS** | SavedStateHandle & Room round-trip preserved URI, pos=45s, speed=1.5x, delays |
| `MATRIX-D-05` | Matrix D (Storage & Lifecycle) | SAF_TREE × ProcessDeath_SavedState | **PASS** | SavedStateHandle & Room round-trip preserved URI, pos=45s, speed=1.5x, delays |
| `MATRIX-D-06` | Matrix D (Storage & Lifecycle) | SAF_TREE × LowMemory_Trim | **PASS** | SavedStateHandle & Room round-trip preserved URI, pos=45s, speed=1.5x, delays |
| `MATRIX-D-07` | Matrix D (Storage & Lifecycle) | NETWORK_STREAM × ConfigChange | **PASS** | SavedStateHandle & Room round-trip preserved URI, pos=45s, speed=1.5x, delays |
| `MATRIX-D-08` | Matrix D (Storage & Lifecycle) | NETWORK_STREAM × ProcessDeath_SavedState | **PASS** | SavedStateHandle & Room round-trip preserved URI, pos=45s, speed=1.5x, delays |
| `MATRIX-D-09` | Matrix D (Storage & Lifecycle) | NETWORK_STREAM × LowMemory_Trim | **PASS** | SavedStateHandle & Room round-trip preserved URI, pos=45s, speed=1.5x, delays |
| `MATRIX-X-01` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × None × Single × FIT × NORMAL × 0.5 × PORTRAIT × LOSS_TRANSIENT × SPEAKER × OFF × MEDIA_STORE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-02` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × SRT × Multi+Delay × FILL × PIP × 1.0 × LANDSCAPE × LOSS_TRANSIENT_CAN_DUCK × WIRED_HEADSET × ROCK × SAF_TREE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-03` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × ASS × Single × ZOOM × BACKGROUND_AUDIO × 2.0 × LOCKED_CURRENT × GAIN × BT_DISCONNECT × CUSTOM_XF × NETWORK_STREAM | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-04` | Matrix X (Cross-Matrix Pairwise) | SOFTWARE × None × Multi+Delay × ZOOM × AB_LOOP × 0.5 × LANDSCAPE × GAIN × SPEAKER × ROCK × NETWORK_STREAM | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-05` | Matrix X (Cross-Matrix Pairwise) | SOFTWARE × SRT × Single × FIT × PIP × 2.0 × PORTRAIT × LOSS_TRANSIENT_CAN_DUCK × BT_DISCONNECT × OFF × SAF_TREE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-06` | Matrix X (Cross-Matrix Pairwise) | SOFTWARE × ASS × Multi+Delay × FIT × NORMAL × 1.0 × LOCKED_CURRENT × LOSS_TRANSIENT × WIRED_HEADSET × CUSTOM_XF × MEDIA_STORE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-07` | Matrix X (Cross-Matrix Pairwise) | SOFTWARE × None × Single × FILL × BACKGROUND_AUDIO × 1.0 × PORTRAIT × GAIN × WIRED_HEADSET × OFF × NETWORK_STREAM | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-08` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × SRT × Single × ZOOM × AB_LOOP × 1.0 × PORTRAIT × LOSS_TRANSIENT × BT_DISCONNECT × ROCK × MEDIA_STORE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-09` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × ASS × Single × FILL × AB_LOOP × 0.5 × LOCKED_CURRENT × LOSS_TRANSIENT_CAN_DUCK × SPEAKER × CUSTOM_XF × SAF_TREE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-10` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × None × Single × ZOOM × PIP × 0.5 × LOCKED_CURRENT × LOSS_TRANSIENT_CAN_DUCK × WIRED_HEADSET × OFF × MEDIA_STORE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-11` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × SRT × Single × FILL × NORMAL × 2.0 × LANDSCAPE × LOSS_TRANSIENT × BT_DISCONNECT × ROCK × MEDIA_STORE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-12` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × SRT × Multi+Delay × FIT × BACKGROUND_AUDIO × 0.5 × LANDSCAPE × GAIN × SPEAKER × OFF × MEDIA_STORE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-13` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × ASS × Single × FIT × PIP × 0.5 × PORTRAIT × LOSS_TRANSIENT × SPEAKER × ROCK × NETWORK_STREAM | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-14` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × None × Single × FIT × AB_LOOP × 2.0 × PORTRAIT × LOSS_TRANSIENT × WIRED_HEADSET × CUSTOM_XF × SAF_TREE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-15` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × None × Single × ZOOM × NORMAL × 0.5 × PORTRAIT × LOSS_TRANSIENT_CAN_DUCK × BT_DISCONNECT × OFF × SAF_TREE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-16` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × None × Multi+Delay × FIT × NORMAL × 2.0 × PORTRAIT × GAIN × SPEAKER × OFF × SAF_TREE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-17` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × SRT × Single × FIT × NORMAL × 0.5 × LOCKED_CURRENT × LOSS_TRANSIENT × SPEAKER × ROCK × NETWORK_STREAM | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-18` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × ASS × Single × FIT × NORMAL × 0.5 × LANDSCAPE × LOSS_TRANSIENT × SPEAKER × OFF × MEDIA_STORE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-19` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × None × Single × FIT × PIP × 0.5 × PORTRAIT × GAIN × SPEAKER × CUSTOM_XF × MEDIA_STORE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-20` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × None × Single × FIT × BACKGROUND_AUDIO × 0.5 × PORTRAIT × LOSS_TRANSIENT × SPEAKER × ROCK × SAF_TREE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-21` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × None × Single × FIT × BACKGROUND_AUDIO × 0.5 × PORTRAIT × LOSS_TRANSIENT_CAN_DUCK × SPEAKER × OFF × NETWORK_STREAM | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-22` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × None × Multi+Delay × FIT × NORMAL × 0.5 × PORTRAIT × LOSS_TRANSIENT × BT_DISCONNECT × OFF × MEDIA_STORE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-23` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × None × Single × FIT × NORMAL × 1.0 × PORTRAIT × LOSS_TRANSIENT × SPEAKER × OFF × MEDIA_STORE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-24` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × SRT × Single × FIT × NORMAL × 0.5 × LANDSCAPE × LOSS_TRANSIENT × SPEAKER × CUSTOM_XF × MEDIA_STORE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-X-25` | Matrix X (Cross-Matrix Pairwise) | HARDWARE × None × Single × FIT × AB_LOOP × 0.5 × PORTRAIT × LOSS_TRANSIENT × SPEAKER × OFF × MEDIA_STORE | **PASS** | 11-dim IPOG pairwise verified (0 missing pairs) |
| `MATRIX-E-01` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | NeutralOffload × LowBat=false × OLED_BLACK × VaultUnlocked=false | **PASS** | Offload bypass=true, FFT=true, OLED #000000 & Vault isolation verified |
| `MATRIX-E-02` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | NeutralOffload × LowBat=false × OLED_BLACK × VaultUnlocked=true | **PASS** | Offload bypass=true, FFT=true, OLED #000000 & Vault unlock verified |
| `MATRIX-E-03` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | NeutralOffload × LowBat=false × OBSIDIAN_CINEMA × VaultUnlocked=false | **PASS** | Offload bypass=true, FFT=true, Obsidian theme & Vault isolation verified |
| `MATRIX-E-04` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | NeutralOffload × LowBat=false × OBSIDIAN_CINEMA × VaultUnlocked=true | **PASS** | Offload bypass=true, FFT=true, Obsidian theme & Vault unlock verified |
| `MATRIX-E-05` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | NeutralOffload × LowBat=true × OLED_BLACK × VaultUnlocked=false | **PASS** | Offload bypass=true, FFT=false (0% CPU), OLED #000000 & Vault isolation verified |
| `MATRIX-E-06` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | NeutralOffload × LowBat=true × OLED_BLACK × VaultUnlocked=true | **PASS** | Offload bypass=true, FFT=false (0% CPU), OLED #000000 & Vault unlock verified |
| `MATRIX-E-07` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | NeutralOffload × LowBat=true × OBSIDIAN_CINEMA × VaultUnlocked=false | **PASS** | Offload bypass=true, FFT=false (0% CPU), Obsidian theme & Vault isolation verified |
| `MATRIX-E-08` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | NeutralOffload × LowBat=true × OBSIDIAN_CINEMA × VaultUnlocked=true | **PASS** | Offload bypass=true, FFT=false (0% CPU), Obsidian theme & Vault unlock verified |
| `MATRIX-E-09` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | MovieNightDRC × LowBat=false × OLED_BLACK × VaultUnlocked=false | **PASS** | Offload bypass=false, FFT=true, OLED #000000 & Vault isolation verified |
| `MATRIX-E-10` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | MovieNightDRC × LowBat=false × OLED_BLACK × VaultUnlocked=true | **PASS** | Offload bypass=false, FFT=true, OLED #000000 & Vault unlock verified |
| `MATRIX-E-11` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | MovieNightDRC × LowBat=false × OBSIDIAN_CINEMA × VaultUnlocked=false | **PASS** | Offload bypass=false, FFT=true, Obsidian theme & Vault isolation verified |
| `MATRIX-E-12` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | MovieNightDRC × LowBat=false × OBSIDIAN_CINEMA × VaultUnlocked=true | **PASS** | Offload bypass=false, FFT=true, Obsidian theme & Vault unlock verified |
| `MATRIX-E-13` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | MovieNightDRC × LowBat=true × OLED_BLACK × VaultUnlocked=false | **PASS** | Offload bypass=false, FFT=false (0% CPU), OLED #000000 & Vault isolation verified |
| `MATRIX-E-14` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | MovieNightDRC × LowBat=true × OLED_BLACK × VaultUnlocked=true | **PASS** | Offload bypass=false, FFT=false (0% CPU), OLED #000000 & Vault unlock verified |
| `MATRIX-E-15` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | MovieNightDRC × LowBat=true × OBSIDIAN_CINEMA × VaultUnlocked=false | **PASS** | Offload bypass=false, FFT=false (0% CPU), Obsidian theme & Vault isolation verified |
| `MATRIX-E-16` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | MovieNightDRC × LowBat=true × OBSIDIAN_CINEMA × VaultUnlocked=true | **PASS** | Offload bypass=false, FFT=false (0% CPU), Obsidian theme & Vault unlock verified |
| `MATRIX-E-17` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | BS2BCrossfeed × LowBat=false × OLED_BLACK × VaultUnlocked=false | **PASS** | Offload bypass=false, FFT=true, OLED #000000 & Vault isolation verified |
| `MATRIX-E-18` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | BS2BCrossfeed × LowBat=false × OLED_BLACK × VaultUnlocked=true | **PASS** | Offload bypass=false, FFT=true, OLED #000000 & Vault unlock verified |
| `MATRIX-E-19` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | BS2BCrossfeed × LowBat=false × OBSIDIAN_CINEMA × VaultUnlocked=false | **PASS** | Offload bypass=false, FFT=true, Obsidian theme & Vault isolation verified |
| `MATRIX-E-20` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | BS2BCrossfeed × LowBat=false × OBSIDIAN_CINEMA × VaultUnlocked=true | **PASS** | Offload bypass=false, FFT=true, Obsidian theme & Vault unlock verified |
| `MATRIX-E-21` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | BS2BCrossfeed × LowBat=true × OLED_BLACK × VaultUnlocked=false | **PASS** | Offload bypass=false, FFT=false (0% CPU), OLED #000000 & Vault isolation verified |
| `MATRIX-E-22` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | BS2BCrossfeed × LowBat=true × OLED_BLACK × VaultUnlocked=true | **PASS** | Offload bypass=false, FFT=false (0% CPU), OLED #000000 & Vault unlock verified |
| `MATRIX-E-23` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | BS2BCrossfeed × LowBat=true × OBSIDIAN_CINEMA × VaultUnlocked=false | **PASS** | Offload bypass=false, FFT=false (0% CPU), Obsidian theme & Vault isolation verified |
| `MATRIX-E-24` | Matrix E (v2.0 Pro Power/DSP/Theme/Vault) | BS2BCrossfeed × LowBat=true × OBSIDIAN_CINEMA × VaultUnlocked=true | **PASS** | Offload bypass=false, FFT=false (0% CPU), Obsidian theme & Vault unlock verified |
