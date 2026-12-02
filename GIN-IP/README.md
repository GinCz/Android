# 🌐 GIN-IP: Fast Network & Public IP Diagnostics Utility for Android

<div align="center">

![Platform](https://img.shields.io/badge/Platform-Android%207.0+-3DDC84?logo=android&logoColor=white)
![Release](https://img.shields.io/badge/Release-v013-brightgreen)
![License](https://img.shields.io/badge/License-Freeware%20%7C%20Free%20to%20Use-blue)

**Ultra-lightweight Android network diagnostic utility. Instantly inspects external IP, ISP details, ASN, geographic routing, and DNS latency with 1-tap copy.**

[⬇️ Download v013](#-quick-download--latest-release-v013) • [Key Features](#-key-features) • [Changelog](CHANGELOG.md)

</div>

---

## 🚀 Quick Download & Latest Release (v013)

<div align="center">

### 🌐 [⬇️ Click Here to Download GIN-IP.apk (v013)](https://github.com/GinCz/Windows_scripts/raw/main/Android/GIN-IP/GIN-IP.apk)
*Single standalone APK (5.8 MB) • Android 7.0+*

</div>

> [!NOTE]
> **Strict Single-Release Policy:** We exclusively distribute **only the latest, thoroughly tested production build**. Outdated legacy versions are retired.

---

## 🌟 Key Features

* **⚡ Instant IP Audit:** Reveals public IPv4/IPv6, ISP provider name, country, city, and ASN.
* **📶 Local Wi-Fi & Gateway Diagnostics:** Displays internal IP, subnet mask, gateway IP, and link speed.
* **⏱️ Latency Benchmarks:** Multi-threaded ping tests to global DNS resolvers (1.1.1.1, 8.8.8.8, 9.9.9.9).
* **📋 1-Tap Copy:** Copy IP or full diagnostic report directly to clipboard.

---

## 👤 Author & Maintainer

* **Author:** **Vladimir Bulantsev** ([GinCz ↗](https://github.com/GinCz))
* **Email:** `gin@volny.cz` | `gin.vladimir@gmail.com`
* **Repository:** [https://github.com/GinCz/Windows_scripts ↗](https://github.com/GinCz/Windows_scripts)

---

## 📄 License & Distribution

This application is provided completely **free of charge (Freeware)** for personal use. Zero ads, zero tracking.


---

## 🛠️ Build Server & Toolchain (`DE-222`)
- **Build Server:** `DE-222` (`152.53.182.222`, Ubuntu 24.04 x64) — or `Oracle-49` (`92.5.111.49`).
- **Pre-installed Tools on `DE-222`:** `JDK 17` (`/usr/lib/jvm/java-17-openjdk-amd64`), Android SDK (`/opt/android-sdk`), Gradle (`./gradlew assembleRelease`), `zipalign`, `apksigner`, `mega-put`.
- **Policy:** Do **NOT** install Android Studio, JDK, or Android SDK locally on Vladimir's Windows PC. Always build APKs on `DE-222` and deliver to `de222:/storage/user/APK/`, `/MEGA/WIN-FLASH/ANDROID/GIN_APK/`, and `/MEGA/DOCS/desktop/`.
