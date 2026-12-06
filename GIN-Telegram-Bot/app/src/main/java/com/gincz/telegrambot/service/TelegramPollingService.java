package com.gincz.telegrambot.service;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.media.AudioManager;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.CallLog;
import android.provider.Telephony;
import android.speech.tts.TextToSpeech;
import android.telephony.TelephonyManager;
import android.util.Log;
import com.gincz.telegrambot.MainActivity;
import com.gincz.telegrambot.R;
import com.gincz.telegrambot.controller.AudioRecorder;
import com.gincz.telegrambot.controller.MediaControlManager;
import com.gincz.telegrambot.controller.RemoteCamera;
import com.gincz.telegrambot.data.AccessManager;
import com.gincz.telegrambot.data.ConfigManager;
import com.gincz.telegrambot.transport.TelegramClient;
import com.gincz.telegrambot.util.ContactsHelper;
import com.gincz.telegrambot.util.LocationHelper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Background duplex polling service for receiving Telegram commands and inline callbacks.
 * Enables remote control of media playback (YouTube, players), volume, and device status.
 */
public class TelegramPollingService extends Service {
    private static final String TAG = "GIN-PollingService";
    private static final String CHANNEL_ID = "gin_tg_bot_service";
    private static final int NOTIFICATION_ID = 4210;
    private static volatile boolean isRunning = false;
    private Thread pollingThread;
    private String serviceStatus = "Служба активна • ожидание команд";
    private TextToSpeech tts;

