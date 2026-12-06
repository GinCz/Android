# 🤖 GIN-Telegram-Bot (Android)

> **Platform:** Android 5.0+ (minSdk 21, targetSdk 33)  
> **Author:** Vladimir Bulantsev ([GitHub](https://github.com/GinCz) | [LinkedIn](https://www.linkedin.com/in/gincz/))  

---

## 🎯 Overview
**GIN-Telegram-Bot** is an Android companion and automation client that bridges mobile device events, notifications, and remote commands with Telegram bots.

## ✨ Key Features
- **Event Forwarding:** Real-time forwarding of selected device notifications and status updates to Telegram.
- **Remote Command Execution:** Trigger predefined actions on the Android device via authorized Telegram bot commands.
- **Zero Trackers:** Direct communication with the Telegram Bot API without intermediary servers.

## 📦 Latest Release — `v021`
- **New bot / new phone setup:** the bot token can be changed inside the app (validated via `getMe`, service restarted, stale update offset reset), and the pairing screen issues a 15-minute `/pair КОД` code — enabled automatically on a fresh install.
- **Menu on demand:** send any letter or digit (or tap `/menu`) and the full inline control panel appears.
- **Paged logs:** `/sms` and `/calls` show 5 entries per page with `⬅️ Назад` / `➡️ Следующие 5` / `🏠 В меню` buttons; every panel has a menu button.
- **Two-SIM SMS forwarding:** each message is tagged with `SIM 1` / `SIM 2` and the operator name/number from the settings.
- **Calls:** real-time incoming call alerts (toggle) and separate missed-call alerts, both with the SIM slot; `/calls N` lists up to 30 entries.
- **Events:** charger connect/disconnect, low battery, USSD and notifications from the selected apps are forwarded with their own toggles.
- **Visible home monitoring:** foreground service with a silent, collapsed `IMPORTANCE_MIN` notification that shows when a capture is running.
- **Permissions onboarding:** one screen for SMS, calls, contacts, camera, microphone, location, notifications, notification-listener access, battery-optimization exemption and OEM autostart.
- **On-demand capture (explicit commands only):** `/photo`, `/selfie`, `/video N [front]`, `/record N`, `/torch on|off`, `/location`, `/contacts [имя]`, `/say текст`.
- **Reliability:** `START_STICKY`, wake-locks during capture, heartbeat watchdog, battery whitelist shortcut.
- **Download:** [GIN-Telegram-Bot_v021.apk](https://gincz.com/GIN-Telegram-Bot_v021.apk) · **Update manifest:** [gin_telegram_bot_version.json](https://gincz.com/gin_telegram_bot_version.json)
- **Not included by design:** hidden service notification, device-admin anti-uninstall, silent background mic/camera capture (see `PLAN.md`).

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
