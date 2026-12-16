# 📝 Changelog — GIN-Telegram-Bot

All notable changes to this project are documented in this file.

---

## [v022] — 2026-12-16
### Снижение ложных срабатываний Android Play Protect и антивирусов (на базе v021)
- **Весь функционал `v014`–`v021` сохранён на 100%** (постраничные `/sms` и `/calls`, камера, микрофон, GPS, контакты, TTS, входящие звонки в реальном времени, Dual-SIM, USSD, NotificationListener).
- **Удалены триггеры dropper/установщика из `AndroidManifest.xml` и `PermissionsActivity.java`:**
  - Удалено `REQUEST_INSTALL_PACKAGES` и `GenericFileProvider`.
  - Удалены `WRITE_EXTERNAL_STORAGE` и `READ_EXTERNAL_STORAGE`.
- **`UpdateManager.java`:** встроенный загрузчик/установщик APK заменён на открытие официальной HTTPS-ссылки релиза в системном браузере (`Intent.ACTION_VIEW`).
- **`SmsReceiver`:** приоритет снижен с `2147483647` (`Integer.MAX_VALUE`) до `100`.
- **Подпись APK v3:** включена схема подписи V3 в дополнение к V1+V2 (`build.gradle.kts`, `build_deploy.sh`).
- **Синхронизация репозиториев:** исходники `Secret_Privat/Android/GIN-Telegram-Bot` полностью синхронизированы с актуальной веткой `v022` из `GinCz/Android`.

---

## [v021] — 2026-12-06
### Paged SMS / Call Logs, Camera Reliability, Honest Location Errors
- **SMS and calls are now paged:** each page shows 5 entries plus `⬅️ Назад`, `➡️ Следующие 5` and `🏠 В меню` buttons, so the log can be scrolled instead of showing a dead end.
- **`🏠 Главное меню`** button is appended to every control panel.
- **`/sms N`** and **`/calls N`** accept a page size up to 30.
- **Camera:** `Camera.open()` is retried up to four times after the app releases its own handle, so a previously used torch/preview no longer causes `Fail to connect to camera service`; a 12-second watchdog turns a hung capture into a readable message instead of silence; missing front camera falls back to camera 0.
- **Location:** the newest last-known fix from any provider is used first, then GPS and network are queried in parallel for 30 s; a failure now reports the real reason plus the GPS/network state instead of only "GPS недоступен".
- No new permissions.

---

## [v020] — 2026-12-06
### Any Letter or Digit Opens the Control Menu
- Sending any plain character (`1`, `a`, `.`, a word) that is not a command replies with the full inline control panel.
- Unknown slash commands also answer with the panel plus a “Неизвестная команда” note.
- `/help` is now sent together with the button keyboard.
- No new permissions, no behaviour change for existing commands.

---

## [v019] — 2026-12-06
### First Pairing Sets the Notification Target
- After a successful `/pair КОД` on a fresh install, the paired chat is stored as the primary `chat_id` automatically.
- Without this, SMS / call / battery / app notification forwarding had no destination on a newly installed phone until the chat ID was typed in manually.
- Setup on a new phone is now three steps: paste the bot token → `/pair КОД` → everything is forwarded.

---

## [v018] — 2026-12-06
### New Bot Onboarding, Pairing Screen, Real-Time Incoming Calls
- **Bot token change is now safe and immediate:**
  - Entering a different token resets the stored `update_id` offset — previously a new bot's updates were silently filtered out because the old bot's offset was kept.
  - Token is validated via `getMe` and the bot username is shown; the polling service restarts automatically on success.
  - Token stays masked in the UI; "📋 Вставить" pulls it from the clipboard.
- **Pairing / access section in the app:**
  - “🔓 Разрешить сопряжение новых пользователей” checkbox (was saved in prefs but had no UI and was always off).
  - “🔑 Показать код сопряжения”: 4-digit code valid 15 minutes, one-tap copy of `/pair КОД`.
  - Pairing is enabled automatically on a fresh install (no chat ID, no authorized users), so a new phone can be linked out of the box.
