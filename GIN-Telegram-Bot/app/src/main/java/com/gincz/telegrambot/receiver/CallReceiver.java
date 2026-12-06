package com.gincz.telegrambot.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.Log;
import com.gincz.telegrambot.data.ConfigManager;
import com.gincz.telegrambot.transport.TelegramClient;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Intercepts incoming telephone call states to detect and report missed calls.
 */
public class CallReceiver extends BroadcastReceiver {
    private static final String TAG = "GIN-CallReceiver";

    private static String lastIncomingNumber = null;
    private static boolean isIncomingRinging = false;
    private static boolean callAnswered = false;
    private static int detectedSlot = 0;
    private static long ringStartTime = 0;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) {
            return;
        }

        ConfigManager config = ConfigManager.getInstance(context);
        if (!config.isServiceActive()) {
            return;
        }

        String stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        if (stateStr == null) return;

        Bundle extras = intent.getExtras();

        if (TelephonyManager.EXTRA_STATE_RINGING.equals(stateStr)) {
            isIncomingRinging = true;
            callAnswered = false;
            ringStartTime = System.currentTimeMillis();

            String incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
            if (incomingNumber != null && !incomingNumber.trim().isEmpty()) {
                lastIncomingNumber = incomingNumber.trim();
            }

            if (extras != null) {
                detectedSlot = detectSimSlot(context, extras);
            }
            Log.d(TAG, "Incoming call ringing from: " + lastIncomingNumber + " on SIM slot: " + detectedSlot);

            if (config.isIncomingCallsAlertsEnabled()) {
                String caller = (lastIncomingNumber != null && !lastIncomingNumber.isEmpty())
                        ? lastIncomingNumber : "Номер скрыт / Неизвестно";
                String timeStr = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());

                StringBuilder html = new StringBuilder();
                html.append("📲 <b>[").append(TelegramClient.escapeHtml(config.getDeviceName()))
                        .append(" • Входящий вызов]</b>\n");
                html.append("<b>Слот:</b> [").append(TelegramClient.escapeHtml(buildSimLabel(config, detectedSlot))).append("]\n");
                html.append("<b>От кого:</b> <code>").append(TelegramClient.escapeHtml(caller)).append("</code>\n");
                html.append("<b>Время:</b> ").append(timeStr);

                TelegramClient.sendAsync(context, html.toString(), true, null);
            }

        } else if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(stateStr)) {
            if (isIncomingRinging) {
                callAnswered = true; // Call was answered, not a missed call
                Log.d(TAG, "Incoming call answered");
            }

        } else if (TelephonyManager.EXTRA_STATE_IDLE.equals(stateStr)) {
            if (isIncomingRinging && !callAnswered && config.isMissedCallsAlertsEnabled()) {
                // MISSED CALL DETECTED!
                long duration = (System.currentTimeMillis() - ringStartTime) / 1000;
                Log.i(TAG, "Missed call detected from: " + lastIncomingNumber + ", ring duration: " + duration + "s");

                String caller = (lastIncomingNumber != null && !lastIncomingNumber.isEmpty()) ? lastIncomingNumber : "Номер скрыт / Неизвестно";
                String timeStr = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());

                StringBuilder html = new StringBuilder();
                html.append("📞 <b>[").append(TelegramClient.escapeHtml(config.getDeviceName())).append(" • Пропущенный вызов]</b>\n");
                html.append("<b>Слот:</b> [").append(TelegramClient.escapeHtml(buildSimLabel(config, detectedSlot))).append("]\n");
                html.append("<b>От кого:</b> <code>").append(TelegramClient.escapeHtml(caller)).append("</code>\n");
                html.append("<b>Время:</b> ").append(timeStr);

                TelegramClient.sendAsync(context, html.toString(), true, null);
            }

            // Reset state
            isIncomingRinging = false;
            callAnswered = false;
            lastIncomingNumber = null;
        }
    }

    private String buildSimLabel(ConfigManager config, int slot) {
        String simTag = (slot == 1) ? "SIM 2" : "SIM 1";
        String simName = (slot == 1) ? config.getSim2Name() : config.getSim1Name();
        String simNumber = (slot == 1) ? config.getSim2Number() : config.getSim1Number();

        StringBuilder simLabel = new StringBuilder(simTag);
        if (simName != null && !simName.trim().isEmpty()) {
            simLabel.append(" • ").append(simName.trim());
        }
        if (simNumber != null && !simNumber.trim().isEmpty()) {
            simLabel.append(" | ").append(simNumber.trim());
        }
        return simLabel.toString();
    }

    private int detectSimSlot(Context context, Bundle bundle) {
        String[] slotKeys = {"slot", "simId", "sim_id", "sim_slot", "phone", "slot_id", "slot_idx", "subscription"};
        for (String key : slotKeys) {
            if (bundle.containsKey(key)) {
                try {
                    int slot = bundle.getInt(key, -1);
                    if (slot >= 0) return slot;
                } catch (Exception ignored) {}
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            try {
                int subId = bundle.getInt("subscription", -1);
                if (subId >= 0) {
                    SubscriptionManager sm = SubscriptionManager.from(context);
                    SubscriptionInfo info = sm.getActiveSubscriptionInfo(subId);
                    if (info != null) return info.getSimSlotIndex();
                }
            } catch (Exception ignored) {}
        }
        return 0;
    }
}
