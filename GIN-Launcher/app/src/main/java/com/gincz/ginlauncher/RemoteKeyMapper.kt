/*
 * Execution Context : Android Application (Kotlin)
 * Target Server     : Client Android TV Device (SDK 23+)
 * Description       : Remote Control Button Remapper & Background App Killer Engine
 */

package com.gincz.ginlauncher

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast

data class ButtonMapping(
    val slot: Int,
    val keyCode: Int,
    val scanCode: Int,
    val keyLabel: String,
    val interceptedPackage: String = "",
    val targetPackage: String,
    val targetLabel: String,
    val killBackgroundApps: Boolean
)

object RemoteKeyMapper {

    private const val PREFS_NAME = "gin_launcher_prefs"
    private const val TAG = "RemoteKeyMapper"

    // Recording callback for button capture dialog: receives (keyCode, scanCode, keyLabel, interceptedPkg)
    @Volatile
    var recordingCallback: ((Int, Int, String, String) -> Unit)? = null

    private var lastTriggerTime = 0L

    // Reserved navigation keys that cannot be remapped to prevent locking out the user
    private val reservedKeyCodes = setOf(
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_BACK,
        KeyEvent.KEYCODE_HOME,
        KeyEvent.KEYCODE_POWER,
        KeyEvent.KEYCODE_SLEEP,
        KeyEvent.KEYCODE_WAKEUP,
        KeyEvent.KEYCODE_VOLUME_UP,
        KeyEvent.KEYCODE_VOLUME_DOWN,
        KeyEvent.KEYCODE_VOLUME_MUTE
    )

    fun isReservedKey(keyCode: Int): Boolean = reservedKeyCodes.contains(keyCode)

    fun getSlotColorIndicator(slot: Int): String = when (slot) {
        1 -> "🔴 Кнопка 1 (Красная / YouTube)"
        2 -> "🔵 Кнопка 2 (Синяя / Prime Video)"
        3 -> "⚪ Кнопка 3 (Белая 1)"
        4 -> "⚪ Кнопка 4 (Белая 2)"
        else -> "🔘 Кнопка $slot"
    }

    fun getHumanKeyName(keyCode: Int, scanCode: Int): String {
        val friendly = when (keyCode) {
            KeyEvent.KEYCODE_PROG_RED -> "Красная (PROG_RED)"
            KeyEvent.KEYCODE_PROG_GREEN -> "Зеленая (PROG_GREEN)"
            KeyEvent.KEYCODE_PROG_YELLOW -> "Желтая (PROG_YELLOW)"
            KeyEvent.KEYCODE_PROG_BLUE -> "Синяя (PROG_BLUE)"
            KeyEvent.KEYCODE_BUTTON_1 -> "Кнопка 1 (BTN_1)"
            KeyEvent.KEYCODE_BUTTON_2 -> "Кнопка 2 (BTN_2)"
            KeyEvent.KEYCODE_BUTTON_3 -> "Кнопка 3 (BTN_3)"
            KeyEvent.KEYCODE_BUTTON_4 -> "Кнопка 4 (BTN_4)"
            KeyEvent.KEYCODE_F1 -> "F1 (YouTube/App)"
            KeyEvent.KEYCODE_F2 -> "F2 (Netflix/App)"
            KeyEvent.KEYCODE_F3 -> "F3 (Prime/App)"
            KeyEvent.KEYCODE_F4 -> "F4 (App)"
            KeyEvent.KEYCODE_F5 -> "F5 (App)"
            KeyEvent.KEYCODE_F6 -> "F6 (App)"
            KeyEvent.KEYCODE_F7 -> "F7 (App)"
            KeyEvent.KEYCODE_F8 -> "F8 (App)"
            KeyEvent.KEYCODE_F9 -> "F9 (App)"
            KeyEvent.KEYCODE_F10 -> "F10 (App)"
            KeyEvent.KEYCODE_F11 -> "F11 (App)"
            KeyEvent.KEYCODE_F12 -> "F12 (App)"
            KeyEvent.KEYCODE_GUIDE -> "Гид (GUIDE)"
            KeyEvent.KEYCODE_INFO -> "Инфо (INFO)"
            KeyEvent.KEYCODE_TV -> "TV"
            KeyEvent.KEYCODE_BOOKMARK -> "Закладка"
            KeyEvent.KEYCODE_DVR -> "DVR"
            KeyEvent.KEYCODE_CAPTIONS -> "Субтитры"
            KeyEvent.KEYCODE_MEDIA_TOP_MENU -> "Меню медиа"
            else -> {
                if (keyCode != KeyEvent.KEYCODE_UNKNOWN && keyCode != 0) {
                    val raw = KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
                    "$raw (#$keyCode)"
                } else {
                    "Scan #$scanCode"
                }
            }
        }
        return if (scanCode > 0 && keyCode != KeyEvent.KEYCODE_UNKNOWN && keyCode != 0) {
            "$friendly [SC:$scanCode]"
        } else {
            friendly
        }
    }