- **Calls:**
  - New “📲 Входящие звонки (в реальном времени)” toggle: every incoming call is forwarded at ring time with the SIM slot label, not only missed ones.
  - `/calls N` — call history up to 30 entries (default 8), incoming/outgoing/missed labels.
- **SMS:** two-SIM forwarding unchanged — slot, operator name and number from the app settings are attached to every forwarded SMS.

---

## [v017] — 2026-12-06
### Visible Home Monitoring: Permissions Onboarding, Camera, Microphone, Location
- **Foreground Service with low-importance notification:**
  - `TelegramPollingService` now runs as a foreground service (`startForeground`), keeping the polling loop alive under Doze and OEM task killers.
  - Notification channel `gin_tg_bot_service` uses `IMPORTANCE_MIN` / `PRIORITY_MIN`: no sound, no heads-up banner, single collapsed line. The text updates while a capture is active.
  - `startForegroundService()` on Android 8+, `START_STICKY` restart, watchdog re-arm from `HeartbeatManager` on Android < 12.
- **Permissions onboarding screen (`PermissionsActivity`):**
  - Sequential request of SMS, phone state, call log, contacts, camera, microphone, GPS/network location, storage and (Android 13+) notifications.
  - Built-in shortcuts: notification-listener access, battery-optimization exemption, OEM autostart settings (Xiaomi, Huawei, Samsung, OPPO, vivo, OnePlus, Letv), app settings.
  - Auto-opens once on first launch when critical permissions are missing; available later via the new “🔐 Все разрешения и фоновый режим” button.
- **Remote camera (`RemoteCamera`, Camera1 API + MediaRecorder):**
  - `/photo` — JPEG from the rear camera, `/selfie` — front camera.
  - `/video 10` — MP4 clip with audio, up to 60 s, add `front` for the front camera.
  - `/torch on|off` — LED flashlight; releases the camera when disabled.
- **Remote microphone (`AudioRecorder`):**
  - `/record 10` — AAC audio clip, up to 120 s, delivered to Telegram.
- **Sensors & utilities:**
  - `/location` — `LocationHelper`: last known fix or a single-shot GPS request (25 s timeout) with a map link.
  - `/contacts [имя]` — `ContactsHelper`: up to 25 contacts.
  - `/say текст` — Russian TTS playback on the device.
- **Transport:** `TelegramClient` gained chunked multipart upload (`sendPhoto` / `sendDocument`) with MIME detection.
- **Compatibility:** minSdk 21 unchanged; all new permissions are declared with `uses-feature required="false"`.

---

## [v016] — 2026-12-06
### Expanded Bot Control Menu, Recent SMS & Call Log
- **Expanded Inline Menu (`/menu`, `/start`):**
  - Added quick volume presets (`🔇 0%`, `25%`, `50%`, `75%`, `🔊 100%`) alongside `🔉 -` and `🔊 +`.
  - Added `⏹ Стоп` (`/stop`) media control button and `🔔 Найти телефон` (`/ring`) audible `ToneGenerator` alert.
  - Added `📩 Последние SMS` (`/sms`) to query the last 5 SMS messages via `Telephony.Sms.CONTENT_URI`.
  - Added `📞 Последние звонки` (`/calls`) to query the last 8 call log entries via `CallLog.Calls.CONTENT_URI`.
- **Permissions & Compatibility (Android 5.0+ / minSdk 21):**
  - Added `android.permission.READ_CALL_LOG` to `AndroidManifest.xml` and `MainActivity.requestSmsPermissions()`.
- **Enhanced `/status`:**
  - Added mobile network operator name (`TelephonyManager`) and free/total RAM (`ActivityManager.MemoryInfo`).
- **Documentation:**
  - Added `PLAN.md` documenting implemented `v016` scope and excluded surveillance/stealth features.

---

