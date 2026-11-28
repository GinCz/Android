package com.gincz.telegrambot.service;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;
import com.gincz.telegrambot.controller.MediaControlManager;
import com.gincz.telegrambot.data.AccessManager;
import com.gincz.telegrambot.data.ConfigManager;
import com.gincz.telegrambot.transport.TelegramClient;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.List;

/**
 * Background duplex polling service for receiving Telegram commands and inline callbacks.
 * Enables remote control of media playback (YouTube, players), volume, and device status.
 */
public class TelegramPollingService extends Service {
    private static final String TAG = "GIN-PollingService";
    private static volatile boolean isRunning = false;
    private Thread pollingThread;

    public static void start(Context context) {
        try {
            Intent intent = new Intent(context, TelegramPollingService.class);
            context.startService(intent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to start service: " + e.getMessage());
        }
    }

    public static void stop(Context context) {
        try {
            Intent intent = new Intent(context, TelegramPollingService.class);
            context.stopService(intent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to stop service: " + e.getMessage());
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Log.i(TAG, "TelegramPollingService created");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!isRunning) {
            isRunning = true;
            startPollingThread();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        if (pollingThread != null) {
            pollingThread.interrupt();
            pollingThread = null;
        }
        Log.i(TAG, "TelegramPollingService destroyed");
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startPollingThread() {
        pollingThread = new Thread(new Runnable() {
            @Override
            public void run() {
                Log.i(TAG, "Background Telegram Polling started");
                ConfigManager config = ConfigManager.getInstance(TelegramPollingService.this);

                while (isRunning) {
                    try {
                        if (!config.isServiceActive()) {
                            SystemClock.sleep(4000);
                            continue;
                        }

                        String token = config.getBotToken();
                        if (token == null || token.isEmpty()) {
                            SystemClock.sleep(4000);
                            continue;
                        }

                        if (!TelegramClient.isNetworkAvailable(TelegramPollingService.this)) {
                            SystemClock.sleep(5000);
                            continue;
                        }

                        long offset = config.getLastUpdateOffset();
                        String response = TelegramClient.getUpdates(token, offset, 20);

                        if (response != null && !response.isEmpty()) {
                            JSONObject json = new JSONObject(response);
                            if (json.optBoolean("ok", false)) {
                                JSONArray result = json.optJSONArray("result");
                                if (result != null && result.length() > 0) {
                                    for (int i = 0; i < result.length(); i++) {
                                        JSONObject update = result.getJSONObject(i);
                                        long updateId = update.optLong("update_id");
                                        if (updateId >= offset) {
                                            offset = updateId + 1;
                                            config.setLastUpdateOffset(offset);
                                        }

                                        if (update.has("message")) {
                                            handleIncomingMessage(update.getJSONObject("message"));
                                        } else if (update.has("callback_query")) {
                                            handleCallbackQuery(update.getJSONObject("callback_query"));
                                        }
                                    }
                                }
                            }
                        } else {
                            SystemClock.sleep(1000);
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error in polling loop: " + e.getMessage());
                        SystemClock.sleep(3000);
                    }
                }
                Log.i(TAG, "Background Telegram Polling stopped");
            }
        });
        pollingThread.start();
    }

    private void handleIncomingMessage(JSONObject message) {
        try {
            JSONObject from = message.optJSONObject("from");
            JSONObject chat = message.optJSONObject("chat");
            if (from == null || chat == null) return;

            long userId = from.optLong("id");
            String username = from.optString("username", "");
            String firstName = from.optString("first_name", "");
            String lastName = from.optString("last_name", "");
            String fullName = (firstName + " " + lastName).trim();
            long chatId = chat.optLong("id");
            String text = message.optString("text", "").trim();

            ConfigManager config = ConfigManager.getInstance(this);
            AccessManager access = AccessManager.getInstance(this);
            MediaControlManager media = MediaControlManager.getInstance(this);

            if (text.startsWith("/pair")) {
                handlePairCommand(userId, username, fullName, chatId, text);
                return;
            }

            if (!access.isAuthorized(userId)) {
                if (text.startsWith("/start")) {
                    if (config.isPairingAllowed()) {
                        String pairMsg = "🔒 <b>Запрос доступа к устройству</b>\n\n" +
                                "Устройство: <b>" + TelegramClient.escapeHtml(config.getDeviceName()) + "</b>\n" +
                                "Для получения доступа введите 4-значный код подтверждения с экрана телефона:\n" +
                                "<code>/pair КОД</code>";
                        TelegramClient.sendMessageToChat(this, String.valueOf(chatId), pairMsg, null, false);
                    } else {
                        String deniedMsg = "⛔ <b>Доступ запрещен</b>\n" +
                                "Устройство: <b>" + TelegramClient.escapeHtml(config.getDeviceName()) + "</b>\n" +
                                "Добавление новых пользователей отключено в настройках приложения на телефоне.";
                        TelegramClient.sendMessageToChat(this, String.valueOf(chatId), deniedMsg, null, false);
                    }
                }
                return;
            }

            // User is authorized - process commands
            if (text.startsWith("/start") || text.equalsIgnoreCase("/menu")) {
                sendControlMenu(chatId, "🎮 <b>Панель управления устройством</b>\nУстройство: <b>" +
                        TelegramClient.escapeHtml(config.getDeviceName()) + "</b>\nВыберите действие кнопками ниже:");
            } else if (text.equalsIgnoreCase("/status")) {
                sendControlMenu(chatId, buildStatusHtml());
            } else if (text.equalsIgnoreCase("/play")) {
                media.play();
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "▶️ Воспроизведение запущено", null, false);
            } else if (text.equalsIgnoreCase("/pause")) {
                media.pause();
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "⏸️ Воспроизведение приостановлено", null, false);
            } else if (text.equalsIgnoreCase("/playpause")) {
                media.togglePlayPause();
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "⏯️ Play / Pause переключен", null, false);
            } else if (text.equalsIgnoreCase("/next")) {
                media.next();
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "⏭️ Следующий трек", null, false);
            } else if (text.equalsIgnoreCase("/prev")) {
                media.previous();
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "⏮️ Предыдущий трек", null, false);
            } else if (text.equalsIgnoreCase("/vol_up") || text.equalsIgnoreCase("/volup")) {
                int pct = media.volumeUp();
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "🔊 Громкость увеличена: " + pct + "%", null, false);
            } else if (text.equalsIgnoreCase("/vol_down") || text.equalsIgnoreCase("/voldown")) {
                int pct = media.volumeDown();
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "🔉 Громкость уменьшена: " + pct + "%", null, false);
            } else if (text.toLowerCase().startsWith("/vol ")) {
                try {
                    int pct = Integer.parseInt(text.substring(5).trim());
                    int applied = media.setVolumePercent(pct);
                    TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "🔊 Громкость установлена: " + applied + "%", null, false);
                } catch (Exception e) {
                    TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "Использование: <code>/vol 0..100</code>", null, false);
                }
            } else if (text.equalsIgnoreCase("/mute")) {
                media.setVolumePercent(0);
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "🔇 Звук выключен (Mute)", null, false);
            } else if (text.equalsIgnoreCase("/users")) {
                if (access.isPrimaryAdmin(userId)) {
                    List<AccessManager.AuthorizedUser> users = access.getAuthorizedUsers();
                    StringBuilder sb = new StringBuilder("👥 <b>Авторизованные пользователи (" + users.size() + "):</b>\n\n");
                    sb.append("👑 <b>Главный владелец:</b> <code>").append(config.getChatId()).append("</code>\n");
                    for (AccessManager.AuthorizedUser u : users) {
                        sb.append("• ").append(TelegramClient.escapeHtml(u.fullName.isEmpty() ? u.username : u.fullName))
                          .append(" (@").append(TelegramClient.escapeHtml(u.username)).append(")")
                          .append(" [ID: <code>").append(u.userId).append("</code>]\n");
                    }
                    TelegramClient.sendMessageToChat(this, String.valueOf(chatId), sb.toString(), null, false);
                }
            } else if (text.equalsIgnoreCase("/help")) {
                String help = "📖 <b>Доступные команды:</b>\n\n" +
                        "🎮 <b>Мультимедиа:</b>\n" +
                        "/playpause — Воспроизведение / Пауза\n" +
                        "/next — Следующий трек\n" +
                        "/prev — Предыдущий трек\n" +
                        "/vol_up — Громче\n" +
                        "/vol_down — Тише\n" +
                        "/vol 50 — Установить громкость в %\n" +
                        "/mute — Выключить звук\n\n" +
                        "📱 <b>Система:</b>\n" +
                        "/status — Текущий статус устройства\n" +
                        "/menu — Панель интерактивных кнопок\n" +
                        "/users — Список пользователей (админ)";
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), help, null, false);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error handling incoming message: " + e.getMessage());
        }
    }

    private void handlePairCommand(long userId, String username, String fullName, long chatId, String text) {
        AccessManager access = AccessManager.getInstance(this);
        ConfigManager config = ConfigManager.getInstance(this);

        if (!config.isPairingAllowed()) {
            TelegramClient.sendMessageToChat(this, String.valueOf(chatId),
                    "⛔ Добавление новых пользователей отключено в настройках приложения на телефоне.", null, false);
            return;
        }

        String[] parts = text.split("\\s+");
        if (parts.length < 2) {
            TelegramClient.sendMessageToChat(this, String.valueOf(chatId),
                    "Использование: <code>/pair КОД_ИЗ_ПРИЛОЖЕНИЯ</code>", null, false);
            return;
        }

        String code = parts[1].trim();
        boolean authorized = access.authorizeNewUser(userId, username, fullName, code);
        if (authorized) {
            String successMsg = "✅ <b>Успешно авторизован!</b>\n\n" +
                    "Устройство: <b>" + TelegramClient.escapeHtml(config.getDeviceName()) + "</b>\n" +
                    "Вам открыт доступ к удаленному управлению плеером, громкостью и статусом.";
            sendControlMenu(chatId, successMsg);

            // Notify primary admin
            String adminChat = config.getChatId();
            if (adminChat != null && !adminChat.isEmpty()) {
                String adminAlert = "🔔 <b>[Новый пользователь авторизован]</b>\n" +
                        "Пользователь: <b>" + TelegramClient.escapeHtml(fullName) + "</b> (@" + TelegramClient.escapeHtml(username) + ")\n" +
                        "Telegram ID: <code>" + userId + "</code>\n" +
                        "Устройство: <b>" + TelegramClient.escapeHtml(config.getDeviceName()) + "</b>";
                TelegramClient.sendMessageToChat(this, adminChat, adminAlert, null, false);
            }
        } else {
            TelegramClient.sendMessageToChat(this, String.valueOf(chatId),
                    "❌ <b>Неверный код сопряжения</b>\nКод не подошел или истек срок его действия (15 минут). Проверьте код на телефоне.", null, false);
        }
    }

    private void handleCallbackQuery(JSONObject callback) {
        try {
            String callbackId = callback.optString("id");
            JSONObject from = callback.optJSONObject("from");
            if (from == null) return;
            long userId = from.optLong("id");
            String data = callback.optString("data", "");

            JSONObject msg = callback.optJSONObject("message");
            long chatId = msg != null && msg.optJSONObject("chat") != null ? msg.optJSONObject("chat").optLong("id") : userId;
            int messageId = msg != null ? msg.optInt("message_id") : 0;

            AccessManager access = AccessManager.getInstance(this);
            MediaControlManager media = MediaControlManager.getInstance(this);

            if (!access.isAuthorized(userId)) {
                TelegramClient.answerCallbackQuery(this, callbackId, "⛔ Доступ запрещен");
                return;
            }

            if ("cmd:playpause".equals(data)) {
                media.togglePlayPause();
                TelegramClient.answerCallbackQuery(this, callbackId, "⏯️ Play / Pause переключен");
            } else if ("cmd:volup".equals(data)) {
                int pct = media.volumeUp();
                TelegramClient.answerCallbackQuery(this, callbackId, "🔊 Громкость: " + pct + "%");
                if (messageId > 0) {
                    TelegramClient.editMessageText(this, String.valueOf(chatId), messageId, buildStatusHtml(), getKeyboardJson());
                }
            } else if ("cmd:voldown".equals(data)) {
                int pct = media.volumeDown();
                TelegramClient.answerCallbackQuery(this, callbackId, "🔉 Громкость: " + pct + "%");
                if (messageId > 0) {
                    TelegramClient.editMessageText(this, String.valueOf(chatId), messageId, buildStatusHtml(), getKeyboardJson());
                }
            } else if ("cmd:next".equals(data)) {
                media.next();
                TelegramClient.answerCallbackQuery(this, callbackId, "⏭️ Следующий трек");
            } else if ("cmd:prev".equals(data)) {
                media.previous();
                TelegramClient.answerCallbackQuery(this, callbackId, "⏮️ Предыдущий трек");
            } else if ("cmd:status".equals(data)) {
                TelegramClient.answerCallbackQuery(this, callbackId, "Статус обновлен");
                if (messageId > 0) {
                    TelegramClient.editMessageText(this, String.valueOf(chatId), messageId, buildStatusHtml(), getKeyboardJson());
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error handling callback query: " + e.getMessage());
        }
    }

    private void sendControlMenu(long chatId, String text) {
        TelegramClient.sendMessageToChat(this, String.valueOf(chatId), text, getKeyboardJson(), false);
    }

    private String getKeyboardJson() {
        return "{\"inline_keyboard\":[" +
                "[{\"text\":\"⏯ Play / Pause\",\"callback_data\":\"cmd:playpause\"}]," +
                "[{\"text\":\"🔉 Тише\",\"callback_data\":\"cmd:voldown\"},{\"text\":\"🔊 Громче\",\"callback_data\":\"cmd:volup\"}]," +
                "[{\"text\":\"⏮ Предыдущий\",\"callback_data\":\"cmd:prev\"},{\"text\":\"⏭ Следующий\",\"callback_data\":\"cmd:next\"}]," +
                "[{\"text\":\"🔄 Обновить статус\",\"callback_data\":\"cmd:status\"}]" +
                "]}";
    }

    private String buildStatusHtml() {
        ConfigManager config = ConfigManager.getInstance(this);
        MediaControlManager media = MediaControlManager.getInstance(this);

        int batteryPct = getBatteryPercentage();
        boolean isCharging = isDeviceCharging();
        String chargingLabel = isCharging ? "Заряжается 🔌" : "Разряжается 🔋";
        String volumeStatus = media.getVolumeStatus();
        String wifi = getWifiDetails();

        return "📱 <b>[" + TelegramClient.escapeHtml(config.getDeviceName()) + " • Статус устройства]</b>\n\n" +
                "🔋 <b>Батарея:</b> " + batteryPct + "% (" + chargingLabel + ")\n" +
                "🔊 <b>Громкость медиа:</b> " + TelegramClient.escapeHtml(volumeStatus) + "\n" +
                "📶 <b>Сеть Wi-Fi:</b> " + TelegramClient.escapeHtml(wifi) + "\n" +
                "⏱ <b>Время работы:</b> " + getFormattedUptime();
    }

    private int getBatteryPercentage() {
        try {
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent batteryStatus = registerReceiver(null, filter);
            if (batteryStatus != null) {
                int level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0) {
                    return (int) ((level / (float) scale) * 100);
                }
            }
        } catch (Exception ignored) {}
        return 100;
    }

    private boolean isDeviceCharging() {
        try {
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent batteryStatus = registerReceiver(null, filter);
            if (batteryStatus != null) {
                int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private String getWifiDetails() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null && wm.isWifiEnabled()) {
                WifiInfo info = wm.getConnectionInfo();
                if (info != null) {
                    String ssid = info.getSSID();
                    if (ssid != null && ssid.startsWith("\"") && ssid.endsWith("\"")) {
                        ssid = ssid.substring(1, ssid.length() - 1);
                    }
                    int rssi = info.getRssi();
                    return ssid + " (" + rssi + " dBm)";
                }
            }
        } catch (Exception ignored) {}
        return "Подключено";
    }

    private String getFormattedUptime() {
        long uptimeMs = SystemClock.elapsedRealtime();
        long seconds = uptimeMs / 1000;
        long minutes = seconds / 60;
        long hours = minutes / 60;
        long days = hours / 24;

        if (days > 0) {
            return days + " д. " + (hours % 24) + " ч.";
        } else if (hours > 0) {
            return hours + " ч. " + (minutes % 60) + " мин.";
        } else {
            return minutes + " мин.";
        }
    }
}
