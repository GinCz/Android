# 📺 GIN-TV: High-Performance IPTV & Live Streaming Client for Android & Smart TV

<div align="center">

![Platform](https://img.shields.io/badge/Platform-Android%207.0+%20%7C%20Smart%20TV-3DDC84?logo=android&logoColor=white)
![Engine](https://img.shields.io/badge/Stream-Low%20Latency%20HLS%20%2F%20M3U8-blue)
![Release](https://img.shields.io/badge/Release-v077-brightgreen)
![License](https://img.shields.io/badge/License-Freeware%20%7C%20Free%20to%20Use-blue)

**Ultra-fast live TV player engineered for Android TV boxes, Smart TVs, and Android mobile devices. Instant channel switching (< 0.3s), built-in EPG guide, and zero buffering overhead.**

[⬇️ Download v077](#-quick-download--latest-release-v077) • [Key Features](#-key-features) • [Changelog](CHANGELOG.md)

</div>

---

## 🚀 Quick Download & Latest Release (v077)

<div align="center">

### 📺 [⬇️ Click Here to Download GIN-TV.apk (v077)](https://github.com/GinCz/Windows_scripts/raw/main/Android/GIN-TV/GIN-TV.apk)
*Single standalone APK (9.1 MB) • Android 7.0+ & Smart TV*

</div>

> [!NOTE]
> **Strict Single-Release Policy:** We exclusively distribute **only the latest, thoroughly tested production build**. Outdated legacy versions are retired to ensure reliable streaming and channel availability.

---

## 🌟 Key Features

* **⚡ Sub-Second Channel Switching:** Near-instantaneous channel tuning with pre-buffered HLS chunks.
* **📺 Smart TV Remote Optimization:** Full D-Pad control, numerical channel jump, and categorical sidebar overlay.
* **📅 Built-In EPG Guide:** Automatic synchronization of electronic TV schedule for upcoming programs.
* **🚫 Zero Ads & Zero Tracking:** Pure streaming utility with clean interface.

---

## 👤 Author & Maintainer

* **Author:** **Vladimir Bulantsev** ([GinCz ↗](https://github.com/GinCz))
* **Email:** `gin@volny.cz` | `gin.vladimir@gmail.com`
* **Repository:** [https://github.com/GinCz/Windows_scripts ↗](https://github.com/GinCz/Windows_scripts)

---

## 📄 License & Distribution

This application is provided completely **free of charge (Freeware)** for personal use.


---

## 🛠️ Build Server & Toolchain (`DE-222`)
- **Build Server:** `DE-222` (`152.53.182.222`, Ubuntu 24.04 x64) — or `Oracle-49` (`92.5.111.49`).
- **Pre-installed Tools on `DE-222`:** `JDK 17` (`/usr/lib/jvm/java-17-openjdk-amd64`), Android SDK (`/opt/android-sdk`), Gradle (`./gradlew assembleRelease`), `zipalign`, `apksigner`, `mega-put`.
- **Policy:** Do **NOT** install Android Studio, JDK, or Android SDK locally on Vladimir's Windows PC. Always build APKs on `DE-222` and deliver to `de222:/storage/user/APK/`, `/MEGA/WIN-FLASH/ANDROID/GIN_APK/`, and `/MEGA/DOCS/desktop/`.
