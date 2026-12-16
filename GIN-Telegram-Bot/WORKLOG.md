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

## [2026-12-06] Release v021 - Paged Logs, Camera Recovery, Location Diagnostics
- **Feedback from the device:** SMS/call panels were a dead end (only 5 rows + full menu), photo/selfie failed with `Fail to connect to camera service`, `/location` printed coordinates and then "GPS недоступен".
- **Paging:** `buildRecentSmsHtml` / `buildRecentCallsHtml` return a `Page` (html + hasMore) and accept an offset; `buildPagerKeyboard()` renders `⬅️ Назад` / `➡️ Следующие N` / `🏠 В меню`. Offset is applied in the cursor loop (not via `LIMIT ... OFFSET` in sortOrder) because the SMS provider on Android 5.1 is not guaranteed to accept it.
- **Camera:** `RemoteCamera.openCameraWithRetry()` frees the app's own handle, retries 4 times with growing delay and falls back to any camera; `beginCapture()/endCapture()` guard against overlapping sessions; a 12 s watchdog reports a timeout; `recordVideo()` also ends the capture state.
- **Location:** `LocationHelper` now returns a `Result` with the fix, error text and provider states; last-known fix is preferred when younger than 10 minutes; GPS+NETWORK are requested simultaneously.
- **Files:** `service/TelegramPollingService.java`, `controller/RemoteCamera.java`, `util/LocationHelper.java`, `app/build.gradle.kts` (v021 / versionCode 21), `gin_telegram_bot_version.json`, `CHANGELOG.md`.
- **Verification:** rebuilt on DE-222 (`BUILD SUCCESSFUL`), `versionCode='21' versionName='v021'` via `aapt2`, signature unchanged (`CN=Vladimir Bulantsev`), published to gincz.com + `/storage/user/APK` + desktop with SHA-256 parity.

## [2026-12-06] Release v020 - Any Letter or Digit Opens the Menu
- **Request:** after installing, there was no obvious way to summon the inline button panel.
- **Change:** `TelegramPollingService` falls through to `sendControlMenu()` for any text that is not a command, and for unknown `/commands` (with a note). `/help` now includes the keyboard too.
- **Files:** `service/TelegramPollingService.java`, `app/build.gradle.kts` (v020 / versionCode 20), `gin_telegram_bot_version.json`, `CHANGELOG.md`, `PLAN.md`, `README.md`.
- **Verification:** rebuilt on DE-222, versionCode 20 via `aapt2`, signature unchanged, published with SHA-256 parity.

## [2026-12-06] Release v019 - First Pairing Sets Notification Target
- **Gap found while reviewing the new-phone flow:** `TelegramClient.sendAsync()` sends to `ConfigManager.getChatId()`, which is empty on a fresh install. After pairing, forwarded SMS/calls/battery events were only queued offline and never delivered.
- **Fix:** `TelegramPollingService.handlePairCommand()` now stores the paired chat as `chat_id` when none is configured. Setup on a new phone = token → `/pair КОД` → forwarding works.
- **Files:** `service/TelegramPollingService.java`, `app/build.gradle.kts` (v019 / versionCode 19), `gin_telegram_bot_version.json`, `CHANGELOG.md`.
- **Verification:** rebuilt on DE-222, versionCode 19 confirmed via `aapt2`, signature unchanged, published with SHA-256 parity.

## [2026-12-06] Release v018 - New Bot Onboarding, Pairing Screen, Incoming Calls
- **Reported need:** install the bot on another phone with a freshly created Telegram bot and configure everything from the app; keep two-SIM SMS forwarding, incoming/missed calls, power and app notifications.
- **Fixed (real bug):** `ConfigManager.setBotToken()` now resets `key_last_update_offset` when the token changes. Previously a new bot inherited the old bot's `update_id`, so all of its updates were skipped and the bot appeared silent.
- **Changed files:**
  - `data/ConfigManager.java` — offset reset on token change; `incoming_calls` alerts preference.
  - `MainActivity.java` — `getMe` token validation + service restart, fresh-install pairing auto-enable, pairing code dialog with clipboard copy, new checkbox wiring.
  - `receiver/CallReceiver.java` — real-time incoming call alert (SIM slot label), missed-call alert now independent of that toggle.
  - `service/TelegramPollingService.java` — `/calls N` (max 30), help text.
  - `transport/TelegramClient.java` — `getMeAsync()`.
  - `res/layout/activity_main.xml` — access/pairing block, incoming-call checkbox.
  - `app/build.gradle.kts`, `gin_telegram_bot_version.json` — v018 / versionCode 18.
- **Verification:** Gradle `assembleRelease` on DE-222 (`safe_build`); APK signing and manifest checked; `aapt2 dump badging` = versionCode 18; published to gincz.com with HTTP 200 and SHA-256 parity across local/desktop/webroot/storage copies.
- **Rollback:** `GIN-Telegram-Bot_v017.apk` remains in the repository.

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

## [2026-12-16 16:52] v022: снижение ложных срабатываний AV/Play Protect на базе v021
- На базе актуальной `v021` (без потери каких-либо функций `v014`–`v021`) удалены `REQUEST_INSTALL_PACKAGES`, `READ/WRITE_EXTERNAL_STORAGE` и `GenericFileProvider`; `UpdateManager` переведён на открытие HTTPS-ссылки в браузере; приоритет `SmsReceiver` снижен с `2147483647` до `100`; включена подпись APK V3 (V1+V2+V3).
- `GIN-Telegram-Bot_v022.apk` (194K) собран, верифицирован (`apksigner verify` 0 warnings) и развёрнут на Samba DE-222, `gincz.com`, `eco-seo.cz`, `ru-tv.eu`, `MEGA/WIN-FLASH/ANDROID/GIN_APK/` и `/MEGA/DOCS/desktop/`.
