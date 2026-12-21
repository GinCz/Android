# 📱 Android Applications & Smart TV Suite

> **Official Showcase & Distribution Repository:** [GinCz/Android ↗](https://github.com/GinCz/Android)  
> **Author & Architect:** Ing. Vladimir Bulantsev ([GinCz ↗](https://github.com/GinCz)) & Anti-Gravity AI  
> **Target Platforms:** Android 7.0+ • Android TV • Google TV • FireTV • Smart TV Boxes  
> **Policy:** 100% Free • Ad-Free • Zero Trackers • Hardware-Accelerated Playback  

---

## 🧭 Official Applications Catalog & Direct Downloads

Official public repository of production-ready Android and Smart TV applications created by **Vladimir Bulantsev (GinCz) + AI**.

Each application is distributed as a single standalone APK build without third-party advertisements, tracking SDKs, or forced subscriptions:

| Application | Target Platform | Latest Release | Direct Download (.apk) | SHA-256 Checksum |
| :--- | :--- | :---: | :--- | :--- |
| 🚀 **[GIN-Launcher ↗](GIN-Launcher/)** | Android TV / Google TV / FireTV | `v034` | [⬇️ **Download GIN-TV-Launcher_v054.apk**](https://github.com/GinCz/Android/raw/main/GIN-Launcher/GIN-TV-Launcher_v054.apk) | `36.5 MB` |
| 🎬 **[GIN-Cinema ↗](GIN-Cinema/)** | Android TV / Tablets / Phones | `v114` | [⬇️ **Download GIN-Cinema.apk**](https://github.com/GinCz/Android/raw/main/GIN-Cinema/GIN-Cinema.apk) | `5c6a3fe852e3...` |
| 📺 **[GIN-TV ↗](GIN-TV/)** | Android TV / Smart TV / Mobile | `v077` | [⬇️ **Download GIN-TV.apk**](https://github.com/GinCz/Android/raw/main/GIN-TV/GIN-TV.apk) | `da988b95ef5d...` |
| 🌐 **[GIN-IP ↗](GIN-IP/)** | All Android Devices (Phone/TV) | `v013` | [⬇️ **Download GIN-IP.apk**](https://github.com/GinCz/Android/raw/main/GIN-IP/GIN-IP.apk) | `bbee1deb4cd8...` |
| 📊 **[Work Time Stat ↗](Work_Time_Stat/)** | Android 5.0+ (Workstation Monitor) | — | Description & Contact | — |
| 📱 **[GIN-Remote-Android ↗](GIN-Remote-Android/)** | Android 7.0+ (Remote Control) | — | Description & Contact | — |
| 💬 **[GIN-SMS-Backup ↗](GIN-SMS-Backup/)** | Android 7.0+ (SMS Archiving) | — | Description & Contact | — |
| 🤖 **[GIN-Telegram-Bot ↗](GIN-Telegram-Bot/)** | Android 7.0+ (Telegram Automation) | — | Description & Contact | — |

---

## ⚡ Application Highlights

### 🚀 [GIN-TV-Launcher](GIN-Launcher/) — Leanback Smart TV Home Interface
- **Ultra-Lightweight Footprint:** Sub-25MB RAM consumption, optimized for low-end MediaTek / Amlogic chipsets.
- **D-Pad Native:** Smooth 60 FPS remote control navigation with customizable quick-launch shortcuts.
- **Live Status Sentinels:** Integrated Windows 10 style LAN/Wi-Fi connection sentinels and real-time clock.
- **Sleep Timer:** Auto-standby sleep timer designed for bedtime streaming.
- **Dynamic Theming:** 12 curated high-definition wallpapers with ambient transitions.

### 🎬 [GIN-Cinema](GIN-Cinema/) — Online Cinema Streaming Client
- **ExoPlayer Engine:** Native hardware-accelerated HEVC/H.264/AV1 4K HDR video decoding.
- **Family Sync Ecosystem:** Fast family PIN synchronization (`XXX-XXX-XXX`) across TV, mobile, and desktop.
- **Zero Ads:** Clean, uninterrupted playback without popups or commercial interruptions.
- **Voice & D-Pad Search:** Instant title lookups with curated "TOP-33" recommendation shelves.

### 📺 [GIN-TV](GIN-TV/) — Ultra-Fast IPTV & Live Streaming Client
- **Sub-300ms Channel Switching:** Instant stream buffering and channel zapping without UI freeze.
- **Interactive EPG Guide:** Comprehensive electronic program guide with real-time schedule alignment.
- **Adaptive Bitrate (ABR):** Smooth playback on both mobile LTE and fiber optic networks.

### 🌐 [GIN-IP](GIN-IP/) — Network Diagnostics Utility
- **One-Tap Diagnostics:** External IP, ISP provider, Autonomous System Number (ASN), and geolocation details.
- **DNS Latency Benchmark:** Real-time round-trip latency checks to major DNS resolvers.
- **Clean Clipboard Export:** Copy network metrics with a single tap.

### 📊 [Work Time Stat](Work_Time_Stat/) — Workstation Activity & Productivity Monitor
- **Real-Time Status:** Monitor active workstations, application usage, and AFK/idle pauses remotely.
- **Multilingual:** English, Russian, and Ukrainian interface.

### 📱 [GIN-Remote-Android](GIN-Remote-Android/) — Remote Device Control
- **Low-Latency Control:** Execute navigation, media, and system commands remotely over local networks or VPN.

### 💬 [GIN-SMS-Backup](GIN-SMS-Backup/) — Automated SMS Archiving
- **Privacy-First:** Local background archiving and structured export of SMS messages with zero trackers.

### 🤖 [GIN-Telegram-Bot](GIN-Telegram-Bot/) — Telegram Companion & Automation
- **Event Forwarding:** Real-time notification forwarding and remote command execution via Telegram Bot API.

---

## 🔒 Verification & Release Integrity

Verify the cryptographic SHA-256 hash of downloaded APK files prior to installation:

```bash
# Verify checksum on Linux / macOS:
sha256sum GIN-TV-Launcher_v054.apk

# Verify checksum on Windows (PowerShell):
Get-FileHash -Algorithm SHA256 .\GIN-TV-Launcher_v054.apk
```

| Package Name | File | SHA-256 Hash |
| :--- | :--- | :--- |
| `GIN-TV-Launcher` | `GIN-TV-Launcher_v054.apk` | `67d04ad62959efbf22ffa2ae800b2bd43ac2160cfbdea75dcc117a0eb98fcb84` |
| `GIN-Cinema` | `GIN-Cinema.apk` | `5c6a3fe852e3baad0409806856c6c8ed415b9c8362b7c89d9b6452149c4bc0af` |
| `GIN-TV` | `GIN-TV.apk` | `da988b95ef5dea5d81af8ca0ab6d71e06e49aca1c4492227ec6a404cd0c2fb29` |
| `GIN-IP` | `GIN-IP.apk` | `bbee1deb4cd896ffa60367bfac670f7745803f2a8d1435373121230da22951ea` |

---

## 📦 Distribution & Source Code Policy

- **Single Active Release Standard:** Each directory maintains strictly **one active production APK file** with a stable filename for seamless self-updating.
- **Proprietary Source Repositories:** Full Kotlin, Java, and Gradle build pipelines are securely maintained in private vaults ([Secret_Privat ↗](https://github.com/GinCz/Secret_Privat)).

---

<div align="center">

<h3>= Engineered by VladiMIR + AI =</h3>

<a href="https://github.com/GinCz" target="_blank" rel="noopener noreferrer"><img src="https://img.shields.io/badge/GitHub-GinCz-181717?style=flat&logo=github&logoColor=white" alt="GitHub" /></a>
&nbsp;&nbsp;<b>|||</b>&nbsp;&nbsp;
<a href="https://www.linkedin.com/in/gincz/" target="_blank" rel="noopener noreferrer"><img src="https://img.shields.io/badge/LinkedIn-Vladimir%20Bulantsev-0A66C2?style=flat&logo=linkedin&logoColor=white" alt="LinkedIn" /></a>

<br/><br/>

<sub>Android Suite &copy; 2026. Ing. Vladimir Bulantsev</sub>

<br/><br/>

`#Android` `#AndroidTV` `#GoogleTV` `#SmartTV` `#APK` `#ExoPlayer` `#IPTV` `#TVLauncher` `#NetworkScanner` `#Kotlin` `#Java` `#AdFree` `#OpenSource`

</div>


---

## 🛠️ Build Server & Toolchain (`DE-222`)
- **Build Server:** `DE-222` (`152.53.182.222`, Ubuntu 24.04 x64) — or `Oracle-49` (`92.5.111.49`).
- **Pre-installed Tools on `DE-222`:** `JDK 17` (`/usr/lib/jvm/java-17-openjdk-amd64`), Android SDK (`/opt/android-sdk`), Gradle (`./gradlew assembleRelease`), `zipalign`, `apksigner`, `mega-put`.
- **Policy:** Do **NOT** install Android Studio, JDK, or Android SDK locally on Vladimir's Windows PC. Always build APKs on `DE-222` and deliver to `de222:/storage/user/APK/`, `/MEGA/WIN-FLASH/ANDROID/GIN_APK/`, and `/MEGA/DOCS/desktop/`.
