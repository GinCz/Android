package com.gincz.telegrambot.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.util.Log;
import com.gincz.telegrambot.data.ConfigManager;
import com.gincz.telegrambot.transport.TelegramClient;

/**
 * System event receiver for battery charging state changes and low battery alerts.
 */
public class BatteryReceiver extends BroadcastReceiver {
    private static final String TAG = "GIN-BatteryReceiver";
    private static long lastChargingAlertTime = 0;
    private static long lastBatteryLowAlertTime = 0;
    private static final long DEBOUNCE_MS = 6000; // 6 seconds debounce to prevent cable contact spam

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (action == null) return;

        ConfigManager config = ConfigManager.getInstance(context);
        if (!config.isServiceActive()) return;

        long now = System.currentTimeMillis();
        String deviceName = config.getDeviceName();

        if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
            if (!config.isChargingAlertsEnabled()) return;
            if (now - lastChargingAlertTime < DEBOUNCE_MS) return;
            lastChargingAlertTime = now;

            int pct = getBatteryPct(context);
            String plugType = getPlugType(context);

            String html = "🔌 <b>[" + TelegramClient.escapeHtml(deviceName) + " • Зарядка подключена]</b>\n" +
                    "<b>Источник:</b> " + TelegramClient.escapeHtml(plugType) + "\n" +
                    "<b>Уровень заряда:</b> " + pct + "%";
            TelegramClient.sendAsync(context, html, true, null);
            Log.i(TAG, "Power connected alert sent");

        } else if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) {
            if (!config.isChargingAlertsEnabled()) return;
            if (now - lastChargingAlertTime < DEBOUNCE_MS) return;
            lastChargingAlertTime = now;

            int pct = getBatteryPct(context);

            String html = "🔋 <b>[" + TelegramClient.escapeHtml(deviceName) + " • Зарядка отключена]</b>\n" +
                    "<b>Устройство работает от батареи</b>\n" +
                    "<b>Уровень заряда:</b> " + pct + "%";
            TelegramClient.sendAsync(context, html, true, null);
            Log.i(TAG, "Power disconnected alert sent");

        } else if (Intent.ACTION_BATTERY_LOW.equals(action)) {
            if (!config.isBatteryLowAlertsEnabled()) return;
            if (now - lastBatteryLowAlertTime < 60000) return; // 1 min debounce
            lastBatteryLowAlertTime = now;

            int pct = getBatteryPct(context);

            String html = "⚠️ <b>[" + TelegramClient.escapeHtml(deviceName) + " • Низкий заряд батареи!]</b>\n" +
                    "Уровень заряда упал до <b>" + pct + "%</b>.\n" +
                    "Пожалуйста, подключите зарядное устройство для бесперебойной работы шлюза.";
            TelegramClient.sendAsync(context, html, true, null);
            Log.i(TAG, "Battery low alert sent");
        }
    }

    private int getBatteryPct(Context context) {
        try {
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent batteryStatus = context.registerReceiver(null, filter);
            if (batteryStatus != null) {
                int level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0) {
                    return (int) ((level / (float) scale) * 100);
                }
            }
        } catch (Exception ignored) {}
        return 0;
    }

    private String getPlugType(Context context) {
        try {
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent batteryStatus = context.registerReceiver(null, filter);
            if (batteryStatus != null) {
                int plugged = batteryStatus.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
                if (plugged == BatteryManager.BATTERY_PLUGGED_AC) {
                    return "Сетевой адаптер (AC 220V)";
                } else if (plugged == BatteryManager.BATTERY_PLUGGED_USB) {
                    return "USB-порт / Компьютер";
                } else if (plugged == 4) { // WIRELESS
                    return "Беспроводная зарядка";
                }
            }
        } catch (Exception ignored) {}
        return "Внешнее питание";
    }
}
