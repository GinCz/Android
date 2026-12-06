package com.gincz.telegrambot.util;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * One-shot location resolver. It reads the freshest last-known fix from every
 * provider first, then waits for a live fix from GPS and NETWORK simultaneously.
 * No background subscription is left behind.
 */
public class LocationHelper {
    private static final String TAG = "GIN-LocationHelper";

    /** A fix younger than this is returned without waiting for the GPS. */
    private static final long FRESH_MS = 10 * 60 * 1000L;

    public static final class Fix {
        public final double latitude;
        public final double longitude;
        public final float accuracy;
        public final String provider;
        public final long time;

        Fix(double latitude, double longitude, float accuracy, String provider, long time) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.accuracy = accuracy;
            this.provider = provider;
            this.time = time;
        }

        public boolean hasCoordinates() {
            return !Double.isNaN(latitude) && !Double.isNaN(longitude);
        }

        public String toHtml(String deviceName) {
            String maps = "https://maps.google.com/?q=" + latitude + "," + longitude;
            long ageSec = Math.max(0, (System.currentTimeMillis() - time) / 1000);
            String age = ageSec < 90 ? (ageSec + " сек назад")
                    : ageSec < 3600 ? (ageSec / 60 + " мин назад")
                    : (ageSec / 3600 + " ч назад");
            return "📍 <b>[" + escape(deviceName) + " • Геолокация]</b>\n\n" +
                    "Широта: <code>" + latitude + "</code>\n" +
                    "Долгота: <code>" + longitude + "</code>\n" +
                    "Точность: ±" + Math.round(accuracy) + " м\n" +
                    "Источник: " + escape(provider) + "\n" +
                    "Обновлено: " + age + "\n" +
                    "<a href=\"" + maps + "\">Открыть на карте</a>";
        }

        private String escape(String s) {
            if (s == null) return "";
            return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }

    /** Outcome of one location attempt: either a fix, or a reason why there is none. */
    public static final class Result {
        public final Fix fix;
        public final String error;
        public final boolean gpsEnabled;
        public final boolean networkEnabled;

        Result(Fix fix, String error, boolean gpsEnabled, boolean networkEnabled) {
            this.fix = fix;
            this.error = error;
            this.gpsEnabled = gpsEnabled;
            this.networkEnabled = networkEnabled;
        }
    }

    public static Result getLocation(Context context, long timeoutMs) {
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            return new Result(null, "Служба геолокации недоступна на этом устройстве", false, false);
        }

        boolean gpsEnabled = false;
        boolean networkEnabled = false;
        try {
            gpsEnabled = lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
        } catch (Exception ignored) {}
        try {
            networkEnabled = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Exception ignored) {}

        if (!gpsEnabled && !networkEnabled) {
            return new Result(null,
                    "Геолокация выключена в системе. Включите GPS / «Местоположение» и повторите команду",
                    false, false);
        }

        // 1. Freshest last-known fix from any provider (works instantly indoors).
        Location best = null;
        try {
            List<String> providers = lm.getProviders(true);
            for (String provider : providers) {
                Location last = lm.getLastKnownLocation(provider);
                if (last == null) continue;
                if (best == null || last.getTime() > best.getTime()) best = last;
            }
        } catch (SecurityException se) {
            Log.w(TAG, "No location permission: " + se.getMessage());
            return new Result(null, "Нет разрешения «Местоположение» — выдайте его в приложении", gpsEnabled, networkEnabled);
        } catch (Exception e) {
            Log.w(TAG, "lastKnown failed: " + e.getMessage());
        }

        if (best != null && System.currentTimeMillis() - best.getTime() < FRESH_MS) {
            return new Result(toFix(best), null, gpsEnabled, networkEnabled);
        }

        // 2. Wait for a live fix from every enabled provider at once.
        final CountDownLatch latch = new CountDownLatch(1);
        final Location[] holder = new Location[1];
        HandlerThread thread = new HandlerThread("GIN-Location");
        thread.start();
        Looper looper = thread.getLooper();

        LocationListener listener = new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                if (location == null) return;
                Location current = holder[0];
                if (current == null || location.getAccuracy() <= current.getAccuracy()) {
                    holder[0] = location;
                }
                latch.countDown();
            }

            @Override
            public void onStatusChanged(String p, int status, Bundle extras) {}

            @Override
            public void onProviderEnabled(String p) {}

            @Override
            public void onProviderDisabled(String p) {}
        };

        try {
            if (gpsEnabled) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, looper);
            if (networkEnabled) lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 1000L, 0f, listener, looper);
            latch.await(Math.max(5000L, timeoutMs), TimeUnit.MILLISECONDS);
        } catch (SecurityException se) {
            Log.w(TAG, "Location update denied: " + se.getMessage());
        } catch (Exception e) {
            Log.w(TAG, "Location update failed: " + e.getMessage());
        } finally {
            try { lm.removeUpdates(listener); } catch (Exception ignored) {}
            try { thread.quitSafely(); } catch (Exception ignored) {}
        }

        if (holder[0] != null) return new Result(toFix(holder[0]), null, gpsEnabled, networkEnabled);
        if (best != null) return new Result(toFix(best), null, gpsEnabled, networkEnabled);

        return new Result(null,
                "GPS не дал координат за " + Math.round(Math.max(5000L, timeoutMs) / 1000)
                        + " с. В помещении сигнал часто отсутствует — попробуйте у окна или повторите позже",
                gpsEnabled, networkEnabled);
    }

    private static Fix toFix(Location l) {
        return new Fix(l.getLatitude(), l.getLongitude(), l.getAccuracy(), l.getProvider(), l.getTime());
    }
}
