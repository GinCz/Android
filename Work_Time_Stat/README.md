# 📊 Work Time Stat (Android)

> **Platform:** Android 5.0+ (API 21–35)  
> **Author:** Vladimir Bulantsev ([GitHub](https://github.com/GinCz) | [LinkedIn](https://www.linkedin.com/in/gincz/))  

---

## 🎯 Overview
**Work Time Stat** is a lightweight native Android client for real-time workstation activity and productivity monitoring.  
It allows managers and team leads to track active workstations, current tasks, application usage statistics, and AFK/idle pauses securely from anywhere.

## ✨ Key Features
- **Real-Time Workstation Overview:** Live status of connected workstations (active, idle, offline).
- **Application Usage Analytics:** Breakdown of time spent across work applications.
- **AFK & Break Tracking:** Accurate detection and logging of inactive periods.
- **Multilingual Interface:** English (default), Russian, and Ukrainian.
- **Secure Authentication:** Token/credential-based access over HTTPS.

---

## 📬 Contact & Custom Solutions
For inquiries, demo access, or custom enterprise deployment, please reach out:
- **GitHub:** [https://github.com/GinCz](https://github.com/GinCz)
- **LinkedIn:** [https://www.linkedin.com/in/gincz/](https://www.linkedin.com/in/gincz/)


---

## 🛠️ Build Server & Toolchain (`DE-222`)
- **Build Server:** `DE-222` (`152.53.182.222`, Ubuntu 24.04 x64) — or `Oracle-49` (`92.5.111.49`).
- **Pre-installed Tools on `DE-222`:** `JDK 17` (`/usr/lib/jvm/java-17-openjdk-amd64`), Android SDK (`/opt/android-sdk`), Gradle (`./gradlew assembleRelease`), `zipalign`, `apksigner`, `mega-put`.
- **Policy:** Do **NOT** install Android Studio, JDK, or Android SDK locally on Vladimir's Windows PC. Always build APKs on `DE-222` and deliver to `de222:/storage/user/APK/`, `/MEGA/WIN-FLASH/ANDROID/GIN_APK/`, and `/MEGA/DOCS/desktop/`.