## [v015] — 2026-11-29
### Event Forwarding & Security
- **Added Event Forwarding Card:**
  - **Charging Status (`cb_charging_status`):** Instant HTML notifications on charger connect (detecting AC 220V adapter vs PC USB port) and disconnect with current battery percentage.
  - **Low Battery (`cb_battery_low`):** Warning alert when battery drops below 15%.
  - **Missed Calls (`cb_missed_calls`):** New `CallReceiver` broadcast listener (`PHONE_STATE`). On missed incoming calls, sends a detailed alert with SIM slot, carrier name, caller number, and exact timestamp.
  - **USSD Messages (`cb_ussd_messages`):** Intercepts carrier Flash/Class-0 SMS with a dedicated `[USSD / Flash]` tag.
  - **Default Configuration:** All 4 options enabled by default (`checked="true"`).
- **UI:**
  - Renamed whitelist button to **"📱 Forward App Notifications (Push)"**.
  - Removed legacy multi-user remote control and PIN pairing block.
  - Updated footer badge to `VladiMIR+AI ||| v015`.

---

## [v014] — 2026-11-29
### UI & Ergonomics (Zero-Keyboard & Compact View)
- **Status Card Cleanup:**
  - Removed misleading notification access status line (`tv_notif_status`) while preserving the bottom permission button.
  - Removed duplicate `Gateway Active` switch (`switch_service`), merging control into the main start/stop button.
  - Switched main button to clean text without unsupported Unicode 9.0+ glyphs: `Start Telegram Bot` (`#2E7D32`) and `Stop Telegram Bot` (`#D32F2F`), eliminating missing-glyph boxes on Android 5.1.
  - Added `tv_queue_status` indicator ("Offline queue: X items") at the bottom of the card.
- **Modal Field Editing Without Unwanted Keyboard:**
  - `Device Name` and `Telegram Chat ID` fields switched to protected read-only view with dedicated `Edit` buttons.
  - Virtual keyboard no longer pops up while scrolling or viewing settings.
  - Integrated `📋 Paste` button into edit modals to read from the system clipboard in one tap.
- **Compact Single-Row Two-Column SIM Layout:**
  - `Name` and `Phone Number` for SIM 1 and SIM 2 arranged horizontally (`LinearLayout horizontal`), cutting vertical height by more than 2x.
  - Each SIM card includes a quick `Edit` modal with clipboard paste support.
- **Updated footer badge to `VladiMIR+AI ||| v014`.**

---

## [v013] — 2026-11-29
### Instant Delivery & Network Optimization
- **Eliminated 10-Second Telegram Send Delay (< 300 ms):**
  - **Forced IPv4 Stack Priority (`preferIPv4Stack=true` / `preferIPv6Addresses=false`):** Eliminated 6–8 second TCP SYN timeouts on mobile networks and Android 5.0+ caused by unreachable Telegram IPv6 endpoints (`2001:67c:4e8:f004::9`).
  - **Connection Reuse (HTTP Keep-Alive):** Removed forced `conn.disconnect()` after each send, avoiding repeated heavy TLS 1.2 RSA-2048 handshakes on MT6580 CPUs.
  - **Multi-Threaded Dispatch Pool (`FixedThreadPool(4)`):** Separated user test messages from background tasks.
  - **Timeouts:** Connect timeout set to 3500 ms, read timeout to 5000 ms.

### UI & UX
- **Removed Manual Uptime Kuma Check Button:**
  - Removed `btn_test_kuma` and hid the Uptime Kuma monitoring block from the main UI for a cleaner layout.
  - Autonomous background `HeartbeatManager` remains active to alert the owner on connectivity loss.
  - Expanded `🚀 Test Telegram` button to full screen width.

### Security & Signing (Zero Warnings for Android 5.0+)
- **Build Metadata Cleanup & V1+V2 Signing:**
  - Stripped unsigned Gradle metadata (`app-metadata.properties`, `version-control-info.textproto`) prior to signing.
  - Signed with corporate release key `CN=Vladimir Bulantsev, O="VladiMIR+AI", C=CZ` (RSA 4096-bit, 50 years) using V1 (JAR) + V2 schemes (`apksigner verify -v` passes with 0 warnings).

---

## [v012] — 2026-11-28
### Remote Control & Security
- **Full-Duplex Telegram Bot (Long Polling):**
  - Background `TelegramPollingService` for remote Telegram commands.
  - Media playback control (YouTube, players), pause, track skip, volume control.
  - Interactive Telegram inline button panel for device control.
  - Dynamic 4-digit PIN pairing for new authorized users.
  - Automatic charger connect/disconnect and low-battery alerts.

