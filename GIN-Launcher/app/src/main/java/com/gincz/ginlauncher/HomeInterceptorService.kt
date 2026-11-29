package com.gincz.ginlauncher

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class HomeInterceptorService : AccessibilityService() {

    private var lastInterceptTime = 0L
    private var screenReceiver: BroadcastReceiver? = null

    companion object {
        var instance: HomeInterceptorService? = null
        var isUpdateInProgress = false
        var updateStartTime = 0L

        var isSettingsOpen = false
        var settingsOpenTime = 0L

        fun isServiceActive(): Boolean = instance != null

        fun pauseForUpdate() {
            isUpdateInProgress = true
            updateStartTime = SystemClock.elapsedRealtime()
            Log.i("HomeInterceptor", "Launcher interception paused for update installation")
        }

        fun pauseForSettings() {
            isSettingsOpen = true
            settingsOpenTime = SystemClock.elapsedRealtime()
            Log.i("HomeInterceptor", "Launcher interception paused for Settings")
        }

        fun resumeFromSettings() {
            isSettingsOpen = false
            Log.i("HomeInterceptor", "Launcher interception resumed from Settings")
        }

        fun putToSleep(): Boolean {
            val service = instance ?: return false
            return try {
                service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            } catch (e: Exception) {
                Log.w("HomeInterceptor", "GLOBAL_ACTION_LOCK_SCREEN error: ${e.message}")
                false
            }
        }

        fun showPowerDialog(): Boolean {
            val service = instance ?: return false
            return try {
                service.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
            } catch (e: Exception) {
                Log.w("HomeInterceptor", "GLOBAL_ACTION_POWER_DIALOG error: ${e.message}")
                false
            }
        }

        fun syncKeyFilter() {
            // No-op: Key filtering via AccessibilityService is permanently disabled to guarantee 0ms latency
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i("HomeInterceptor", "HomeInterceptorService connected (Native Key Pass-Through Mode)")

        // Register dynamic receiver for SCREEN_ON and USER_PRESENT to catch wake-ups from sleep
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            screenReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    Log.i("HomeInterceptor", "Screen event received: ${intent?.action} -> dismissing FallbackHome and restoring GIN-Launcher")
                    dismissFallbackHomeAndLaunch()
                }
            }
            registerReceiver(screenReceiver, filter)
        } catch (e: Exception) {
            Log.w("HomeInterceptor", "ScreenReceiver registration error: ${e.message}")
        }

        // Immediately check and dismiss FallbackHome upon service start
        dismissFallbackHomeAndLaunch()
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            screenReceiver?.let { unregisterReceiver(it) }
        } catch (_: Exception) {}
        screenReceiver = null
        if (instance == this) instance = null
    }

    fun dismissFallbackHomeAndLaunch() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastInterceptTime < 300) return
        lastInterceptTime = now
        Log.i("HomeInterceptor", "Restoring GIN-Launcher to front (0ms seamless transition)")

        try {
            val homeIntent = Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                putExtra("GO_TO_FAVORITES", true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            val pi = android.app.PendingIntent.getActivity(
                this, 0, homeIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            pi.send()
        } catch (e: Exception) {
            Log.w("HomeInterceptor", "PendingIntent launch error: ${e.message}")
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        // If an update is in progress, skip interception for 3 minutes to prevent dismissing package installer
        if (isUpdateInProgress) {
            if (SystemClock.elapsedRealtime() - updateStartTime < 180_000) {
                return
            } else {
                isUpdateInProgress = false
            }
        }

        val pkgName = event.packageName?.toString() ?: return

        // If settings is open, do not intercept com.android.tv.settings!
        if (isSettingsOpen) {
            if (SystemClock.elapsedRealtime() - settingsOpenTime < 60_000L) {
                if (pkgName == "com.android.tv.settings") {
                    return
                }
            } else {
                isSettingsOpen = false
            }
        }

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED) {

            // If FallbackHome (com.android.tv.settings) appears, bring GIN-Launcher to front immediately
            val clsName = event.className?.toString() ?: ""
            if (pkgName == "com.android.tv.settings" && clsName.contains("FallbackHome")) {
                dismissFallbackHomeAndLaunch()
                return
            }

            // If any other stock launcher appears, immediately override and redirect to GIN-Launcher
            val isStockLauncher = pkgName == "com.google.android.tvlauncher" ||
                    pkgName == "com.google.android.apps.tv.launcherx" ||
                    pkgName == "com.google.android.leanbacklauncher" ||
                    pkgName == "com.luancher.apps" ||
                    pkgName == "com.hkw.simplelauncher" ||
                    pkgName == "com.android.launcher" ||
                    pkgName == "com.android.launcher3" ||
                    pkgName == "com.softwinner.launcher" ||
                    pkgName == "com.kk.launcher"
            if (isStockLauncher) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastInterceptTime < 300) {
                    return // Debounce rapid events
                }
                lastInterceptTime = now
                Log.i("HomeInterceptor", "Intercepted stock launcher ($pkgName) -> Bringing GIN-Launcher to front")

                try {
                    val homeIntent = Intent(this, MainActivity::class.java).apply {
                        action = Intent.ACTION_MAIN
                        // Signal MainActivity to switch to Favorites tab on Home button press
                        putExtra("GO_TO_FAVORITES", true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    }
                    val pi = android.app.PendingIntent.getActivity(
                        this, 0, homeIntent,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                    )
                    pi.send()
                } catch (e: Exception) {
                    Log.w("HomeInterceptor", "PendingIntent stock override error: ${e.message}")
                }
                return
            }

            // Also check if any remote button is mapped to replace a hardcoded OEM app package
            RemoteKeyMapper.handleWindowPackageChanged(this, pkgName)
        }
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        // Zero key interception: All key events pass untouched to the active foreground application and TV OS
        return false
    }

    override fun onInterrupt() {
        Log.w("HomeInterceptor", "HomeInterceptorService interrupted")
    }
}
