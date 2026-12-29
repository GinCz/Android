# 🌐 GIN-IP: Fast Network, Speedtest & Public IP Diagnostics for Android (`v020`)

<div align="center">

![Platform](https://img.shields.io/badge/Platform-Android%207.0+-3DDC84?logo=android&logoColor=white)
![Release](https://img.shields.io/badge/Release-v020-brightgreen)
![License](https://img.shields.io/badge/License-Freeware%20%7C%20Free%20to%20Use-blue)

**Ultra-lightweight Android network diagnostic utility. Instantly inspects external IP, ISP details, ASN, geographic routing, and DNS latency with 1-tap copy.**

[⬇️ Download v020](https://github.com/GinCz/Android/releases/download/gin-ip-v020/GIN-IP_v020.apk) • [Key Features](#-key-features) • [Changelog](CHANGELOG.md)

</div>

---

## 🚀 Quick Download & Latest Release (v020)

<div align="center">

### 🌐 [⬇️ Download GIN-IP_v020.apk](https://github.com/GinCz/Android/releases/download/gin-ip-v020/GIN-IP_v020.apk)
*Standalone signed release APK • Android 5.0+ (API 21–35) • Published automatically via GitHub Actions*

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
* **Repository:** [https://github.com/GinCz/Android](https://github.com/GinCz/Android)

---

## 📄 License & Distribution

This application is provided completely **free of charge (Freeware)** for personal use. Zero ads, zero tracking.


---

## 🛠️ Build Server & Toolchain (`DE-222`)
- **Build Server:** `DE-222` (`152.53.182.222`, Ubuntu 24.04 x64) — or `Oracle-49` (`92.5.111.49`).
- **Pre-installed Tools on `DE-222`:** `JDK 17` (`/usr/lib/jvm/java-17-openjdk-amd64`), Android SDK (`/opt/android-sdk`), Gradle (`./gradlew assembleRelease`), `zipalign`, `apksigner`, `mega-put`.
- **Policy:** Do **NOT** install Android Studio, JDK, or Android SDK locally on Vladimir's Windows PC. Always build APKs on `DE-222` and deliver to `de222:/storage/user/APK/`, `/MEGA/WIN-FLASH/ANDROID/GIN_APK/`, and `/MEGA/DOCS/desktop/`.