    fun getMapping(context: Context, slot: Int): ButtonMapping {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val keyCode = prefs.getInt("rm_slot_${slot}_keycode", 0)
        val scanCode = prefs.getInt("rm_slot_${slot}_scancode", 0)
        val keyLabel = prefs.getString("rm_slot_${slot}_keylabel", "") ?: ""
        val interceptedPkg = prefs.getString("rm_slot_${slot}_intercept_pkg", "") ?: ""
        val targetPkg = prefs.getString("rm_slot_${slot}_pkg", "") ?: ""
        val targetLabel = prefs.getString("rm_slot_${slot}_applabel", "") ?: ""
        val killBg = prefs.getBoolean("rm_slot_${slot}_killbg", true)
        return ButtonMapping(slot, keyCode, scanCode, keyLabel, interceptedPkg, targetPkg, targetLabel, killBg)
    }

    fun saveMapping(context: Context, mapping: ButtonMapping) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt("rm_slot_${mapping.slot}_keycode", mapping.keyCode)
            .putInt("rm_slot_${mapping.slot}_scancode", mapping.scanCode)
            .putString("rm_slot_${mapping.slot}_keylabel", mapping.keyLabel)
            .putString("rm_slot_${mapping.slot}_intercept_pkg", mapping.interceptedPackage)
            .putString("rm_slot_${mapping.slot}_pkg", mapping.targetPackage)
            .putString("rm_slot_${mapping.slot}_applabel", mapping.targetLabel)
            .putBoolean("rm_slot_${mapping.slot}_killbg", mapping.killBackgroundApps)
            .apply()
        HomeInterceptorService.syncKeyFilter()
    }

    fun clearMapping(context: Context, slot: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove("rm_slot_${slot}_keycode")
            .remove("rm_slot_${slot}_scancode")
            .remove("rm_slot_${slot}_keylabel")
            .remove("rm_slot_${slot}_intercept_pkg")
            .remove("rm_slot_${slot}_pkg")
            .remove("rm_slot_${slot}_applabel")
            .apply()
        HomeInterceptorService.syncKeyFilter()
    }

    fun isKillOthersGlobalEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean("rm_global_kill_others", true)
    }

    fun setKillOthersGlobalEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean("rm_global_kill_others", enabled).apply()
    }

    fun getConfiguredCount(context: Context): Int {
        var count = 0
        for (slot in 1..4) {
            val m = getMapping(context, slot)
            if (m.targetPackage.isNotEmpty() && (m.keyCode != 0 || m.scanCode != 0 || m.interceptedPackage.isNotEmpty())) {
                count++
            }
        }
        return count
    }

    /**
     * Checks if a KeyEvent matches any of the 4 programmed slots or if recording mode is active.
     * Returns true if the event was consumed.
     */
    fun handleKeyEvent(context: Context, event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val scanCode = event.scanCode

        // System & Navigation keys (Volume, D-pad, Back, Enter, Power) are strictly pass-through
        if (isReservedKey(keyCode)) return false

        // 1. Check if we are currently recording a button press in Settings
        val callback = recordingCallback
        if (callback != null) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val label = getHumanKeyName(keyCode, scanCode)
                recordingCallback = null
                Handler(Looper.getMainLooper()).post {
                    callback(keyCode, scanCode, label, "")
                }
            }
            return true // Consume both DOWN and UP during recording
        }

        // 2. Match against the 4 configured slots
        var matchedMapping: ButtonMapping? = null
        for (slot in 1..4) {
            val m = getMapping(context, slot)
            if (m.targetPackage.isEmpty()) continue

            val keyMatches = (m.keyCode != 0 && m.keyCode != KeyEvent.KEYCODE_UNKNOWN && m.keyCode == keyCode)
            val scanMatches = (m.scanCode != 0 && m.scanCode == scanCode && (m.keyCode == 0 || m.keyCode == KeyEvent.KEYCODE_UNKNOWN || m.keyCode == keyCode))

            if (keyMatches || scanMatches) {
                matchedMapping = m
                break
            }
        }

        if (matchedMapping != null) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastTriggerTime > 400) {
                    lastTriggerTime = now
                    executeMappedAction(context, matchedMapping)
                }
            }
            return true // Consume the button press so default OEM app (e.g. stock YouTube/Prime) does not open
        }

        return false
    }

    /**
     * Handles Window State Changes for OEM remotes that launch vendor apps (e.g., com.google.android.youtube.tv,
     * com.amazon.amazonvideo.livingroom, com.netflix.ninja) directly via firmware without standard KeyEvents.
     */
    fun handleWindowPackageChanged(context: Context, pkgName: String): Boolean {
        if (pkgName == context.packageName ||
            pkgName == "com.google.android.tvlauncher" ||
            pkgName == "com.google.android.apps.tv.launcherx" ||
            pkgName.startsWith("com.android.systemui") ||
            pkgName.startsWith("com.android.settings") ||
            pkgName.startsWith("com.android.tv.settings") ||
            pkgName.startsWith("com.google.android.packageinstaller") ||
            pkgName.startsWith("com.android.packageinstaller") ||
            pkgName.startsWith("com.google.android.tv.remote") ||
            pkgName.startsWith("com.vestel.smartcenter") ||
            pkgName.startsWith("com.vestel.tv.eib")
        ) {
            return false
        }

        // 1. If we are in recording mode ("Нажмите кнопку на пульте...") and an OEM button directly launched an app:
        val callback = recordingCallback
        if (callback != null) {
            recordingCallback = null
            HomeInterceptorService.syncKeyFilter()
            val appName = try {
                val pm = context.packageManager
                val ai = pm.getApplicationInfo(pkgName, 0)
                pm.getApplicationLabel(ai).toString()
            } catch (_: Exception) {
                pkgName
            }
            val label = "Кнопка $appName"
            // Immediately return to GIN-Launcher so the user stays in our settings dialog!
            val homeIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            context.startActivity(homeIntent)

            Handler(Looper.getMainLooper()).postDelayed({
                callback(0, 0, label, pkgName)
            }, 250)
            return true
        }

        // 2. Check if any of the 4 slots intercepts this OEM package
        for (slot in 1..4) {
            val m = getMapping(context, slot)
            if (m.targetPackage.isNotEmpty() && m.interceptedPackage.isNotEmpty() && m.interceptedPackage == pkgName && m.targetPackage != pkgName) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastTriggerTime > 600) {
                    lastTriggerTime = now
                    executeMappedAction(context, m)
                }
                return true
            }
        }
        return false
    }

    /**
     * Fallback Window State Interceptor:
     * Some TV remotes hardcode vendor apps (like official YouTube, Netflix, Prime Video) at firmware level
     * without sending standard KeyEvents. If the user mapped a button to a replacement app (like GIN-Tube / SmartTube)
     * or enabled OEM replacement, or if a button triggers right as an OEM window opens, we also allow optional
     * package-to-package redirection if configured.
     */
    fun executeMappedAction(context: Context, mapping: ButtonMapping) {
        val targetPkg = mapping.targetPackage
        val targetLabel = mapping.targetLabel.ifEmpty { targetPkg }
        val shouldKillOthers = isKillOthersGlobalEnabled(context) && mapping.killBackgroundApps

        Log.i(TAG, "Triggering Slot ${mapping.slot}: launching $targetLabel ($targetPkg), killOthers=$shouldKillOthers")

        Handler(Looper.getMainLooper()).post {
            if (shouldKillOthers) {
                killAllOtherApps(context, targetPkg)
            }
            val launched = launchPackage(context, targetPkg)
            if (launched) {
                val msg = if (shouldKillOthers) {
                    "🚀 Запуск $targetLabel (остальные приложения закрыты)"
                } else {
                    "🚀 Запуск $targetLabel"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Не удалось запустить: $targetLabel", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun killAllOtherApps(context: Context, keepPackage: String) {
        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val myPkg = context.packageName
            val pm = context.packageManager

            // Collect all installed user/TV launchable packages so we stop everything except keepPackage and launcher
            val packagesToKill = mutableSetOf<String>()

            val tvIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) }
            for (info in pm.queryIntentActivities(tvIntent, 0)) {
                packagesToKill.add(info.activityInfo.packageName)
            }

            val stdIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
            for (info in pm.queryIntentActivities(stdIntent, 0)) {
                packagesToKill.add(info.activityInfo.packageName)
            }

            val procs = am.runningAppProcesses ?: emptyList()
            for (p in procs) {
                p.pkgList?.forEach { packagesToKill.add(it) }
            }

            // Filter out essential system components, Launcher itself, Google Cast receiver, and the target app
            val filtered = packagesToKill.filter { pkg ->
                pkg != myPkg &&
                pkg != keepPackage &&
                pkg != "com.google.android.tvlauncher" &&
                pkg != "com.google.android.apps.tv.launcherx" &&
                pkg != "com.google.android.apps.mediashell" && // Protect Chromecast built-in
                !pkg.startsWith("com.android.systemui") &&
                !pkg.startsWith("com.android.settings") &&
                !pkg.startsWith("com.android.tv.settings") &&
                !pkg.startsWith("com.google.android.gms") &&
                !pkg.startsWith("com.google.android.gsf") &&
                !pkg.startsWith("com.mediatek.")
            }

            // 1. Standard Android API killBackgroundProcesses
            for (pkg in filtered) {
                try {
                    am.killBackgroundProcesses(pkg)
                } catch (_: Exception) {}
            }

            // 2. If root / su is available on the TV, execute a single fast batch am force-stop in background thread
            Thread {
                try {
                    val cmdBuilder = StringBuilder()
                    for (pkg in filtered) {
                        cmdBuilder.append("am force-stop ").append(pkg).append("; ")
                    }
                    if (cmdBuilder.isNotEmpty()) {
                        Runtime.getRuntime().exec(arrayOf("su", "-c", cmdBuilder.toString()))
                    }
                } catch (_: Exception) {}
            }.start()

        } catch (e: Exception) {
            Log.w(TAG, "Error killing background apps: ${e.message}")
        }
    }

    fun launchPackage(context: Context, pkg: String): Boolean {
        val pm = context.packageManager
        try {
            // 1. Try Leanback TV Launch Intent first
            val leanbackIntent = pm.getLeanbackLaunchIntentForPackage(pkg)
            if (leanbackIntent != null) {
                leanbackIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                context.startActivity(leanbackIntent)
                return true
            }

            // 2. Try Standard Launch Intent
            val stdIntent = pm.getLaunchIntentForPackage(pkg)
            if (stdIntent != null) {
                stdIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                context.startActivity(stdIntent)
                return true
            }

            // 3. Query explicit MAIN activity
            val queryIntent = Intent(Intent.ACTION_MAIN).apply { `package` = pkg }
            val resolves = pm.queryIntentActivities(queryIntent, 0)
            if (resolves.isNotEmpty()) {
                val act = resolves[0].activityInfo
                val explicit = Intent(Intent.ACTION_MAIN).apply {
                    component = ComponentName(act.packageName, act.name)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                context.startActivity(explicit)
                return true
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch $pkg: ${e.message}")
        }
        return false
    }
}
