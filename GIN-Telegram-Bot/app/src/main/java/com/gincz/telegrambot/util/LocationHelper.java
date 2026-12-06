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
 * One-shot location resolver: returns the freshest fix it can get without
 * keeping a background location subscription alive.
 */
public class LocationHelper {
    private static final String TAG = "GIN-LocationHelper";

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

        public String toHtml(String deviceName) {
            String maps = "https://maps.google.com/?q=" + latitude + "," + longitude;
            return "📍 <b>[" + escape(deviceName) + " • Геолокация]</b>\n\n" +
                    "Широта: <code>" + latitude + "</code>\n" +
                    "Долгота: <code>" + longitude + "</code>\n" +
                    "Точность: ±" + Math.round(accuracy) + " м\n" +
                    "Источник: " + escape(provider) + "\n" +
                    "<a href=\"" + maps + "\">Открыть на карте</a>";
        }

        private String escape(String s) {
            if (s == null) return "";
            return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }

    public static Fix getLocation(Context context, long timeoutMs) {
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return null;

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
            return null;
        } catch (Exception e) {
            Log.w(TAG, "lastKnown failed: " + e.getMessage());
        }

        // A fix younger than 2 minutes is good enough.
        if (best != null && System.currentTimeMillis() - best.getTime() < 2 * 60 * 1000L) {
            return toFix(best);
        }

        final String provider;
        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) provider = LocationManager.GPS_PROVIDER;
            else if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) provider = LocationManager.NETWORK_PROVIDER;
            else provider = null;
        } catch (Exception e) {
            return best != null ? toFix(best) : null;
        }
        if (provider == null) return best != null ? toFix(best) : null;

        final CountDownLatch latch = new CountDownLatch(1);
        final Location[] holder = new Location[1];
        HandlerThread thread = new HandlerThread("GIN-Location");
        thread.start();
        Looper looper = thread.getLooper();

        LocationListener listener = new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                holder[0] = location;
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
            lm.requestSingleUpdate(provider, listener, looper);
            latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (SecurityException se) {
            Log.w(TAG, "requestSingleUpdate denied: " + se.getMessage());
        } catch (Exception e) {
            Log.w(TAG, "requestSingleUpdate failed: " + e.getMessage());
        } finally {
            try { lm.removeUpdates(listener); } catch (Exception ignored) {}
            thread.quitSafely();
        }

        if (holder[0] != null) return toFix(holder[0]);
        return best != null ? toFix(best) : null;
    }

    private static Fix toFix(Location l) {
        return new Fix(l.getLatitude(), l.getLongitude(), l.getAccuracy(), l.getProvider(), l.getTime());
    }
}
