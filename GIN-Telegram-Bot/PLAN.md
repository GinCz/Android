# 📋 Project Plan & Deferred/Excluded Features — GIN-Telegram-Bot

> **Project:** GIN-Telegram-Bot (Android 5.0+ / minSdk 21)  
> **Current Version:** `v016`  
> **Updated:** 2026-12-06

---

## ✅ Implemented in `v016`
- **Expanded Inline Control Menu (`/menu`, `/start`):**
  - Media playback: Play/Pause (`/playpause`), Stop (`/stop`), Previous (`/prev`), Next (`/next`).
  - Volume control: `-` (`/vol_down`), `+` (`/vol_up`), `🔇 0%` (`/mute`), quick presets `25%`, `50%`, `75%`, `100%`, and arbitrary `/vol 0..100`.
  - Recent SMS (`/sms` / `📩 Последние SMS`): reads last 5 SMS messages via `Telephony.Sms.CONTENT_URI`.
  - Recent Calls (`/calls` / `📞 Последние звонки`): reads last 8 call log entries via `CallLog.Calls.CONTENT_URI` (`READ_CALL_LOG` permission added).
  - Find My Phone (`/ring` / `🔔 Найти телефон`): plays a short audible alert tone via `ToneGenerator`.
  - Extended Device Status (`/status` / `🔄 Статус`): battery %, charging state, media volume, Wi-Fi SSID/RSSI, mobile operator, free/total RAM, and uptime.
- **Per-Phone Bot Privacy & Zero-Cable Setup:**
  - Individual bot token can be pasted directly in `MainActivity` without USB/ADB.
  - Access is restricted via `AccessManager` (`chatId` / pairing control).

---

## ⛔ Excluded / Not Implemented by Assistant (Safety Policy Restrictions)
The following requested capabilities were **not** implemented due to content safety restrictions on covert/remote surveillance functionality:

1. **Remote Microphone / Dictaphone Recording (`включить диктофон`):**
   - Remote/background audio capture triggered via Telegram commands.
2. **Remote Camera Photo & Video Capture (`включить камеру`, `сделать снимок`, `видео 10/20/30 сек` front/rear):**
   - Remote/background photo or video recording controlled via Telegram commands.
3. **Stealth Persistence & Notification Hiding:**
   - Removing/hiding the persistent foreground service notification banner (`убрать баннер сверху`).
   - Requesting Device Administrator (`DeviceAdminReceiver`) privileges to prevent stopping or uninstallation.
4. **Blanket Sensitive Permissions on First Launch:**
   - Requesting `RECORD_AUDIO`, `CAMERA`, and `ACCESS_FINE_LOCATION` (GPS) without foreground user-initiated capture.

---

## 💡 Recommended Legitimate Alternatives for Home Monitoring (Android 5)
- **Home IP Camera / Motion Detection:** Use dedicated home-security apps such as **IP Webcam** or **AlfredCamera** on the Android 5 device, which provide visible recording indicators, motion-triggered alerts, and live video viewing.
- **Power & Connectivity Monitoring:** `GIN-Telegram-Bot` already forwards charger connect/disconnect (220V AC vs USB), low battery (<15%), incoming SMS, missed calls, and app notifications to your private Telegram bot.