### Security & Signing (v011)
- **Migrated to Corporate Release Keystore `VladiMIR+AI`:**
  - Replaced `CN=Android Debug` with `CN=Vladimir Bulantsev, O=VladiMIR+AI, C=CZ` (RSA 4096-bit, SHA256withRSA, 50-year validity).
  - Dual **v1 (JAR Signature)** + **v2 (APK Signature Scheme)** signing for full Android 5.1–16+ compatibility.
- **UI:** Updated footer badge to `VladiMIR+AI ||| v011`.
- **Deployment:** Published to DE-222 Samba (`\\s.gincz.com\user\APK\`), FastPanel web mirrors (`gincz.com`, `eco-seo.cz`, `ru-tv.eu`), and MEGA Flash (`/MEGA/WIN-FLASH/ANDROID/GIN_APK/`).

---

## [v010] — 2026-11-28
### Changed & Improved
- **Compact Telegram SMS Formatting:**
  - Moved SIM phone number into header brackets: `📩 [SIM 2 • MTS | +79122855763] HH:mm:ss` (or `[SIM 1 | +7...]` when carrier is unavailable).
  - Removed redundant `To:` and `From:` lines.
  - Combined sender and SMS body onto a single compact line.
- **UI:** Updated footer badge to `VladiMIR+AI ||| v010`.
- **Deployment:** Built, aligned (`zipalign 4`), signed (`v1+v2`), and deployed `GIN-Telegram-Bot_v010.apk` (150 KB).

---

## [v009] — 2026-11-28
### Added & Improved
- **Main Gateway Start/Stop Button:**
  - Added full-width high-contrast control button: `🛑 Stop Telegram Bot` (red) / `▶️ Start Telegram Bot` (green).
  - Synchronized button state with switch and `HeartbeatManager` / `ConfigManager`.
- **Eliminated Unwanted Soft Keyboard Popup:**
  - Set `android:windowSoftInputMode="stateHidden|adjustResize"` on `MainActivity`.
  - Configured root `ScrollView` and `LinearLayout` focus attributes to prevent `EditText` autofocus.
  - Added `SOFT_INPUT_STATE_ALWAYS_HIDDEN` with `clearFocus()` in `onCreate` and `onResume`.
- **UI:** Updated footer badge to `VladiMIR+AI ||| v009`.

---

## [v008] — 2026-11-28
### Fixed & Improved
- **Resilient OTA Updates for Android 5.1 (DOOGEE X3):**
  - **Cascaded Public Storage Lookup:** `UpdateManager.java` cascades across `getExternalCacheDir()` ➔ `getExternalFilesDir(null)` ➔ `DIRECTORY_DOWNLOADS` ➔ `getCacheDir()` to prevent `EACCES` in `PackageInstaller`.
  - **URI `ClipData` Grant:** Added `intent.setClipData(ClipData.newRawUri("", apkUri))` in `installApk()` so Android 5.1 respects `FLAG_GRANT_READ_URI_PERMISSION`.
  - Synchronized cascaded paths in `GenericFileProvider`.
- **UI:** Updated footer badge to `VladiMIR+AI ||| v008`.

---

## [v007] — 2026-11-28
### Fixed
- **Fixed Parse Error (`PackageParser: INVALID TYPE CONFIG`) on Android 5.1 (DOOGEE X3):**
  - **Disabled R8 Resource Shrinker (`isShrinkResources = false`, `isMinifyEnabled = false`):** Prevented AGP 8.7 from leaving empty resource type gaps in `resources.arsc` that crashed Android 5.1 C++ `AssetManager::addAssetPath`.
  - **Stabilized Java Bytecode (`VERSION_1_8`):** Set `sourceCompatibility` and `targetCompatibility` to `JavaVersion.VERSION_1_8` for first-gen ART on Android 5.1.
  - Disabled `android.enableR8.fullMode` in `gradle.properties`.
- **UI:** Updated footer badge to `VladiMIR+AI ||| v007`.

---

## [v006] — 2026-11-28
### Fixed
- **Fixed Parse Error on MediaTek Android 5.1 (API 22, DOOGEE X3):**
  - Removed `android:roundIcon` (API 25+) and `mipmap-anydpi-v26` `<adaptive-icon>` (API 26+), switching to pure raster PNG mipmap icons (`mdpi`–`xxxhdpi`).
  - Stripped unsigned Gradle metadata (`app-metadata.properties`, `version-control-info.textproto`) from `META-INF` for `StrictJarFile` compatibility.
  - Enabled `enableV1Signing = true` and `enableV2Signing = true`, stabilized `targetSdk` at `33`.
- **UI:** Updated footer badge to `VladiMIR+AI ||| v006`.

---

## [v005] — 2026-11-28
### Fixed
- **Fixed Auto-Update Parse Error on Android 5.0 / 5.1 (API 21/22):**
  - Moved update downloads from private `/data/data/.../cache/` to `activity.getExternalCacheDir()`.
  - Applied `apkFile.setReadable(true, false)` and `updatesDir.setExecutable(true, false)`.
  - Updated `GenericFileProvider` to serve from both external and internal caches.
- **UI:** Updated footer badge to `VladiMIR+AI ||| v005`.

---

## [v004] — 2026-11-28
### Added
- **Protected Bot Token Input:** Moved Telegram Bot API token to a masked block (`544457417:••••••••••••3kTg`) with modal `✏️ Edit` dialog to prevent accidental deletion.
- **Larger Accessible Fonts:** Scaled texts (15–16sp) and headers (16–24sp) for smartphone readability.
- **Custom App Icon:** Generated branded Telegram-blue mipmap icon set.
- **UI:** Updated footer badge to `VladiMIR+AI ||| v004`.

---

## [v003] — 2026-11-28
### Added
- **SIM 1 & SIM 2 Phone Number Fields:** Added `et_sim1_number` and `et_sim2_number` persisted via `ConfigManager`.
- **Recipient Line in Telegram Alerts:** Added `<b>To:</b> <code>+7...</code>` in `SmsReceiver` HTML messages.
- **Detailed Test Message:** "Test Telegram" now lists active SIM 1 and SIM 2 configurations.
- **UI:** Updated footer badge to `VladiMIR+AI ||| v003`.

---

## [v002] — 2026-11-28
### Added
- **Manual On-Demand OTA Updater:** Added `UpdateManager` and zero-dependency `GenericFileProvider` for Android 5.0–15+.
- **Branded `VladiMIR+AI ||| v002` Button:** Accent button (`#E5A93C`) triggering update check, changelog dialog, and APK install.
- **Redundant Update Mirrors:** Deployed `version.json` and APK releases to `https://gincz.com/gin_telegram_bot_version.json` and `https://eco-seo.cz/apk/telegram_bot/version.json`.

### Fixed & Improved
- **Dedicated `WakeLock` in `TelegramClient.sendAsync`:** Keeps CPU awake during `api.telegram.org` HTTP requests (10s timeout) after synchronous `SmsReceiver.onReceive()`.

---

## [v001] — 2026-11-28
### Added
- Full implementation of ultra-lightweight (30 KB) native `GIN-Telegram-Bot` gateway replacing `Remote Bot Pro`.
- Pure Android SDK Gradle project (`minSdk 21`, `targetSdk 35`, `compileSdk 35`) with R8 optimization.
- `SmsReceiver`: priority 2147483647 SMS interception, SIM 1/SIM 2 slot detection (`SubscriptionManager` + MediaTek extras), HTML formatting.
- `NotificationListener`: background service with banking/government app whitelist, noise filtering, and 30s deduplication.
- `KumaPinger` & `HeartbeatManager`: 15-minute `AlarmManager` Uptime Kuma pings with battery, charging, Wi-Fi SSID/RSSI, and offline queue telemetry.
- `OfflineQueue`: resilient SQLite buffer with automatic flush on network recovery.
- `TelegramClient`: native `HttpURLConnection` transport for Telegram Bot API.
- `MainActivity` UI and automated `build_deploy.sh` publishing to DE-222 Samba and MEGA Cloud.
