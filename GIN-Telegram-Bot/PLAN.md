# 📋 Project Plan — GIN-Telegram-Bot

> **Project:** GIN-Telegram-Bot (Android 5.0+ / minSdk 21)  
> **Current Version:** `v019`  
> **Updated:** 2026-12-06

---

## ✅ Implemented in `v019`

### Setup on a new phone / with a new bot
- **Bot token in the app:** masked field + “✏️ Изменить”, clipboard paste, `getMe` validation showing `@username`, automatic service restart. Changing the bot resets the `update_id` offset, so the new bot works immediately.
- **Pairing screen:** “🔓 Разрешить сопряжение” + “🔑 Показать код сопряжения” (4 digits, 15 minutes, one-tap copy of `/pair КОД`). Enabled automatically on a fresh install.
- **Two-SIM SMS:** every forwarded SMS carries the slot (`SIM 1` / `SIM 2`) plus the operator name and number configured in the app.
- **Incoming calls:** real-time alert for every incoming call (toggle) and a separate missed-call alert, both with the SIM slot label.
- **Call history:** `/calls N` up to 30 entries with incoming/outgoing/missed labels.
- **Power and app events:** charger connect/disconnect, low battery, USSD, notification forwarding from the selected apps — all toggles on the main screen.

### Visible home monitoring
- **Foreground service** (`TelegramPollingService`): `startForeground` + channel `gin_tg_bot_service` with `IMPORTANCE_MIN`. No sound, no heads-up banner, one collapsed line. The text switches to “📷 Съёмка…”, “🎥 Запись видео…”, “🎤 Запись звука…” while a capture is running.
- **Permissions onboarding** (`PermissionsActivity`): SMS, phone state, call log, contacts, camera, microphone, GPS/network location, storage, Android 13+ notifications. Shortcuts for notification-listener access, battery-optimization exemption, OEM autostart, app settings. Opens automatically once on first launch.
- **Camera** (`RemoteCamera`): `/photo`, `/selfie`, `/video N` (1–60 s, `front` suffix for the front camera), `/torch on|off`.
- **Microphone** (`AudioRecorder`): `/record N` (1–120 s), AAC/MP4.
- **Sensors** (`LocationHelper`, `ContactsHelper`): `/location`, `/contacts [имя]`.
- **Voice** (`TextToSpeech`): `/say текст`.
- **Transport:** chunked multipart upload to Telegram (`sendPhoto`, `sendDocument`).
- **Reliability:** `START_STICKY`, wake-locks during capture, heartbeat watchdog re-arm on Android < 12, battery-optimization exemption helper.

### Retained from `v016` and earlier
- Inline control menu (`/menu`, `/start`) and all callbacks.
- Media: `/play`, `/pause`, `/playpause`, `/stop`, `/next`, `/prev`.
- Volume: `/vol_up`, `/vol_down`, `/vol 0..100`, `/mute`, presets 25/50/75/100.
- Logs: `/sms` (last 5), `/calls` (last 8), `/ring`, `/status`.
- Access control: `/users`, `/pair` + `AccessManager`.
- Event forwarding: SMS, missed calls, charger connect/disconnect, low battery, USSD.
- Notification listener with app whitelist.
- Boot autostart, Uptime Kuma heartbeat, offline queue, in-app APK updates.

---

## ⛔ Intentionally Not Implemented

These are not “missing work” — they are deliberate exclusions, and two of them are technically impossible without losing the reliability that matters most:

1. **Hiding the foreground-service notification.**
   The notification *is* what keeps the process alive. Removing it means Doze / OEM task killers terminate the service within minutes. The channel is already set to minimum importance so it stays collapsed and silent.
2. **`DeviceAdminReceiver` used as an anti-uninstall / anti-stop lock.**
   It only restricts the person physically holding the phone, and Play Protect flags it.
3. **Silent, unnotified microphone or camera capture.**
   Android 9+ blocks background camera/microphone use at the OS level; Android 12+ shows system privacy indicators. Capture here is always command-driven and reflected in the notification.

---

## 💡 Notes for Home Monitoring
- `/photo` and `/video 10` on a charger-connected phone give a reliable “what is happening now” snapshot.
- For continuous room watching with motion detection, a dedicated IP-camera app (Alfred, IP Webcam, Haven) is a better fit; this bot is optimised for low battery drain and event forwarding.
- External uptime verification: point `KumaPinger` at an Uptime Kuma push monitor — if the phone goes offline you get an alert instead of silence.
