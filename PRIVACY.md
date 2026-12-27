# ApexMedia Privacy Policy

**Effective Date:** December 2026  
**Applies to:** ApexMedia (`com.apexmedia.player` — `direct` and `play` flavors)

## 1. Zero Telemetry & Offline-First Guarantee
ApexMedia is an offline-first video and music player. It contains:
- **Zero** analytics SDKs
- **Zero** advertising networks
- **Zero** behavioral tracking or telemetry beacons
- **Zero** cloud accounts or automatic crash uploads

## 2. On-Device Data Storage
All user data stays strictly on your device inside Android app-private storage:
- Indexed media metadata, resume positions, playlists, bookmarks, series skip rules, and DSP curves (SQLite / Room).
- Private Media Vault PIN hashes protected with a per-user random 16-byte salt and PBKDF2-HMAC-SHA256 (120,000 iterations). PIN hashes are never exported in backups.
- Local crash and warning diagnostics (`diagnostics/apexmedia_diagnostics.log`, capped at 256 KB, with email/token/code redaction). Diagnostics are never transmitted anywhere unless you explicitly tap **Export Crash Log** and choose a destination via Android Storage Access Framework (SAF).
- Optional encrypted backups use authenticated **AES-256-GCM** with PBKDF2-HMAC-SHA256 key derivation using your chosen passphrase.

## 3. Permissions Used
- **Scoped Media Storage (`READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, `READ_MEDIA_VISUAL_USER_SELECTED`, or legacy `READ_EXTERNAL_STORAGE` on API ≤ 32):** Used strictly to index and play local media files.
- **Foreground Media Playback & Notifications (`FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`):** Used only while active media playback is running.
- **Biometrics (`USE_BIOMETRIC`):** Used solely to unlock the Private Media Vault locally via Android `BiometricPrompt`.
- **Network (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`):** Dormant unless you explicitly play a network stream, browse a LAN/WebDAV share, start the pairing-code-protected Wi-Fi File Drop server, or manually check for updates (`direct` flavor only). Enabling **Strict Offline-Only Mode** blocks all network usage.
- **Install Unknown Apps (`REQUEST_INSTALL_PACKAGES`):** Included **only** in the `direct` (GitHub/F-Droid) flavor for verified one-tap self-updates; completely omitted from the Google Play (`play`) flavor.

## 4. Contact & Source Transparency
Source code and public release verification manifests are published at:  
https://github.com/Faisalshah199/ApexMedia
