package com.gincz.telegrambot.transport;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.util.Log;
import com.gincz.telegrambot.data.ConfigManager;
import com.gincz.telegrambot.data.OfflineQueue;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TelegramClient {
    private static final String TAG = "GIN-TelegramClient";
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(4);

    static {
        // Enforce IPv4 priority to eliminate 5-10s dual-stack IPv6 connection timeouts on Android
        try {
            System.setProperty("java.net.preferIPv4Stack", "true");
            System.setProperty("java.net.preferIPv6Addresses", "false");
            System.setProperty("http.keepAlive", "true");
            System.setProperty("http.maxConnections", "8");
        } catch (Exception ignored) {}
    }

    public interface SendCallback {
        void onResult(boolean success, String error);
    }

    public interface BotInfoCallback {
        /**
         * @param username bot username without "@", or null when the token is invalid
         * @param error    human readable error, or null on success
         */
        void onResult(String username, String error);
    }

    /**
     * Validates the configured bot token via getMe and returns the bot username.
     * Runs on a background thread; the callback is invoked on the same thread.
     */
    public static void getMeAsync(final Context context, final BotInfoCallback callback) {
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                ConfigManager config = ConfigManager.getInstance(context);
                String botToken = config.getBotToken();
                if (botToken.isEmpty()) {
                    if (callback != null) callback.onResult(null, "токен не задан");
                    return;
                }
                HttpURLConnection conn = null;
                try {
                    URL url = new URL("https://api.telegram.org/bot" + botToken + "/getMe");
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(5000);
                    conn.setReadTimeout(5000);

                    int code = conn.getResponseCode();
                    BufferedReader br = new BufferedReader(new InputStreamReader(
                            code == 200 ? conn.getInputStream() : conn.getErrorStream(),
                            StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line);
                    }
                    br.close();

                    if (code == 200) {
                        JSONObject json = new JSONObject(sb.toString());
                        JSONObject result = json.optJSONObject("result");
                        String username = result != null ? result.optString("username", "") : "";
                        if (!username.isEmpty() && callback != null) {
                            callback.onResult(username, null);
                        } else if (callback != null) {
                            callback.onResult(null, "ответ Telegram без username");
                        }
                    } else {
                        String description = "HTTP " + code;
                        try {
                            description = new JSONObject(sb.toString()).optString("description", description);
                        } catch (Exception ignored) {}
                        if (callback != null) callback.onResult(null, description);
                    }
                } catch (Exception e) {
                    if (callback != null) callback.onResult(null, String.valueOf(e.getMessage()));
                } finally {
                    if (conn != null) {
                        try { conn.disconnect(); } catch (Exception ignored) {}
                    }
                }
            }
        });
    }

    public static boolean isNetworkAvailable(Context context) {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm != null) {
            NetworkInfo activeNetwork = cm.getActiveNetworkInfo();
            return activeNetwork != null && activeNetwork.isConnected();
        }
        return false;
    }

    public static void sendAsync(final Context context, final String htmlMessage, final boolean canEnqueue, final SendCallback callback) {
        android.os.PowerManager pm = (android.os.PowerManager) context.getSystemService(Context.POWER_SERVICE);
        final android.os.PowerManager.WakeLock wakeLock = (pm != null) ?
                pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "GIN-TelegramBot:SendAsyncWakeLock") : null;
        if (wakeLock != null) {
            try {
                wakeLock.acquire(10000);
            } catch (Exception ignored) {}
        }

        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    boolean success = sendSync(context, htmlMessage, canEnqueue);
                    if (callback != null) {
                        callback.onResult(success, success ? null : "Network error or offline");
                    }
                } finally {
                    if (wakeLock != null && wakeLock.isHeld()) {
                        try {
                            wakeLock.release();
                        } catch (Exception ignored) {}
                    }
                }
            }
        });
    }

    public static boolean sendSync(Context context, String htmlMessage, boolean canEnqueue) {
        ConfigManager config = ConfigManager.getInstance(context);
        return sendMessageToChat(context, config.getChatId(), htmlMessage, null, canEnqueue);
    }

    public static boolean sendMessageToChat(Context context, String targetChatId, String htmlMessage, String replyMarkupJson, boolean canEnqueue) {
        ConfigManager config = ConfigManager.getInstance(context);
        String botToken = config.getBotToken();

        if (botToken.isEmpty() || targetChatId == null || targetChatId.isEmpty()) {
            Log.w(TAG, "Cannot send: Telegram Bot Token or target Chat ID is empty");
            if (canEnqueue) {
                OfflineQueue.getInstance(context).enqueue(htmlMessage);
            }
            return false;
        }

        if (!isNetworkAvailable(context)) {
            Log.w(TAG, "No network connection. Enqueueing message");
            if (canEnqueue) {
                OfflineQueue.getInstance(context).enqueue(htmlMessage);
            }
            return false;
        }

        HttpURLConnection conn = null;
        try {
            URL url = new URL("https://api.telegram.org/bot" + botToken + "/sendMessage");
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(3500);
            conn.setReadTimeout(5000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8");
            conn.setRequestProperty("Connection", "Keep-Alive");

            StringBuilder postData = new StringBuilder();
            postData.append("chat_id=").append(URLEncoder.encode(targetChatId, "UTF-8"))
                    .append("&parse_mode=HTML")
                    .append("&disable_web_page_preview=true")
                    .append("&text=").append(URLEncoder.encode(htmlMessage, "UTF-8"));

            if (replyMarkupJson != null && !replyMarkupJson.isEmpty()) {
                postData.append("&reply_markup=").append(URLEncoder.encode(replyMarkupJson, "UTF-8"));
            }

            byte[] postDataBytes = postData.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(postDataBytes.length);

            OutputStream os = conn.getOutputStream();
            os.write(postDataBytes);
            os.flush();
            os.close();

            int responseCode = conn.getResponseCode();
            if (responseCode == 200) {
                Log.i(TAG, "Telegram message sent successfully to " + targetChatId);
                // Consume response body to retain TCP/TLS connection in HTTP Keep-Alive pool
                try {
                    java.io.InputStream is = conn.getInputStream();
                    if (is != null) {
                        byte[] buf = new byte[512];
                        while (is.read(buf) > 0) {}
                        is.close();
                    }
                } catch (Exception ignored) {}
                flushQueueAsync(context);
                return true;
            } else {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getErrorStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                br.close();
                Log.e(TAG, "Telegram API error (" + responseCode + "): " + sb.toString());
                if (canEnqueue) {
                    OfflineQueue.getInstance(context).enqueue(htmlMessage);
                }
                try { conn.disconnect(); } catch (Exception ignored) {}
                conn = null;
                return false;
            }
        } catch (Exception e) {
            Log.e(TAG, "Network exception sending to Telegram: " + e.getMessage());
            if (conn != null) {
                try { conn.disconnect(); } catch (Exception ignored) {}
                conn = null;
            }
            if (canEnqueue) {
                OfflineQueue.getInstance(context).enqueue(htmlMessage);
            }
            return false;
        } finally {
            // Keep connection alive in pool on success
        }
    }

    public static void answerCallbackQuery(final Context context, final String callbackQueryId, final String text) {
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                ConfigManager config = ConfigManager.getInstance(context);
                String botToken = config.getBotToken();
                if (botToken.isEmpty() || callbackQueryId == null) return;

                HttpURLConnection conn = null;
                try {
                    URL url = new URL("https://api.telegram.org/bot" + botToken + "/answerCallbackQuery");
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(5000);
                    conn.setReadTimeout(5000);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8");

                    StringBuilder postData = new StringBuilder();
                    postData.append("callback_query_id=").append(URLEncoder.encode(callbackQueryId, "UTF-8"));
                    if (text != null && !text.isEmpty()) {
                        postData.append("&text=").append(URLEncoder.encode(text, "UTF-8"));
                    }

                    byte[] postDataBytes = postData.toString().getBytes(StandardCharsets.UTF_8);
                    conn.setFixedLengthStreamingMode(postDataBytes.length);

                    OutputStream os = conn.getOutputStream();
                    os.write(postDataBytes);
                    os.flush();
                    os.close();
                    conn.getResponseCode();
                } catch (Exception ignored) {
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
        });
    }

    public static void editMessageText(final Context context, final String chatId, final int messageId, final String newText, final String replyMarkupJson) {
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                ConfigManager config = ConfigManager.getInstance(context);
                String botToken = config.getBotToken();
                if (botToken.isEmpty() || chatId == null) return;

                HttpURLConnection conn = null;
                try {
                    URL url = new URL("https://api.telegram.org/bot" + botToken + "/editMessageText");
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(6000);
                    conn.setReadTimeout(6000);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8");

                    StringBuilder postData = new StringBuilder();
                    postData.append("chat_id=").append(URLEncoder.encode(chatId, "UTF-8"))
                            .append("&message_id=").append(messageId)
                            .append("&parse_mode=HTML")
                            .append("&disable_web_page_preview=true")
                            .append("&text=").append(URLEncoder.encode(newText, "UTF-8"));

                    if (replyMarkupJson != null && !replyMarkupJson.isEmpty()) {
                        postData.append("&reply_markup=").append(URLEncoder.encode(replyMarkupJson, "UTF-8"));
                    }

                    byte[] postDataBytes = postData.toString().getBytes(StandardCharsets.UTF_8);
                    conn.setFixedLengthStreamingMode(postDataBytes.length);

                    OutputStream os = conn.getOutputStream();
                    os.write(postDataBytes);
                    os.flush();
                    os.close();
                    conn.getResponseCode();
                } catch (Exception ignored) {
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
        });
    }

    public static String getUpdates(String botToken, long offset, int timeoutSeconds) {
        if (botToken == null || botToken.isEmpty()) return null;
        HttpURLConnection conn = null;
        try {
            String spec = "https://api.telegram.org/bot" + botToken + "/getUpdates?offset=" + offset +
                    "&timeout=" + timeoutSeconds + "&limit=10";
            URL url = new URL(spec);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout((timeoutSeconds + 5) * 1000);
            conn.setReadTimeout((timeoutSeconds + 5) * 1000);

            int code = conn.getResponseCode();
            if (code == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                br.close();
                return sb.toString();
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return null;
    }

    public static void flushQueueAsync(final Context context) {
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                flushQueueSync(context);
            }
        });
    }

    public static void flushQueueSync(Context context) {
        if (!isNetworkAvailable(context)) return;
        OfflineQueue queue = OfflineQueue.getInstance(context);
        int pending = queue.getCount();
        if (pending == 0) return;

        Log.i(TAG, "Flushing " + pending + " pending messages from offline queue...");
        List<OfflineQueue.QueueItem> items = queue.peekAll(20);
        for (OfflineQueue.QueueItem item : items) {
            boolean sent = sendSync(context, item.message, false);
            if (sent) {
                queue.delete(item.id);
            } else {
                Log.w(TAG, "Failed to send queued item " + item.id + ", pausing flush");
                break;
            }
            try {
                Thread.sleep(300); // Prevent hitting Telegram rate limits
            } catch (InterruptedException ignored) {}
        }
    }

    public static void sendPhotoAsync(final Context context, final String chatId, final File file,
                                      final String caption, final SendCallback callback) {
        uploadAsync(context, "sendPhoto", "photo", chatId, file, caption, callback);
    }

    public static void sendDocumentAsync(final Context context, final String chatId, final File file,
                                         final String caption, final SendCallback callback) {
        uploadAsync(context, "sendDocument", "document", chatId, file, caption, callback);
    }

    private static void uploadAsync(final Context context, final String method, final String field,
                                    final String chatId, final File file, final String caption,
                                    final SendCallback callback) {
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                String error = uploadSync(context, method, field, chatId, file, caption);
                if (callback != null) {
                    callback.onResult(error == null, error);
                }
            }
        });
    }

    /**
     * Multipart upload for photos, videos and audio clips.
     * Returns null on success, otherwise a human-readable error string.
     */
    public static String uploadSync(Context context, String method, String field, String chatId,
                                    File file, String caption) {
        ConfigManager config = ConfigManager.getInstance(context);
        String botToken = config.getBotToken();
        if (botToken.isEmpty() || chatId == null || chatId.isEmpty()) {
            return "Не задан токен бота или chat_id";
        }
        if (file == null || !file.exists() || file.length() == 0) {
            return "Файл не создан";
        }
        if (!isNetworkAvailable(context)) {
            return "Нет соединения с интернетом";
        }

        String boundary = "GINBoundary" + System.currentTimeMillis();
        HttpURLConnection conn = null;
        try {
            URL url = new URL("https://api.telegram.org/bot" + botToken + "/" + method);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(90000);
            conn.setDoOutput(true);
            conn.setChunkedStreamingMode(65536);
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            conn.setRequestProperty("Connection", "Keep-Alive");

            OutputStream os = conn.getOutputStream();
            writeFormField(os, boundary, "chat_id", chatId);
            if (caption != null && !caption.isEmpty()) {
                writeFormField(os, boundary, "caption", caption);
                writeFormField(os, boundary, "parse_mode", "HTML");
            }

            os.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            os.write(("Content-Disposition: form-data; name=\"" + field + "\"; filename=\""
                    + file.getName() + "\"\r\n").getBytes(StandardCharsets.UTF_8));
            os.write(("Content-Type: " + mimeType(file.getName()) + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));

            FileInputStream fis = new FileInputStream(file);
            byte[] buffer = new byte[65536];
            int read;
            while ((read = fis.read(buffer)) != -1) {
                os.write(buffer, 0, read);
            }
            fis.close();

            os.write("\r\n".getBytes(StandardCharsets.UTF_8));
            os.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            os.flush();
            os.close();

            int code = conn.getResponseCode();
            if (code == 200) {
                try {
                    java.io.InputStream is = conn.getInputStream();
                    byte[] buf = new byte[512];
                    while (is.read(buf) > 0) {}
                    is.close();
                } catch (Exception ignored) {}
                Log.i(TAG, method + " uploaded: " + file.getName() + " (" + file.length() + " bytes)");
                return null;
            }

            StringBuilder sb = new StringBuilder();
            if (conn.getErrorStream() != null) {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getErrorStream()));
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();
            }
            Log.e(TAG, method + " failed (" + code + "): " + sb);
            return "Telegram API " + code + ": " + sb.toString();
        } catch (Exception e) {
            Log.e(TAG, method + " exception: " + e.getMessage());
            return "Ошибка отправки: " + e.getMessage();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void writeFormField(OutputStream os, String boundary, String name, String value)
            throws java.io.IOException {
        os.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        os.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        os.write(value.getBytes(StandardCharsets.UTF_8));
        os.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private static String mimeType(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".m4a")) return "audio/mp4";
        if (lower.endsWith(".3gp")) return "video/3gpp";
        if (lower.endsWith(".amr")) return "audio/amr";
        return "application/octet-stream";
    }

    public static String escapeHtml(String input) {
        if (input == null) return "";
        return input.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;");
    }
}
