# 📝 Changelog — GIN-SMS-Backup

All notable changes to this project are documented in this file.

---

## [v004] — 2026-11-28
### Security & Signing
- **Migrated to Corporate Release Keystore `VladiMIR+AI`:**
  - Replaced temporary debug certificate `CN=Android Debug` with permanent personal release certificate: `CN=Vladimir Bulantsev, O=VladiMIR+AI, C=CZ`.
  - Key algorithm: **RSA 4096-bit**, signature algorithm: **SHA256withRSA**, validity: **50 years** (until November 2076).
  - Signed APK with simultaneous **v1 (JAR Signature)** and **v2 (Full APK Signature Scheme)** support, ensuring 100% compatibility from Android 5.1 Lollipop through modern Android versions.
  - Eliminated heuristic classification as a debug build by `PackageInstaller` and Google Play Protect.
- **UI:** Updated footer signature badge to `VladiMIR+AI ||| v004`.
- **v004 Release Deployment:** Compiled, aligned (`zipalign 4`), signed with the release key, and published to DE-222 Samba (`\\s.gincz.com\user\APK\`), FastPanel web mirror (`gincz.com`), and MEGA Flash (`/MEGA/WIN-FLASH/ANDROID/GIN_APK/`).

---

## [v003] — 2026-11-28
### Added & Improved
- **Suppressed Unwanted Soft Keyboard Popup:**
  - Added `android:windowSoftInputMode="stateHidden|adjustResize"` for `MainActivity` in `AndroidManifest.xml`.
  - Configured root `ScrollView` and inner `LinearLayout` with `android:focusable="true"`, `android:focusableInTouchMode="true"`, and `android:descendantFocusability="beforeDescendants"` to block autofocus on Gmail settings inputs.
  - Added `SOFT_INPUT_STATE_ALWAYS_HIDDEN` with `clearFocus()` in `MainActivity.java` `onCreate()` and `onResume()`.
- **Primary Backup Start/Stop Button:**
  - Added prominent `btn_toggle_service` control button to status card:
    - When active: `🛑 Stop Backup Service` (`#D32F2F`);
    - When stopped: `▶️ Start Backup Service` (`#2E7D32`).
  - Synchronized button state with `CheckBox` and `startService()` / `stopService()` calls on `ImapSyncService`.
- **Moved Update Button to Bottom of Screen:**
  - Relocated `btn_version` (`VladiMIR+AI ||| v003`) to the bottom of the screen below action controls.
- **Resilient OTA Updates for Android 5.1 (DOOGEE X3):**
  - Implemented external storage APK download cascade with `setReadable(true, false)` and `ClipData` URI permissions to prevent `PackageInstaller` parse/access errors.
  - Added cascaded APK lookup in `UpdateFileProvider.java`.
- **v003 Release Deployment:** Compiled, aligned (`zipalign 4`), signed, and deployed `GIN-SMS-Backup_v003.apk` (73 KB) to DE-222 Samba, FastPanel (`gincz.com`), and MEGA Cloud.

---

## [v002] — 2026-11-28
### Added
- **Built-in OTA Engine:** Developed standalone `UpdateManager.java` checking releases via primary CDN `https://gincz.com/gin_sms_backup_version.json` and GitHub mirrors with `no-cache, no-store, must-revalidate` headers.
- **Branded Settings Button (`VladiMIR+AI ||| v002`):** Added `btn_version` to `activity_main.xml` for on-demand manual update checks.
- **Lightweight `UpdateFileProvider`:** Custom `ContentProvider` with zero AndroidX dependencies to grant APK read permissions to the system installer on Android 7.0–15+.
- **`REQUEST_INSTALL_PACKAGES` Permission:** Added to manifest with Android 8.0+ unknown-sources settings handling.
- **Deployment Sync:** Updated `build_apk.sh` to generate and publish `gin_sms_backup_version.json` to `gincz.com`, DE-222 Samba, MEGA Cloud, and the public repository.

### Fixed & Improved
- **Forced IPv4 Preference (IPv6 Blackhole Fix):** Added `Inet4Address` filtering in `ImapTlsClient` when resolving `imap.gmail.com` and a 10-second `Socket.connect()` timeout, eliminating 90-second hangs on broken IPv6 routes.
- **Continuous Queue Drain Loop (`while (true)`):** Switched `ImapSyncService` to drain batches of 50 messages continuously so incoming SMS during an active session never remain stuck in `PENDING`.
- **Telegram Dispatch WakeLock Protection:** `TelegramClient.sendAsync` in `GIN-Telegram-Bot` now holds a dedicated `WakeLock` during background dispatch to prevent socket drops after `onReceive()`.

---

## [v001] — 2026-11-28
### Added
- Full implementation of lightweight `GIN-SMS-Backup` Android application for reliable SMS archiving to Gmail.
- Compiled and signed APK size: **only 61 KB** (pure Android SDK, 0 external heavy dependencies or Google Play Services).
- Local transactional SQLite queue `sms_queue.db` with status and timestamp indexes.
- `SmsReceiver` interceptor with multi-part SMS concatenation, SIM 1 / SIM 2 slot extraction, and immediate SQLite persistence.
- Lifecycle receivers `BootReceiver` (auto-start on reboot) and `NetworkReceiver` (wake on network restoration).
- Native TLS client `ImapTlsClient` using pure Java `SSLSocketFactory` for Gmail IMAP (`imap.gmail.com:993`) supporting `LOGIN`, `SELECT`, `CREATE`, `APPEND`, `LOGOUT`.
- RFC 2822 and RFC 2047 compliant `MimeMessageBuilder` (Base64 UTF-8 subjects) compatible with Gmail conversation threading and `X-smssync-*` headers.
- Anti-block `RateLimiter`: 3.0-second delay between messages, persistent socket reuse per batch, and exponential backoff on network failures.
- Foreground service `ImapSyncService` with silent notification and `WakeLock`.
- `MainActivity` UI with queue monitoring, Gmail connection test, error reset, and preset `PrivateConfig` settings.
- `build_apk.sh` build and deployment script publishing to DE-222 Samba, MEGA Cloud, and Telegram notifications.

---

## [v001-plan] — 2026-11-28
### Added
- Created complete architectural specification and step-by-step development plan for `GIN-SMS-Backup`.
- Designed `SmsReceiver` with long PDU concatenation and SIM 1 / SIM 2 slot detection.
- Designed native `ImapTlsClient` for direct `SMS` folder writes on `imap.gmail.com:993` without Google Play Services.
- Designed Google anti-block protection (`docs/RATE_LIMITING_ANTI_BLOCK.md`) with 3-second pauses, session reuse, and exponential backoff.
- Documented RFC 2822 mail format specification for full Gmail web UI thread compatibility.
