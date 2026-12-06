# Development Worklog — GIN-Telegram-Bot

---

## [2026-11-28] Project Initialization & Architecture Planning
- **Goal:** Replace heavy and unstable `Remote Bot Pro` with a lightweight, reliable native Android SMS-to-Telegram gateway and remote control engine.
- **Completed Tasks:**
  1. Created repository structure `Android/GIN-Telegram-Bot/`.
  2. Authored `README.md` with architecture overview, feature comparison, and download links.
  3. Created `docs/ARCHITECTURE.md` with system diagrams.
  4. Defined 5-stage implementation plan in `docs/DEVELOPMENT_PLAN.md`.
  5. Designed Uptime Kuma monitoring integration (`docs/UPTIME_KUMA.md`) and Telegram message specification (`docs/TELEGRAM_SPEC.md`).

## [2026-11-28] Release v001 — Core SMS-to-Telegram Gateway
- Implemented background `SmsReceiver` and `TelegramClient` for forwarding incoming SMS messages to Telegram.
- Conducted ADB field testing on DOOGEE X3 (Android 5.1) and verified delivery to target bot.
- Synchronized initial documentation to GitHub.

## [2026-11-28] Release v002 — Async WakeLock Protection
- Added `WakeLock` protection in `TelegramClient` to prevent CPU sleep from interrupting SMS forwarding.

## [2026-11-28] Release v003 — Dual-SIM Phone Number Support
- Added phone number configuration for SIM 1 and SIM 2 in settings and status reporting.
- Integrated manual update check and version footer.

## [2026-11-28] Release v004 — Bot Token Masking & UI Polish
- Masked Bot Token in UI and moved it to the bottom of settings.
- Added modal confirmation dialogs and improved layout.

## [2026-11-28] Releases v005–v007 — Android 5.0/5.1 Compatibility Fixes
- Resolved package parse errors on MediaTek Android 5.0/5.1 devices (cache permissions, APK signing/zipalign compatibility).
- Documented findings in `docs/ANDROID_5_UPDATE_ISSUES_RETROSPECTIVE.md`.

## [2026-11-28] Release v008–v010 — Bot Control & SMS Formatting
- Added Start/Stop toggle for the Telegram bot service.
- Suppressed automatic background polling when disabled.
- Optimized SMS-to-Telegram message formatting for readability.

## [2026-11-28] Release v011 — Personal Release Keystore
- Migrated signing to the personal release keystore (`VladiMIR+AI`).

## [2026-11-28] Release v012 — Duplex Remote Control Engine
- Implemented full Duplex Remote Control Engine (media, audio, PIN pairing, and remote device commands via Telegram).

## [2026-12-06] Release v017 - Visible Home Monitoring (Permissions, Camera, Mic, Location)
- **Motivation / policy:** covert features (hidden notification, device-admin anti-uninstall, silent background capture) remain intentionally NOT implemented. This release delivers the same practical goal — knowing what happens at home — with an OS-visible foreground service and command-driven capture.
- **New files:**
  - `controller/RemoteCamera.java` — Camera1 + MediaRecorder: JPEG photo, MP4 video (with audio), LED torch; own Looper thread per session.
  - `controller/AudioRecorder.java` — AAC/MP4 microphone clip.
  - `util/LocationHelper.java` — last-known fix or single-shot GPS request, map link.
  - `util/ContactsHelper.java` — deduplicated contact list with optional name filter.
  - `PermissionsActivity.java` — programmatic onboarding UI (no new layout XML).
- **Changed files:**
  - `AndroidManifest.xml` — CAMERA, RECORD_AUDIO, READ_CONTACTS, FINE/COARSE_LOCATION, POST_NOTIFICATIONS, FOREGROUND_SERVICE, REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, FLASHLIGHT, VIBRATE, MODIFY_AUDIO_SETTINGS; `uses-feature required=false`; service `foregroundServiceType="dataSync"`.
  - `service/TelegramPollingService.java` — foreground notification (channel IMPORTANCE_MIN, PRIORITY_MIN below Android 8), `/photo`, `/selfie`, `/video N [front]`, `/record N`, `/torch [on|off]`, `/location`, `/contacts [query]`, `/say`, inline buttons, capture wake-locks, TTS.
  - `transport/TelegramClient.java` — chunked multipart upload (`sendPhoto`, `sendDocument`), MIME detection.
  - `MainActivity.java` — first-launch onboarding + “Все разрешения и фоновый режим” button.
  - `component/HeartbeatManager.java` — watchdog re-arm of the polling service on Android < 12.
  - `data/ConfigManager.java` — `permission_prompt_shown` flag.
  - `res/layout/activity_main.xml` — new permissions button.
  - `app/build.gradle.kts`, `gin_telegram_bot_version.json` — versionCode 17 / v017.
- **Verification:** Gradle `assembleRelease` on DE-222 (safe_build), APK signature and manifest permission dump via `aapt`, install smoke-test on the DOOGEE X3 (Android 5.1) pending user confirmation.
- **Rollback:** previous APK `GIN-Telegram-Bot_v016.apk` kept in the repository; all source changes are additive.

## [2026-12-06] Release v016 - Expanded Bot Menu, SMS/Calls Query & PLAN.md
- Added `READ_CALL_LOG` permission to `AndroidManifest.xml` and `MainActivity.java` runtime permission list.
- Added `playFindPhoneBeep()` in `MediaControlManager.java` using `ToneGenerator`.
- Expanded `TelegramPollingService.java` with `/sms`, `/calls`, `/ring`, `/stop`, quick volume preset callbacks (`cmd:vol:0/25/50/75/100`), mobile operator & RAM info in `/status`, and updated `/help`.
- Created `PLAN.md` listing excluded remote mic/camera/stealth features and legitimate home-monitoring alternatives.
- Incremented `versionCode = 16`, `versionName = "v016"` in `app/build.gradle.kts` and `gin_telegram_bot_version.json`.
