package com.gincz.telegrambot.util;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Native On-Demand Update Checker for GIN-Telegram-Bot.
 * Checks version JSON endpoints and opens the official HTTPS release link
 * in the system browser so the OS PackageInstaller handles installation
 * without requiring REQUEST_INSTALL_PACKAGES.
 */
public class UpdateManager {

    private static final String TAG = "GIN-UpdateManager";

    private static final String[] MANIFEST_URLS = new String[]{
            "https://gincz.com/gin_telegram_bot_version.json",
            "https://eco-seo.cz/apk/telegram_bot/version.json"
    };

    public static class UpdateInfo {
        public final int versionCode;
        public final String versionName;
        public final String apkUrl;
        public final String changelog;

        public UpdateInfo(int versionCode, String versionName, String apkUrl, String changelog) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.apkUrl = apkUrl;
            this.changelog = changelog;
        }
    }

    public static void checkForUpdates(final Activity activity, final boolean silent) {
        if (!silent) {
            Toast.makeText(activity, "Проверка обновлений GIN-Telegram-Bot...", Toast.LENGTH_SHORT).show();
        }

        final Handler mainHandler = new Handler(Looper.getMainLooper());

        new Thread(new Runnable() {
            @Override
            public void run() {
                final UpdateInfo updateInfo = fetchManifest();

                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (activity == null || activity.isFinishing()) {
                            return;
                        }

                        if (updateInfo == null) {
                            if (!silent) {
                                Toast.makeText(activity, "Не удалось проверить обновления: проверьте сеть", Toast.LENGTH_LONG).show();
                            }
                            return;
                        }

                        long currentCode = getCurrentVersionCode(activity);
                        String currentName = getCurrentVersionName(activity);

                        if (updateInfo.versionCode > currentCode) {
                            showUpdateDialog(activity, updateInfo);
                        } else {
                            if (!silent) {
                                Toast.makeText(activity, "У вас установлена последняя версия (" + currentName + ")", Toast.LENGTH_SHORT).show();
                            }
                        }
                    }
                });
            }
        }).start();
    }

    private static UpdateInfo fetchManifest() {
        long timestamp = System.currentTimeMillis();

        for (String baseEndpoint : MANIFEST_URLS) {
            HttpURLConnection conn = null;
            try {
                String sep = baseEndpoint.contains("?") ? "&" : "?";
                URL url = new URL(baseEndpoint + sep + "t=" + timestamp);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setUseCaches(false);
                conn.setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate");
                conn.setRequestProperty("Pragma", "no-cache");
                conn.setInstanceFollowRedirects(true);

                int code = conn.getResponseCode();
                if (code >= 200 && code < 300) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line);
                    }
                    reader.close();

                    JSONObject json = new JSONObject(sb.toString());
                    int vCode = json.optInt("versionCode", 0);
                    String vName = json.optString("versionName", "v" + vCode);
                    String apkUrl = json.optString("apkUrl", "");
                    String changelog = json.optString("changelog", "");

                    if (vCode > 0 && !apkUrl.isEmpty()) {
                        return new UpdateInfo(vCode, vName, apkUrl, changelog);
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Endpoint " + baseEndpoint + " failed: " + e.getMessage());
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        return null;
    }

    private static void showUpdateDialog(final Activity activity, final UpdateInfo updateInfo) {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Доступно обновление " + updateInfo.versionName);

        String message = (updateInfo.changelog != null && !updateInfo.changelog.trim().isEmpty())
                ? updateInfo.changelog + "\n\nОткрыть загрузку обновления в браузере?"
                : "Найдена новая версия " + updateInfo.versionName + ". Открыть загрузку в браузере?";

        builder.setMessage(message);
        builder.setPositiveButton("Скачать", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                openDownloadInBrowser(activity, updateInfo.apkUrl);
            }
        });
        builder.setNegativeButton("Позже", null);
        builder.setCancelable(true);
        builder.show();
    }

    private static void openDownloadInBrowser(Activity activity, String apkUrl) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to open browser", e);
            Toast.makeText(activity, "Не удалось открыть ссылку обновления", Toast.LENGTH_LONG).show();
        }
    }

    public static long getCurrentVersionCode(Context context) {
        try {
            PackageInfo pInfo = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return pInfo.getLongVersionCode();
            } else {
                return pInfo.versionCode;
            }
        } catch (Exception e) {
            return 1;
        }
    }

    public static String getCurrentVersionName(Context context) {
        try {
            PackageInfo pInfo = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return pInfo.versionName != null ? pInfo.versionName : "v001";
        } catch (Exception e) {
            return "v001";
        }
    }
}
