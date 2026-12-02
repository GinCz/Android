# 🤖 GIN-Telegram-Bot (Android)

> **Platform:** Android 7.0+  
> **Author:** Vladimir Bulantsev ([GitHub](https://github.com/GinCz) | [LinkedIn](https://www.linkedin.com/in/gincz/))  

---

## 🎯 Overview
**GIN-Telegram-Bot** is an Android companion and automation client that bridges mobile device events, notifications, and remote commands with Telegram bots.

## ✨ Key Features
- **Event Forwarding:** Real-time forwarding of selected device notifications and status updates to Telegram.
- **Remote Command Execution:** Trigger predefined actions on the Android device via authorized Telegram bot commands.
- **Zero Trackers:** Direct communication with the Telegram Bot API without intermediary servers.

---

## 📬 Contact
For inquiries or custom integration, please reach out:
- **GitHub:** [https://github.com/GinCz](https://github.com/GinCz)
- **LinkedIn:** [https://www.linkedin.com/in/gincz/](https://www.linkedin.com/in/gincz/)


---

## 🛠️ Build Server & Toolchain (`DE-222`)
- **Build Server:** `DE-222` (`152.53.182.222`, Ubuntu 24.04 x64) — or `Oracle-49` (`92.5.111.49`).
- **Pre-installed Tools on `DE-222`:** `JDK 17` (`/usr/lib/jvm/java-17-openjdk-amd64`), Android SDK (`/opt/android-sdk`), Gradle (`./gradlew assembleRelease`), `zipalign`, `apksigner`, `mega-put`.
- **Policy:** Do **NOT** install Android Studio, JDK, or Android SDK locally on Vladimir's Windows PC. Always build APKs on `DE-222` and deliver to `de222:/storage/user/APK/`, `/MEGA/WIN-FLASH/ANDROID/GIN_APK/`, and `/MEGA/DOCS/desktop/`.
