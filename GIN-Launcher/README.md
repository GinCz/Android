# 🚀 GIN-TV-Launcher: High-Performance Android TV & Smart TV Home Interface

<div align="center">

![Platform](https://img.shields.io/badge/Platform-Android%206.0+%20%7C%20Smart%20TV%20%7C%20Google%20TV-3DDC84?logo=android&logoColor=white)
![UI](https://img.shields.io/badge/UI-Leanback%20D--Pad%20Optimized%2060%20FPS-00E5FF)
![Release](https://img.shields.io/badge/Release-v058-brightgreen)
![Architecture](https://img.shields.io/badge/Architecture-Kotlin%20%7C%20Coroutines%20%7C%20OkHttp%20%7C%20Shaders-orange)

**Ultra-fast, ad-free, and resource-efficient open-source launcher engineered specifically for Android TV boxes, Google TV, FireTV, and Smart TVs (MediaTek, Vestel, Xiaomi, TCL, Sony, Nvidia Shield). Sub-25MB RAM footprint, instant 60 FPS D-pad navigation, Wallhaven 4K dynamic wallpapers, infinite procedural ambient themes, OLED living screensaver, IPv4-first updater, adaptive seconds clock layout, and native hardware TV inputs.**

[⬇️ **Download Latest Release (v058)**](https://github.com/GinCz/Android/releases/download/gin-launcher-v058/GIN-TV-Launcher_v058.apk) • [🖼️ Screenshots](#-screenshots--ui-showcase) • [✨ Key Features](#-key-features) • [📜 Changelog](docs/CHANGELOG.md) • [🪵 Worklog](docs/WORKLOG.md) • [🛠️ Build Instructions](#️-building-from-source)

</div>

---

## 🖼️ Screenshots & UI Showcase

<div align="center">

### 1. 🏠 Leanback TV Home Interface (Favorites Grid & Live Sentinels)
*7-column D-pad focusable grid, Windows 10 dual network sentinels, live weather pill, and dual-language Name Days.*

![Home Screen Favorites](docs/screenshots/01_home_screen_favorites.png)

---

### 2. ⏰ Adaptive Seconds Clock & Quick Sleep Timer Mode (New in v054)
*Dynamically scales clock font size by -10% and halves left/right margins to guarantee all 6 toolbar action buttons fit perfectly.*

![Adaptive Seconds Clock](docs/screenshots/02_home_screen_seconds_clock.png)

---

### 3. 🌊 OLED Living Ambient Waves Screensaver
*Obsidian black canvas (`#000000`), hardware-accelerated ambient ribbons, and drifting steel-blue burn-in proof clock.*

![OLED Ambient Screensaver](docs/screenshots/03_oled_ambient_screensaver.png)

---

### 4. ⚙️ Control Center & System Settings Dialog
*Seamless management of 4K wallpapers, screensaver timeouts, 3-tier dimming levels (20% default, 30%, 50%), and AdGuard DNS.*

![Settings Control Center](docs/screenshots/04_settings_control_center.png)

</div>

---

## 🚀 Quick Download & Latest Release (v058)

<div align="center">

### 📺 [⬇️ Download GIN-TV-Launcher_v058.apk](https://github.com/GinCz/Android/releases/download/gin-launcher-v058/GIN-TV-Launcher_v058.apk)
*Production Signed APK • Standalone Release • Android 6.0+ (API 23–35) • Multi-language (EN default / RU / CS) • Published via GitHub Actions*

| Release File | Version | Code | Target Platform |
| :--- | :---: | :---: | :---: |
| **[GIN-TV-Launcher_v058.apk](https://github.com/GinCz/Android/releases/download/gin-launcher-v058/GIN-TV-Launcher_v058.apk)** | `v058` | `58` | Android TV / Google TV (API 23–35) |

</div>

> [!NOTE]
> **Single Active Release Policy:** The repository retains the latest production APK. Previous releases are available in Git history.

---

## 🌟 Key Features & Architectural Highlights

### 1. ⏰ Adaptive Seconds Clock & Top Bar Ergonomics (New in v054)
* **Dynamic Geometry Adaptation:** When the user selects the `"With seconds (HH:mm:ss)"` clock format, the launcher automatically:
  * Reduces clock font size by **10%** (from `32sp` to `28.8sp`) for crisp, proportional digit rendering.
  * Halves the gap between the Date/Weather pill and clock from `16dp` to `8dp`.
  * Halves the margin to the right screen edge from `24dp` to `12dp` via `clipChildren="false"` and `clipToPadding="false"` container alignment.
  * Reclaims **~45dp of horizontal space**, completely eliminating button truncation and allowing all 6 toolbar action buttons to fit seamlessly across 720p, 1080p, and 4K displays.
* **Dual-Language Name Days Sentinel:** Real-time cultural name days display combining Russian *Name Day* and Czech *Svátek*, automatically localized per day without network requests.
* **Live Weather Capsule:** Sleek cyan pill display showcasing current weather conditions and temperature.
* **Windows 10 Dual Network Sentinels (LAN & Wi-Fi):** Native vector drawables displaying real-time connectivity status via Android `ConnectivityManager.NetworkCallback` (zero polling, sub-100ms state transitions, subtle 30% opacity when offline).

### 2. 🎛️ Unified Action Toolbar Suite
* **`[ ⭐ ]` Favorites Grid:** 7-column layout displaying user-pinned favorite apps with custom ordering and focus glow.
* **`[ ▦ ]` All Apps Drawer:** 8-column layout listing all installed television and sideloaded Android apps.
* **`[ 🧹 ]` Instant RAM Cleaner:** 360-degree animated memory purge invoking VM garbage collection (`System.gc()`) and clearing background task caches with live toast feedback (e.g. *“Freed RAM: 240 MB | Available: 890 MB / 1850 MB”*).
* **`[ ⎋ ]` Hardware TV Input Switcher:** Direct integration with MediaTek / Vestel / TV OEM HAL layers to trigger native TV input switching (HDMI 1, HDMI 2, AV, Component) directly from the launcher.
* **`[ 🌙 ]` Quick Night Sleep Standby Timer:** One-touch sleep selector (`30m`, `60m`, `90m`, `120m`, `180m`) with an amber ticking countdown badge (`🌙 89m`) that puts the TV into hardware standby mode upon expiration.
* **`[ ⚙ ]` Control Center Dialog:** Comprehensive settings dialog for wallpapers, screensaver timeouts, dimming levels, DNS ad-filtering, clock formats, and package visibility.

### 3. 🖼️ Wallhaven 4K Dynamic Wallpapers & Infinite Procedural Shaders
* **Wallhaven photo categories:** Finds safe 16:9 images at 2560×1440 or higher, preferring 4K. The selection is saved, and shown images are skipped across app restarts and categories. A refresh runs at startup, when a category is selected, and every five hours after a successful change. If a refresh fails, only a verified image cached for that mode can be restored.
* **Infinite Mathematical Procedural Shaders:** Generates dynamic dark ambient wallpapers in-memory using random harmonic HSV color wheels, multi-octave Bezier curves, and undulating wave crests.
* **Dual-Layer Cross-Fade Architecture:** `wallpaperFront` and `wallpaperBack` cross-fade successive images within the same mode over 2.2 seconds.

### 4. 🌊 OLED Living Ambient Screensaver
* **Pitch Black Obsidian Canvas (`#000000`):** Zero pixel illumination on OLED / AMOLED displays, eliminating burn-in and saving energy.
* **Subtle Undulating Ambient Waves:** Hardware-accelerated `AmbientWavesView` rendering deep organic flowing ribbons (Amethyst, Emerald Aurora, Sapphire) at 10–18% alpha.
* **Subdued Drift Clock:** Floating digital clock with full 4-digit year date (`EEEE, d MMMM yyyy`) softly dissolves across 9 balanced zones every 35 seconds to prevent static image retention.

### 5. ⚡ Fast OkHttp Updater with Strict IPv4 DNS Engine
* **High-Speed Network Stack:** Built on `OkHttpClient` (`okhttp:4.12.0`) with connection pooling, HTTP/2 multiplexing, and TLS 1.3.
* **Enforced IPv4-First DNS Resolution:** Enforces `Dns.SYSTEM.lookup.filter { it is Inet4Address }`, completely eliminating Android TV Ethernet/Wi-Fi IPv6 latency, broken router Router Advertisements (RA), and CDN timeouts.
* **Resilient Multi-Mirror Failover:**
  1. Primary DE-222 direct mirror: `https://ru-tv.eu/cinema_apk/launcher/version.json`
  2. Secondary Oracle-49 mirror: `https://cinema.gincz.com/cinema_apk/launcher/version.json`
  3. Tertiary CDN mirror: `https://gincz.com/version.json`
* **Sub-30ms Manifest Verification:** Verifies version manifest almost instantaneously and displays a non-blocking dialog with detailed release notes and live progress bar.

### 6. 🔅 Idle Dimming Screen Protection (Updated in v054)
* **Triple-Tier Brightness Presets:** Streamlined selectable options:
  * **`20% (Default)`** — Optimal eye comfort in dark rooms.
  * **`30%`** — Medium ambient visibility.
  * **`50%`** — Daylight viewing.
* **Hardware Brightness Management:** Seamlessly adjusts window brightness attributes (`screenBrightness`) upon inactivity and restores full brightness instantly on any remote keypress.

---

## 🛠️ Building from Source

### Prerequisites
* **Java Development Kit:** JDK 17 (OpenJDK 17 recommended)
* **Android SDK:** Platform API 35 (Android 15), Build-Tools `35.0.0`
* **Gradle:** Version 8.9 (included via Gradle Wrapper)

### Compilation Steps

```bash
# 1. Navigate to the project directory
cd Android/GIN-Launcher

# 2. Set Android SDK environment variable (if not in standard PATH)
export ANDROID_HOME=/opt/android-sdk

# 3. Build signed production release APK
./gradlew assembleRelease

# 4. Built APK output location:
# app/build/outputs/apk/release/app-release.apk
```

---

## 📦 Project Structure

```
Android/GIN-Launcher/
├── app/
│   ├── build.gradle.kts                # Application build configurations (SDK 35, Proguard)
│   └── src/main/
│       ├── AndroidManifest.xml         # Leanback TV permissions, services, and intent filters
│       ├── java/com/gincz/ginlauncher/ # Source Code:
│       │   ├── MainActivity.kt         # Core TV UI, D-pad grid, action buttons, clock adapter
│       │   ├── AmbientWavesView.kt     # Hardware-accelerated procedural OLED ambient waves
│       │   ├── WallpaperManager.kt     # Wallhaven 4K API & procedural gradient generator
│       │   ├── UpdateManager.kt        # IPv4-first OkHttp multi-mirror update engine
│       │   ├── NameDayManager.kt       # Cultural calendar name days engine (RU / CZ)
│       │   ├── HomeInterceptorService.kt# Watchdog service for hardware Home button
│       │   ├── AppModel.kt             # Application entity & package metadata model
│       │   └── AppsAdapter.kt          # Leanback focusable RecyclerView grid adapter
│       └── res/                        # Vector drawables, TV layouts, animations, colors
├── docs/                               # All documentation and media assets:
│   ├── screenshots/                    # Full HD UI screenshots:
│   │   ├── 01_home_screen_favorites.png
│   │   ├── 02_home_screen_seconds_clock.png
│   │   ├── 03_oled_ambient_screensaver.png
│   │   └── 04_settings_control_center.png
│   ├── CHANGELOG.md                    # Chronological release notes for all 54 versions
│   ├── WORKLOG.md                      # Full architectural and infrastructure development log
│   └── version.json                    # CDN distribution metadata manifest
├── gradle/wrapper/                     # Gradle 8.9 Wrapper binaries and configuration
├── build.gradle.kts                    # Root build script
├── settings.gradle.kts                 # Project module settings
├── gradle.properties                   # JVM optimization args & AndroidX flags
├── GIN-TV-Launcher_v055.apk            # Single production release binary (v055)
└── README.md                           # Master architectural documentation
```

---

## 📜 Full Version Release History Summary

<details>
<summary><b>Click to expand chronological highlights (v001 – v055)</b></summary>

* **v055 (2026-12-11):** Persistent wallpaper categories, category-only offline cache, and history-aware rotation.
* **v054 (2026-11-29):** Adaptive seconds clock layout (-10% font size, 50% left/right margins), streamlined dimming brightness presets (`20% default`, `30%`, `50%`), full open-source public repository release with Full HD screenshots and organized documentation hierarchy.
* **v053 (2026-11-26):** High-speed OkHttp networking, enforced IPv4-first DNS resolution, multi-mirror failover (`ru-tv.eu`, `cinema.gincz.com`), live download progress dialog.
* **v052 (2026-11-26):** Dynamic 4K wallpaper integration via Wallhaven API, mathematical dynamic Bezier gradient generator, OLED living ambient screensaver (`AmbientWavesView`).
* **v051 (2026-11-26):** 5-hour sequential wallpaper rotation cycle, 16 procedural gradient themes, 4-digit screensaver year format (`EEEE, d MMMM yyyy`), smooth 9-zone dissolve clock relocations.
* **v040 – v050:** TV Inputs OEM HAL integration (`⎋`), instant RAM memory flush (`🧹`), customizable quick sleep standby timer (`🌙`), Windows 10 style vector network sentinels.
* **v001 – v039:** Foundation architecture, Leanback focus grid, D-pad remote navigation, package hiding, favorites management, cultural name days, procedural scrim overlays.

*See [docs/CHANGELOG.md](docs/CHANGELOG.md) for detailed commit-by-commit release notes.*

</details>

---

## 📄 License & Attribution

Distributed under the **MIT License**. Engineered with excellence by **Vladimir Bulantsev ([@GinCz](https://github.com/GinCz))** & AI Engineering Agents.


---

## 🛠️ Build Server & Toolchain (`DE-222`)
- **Build Server:** `DE-222` (`152.53.182.222`, Ubuntu 24.04 x64) — or `Oracle-49` (`92.5.111.49`).
- **Pre-installed Tools on `DE-222`:** `JDK 17` (`/usr/lib/jvm/java-17-openjdk-amd64`), Android SDK (`/opt/android-sdk`), Gradle (`./gradlew assembleRelease`), `zipalign`, `apksigner`, `mega-put`.
- **Policy:** Do **NOT** install Android Studio, JDK, or Android SDK locally on Vladimir's Windows PC. Always build APKs on `DE-222` and deliver to `de222:/storage/user/APK/`, `/MEGA/WIN-FLASH/ANDROID/GIN_APK/`, and `/MEGA/DOCS/desktop/`.
