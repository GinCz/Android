package com.gincz.telegrambot.data;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class ConfigManager {
    private static final String PREF_NAME = "gin_tg_bot_prefs";
    private static ConfigManager instance;
    private final SharedPreferences prefs;

    private static final String KEY_BOT_TOKEN = "key_bot_token";
    private static final String KEY_CHAT_ID = "key_chat_id";
    private static final String KEY_DEVICE_NAME = "key_device_name";
    private static final String KEY_KUMA_URL = "key_kuma_url";
    private static final String KEY_KUMA_INTERVAL = "key_kuma_interval";
    private static final String KEY_WHITELIST = "key_whitelisted_apps";
    private static final String KEY_SIM1_NAME = "key_sim1_name";
    private static final String KEY_SIM1_NUMBER = "key_sim1_number";
    private static final String KEY_SIM2_NAME = "key_sim2_name";
    private static final String KEY_SIM2_NUMBER = "key_sim2_number";
    private static final String KEY_SERVICE_ACTIVE = "key_service_active";
    private static final String KEY_PAIRING_ALLOWED = "key_pairing_allowed";
    private static final String KEY_PAIRING_CODE = "key_pairing_code";
    private static final String KEY_PAIRING_EXPIRY = "key_pairing_expiry";
    private static final String KEY_AUTH_USERS = "key_auth_users_json";
    private static final String KEY_CHARGING_ALERTS = "key_charging_alerts";
    private static final String KEY_BATTERY_LOW_ALERTS = "key_battery_low_alerts";
    private static final String KEY_MISSED_CALLS_ALERTS = "key_missed_calls_alerts";
    private static final String KEY_INCOMING_CALLS_ALERTS = "key_incoming_calls_alerts";
    private static final String KEY_USSD_ALERTS = "key_ussd_alerts";
    private static final String KEY_LAST_UPDATE_OFFSET = "key_last_update_offset";
    private static final String KEY_PERMISSION_PROMPT_SHOWN = "key_permission_prompt_shown";

    private ConfigManager(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized ConfigManager getInstance(Context context) {
        if (instance == null) {
            instance = new ConfigManager(context);
        }
        return instance;
    }

    public String getBotToken() {
        return prefs.getString(KEY_BOT_TOKEN, "");
    }

    public void setBotToken(String token) {
        String normalized = token != null ? token.trim() : "";
        String previous = getBotToken();
        SharedPreferences.Editor editor = prefs.edit().putString(KEY_BOT_TOKEN, normalized);
        if (!normalized.equals(previous)) {
            // A different bot means different update_id sequence: reset the polling
            // offset, otherwise every update of the new bot would be filtered out.
            editor.putLong(KEY_LAST_UPDATE_OFFSET, 0L);
        }
        editor.apply();
    }

    public String getChatId() {
        return prefs.getString(KEY_CHAT_ID, "");
    }

    public void setChatId(String chatId) {
        prefs.edit().putString(KEY_CHAT_ID, chatId != null ? chatId.trim() : "").apply();
    }

    public String getDeviceName() {
        return prefs.getString(KEY_DEVICE_NAME, "DOOGEE X3");
    }

    public void setDeviceName(String name) {
        prefs.edit().putString(KEY_DEVICE_NAME, name != null ? name.trim() : "DOOGEE X3").apply();
    }

    public String getKumaUrl() {
        return prefs.getString(KEY_KUMA_URL, "");
    }

    public void setKumaUrl(String url) {
        prefs.edit().putString(KEY_KUMA_URL, url != null ? url.trim() : "").apply();
    }

    public int getKumaIntervalMinutes() {
        return prefs.getInt(KEY_KUMA_INTERVAL, 15);
    }

    public void setKumaIntervalMinutes(int minutes) {
        prefs.edit().putInt(KEY_KUMA_INTERVAL, Math.max(5, minutes)).apply();
    }

    public String getSim1Name() {
        return prefs.getString(KEY_SIM1_NAME, "МТС");
    }

    public void setSim1Name(String name) {
        prefs.edit().putString(KEY_SIM1_NAME, name != null ? name.trim() : "МТС").apply();
    }

    public String getSim1Number() {
        return prefs.getString(KEY_SIM1_NUMBER, "");
    }

    public void setSim1Number(String number) {
        prefs.edit().putString(KEY_SIM1_NUMBER, number != null ? number.trim() : "").apply();
    }

    public String getSim2Name() {
        return prefs.getString(KEY_SIM2_NAME, "МегаФон");
    }

    public void setSim2Name(String name) {
        prefs.edit().putString(KEY_SIM2_NAME, name != null ? name.trim() : "МегаФон").apply();
    }

    public String getSim2Number() {
        return prefs.getString(KEY_SIM2_NUMBER, "");
    }

    public void setSim2Number(String number) {
        prefs.edit().putString(KEY_SIM2_NUMBER, number != null ? number.trim() : "").apply();
    }

    public boolean isServiceActive() {
        return prefs.getBoolean(KEY_SERVICE_ACTIVE, true);
    }

    public void setServiceActive(boolean active) {
        prefs.edit().putBoolean(KEY_SERVICE_ACTIVE, active).apply();
    }

    public Set<String> getWhitelistedPackages() {
        Set<String> set = prefs.getStringSet(KEY_WHITELIST, null);
        if (set == null) {
            Set<String> defaults = new HashSet<>();
            // Popular Russian banks by default
            defaults.add("ru.tinkoff.activities");
            defaults.add("com.idamob.tinkoff.android");
            defaults.add("ru.sberbankmobile");
            defaults.add("ru.vtb24.mobilebanking");
            defaults.add("ru.alfabank.mobile.android");
            defaults.add("ru.raiffeisennews");
            defaults.add("ru.gazprombank.android.mobilebank.app");
            defaults.add("ru.sberbank.sberid");
            defaults.add("ru.gosuslugi.eskiapp");
            return defaults;
        }
        return new HashSet<>(set);
    }

    public void setWhitelistedPackages(Set<String> packages) {
        prefs.edit().putStringSet(KEY_WHITELIST, new HashSet<>(packages)).apply();
    }

    public boolean isPackageWhitelisted(String packageName) {
        if (packageName == null) return false;
        return getWhitelistedPackages().contains(packageName);
    }

    public boolean isPairingAllowed() {
        return prefs.getBoolean(KEY_PAIRING_ALLOWED, false);
    }

    public void setPairingAllowed(boolean allowed) {
        prefs.edit().putBoolean(KEY_PAIRING_ALLOWED, allowed).apply();
    }

    public String getPairingCode() {
        return prefs.getString(KEY_PAIRING_CODE, "");
    }

    public long getPairingExpiry() {
        return prefs.getLong(KEY_PAIRING_EXPIRY, 0L);
    }

    public void setPairingCode(String code, long expiryMillis) {
        prefs.edit()
             .putString(KEY_PAIRING_CODE, code != null ? code.trim() : "")
             .putLong(KEY_PAIRING_EXPIRY, expiryMillis)
             .apply();
    }

    public String getAuthorizedUsersJson() {
        return prefs.getString(KEY_AUTH_USERS, "[]");
    }

    public void setAuthorizedUsersJson(String json) {
        prefs.edit().putString(KEY_AUTH_USERS, json != null ? json : "[]").apply();
    }

    public boolean isChargingAlertsEnabled() {
        return prefs.getBoolean(KEY_CHARGING_ALERTS, true);
    }

    public void setChargingAlertsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_CHARGING_ALERTS, enabled).apply();
    }

    public boolean isBatteryLowAlertsEnabled() {
        return prefs.getBoolean(KEY_BATTERY_LOW_ALERTS, true);
    }

    public void setBatteryLowAlertsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_BATTERY_LOW_ALERTS, enabled).apply();
    }

    public boolean isMissedCallsAlertsEnabled() {
        return prefs.getBoolean(KEY_MISSED_CALLS_ALERTS, true);
    }

    public void setMissedCallsAlertsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_MISSED_CALLS_ALERTS, enabled).apply();
    }

    public boolean isIncomingCallsAlertsEnabled() {
        return prefs.getBoolean(KEY_INCOMING_CALLS_ALERTS, true);
    }

    public void setIncomingCallsAlertsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_INCOMING_CALLS_ALERTS, enabled).apply();
    }

    public boolean isUssdAlertsEnabled() {
        return prefs.getBoolean(KEY_USSD_ALERTS, true);
    }

    public void setUssdAlertsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_USSD_ALERTS, enabled).apply();
    }

    public long getLastUpdateOffset() {
        return prefs.getLong(KEY_LAST_UPDATE_OFFSET, 0L);
    }

    public void setLastUpdateOffset(long offset) {
        prefs.edit().putLong(KEY_LAST_UPDATE_OFFSET, offset).apply();
    }

    public boolean isPermissionPromptShown() {
        return prefs.getBoolean(KEY_PERMISSION_PROMPT_SHOWN, false);
    }

    public void setPermissionPromptShown(boolean shown) {
        prefs.edit().putBoolean(KEY_PERMISSION_PROMPT_SHOWN, shown).apply();
    }
}