    public static void start(Context context) {
        try {
            Intent intent = new Intent(context, TelegramPollingService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to start service: " + e.getMessage());
            try {
                context.startService(new Intent(context, TelegramPollingService.class));
            } catch (Exception ignored) {}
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
        ensureForeground();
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
        RemoteCamera.releaseAll();
        if (tts != null) {
            try { tts.stop(); tts.shutdown(); } catch (Exception ignored) {}
            tts = null;
        }
        try { stopForeground(true); } catch (Exception ignored) {}
        Log.i(TAG, "TelegramPollingService destroyed");
    }

    private void ensureForeground() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    NotificationChannel channel = new NotificationChannel(
                            CHANNEL_ID, "Служба GIN (фоновый режим)", NotificationManager.IMPORTANCE_MIN);
                    channel.setDescription("Постоянное уведомление фоновой службы Telegram-бота");
                    channel.setShowBadge(false);
                    channel.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
                    channel.enableLights(false);
                    channel.enableVibration(false);
                    channel.setSound(null, null);
                    nm.createNotificationChannel(channel);
                }
            }
            startForeground(NOTIFICATION_ID, buildServiceNotification(serviceStatus));
        } catch (Exception e) {
            Log.e(TAG, "startForeground failed: " + e.getMessage());
        }
    }

    private Notification buildServiceNotification(String text) {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int pFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, openIntent, pFlags);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        builder.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("GIN-Telegram-Bot")
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setContentIntent(pendingIntent);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setPriority(Notification.PRIORITY_MIN);
        }
        return builder.build();
    }

    private void setServiceStatus(String text) {
        serviceStatus = text;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIFICATION_ID, buildServiceNotification(text));
        } catch (Exception ignored) {}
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
            } else if (text.equalsIgnoreCase("/stop")) {
                media.stop();
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "⏹️ Воспроизведение остановлено", null, false);
            } else if (text.equalsIgnoreCase("/sms")) {
                sendSmsPage(chatId, 0, 5);
            } else if (text.toLowerCase(Locale.ROOT).startsWith("/sms ")) {
                sendSmsPage(chatId, 0, parseSeconds(text, 5, 30));
            } else if (text.equalsIgnoreCase("/calls")
                    || text.toLowerCase(Locale.ROOT).startsWith("/calls ")) {
                int step = text.length() > "/calls".length() ? parseSeconds(text, 5, 30) : 5;
                sendCallsPage(chatId, 0, step);
            } else if (text.equalsIgnoreCase("/ring")) {
                media.playFindPhoneBeep();
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "🔔 Звуковой сигнал поиска отправлен на устройство", null, false);
            } else if (text.equalsIgnoreCase("/mute")) {
                media.setVolumePercent(0);
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), "🔇 Звук выключен (Mute)", null, false);
            } else if (text.equalsIgnoreCase("/photo") || text.equalsIgnoreCase("/снимок")) {
                capturePhoto(chatId, false);
            } else if (text.equalsIgnoreCase("/selfie") || text.equalsIgnoreCase("/селфи")) {
                capturePhoto(chatId, true);
            } else if (text.toLowerCase(Locale.ROOT).startsWith("/video")) {
                boolean front = text.toLowerCase(Locale.ROOT).contains("front");
                captureVideo(chatId, front, parseSeconds(text, 10, 60));
            } else if (text.toLowerCase(Locale.ROOT).startsWith("/record") || text.equalsIgnoreCase("/запись")) {
                recordAudio(chatId, parseSeconds(text, 10, 120));
            } else if (text.equalsIgnoreCase("/location") || text.equalsIgnoreCase("/где")) {
                sendLocation(chatId);
            } else if (text.equalsIgnoreCase("/contacts") || text.toLowerCase(Locale.ROOT).startsWith("/contacts ")) {
                String query = text.length() > 9 ? text.substring(9).trim() : "";
                sendContacts(chatId, query);
            } else if (text.toLowerCase(Locale.ROOT).startsWith("/torch")) {
                String arg = text.length() > 6 ? text.substring(6).trim() : "";
                boolean wantOn = !arg.equalsIgnoreCase("off");
                if (arg.isEmpty()) wantOn = !RemoteCamera.isTorchEnabled();
                boolean ok = RemoteCamera.setTorch(wantOn);
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId),
                        ok ? (wantOn ? "🔦 Фонарь включён" : "🔦 Фонарь выключен")
                           : "⚠️ Не удалось переключить фонарь (нет камеры или она занята)",
                        null, false);
            } else if (text.toLowerCase(Locale.ROOT).startsWith("/say ")) {
                String phrase = text.substring(5).trim();
                speak(phrase);
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId),
                        "🔊 Фраза воспроизводится на устройстве", null, false);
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
                        "/stop — Стоп\n" +
                        "/next — Следующий трек\n" +
                        "/prev — Предыдущий трек\n" +
                        "/vol_up — Громче\n" +
                        "/vol_down — Тише\n" +
                        "/vol 50 — Установить громкость в %\n" +
                        "/mute — Выключить звук\n\n" +
                        "📱 <b>Устройство и журнал:</b>\n" +
                        "/sms — Последние 5 SMS (листание кнопками ⬅️ / ➡️)\n" +
                        "/calls — Последние 5 звонков (листание кнопками, <code>/calls 20</code> — до 30)\n" +
                        "/ring — Подать звуковой сигнал (поиск телефона)\n" +
                        "/status — Текущий статус устройства\n" +
                        "/menu — Панель интерактивных кнопок\n" +
                        "/users — Список пользователей (админ)\n\n" +
                        "📷 <b>Камера, микрофон, датчики (видимая сессия):</b>\n" +
                        "/photo — Снимок основной камерой\n" +
                        "/selfie — Снимок фронтальной камерой\n" +
                        "/video 10 — Видео 10 сек (до 60), добавьте <code>front</code> для фронтальной\n" +
                        "/record 10 — Запись звука 10 сек (до 120)\n" +
                        "/torch — Фонарь вкл/выкл (<code>/torch on|off</code>)\n" +
                        "/location — Геолокация устройства\n" +
                        "/contacts [имя] — Список контактов (до 25)\n" +
                        "/say текст — Озвучить фразу вслух\n\n" +
                        "💡 Любая буква или цифра без команды — снова открыть панель кнопок.";
                TelegramClient.sendMessageToChat(this, String.valueOf(chatId), help, getKeyboardJson(), false);
            } else {
                // Any plain letter or digit (and any unknown command) opens the full menu,
                // so the buttons are always one keystroke away.
                String menuText = buildMenuText();
                if (text.startsWith("/")) {
                    menuText = "❓ Неизвестная команда: <code>" + TelegramClient.escapeHtml(text)
                            + "</code>\n\n" + menuText;
                }
                sendControlMenu(chatId, menuText);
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
            // First successful pairing also becomes the notification target, so
            // SMS / call / battery forwarding works on a freshly installed phone.
            if (config.getChatId() == null || config.getChatId().isEmpty()) {
                config.setChatId(String.valueOf(chatId));
            }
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
            } else if ("cmd:stop".equals(data)) {
                media.stop();
                TelegramClient.answerCallbackQuery(this, callbackId, "⏹️ Стоп");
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
            } else if (data.startsWith("cmd:vol:")) {
                try {
                    int targetPct = Integer.parseInt(data.substring("cmd:vol:".length()));
                    int applied = media.setVolumePercent(targetPct);
                    TelegramClient.answerCallbackQuery(this, callbackId, "🔊 Громкость: " + applied + "%");
                    if (messageId > 0) {
                        TelegramClient.editMessageText(this, String.valueOf(chatId), messageId, buildStatusHtml(), getKeyboardJson());
                    }
                } catch (Exception ignored) {
                    TelegramClient.answerCallbackQuery(this, callbackId, "Ошибка громкости");
                }
            } else if ("cmd:next".equals(data)) {
                media.next();
                TelegramClient.answerCallbackQuery(this, callbackId, "⏭️ Следующий трек");
            } else if ("cmd:prev".equals(data)) {
                media.previous();
                TelegramClient.answerCallbackQuery(this, callbackId, "⏮️ Предыдущий трек");
            } else if ("cmd:sms".equals(data)) {
                TelegramClient.answerCallbackQuery(this, callbackId, "📩 Загружаю SMS...");
                sendSmsPage(chatId, 0, 5);
            } else if (data.startsWith("cmd:sms:")) {
                int[] page = parsePageData(data, "cmd:sms:");
                TelegramClient.answerCallbackQuery(this, callbackId, "📩 Страница SMS...");
                sendSmsPage(chatId, page[0], page[1]);
            } else if ("cmd:calls".equals(data)) {
                TelegramClient.answerCallbackQuery(this, callbackId, "📞 Загружаю звонки...");
                sendCallsPage(chatId, 0, 5);
            } else if (data.startsWith("cmd:calls:")) {
                int[] page = parsePageData(data, "cmd:calls:");
                TelegramClient.answerCallbackQuery(this, callbackId, "📞 Страница звонков...");
                sendCallsPage(chatId, page[0], page[1]);
            } else if ("cmd:menu".equals(data)) {
                TelegramClient.answerCallbackQuery(this, callbackId, "🎮 Меню");
                sendControlMenu(chatId, buildMenuText());
            } else if ("cmd:ring".equals(data)) {
                media.playFindPhoneBeep();
                TelegramClient.answerCallbackQuery(this, callbackId, "🔔 Звуковой сигнал запущен");
            } else if ("cmd:photo".equals(data)) {
                TelegramClient.answerCallbackQuery(this, callbackId, "📷 Снимаю...");
                capturePhoto(chatId, false);
            } else if ("cmd:selfie".equals(data)) {
                TelegramClient.answerCallbackQuery(this, callbackId, "🤳 Селфи...");
                capturePhoto(chatId, true);
            } else if ("cmd:video".equals(data)) {
                TelegramClient.answerCallbackQuery(this, callbackId, "🎥 Записываю 10 сек...");
                captureVideo(chatId, false, 10);
            } else if ("cmd:record".equals(data)) {
                TelegramClient.answerCallbackQuery(this, callbackId, "🎤 Записываю 10 сек...");
                recordAudio(chatId, 10);
            } else if ("cmd:location".equals(data)) {
                TelegramClient.answerCallbackQuery(this, callbackId, "📍 Определяю координаты...");
                sendLocation(chatId);
            } else if ("cmd:contacts".equals(data)) {
                TelegramClient.answerCallbackQuery(this, callbackId, "📇 Загружаю контакты...");
                sendContacts(chatId, "");
            } else if ("cmd:torch".equals(data)) {
                boolean ok = RemoteCamera.setTorch(!RemoteCamera.isTorchEnabled());
                TelegramClient.answerCallbackQuery(this, callbackId,
                        ok ? (RemoteCamera.isTorchEnabled() ? "🔦 Фонарь включён" : "🔦 Фонарь выключен")
                           : "⚠️ Фонарь недоступен");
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
                "[{\"text\":\"⏯ Play / Pause\",\"callback_data\":\"cmd:playpause\"},{\"text\":\"⏹ Стоп\",\"callback_data\":\"cmd:stop\"}]," +
                "[{\"text\":\"⏮ Пред.\",\"callback_data\":\"cmd:prev\"},{\"text\":\"⏭ След.\",\"callback_data\":\"cmd:next\"}]," +
                "[{\"text\":\"🔇 0%\",\"callback_data\":\"cmd:vol:0\"},{\"text\":\"🔉 -\",\"callback_data\":\"cmd:voldown\"},{\"text\":\"🔊 +\",\"callback_data\":\"cmd:volup\"},{\"text\":\"🔊 100%\",\"callback_data\":\"cmd:vol:100\"}]," +
                "[{\"text\":\"25%\",\"callback_data\":\"cmd:vol:25\"},{\"text\":\"50%\",\"callback_data\":\"cmd:vol:50\"},{\"text\":\"75%\",\"callback_data\":\"cmd:vol:75\"}]," +
                "[{\"text\":\"📷 Фото\",\"callback_data\":\"cmd:photo\"},{\"text\":\"🤳 Селфи\",\"callback_data\":\"cmd:selfie\"}]," +
                "[{\"text\":\"🎥 Видео 10с\",\"callback_data\":\"cmd:video\"},{\"text\":\"🎤 Запись 10с\",\"callback_data\":\"cmd:record\"}]," +
                "[{\"text\":\"📍 Геолокация\",\"callback_data\":\"cmd:location\"},{\"text\":\"📇 Контакты\",\"callback_data\":\"cmd:contacts\"},{\"text\":\"🔦 Фонарь\",\"callback_data\":\"cmd:torch\"}]," +
                "[{\"text\":\"📩 Последние SMS\",\"callback_data\":\"cmd:sms\"},{\"text\":\"📞 Последние звонки\",\"callback_data\":\"cmd:calls\"}]," +
                "[{\"text\":\"🔔 Найти телефон\",\"callback_data\":\"cmd:ring\"},{\"text\":\"🔄 Статус\",\"callback_data\":\"cmd:status\"}]," +
                "[{\"text\":\"🏠 Главное меню\",\"callback_data\":\"cmd:menu\"}]" +
                "]}";
    }

    // ---------------------------------------------------------------------
    // On-demand camera / microphone / sensors (explicit authorized commands)
    // ---------------------------------------------------------------------

    private int parseSeconds(String text, int defaultValue, int maxSeconds) {
        try {
            String[] parts = text.trim().split("\\s+");
            for (int i = 1; i < parts.length; i++) {
                try {
                    int value = Integer.parseInt(parts[i]);
                    return Math.max(1, Math.min(maxSeconds, value));
                } catch (NumberFormatException ignored) {}
            }
        } catch (Exception ignored) {}
        return defaultValue;
    }

    private PowerManager.WakeLock acquireWakeLock() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm == null) return null;
            PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GIN-TelegramBot:Capture");
            wl.acquire(180000);
            return wl;
        } catch (Exception e) {
            return null;
        }
    }

    private void releaseWakeLock(PowerManager.WakeLock wl) {
        if (wl != null && wl.isHeld()) {
            try { wl.release(); } catch (Exception ignored) {}
        }
    }

    private String now() {
        return new SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault()).format(new Date());
    }

    private void capturePhoto(final long chatId, final boolean front) {
        final PowerManager.WakeLock wakeLock = acquireWakeLock();
        setServiceStatus(front ? "🤳 Съёмка фронтальной камерой" : "📷 Съёмка основной камерой");
        final String deviceName = ConfigManager.getInstance(this).getDeviceName();

        RemoteCamera.capturePhoto(getApplicationContext(), front, new RemoteCamera.PhotoCallback() {
            @Override
            public void onPhoto(File file, String error) {
                setServiceStatus("Служба активна • ожидание команд");
                releaseWakeLock(wakeLock);
                if (file == null) {
                    TelegramClient.sendMessageToChat(TelegramPollingService.this, String.valueOf(chatId),
                            "⚠️ " + TelegramClient.escapeHtml(error), null, false);
                    return;
                }
                String caption = (front ? "🤳 " : "📷 ") +
                        "<b>" + TelegramClient.escapeHtml(deviceName) + " • Снимок</b>\n🕒 " + now();
                sendFile(chatId, file, caption, true);
            }
        });
    }

    private void captureVideo(final long chatId, final boolean front, final int seconds) {
        final PowerManager.WakeLock wakeLock = acquireWakeLock();
        setServiceStatus("🎥 Запись видео " + seconds + " с");
        final String deviceName = ConfigManager.getInstance(this).getDeviceName();

        TelegramClient.sendMessageToChat(this, String.valueOf(chatId),
                "🎥 Записываю видео " + seconds + " сек (" + (front ? "фронтальная" : "основная") + " камера)...",
                null, false);

        RemoteCamera.recordVideo(getApplicationContext(), front, seconds, new RemoteCamera.VideoCallback() {
            @Override
            public void onVideo(File file, String error) {
                setServiceStatus("Служба активна • ожидание команд");
                releaseWakeLock(wakeLock);
                if (file == null) {
                    TelegramClient.sendMessageToChat(TelegramPollingService.this, String.valueOf(chatId),
                            "⚠️ " + TelegramClient.escapeHtml(error), null, false);
                    return;
                }
                String caption = "🎥 <b>" + TelegramClient.escapeHtml(deviceName) + " • Видео "
                        + seconds + " сек</b>\n🕒 " + now();
                sendFile(chatId, file, caption, false);
            }
        });
    }

    private void recordAudio(final long chatId, final int seconds) {
        final PowerManager.WakeLock wakeLock = acquireWakeLock();
        setServiceStatus("🎤 Запись звука " + seconds + " с");
        final String deviceName = ConfigManager.getInstance(this).getDeviceName();

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    File file = AudioRecorder.record(getApplicationContext(), seconds);
                    setServiceStatus("Служба активна • ожидание команд");
                    releaseWakeLock(wakeLock);
                    String caption = "🎤 <b>" + TelegramClient.escapeHtml(deviceName)
                            + " • Аудиозапись " + seconds + " сек</b>\n🕒 " + now();
                    sendFile(chatId, file, caption, false);
                } catch (Exception e) {
                    setServiceStatus("Служба активна • ожидание команд");
                    releaseWakeLock(wakeLock);
                    TelegramClient.sendMessageToChat(TelegramPollingService.this, String.valueOf(chatId),
                            "⚠️ Не удалось записать звук: " + TelegramClient.escapeHtml(String.valueOf(e.getMessage())),
                            null, false);
                }
            }
        }).start();
    }

    private void sendFile(final long chatId, final File file, final String caption, final boolean asPhoto) {
        TelegramClient.SendCallback callback = new TelegramClient.SendCallback() {
            @Override
            public void onResult(boolean success, String error) {
                if (!success) {
                    TelegramClient.sendMessageToChat(TelegramPollingService.this, String.valueOf(chatId),
                            "⚠️ Не удалось отправить файл: " + TelegramClient.escapeHtml(String.valueOf(error)),
                            null, false);
                }
                try { file.delete(); } catch (Exception ignored) {}
            }
        };
        if (asPhoto) {
            TelegramClient.sendPhotoAsync(this, String.valueOf(chatId), file, caption, callback);
        } else {
            TelegramClient.sendDocumentAsync(this, String.valueOf(chatId), file, caption, callback);
        }
    }

    private void sendLocation(final long chatId) {
        final String deviceName = ConfigManager.getInstance(this).getDeviceName();
        new Thread(new Runnable() {
            @Override
            public void run() {
                LocationHelper.Result result = LocationHelper.getLocation(getApplicationContext(), 30000);
                String message;
                if (result != null && result.fix != null) {
                    message = result.fix.toHtml(deviceName);
                } else {
                    String reason = result != null && result.error != null
                            ? result.error : "Не удалось получить координаты";
                    StringBuilder sb = new StringBuilder();
                    sb.append("📍 <b>[").append(TelegramClient.escapeHtml(deviceName))
                            .append(" • Геолокация]</b>\n\n");
                    sb.append(TelegramClient.escapeHtml(reason)).append("\n\n");
                    if (result != null) {
                        sb.append("GPS: ").append(result.gpsEnabled ? "включён" : "выключен")
                                .append("\n");
                        sb.append("Сеть: ").append(result.networkEnabled ? "включена" : "выключена");
                    }
                    message = sb.toString();
                }
                TelegramClient.sendMessageToChat(TelegramPollingService.this, String.valueOf(chatId),
                        message, getKeyboardJson(), false);
            }
        }).start();
    }

    private void sendContacts(long chatId, String query) {
        String deviceName = ConfigManager.getInstance(this).getDeviceName();
        String header = "📇 <b>[" + TelegramClient.escapeHtml(deviceName) + " • Контакты"
                + (query != null && !query.isEmpty() ? " • " + TelegramClient.escapeHtml(query) : "")
                + "]</b>\n\n";
        String list = ContactsHelper.buildList(this, query, 25);
        TelegramClient.sendMessageToChat(this, String.valueOf(chatId), header + list, getKeyboardJson(), false);
    }

    private void speak(final String phrase) {
        if (phrase == null || phrase.trim().isEmpty()) return;
        try {
            if (tts != null) {
                try { tts.stop(); tts.shutdown(); } catch (Exception ignored) {}
                tts = null;
            }
            tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
                @Override
                public void onInit(int status) {
                    if (status != TextToSpeech.SUCCESS || tts == null) return;
                    try {
                        Locale ru = new Locale("ru", "RU");
                        if (tts.isLanguageAvailable(ru) >= TextToSpeech.LANG_AVAILABLE) {
                            tts.setLanguage(ru);
                        }
                    } catch (Exception ignored) {}
                    tts.speak(phrase, TextToSpeech.QUEUE_FLUSH, null);
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "TTS failed: " + e.getMessage());
        }
    }

    private String buildStatusHtml() {
        ConfigManager config = ConfigManager.getInstance(this);
        MediaControlManager media = MediaControlManager.getInstance(this);

        int batteryPct = getBatteryPercentage();
        boolean isCharging = isDeviceCharging();
        String chargingLabel = isCharging ? "Заряжается 🔌" : "Разряжается 🔋";
        String volumeStatus = media.getVolumeStatus();
        String wifi = getWifiDetails();
        String operator = getMobileOperatorName();
        String ram = getFreeRamInfo();

        return "📱 <b>[" + TelegramClient.escapeHtml(config.getDeviceName()) + " • Статус устройства]</b>\n\n" +
                "🔋 <b>Батарея:</b> " + batteryPct + "% (" + chargingLabel + ")\n" +
                "🔊 <b>Громкость медиа:</b> " + TelegramClient.escapeHtml(volumeStatus) + "\n" +
                "📶 <b>Сеть Wi-Fi:</b> " + TelegramClient.escapeHtml(wifi) + "\n" +
                "📡 <b>Оператор:</b> " + TelegramClient.escapeHtml(operator) + "\n" +
                "🧠 <b>Свободно RAM:</b> " + TelegramClient.escapeHtml(ram) + "\n" +
                "⏱ <b>Время работы:</b> " + getFormattedUptime();
    }

    private static final class Page {
        final String html;
        final boolean hasMore;

        Page(String html, boolean hasMore) {
            this.html = html;
            this.hasMore = hasMore;
        }
    }

    private String buildMenuText() {
        String deviceName = ConfigManager.getInstance(this).getDeviceName();
        return "🎮 <b>Панель управления устройством</b>\n" +
                "Устройство: <b>" + TelegramClient.escapeHtml(deviceName) + "</b>\n\n" +
                "Все функции доступны кнопками ниже. Отправьте любую букву или цифру, " +
                "чтобы открыть это меню снова.";
    }

    private int[] parsePageData(String data, String prefix) {
        int offset = 0;
        int step = 5;
        try {
            String tail = data.substring(prefix.length());
            String[] parts = tail.split(":");
            if (parts.length > 0) offset = Math.max(0, Integer.parseInt(parts[0]));
            if (parts.length > 1) step = Math.max(1, Math.min(30, Integer.parseInt(parts[1])));
        } catch (Exception ignored) {}
        return new int[]{offset, step};
    }

    private String buildPagerKeyboard(String kind, int offset, int step, boolean hasMore) {
        StringBuilder row = new StringBuilder("[");
        boolean first = true;
        if (offset > 0) {
            int prev = Math.max(0, offset - step);
            row.append("{\"text\":\"⬅️ Назад\",\"callback_data\":\"cmd:")
                    .append(kind).append(":").append(prev).append(":").append(step).append("\"}");
            first = false;
        }
        if (hasMore) {
            if (!first) row.append(",");
            row.append("{\"text\":\"➡️ Следующие ").append(step)
                    .append("\",\"callback_data\":\"cmd:").append(kind).append(":")
                    .append(offset + step).append(":").append(step).append("\"}");
            first = false;
        }
        if (!first) row.append(",");
        row.append("{\"text\":\"🎮 В меню\",\"callback_data\":\"cmd:menu\"}]");
        return "{\"inline_keyboard\":[" + row + "]}";
    }

    private void sendSmsPage(long chatId, int offset, int step) {
        if (step < 1) step = 5;
        if (step > 30) step = 30;
        if (offset < 0) offset = 0;
        Page page = buildRecentSmsHtml(step, offset);
        TelegramClient.sendMessageToChat(this, String.valueOf(chatId), page.html,
                buildPagerKeyboard("sms", offset, step, page.hasMore), false);
    }

    private void sendCallsPage(long chatId, int offset, int step) {
        if (step < 1) step = 5;
        if (step > 30) step = 30;
        if (offset < 0) offset = 0;
        Page page = buildRecentCallsHtml(step, offset);
        TelegramClient.sendMessageToChat(this, String.valueOf(chatId), page.html,
                buildPagerKeyboard("calls", offset, step, page.hasMore), false);
    }

    private Page buildRecentSmsHtml(int limit, int offset) {
        ConfigManager config = ConfigManager.getInstance(this);
        String range = offset > 0 ? " • с " + (offset + 1) : "";
        StringBuilder sb = new StringBuilder("📩 <b>[" + TelegramClient.escapeHtml(config.getDeviceName())
                + " • Последние SMS" + range + "]</b>\n\n");
        Cursor cursor = null;
        boolean hasMore = false;
        try {
            ContentResolver cr = getContentResolver();
            String[] projection = new String[]{"address", "body", "date", "type"};
            cursor = cr.query(Telephony.Sms.CONTENT_URI, projection, null, null, "date DESC");
            if (cursor == null || cursor.getCount() == 0) {
                return new Page(sb.append(offset > 0 ? "Больше сообщений нет." : "Сообщений не найдено.").toString(), false);
            }
            SimpleDateFormat sdf = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());
            int count = 0;
            int skipped = 0;
            while (cursor.moveToNext()) {
                if (skipped < offset) {
                    skipped++;
                    continue;
                }
                if (count >= limit) {
                    hasMore = true;
                    break;
                }
                String address = cursor.getString(0);
                String body = cursor.getString(1);
                long dateMs = cursor.getLong(2);
                int type = cursor.getInt(3);

                String dir = (type == Telephony.Sms.MESSAGE_TYPE_SENT) ? "📤 Исходящее" : "📥 Входящее";
                if (address == null || address.isEmpty()) address = "Неизвестный";
                if (body == null) body = "";
                if (body.length() > 160) body = body.substring(0, 157) + "...";

                sb.append(dir).append(" • <b>").append(TelegramClient.escapeHtml(address)).append("</b> (")
                  .append(sdf.format(new Date(dateMs))).append(")\n")
                  .append("<code>").append(TelegramClient.escapeHtml(body)).append("</code>\n\n");
                count++;
            }
        } catch (SecurityException se) {
            sb.append("⛔ Нет разрешения на чтение SMS (READ_SMS).");
        } catch (Exception e) {
            sb.append("⚠️ Ошибка чтения SMS: ").append(TelegramClient.escapeHtml(String.valueOf(e.getMessage())));
        } finally {
            if (cursor != null) {
                try { cursor.close(); } catch (Exception ignored) {}
            }
        }
        return new Page(sb.toString().trim(), hasMore);
    }

    private Page buildRecentCallsHtml(int limit, int offset) {
        ConfigManager config = ConfigManager.getInstance(this);
        String range = offset > 0 ? " • с " + (offset + 1) : "";
        StringBuilder sb = new StringBuilder("📞 <b>[" + TelegramClient.escapeHtml(config.getDeviceName())
                + " • Последние звонки" + range + "]</b>\n\n");
        Cursor cursor = null;
        boolean hasMore = false;
        try {
            ContentResolver cr = getContentResolver();
            String[] projection = new String[]{
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NAME,
                    CallLog.Calls.TYPE,
                    CallLog.Calls.DATE,
                    CallLog.Calls.DURATION
            };
            cursor = cr.query(CallLog.Calls.CONTENT_URI, projection, null, null,
                    CallLog.Calls.DATE + " DESC");
            if (cursor == null || cursor.getCount() == 0) {
                return new Page(sb.append(offset > 0 ? "Больше записей нет." : "Журнал звонков пуст.").toString(), false);
            }
            SimpleDateFormat sdf = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());
            int count = 0;
            int skipped = 0;
            while (cursor.moveToNext()) {
                if (skipped < offset) {
                    skipped++;
                    continue;
                }
                if (count >= limit) {
                    hasMore = true;
                    break;
                }
                String number = cursor.getString(0);
                String name = cursor.getString(1);
                int type = cursor.getInt(2);
                long dateMs = cursor.getLong(3);
                long durationSec = cursor.getLong(4);

                String icon;
                if (type == CallLog.Calls.INCOMING_TYPE) icon = "📥 Входящий";
                else if (type == CallLog.Calls.OUTGOING_TYPE) icon = "📤 Исходящий";
                else if (type == CallLog.Calls.MISSED_TYPE) icon = "❌ Пропущенный";
                else icon = "📞 Вызов";

                String caller = (name != null && !name.trim().isEmpty())
                        ? name.trim() + " (" + (number != null ? number : "?") + ")"
                        : (number != null && !number.isEmpty() ? number : "Скрытый номер");

                sb.append(icon).append(" • <b>").append(TelegramClient.escapeHtml(caller)).append("</b>\n")
                  .append("🕒 ").append(sdf.format(new Date(dateMs)))
                  .append(" | ⏱ ").append(durationSec).append(" сек.\n\n");
                count++;
            }
        } catch (SecurityException se) {
            sb.append("⛔ Нет разрешения на чтение журнала звонков (READ_CALL_LOG).");
        } catch (Exception e) {
            sb.append("⚠️ Ошибка чтения звонков: ").append(TelegramClient.escapeHtml(String.valueOf(e.getMessage())));
        } finally {
            if (cursor != null) {
                try { cursor.close(); } catch (Exception ignored) {}
            }
        }
        return new Page(sb.toString().trim(), hasMore);
    }

    private String getMobileOperatorName() {
        try {
            TelephonyManager tm = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
            if (tm != null) {
                String op = tm.getNetworkOperatorName();
                if (op != null && !op.trim().isEmpty()) return op.trim();
            }
        } catch (Exception ignored) {}
        return "Нет сети / SIM";
    }

    private String getFreeRamInfo() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                long availMb = mi.availMem / (1024 * 1024);
                long totalMb = mi.totalMem / (1024 * 1024);
                return availMb + " МБ / " + totalMb + " МБ";
            }
        } catch (Exception ignored) {}
        return "Недоступно";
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
