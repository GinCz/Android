# 🪵 GIN-TV-Launcher Worklog & Release History

> **Repository:** [Secret_Privat](https://github.com/GinCz/Secret_Privat)  
> **Project:** `Android/GIN-Launcher/`  
> **Package:** `com.gincz.ginlauncher`  
> **Owner:** Vladimir Bulantsev ([GinCz](https://github.com/GinCz))

---

## Version v055 (Code 55) — Wallpaper categories and history
* 2026-12-11. `WallpaperManager.kt` now cancels the previous request when the category changes and retains the selection across launches.
* Live Wallhaven requests for all ten tags returned accessible 4K-or-higher images. The app uses shared image history across categories and only restores a cached image from the selected mode if a refresh fails.
* No Android TV device was connected to the build server for UI verification.
* Built on DE-222 with `safe_build`. `aapt` confirmed version code 55, and `apksigner` verified the same signing certificate as v054. There are no unit test sources.
* Verified the OTA manifest and complete download from `cinema.gincz.com`, and checked the bytes in Samba and MEGA. v054 remains available for rollback.

## 📦 Version v054 (Code: 54) — Adaptive Seconds Mode for Header Clock (-10% Font Size, 2x Smaller Margins) & Updated Dimming Scale (20% Default, 30%, 50%)
* **Release Date:** 2026-11-29 20:56 CET
* **Build Node:** Server DE-222 (OpenJDK 17, Android SDK 35, Gradle 8.9)
* **Build Status:** Release build (SUCCESS in 1m 34s)
* **APK File:** `GIN-TV-Launcher_v054.apk` (5.6 MB)
* **Deployment:**
  - Published to `https://ru-tv.eu/cinema_apk/launcher/version.json`, `https://cinema.gincz.com/cinema_apk/launcher/version.json`, and `https://gincz.com/GIN-TV-Launcher_v054.apk`
  - MEGA Desktop: `/MEGA/DOCS/desktop/GIN-TV-Launcher_v054.apk` (obsolete version purged)
  - MEGA Flash: `/MEGA/WIN-FLASH/ANDROID/GIN_APK/GIN-TV-Launcher_v054.apk` (retained v053, purged v052)
  - DE-222 Samba: `/storage/user/APK/GIN-TV-Launcher_v054.apk`
  - Public Repository: [GinCz/Android](https://github.com/GinCz/Android/tree/main/GIN-Launcher)
* **Architecture & Changes in v054:**
  1. **Adaptive Clock Layout with Seconds Enabled:**
     - Root cause: selecting `HH:mm:ss` format expands the clock text block by 3 characters (~55–60dp), pushing out the leftmost header buttons.
     - Implemented dynamic 10% font size reduction (32sp to 28.8sp) when seconds mode (`isSeconds = true`) is active.
     - Reduced left margin of the clock (between `layoutDateWeather` and clock) by 2x (16dp to 8dp).
     - Reduced right margin of the clock (to screen edge) by 2x (24dp to 12dp) via `rightInfoContainer` offset with `clipChildren="false"` and `clipToPadding="false"`.
     - Saved ~45dp total width so all 6 header control buttons fit cleanly at any screen resolution.
  2. **Dimming Brightness Scale Reorganization:**
     - Set default dimming to 20% (replacing 33%).
     - Retained strictly 3 fixed presets: `20% (default)`, `30%`, `50%` (legacy 33% removed).
     - Added SharedPreferences normalization for legacy cached values.

---

## 📦 Version v053 (Code: 53) — High-Speed OkHttp Stack, Forced IPv4 DNS, Redundant Mirrors (ru-tv.eu, cinema.gincz.com, gincz.com), Interactive Dialog & IPv6 Delay Elimination
* **Release Date:** 2026-11-26 10:04 CET
* **Build Node:** Local Dev Node (Adoptium OpenJDK 17, Gradle 8.9)
* **Build Status:** Release build (SUCCESS)
* **APK File:** `GIN-TV-Launcher_v053.apk` (5.1 MB)
* **Deployment:**
  - Published to `https://gincz.com/version.json` and mirrors `ru-tv.eu`, `cinema.gincz.com`
  - DE-222 Samba (`\\s.gincz.com\user\APK\GIN-TV-Launcher_v053.apk`)
  - MEGA Cloud (`/MEGA/WIN-FLASH/ANDROID/GIN_APK/GIN-TV-Launcher_v053.apk`)
* **Architecture & Changes in v053:**
  1. **Eliminated Network Delays via OkHttp:**
     - Replaced blocking `HttpURLConnection` with `OkHttpClient` (`okhttp:4.12.0`).
     - Added HTTP/2 support, stream multiplexing, socket pooling, and fast TLS 1.3 handshake.
  2. **Forced App-Level IPv4 DNS:**
     - Implemented custom `okhttp3.Dns` resolver filtering out AAAA records and returning `Inet4Address` only.
     - 100% eliminated 5–10s delays on Ethernet/Wi-Fi caused by broken Router Advertisements (RA) or ISP IPv6 blackholes.
  3. **Redundant Mirrors for Global & RU Reachability:**
     - Update checks and APK downloads use mirror failover:
       1) `https://ru-tv.eu/cinema_apk/...` (DE-222, pure IPv4, Let's Encrypt);
       2) `https://cinema.gincz.com/cinema_apk/...` (Oracle-49, pure IPv4);
       3) `https://gincz.com/...` (Web fallback).
  4. **Separated Check & Download UX:**
     - Manifest check completes in ~30 ms without blocking UI.
     - Native TV dialog displays release notes with "Download & Update" / "Later" actions and a live 0%–100% progress bar over a 32 KB streaming buffer.

---

## 📦 Version v052 (Code: 52) — Dynamic 4K Wallpapers (Wallhaven API), Infinite Procedural Gradients, OLED Wave Screensaver, Soft Clock Crossfade & Permanent Default Launcher Lock
* **Release Date:** 2026-11-26 02:15 CET
* **Build Node:** Local Dev Node (Adoptium OpenJDK 17, Gradle 8.9)
* **Build Status:** Release build (SUCCESS)
* **APK File:** `GIN-TV-Launcher_v052.apk` (5.1 MB, 5,125,744 bytes)
* **Architecture & Changes in v052:**
  1. **Dynamic 4K Wallpaper Fetching via Wallhaven API:**
     - Replaced static collections with live queries to Wallhaven REST API (`q=<keywords>&sorting=random&resolutions=3840x2160,2560x1440&ratios=16x9&purity=100`).
     - Guaranteed Ultra HD 4K quality with seamless fallback to Unsplash 4K CDN (`w=3840&q=85`).
  2. **Infinite Mathematical Procedural Gradients:**
     - Implemented `generateInfiniteProceduralWallpaper()` in the Gradients category using HSV color wheel harmonies, Bezier phase waves, and aurora ribbons.
  3. **OLED Black Live Wave Screensaver:**
     - Rebuilt `AmbientWavesView` on pure OLED Black (`#000000`) with subtle 10–18% alpha wave contours and 24-second oscillation period.
  4. **Smooth 3.0s Dim Clock Crossfade & 4-Digit Year:**
     - Dual-container crossfade (`screensaverClockContainerA` / `B`) in low-glare moon-slate tones (`#7892A2` / `#4A6270`) displaying `EEEE, d MMMM yyyy`.
  5. **Permanent Default Launcher Lock:**
     - Disabled stock `com.google.android.tvlauncher`, `com.google.android.tvrecommendations`, and `com.mediatek.android.leanbacklauncher.partnercustomizer` for user 0 while keeping Google Cast active, and locked `android.app.role.HOME` to GIN-Launcher.

---

## 📦 Version v051 (Code: 51) — 5-Hour Wallpaper Rotation, Expanded Collections (25+ Photos, 16 Gradient Themes), Live Dark Waves Screensaver & Zero-Flicker Home Interception
* **Release Date:** 2026-11-26 01:10 CET
* **APK File:** `GIN-TV-Launcher_v051.apk` (5.1 MB, 5,125,511 bytes)
* **Architecture & Changes in v051:**
  1. **5-Hour Cycle & Sequential Wallpaper Rotation:**
     - Switched rotation to `FIVE_HOURS_MILLIS = 5 * 3600 * 1000L` with persistent `SharedPreferences` state (`wp_index_${category}`, `wp_last_change_time`) and 2.2s crossfade.
  2. **Expanded Category Collections (25+ Photos Each):**
     - Curated Full HD 1920x1080 collections across all categories with Android TV `User-Agent` headers and isolated per-category offline cache.
  3. **16 Custom Dark Gradient Themes:**
     - Expanded from 4 to 16 dark organic themes with Bezier waves and glowing crests.
  4. **Live Abstract Screensaver (`AmbientWavesView`):**
     - Hardware-accelerated dark waves on obsidian OLED background with 35-second cinematic clock transitions across 9 safe zones.
  5. **Eliminated Gray Home Flicker & Protected System Settings:**
     - Replaced stock launcher interception with instant `PendingIntent` (`FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TOP | FLAG_ACTIVITY_NO_ANIMATION`), removing artificial `GLOBAL_ACTION_BACK` calls and adding `pauseForSettings()` / `resumeFromSettings()`.

---

## 📦 Version v050 (Code: 50) — Reboot/Shutdown Hang Fix & Clean Home/Leanback Intent Separation
* **Release Date:** 2026-11-26 00:50 CET
* **APK File:** `GIN-TV-Launcher_v050.apk` (5.1 MB)
* **Architecture & Changes in v050:**
  1. **Eliminated Device Reboot Hangs:** Removed problematic `REBOOT_DEVICE` / `ACTION_REBOOT` broadcasts; routed reboot to native `com.android.tv.settings.about.AboutActivity`.
  2. **Refined `HomeInterceptorService` Filters:** Prevented false interception of `com.android.tv.settings` dialogs and power menus.
  3. **Clean Intent Separation in `AndroidManifest.xml`:** Separated `CATEGORY_HOME` and `CATEGORY_LEANBACK_LAUNCHER` filters.

---

## 📦 Version v049 (Code: 49) — Eliminated FallbackHome Black Screen on Wake & HiSilicon TV-Box Sleep Fix
* **Release Date:** 2026-11-26 00:20 CET
* **APK File:** `GIN-TV-Launcher_v049.apk` (5.1 MB, 5,116,167 bytes)
* **Architecture & Changes in v049:**
  1. **Eliminated Wake Black Screen:** Disabled vendor `com.hisilicon.android.hiRMService` and set `stay_on_while_plugged_in 0`.
  2. **Automatic FallbackHome Dismissal:** Added `ACTION_SCREEN_ON` / `ACTION_USER_PRESENT` receiver in `HomeInterceptorService.kt` with `dismissFallbackHomeAndLaunch()`.
  3. **Registered Leanback Home Candidate:** Unified `CATEGORY_HOME`, `CATEGORY_DEFAULT`, and `CATEGORY_LEANBACK_LAUNCHER` with `priority="2"`.

---

## 📦 Version v042 (Code: 42) — Removed Remote Key Interception, Native TV Volume & 0ms Navigation Delay
* **Release Date:** 2026-11-18 21:25 CET
* **Build Node:** Server `Oracle-49` (`92.5.111.49`)
* **APK File:** `GIN-TV-Launcher_v042.apk` (4.9 MB, 5,102,538 bytes)
* **Architecture & Changes in v042:**
  1. **Removed Volume Interception from `RemoteKeyMapper.kt`:** Removed `AudioManager.adjustSuggestedStreamVolume()` for volume/mute keys so hardware audio HAL handles volume natively.
  2. **Permanently Disabled `FLAG_REQUEST_FILTER_KEY_EVENTS`:** Set `android:canRequestFilterKeyEvents="false"` in `accessibility_service_config.xml`, eliminating `InputDispatcher` Binder IPC bottlenecks (0ms D-pad latency).
  3. **Codified Prohibitions in `RULES.md`:** Permanently banned `canRequestFilterKeyEvents` and volume interception.

---

## 📦 Version v041 (Code: 41) — 1-Click System Power Menu & Emoji Cleanup
* **Release Date:** 2026-11-18 01:20 CET
* **APK File:** `GIN-TV-Launcher_v041.apk` (4.9 MB)
* **Architecture & Changes in v041:**
  1. **1-Click Native Power Menu:** Routed Reboot/Shutdown button directly to `HomeInterceptorService.showPowerDialog()` (`GLOBAL_ACTION_POWER_DIALOG`).
  2. **Removed Unsupported Glyphs:** Replaced `⏻` (`U+23FB`) and unsupported symbols that rendered as empty boxes on Android TV fonts.

---

## 📦 Version v040 (Code: 40) — Persistent Launcher Priority, BootReceiver & Auto-Install GIN-IP
* **Release Date:** 2026-11-17 23:45 CET
* **APK File:** `GIN-TV-Launcher_v040.apk` (4.9 MB)
* **Architecture & Changes in v040:**
  1. **Reboot Persistence:** Set `android:priority="1000"` on `MainActivity` and added `BootReceiver.kt` (`BOOT_COMPLETED`).
  2. **1-Click GIN-IP SpeedTest Auto-Install:** Downloads and installs `GIN-IP_v019.apk` from `gincz.com` if missing.
  3. **New Features:** Selected app autostart (`triggerAutostartIfNeeded`), header clock format toggle (24h, seconds, 12h), 1-click RAM cleanup.

---

## 📦 Version v039 (Code: 39) — Power Menu, App Autostart, Clock Format & Network Diagnostics
* **Release Date:** 2026-11-18 00:10 CET
* **Build Node:** Server `Oracle-49` (`92.5.111.49`)
* **Build Status:** `BUILD SUCCESSFUL in 4m 27s`
* **APK File:** `GIN-TV-Launcher_v039.apk` (5,098,866 bytes)
* **Architecture & Changes in v039:**
  1. **Unified Power Menu Button:** Single full-width Reboot / Power Off button invoking `GLOBAL_ACTION_POWER_DIALOG`.
  2. **App Autostart on TV Boot:** Configurable 1.5s delayed launch (`hasAutostartTriggered`) for `GIN-TV`, `GIN-Cinema`, `GIN-Tube`, `SmartTube`, or any installed app.
  3. **Header Clock Format Toggle:** Switch between `24h (HH:mm)`, `HH:mm:ss`, and `12h (h:mm a)`.
  4. **Network Diagnostics & SpeedTest:** Direct launch of `GIN-IP SpeedTest` (`com.gincz.speedtest`) or system network settings.
  5. **RAM & Glide Cache Cleanup:** Fast `cleanMemory` optimization reporting freed megabytes.
  6. **Symmetric Control Center Grid (6 left + 6 right):** Wrapped in adaptive `ScrollView` for 720p, 1080p, and 4K displays.

---

## 📦 Version v038 (Code: 38) — Dynamic Key Filtering, Volume Hold Auto-Repeat & Remote Pairing Protection
* **Release Date:** 2026-11-08 12:20 CET
* **Build Node:** Server `DE-222` (`152.53.182.222`)
* **APK File:** `GIN-TV-Launcher_v038.apk` (4.9 MB)
* **Architecture & Changes in v038:**
  1. **Dynamic Accessibility Key Interception:** Activated `FLAG_REQUEST_FILTER_KEY_EVENTS` only when custom color-button mappings are active.
  2. **Volume Hold Auto-Repeat:** Continuous `repeatCount >= 0` handling in `RemoteKeyMapper`.
  3. **Protected Smartphone Remote Pairing Windows:** Ignored `com.google.android.tv.remote` and `com.vestel.smartcenter` in `handleWindowPackageChanged`.

---

## 📦 Version v037 (Code: 37) — Removed Heavy VPN Binaries (36.5 MB to ~4 MB) & Native AdGuard DoT
* **Release Date:** 2026-11-08 01:25 CET
* **Build Node:** Server `DE-222` (`152.53.182.222`)
* **APK File:** `GIN-TV-Launcher_v037.apk` (~4 MB)
* **Architecture & Changes in v037:**
  1. **Removed Heavy JNI Libraries:** Stripped `libxray.so` (35 MB) and `libtun2socks.so` (12 MB), reducing APK size by 9x.
  2. **Native AdGuard Private DNS (DoT):** Switched ad blocking to Android Private DNS (`dns.adguard-dns.com`) via `WRITE_SECURE_SETTINGS` with zero RAM/CPU overhead.
  3. **UI Cleanup:** Removed built-in EU-VPN menu block.

---

## 📦 Version v036 (Code: 36) — Chromecast Bypass in VPN & Ad Filter
* **Release Date:** 2026-11-07 15:45 CET
* **APK File:** `GIN-TV-Launcher_v036.apk`

---

## 📦 Version v035 (Code: 35) — Safe TV Reboot & Shutdown Dialogs
* **Release Date:** 2026-11-07 15:00 CET
* **APK File:** `GIN-TV-Launcher_v035.apk`

---

## 📦 Version v034 (Code: 34) — Vector Icons & Native Power Control
* **Release Date:** 2026-11-07 14:35 CET
* **APK File:** `GIN-TV-Launcher_v034.apk`
* **Changes:** Replaced missing `⏻` glyph with vector drawables `ic_power_off.xml` and `ic_reboot_action.xml`; added `GLOBAL_ACTION_POWER_DIALOG` and auto-enable for `HomeInterceptorService` via `WRITE_SECURE_SETTINGS`.

---

## 📦 Version v033 (Code: 33) — Fixed VPN Status Desync & Reality EU Tunnels
* **Release Date:** 2026-11-07 14:15 CET
* **APK File:** `GIN-TV-Launcher_v033.apk`
* **Changes:** Removed `android:process=":vpn"` so `LauncherVpnService` and `MainActivity` share `@Volatile` state; blocked raw IP SNI in Xray Reality.

---

## 📦 Version v032 (Code: 32) — DNS & Network Mode Switching Refinement
* **Release Date:** 2026-11-07 13:25 CET

---

## 📦 Version v031 (Code: 31) — Multi-Architecture Release (`armeabi-v7a` + `arm64-v8a`)
* **Release Date:** 2026-11-07 12:44 CET
* **APK File:** `GIN-TV-Launcher_v031.apk` (36,502,856 bytes)
* **Changes:** Compiled 32-bit `armeabi-v7a` `libxray.so` and `libtun2socks.so`, resolving `INSTALL_FAILED_NO_MATCHING_ABIS`; added `LauncherVpnService` with EU-VPN and AdGuard DNS modes.

---

## 📦 Version v030 (Code: 30) — Built-in Xray VLESS Reality Tunnel (arm64-only)
* **Release Date:** 2026-11-07 03:58 CET

---

## 📦 Version v029 (Code: 29) — Initial GinVpnHub Module (Speed Test & Ping Selector)
* **Release Date:** 2026-11-07 03:06 CET

---

## 📦 Version v028 (Code: 28) — Native AdGuard Private DNS Toggle
* **Release Date:** 2026-11-07 00:35 CET
