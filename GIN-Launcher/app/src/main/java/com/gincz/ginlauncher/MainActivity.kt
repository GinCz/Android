package com.gincz.ginlauncher

import android.app.ActivityManager
import android.app.AlertDialog
import android.app.Dialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import java.io.File
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    companion object {
        const val ADGUARD_DNS_HOST = "dns.adguard-dns.com"
        private var hasAutostartTriggered = false
    }


    private enum class Tab { FAVORITES, ALL_APPS }
    private var currentTab = Tab.FAVORITES

    private lateinit var wallpaperManager: WallpaperManager
    private lateinit var weatherManager: WeatherManager
    private lateinit var nameDayManager: NameDayManager
    private lateinit var updateManager: UpdateManager
    private lateinit var rvApps: RecyclerView
    private lateinit var tvDate: TextView
    private lateinit var tvWeather: TextView
    private lateinit var tvNamedayCz: TextView
    private lateinit var tvNamedayRu: TextView
    private lateinit var layoutNameDays: View
    private lateinit var tvMoveHint: TextView

    private lateinit var btnFavorites: TextView
    private lateinit var btnAllApps: TextView
    private lateinit var btnClearRam: TextView
    private lateinit var btnInputs: TextView
    private lateinit var btnSettings: TextView
    private lateinit var btnQuickSleep: TextView

    // Network Status Indicators
    private lateinit var ivNetEthernet: ImageView
    private lateinit var ivNetWifi: ImageView
    private var connectivityCallback: ConnectivityManager.NetworkCallback? = null

    // Quick Sleep Timer
    private var quickSleepRemainingMinutes = 0
    private val quickSleepHandler = Handler(Looper.getMainLooper())
    private val quickSleepRunnable = object : Runnable {
        override fun run() {
            if (quickSleepRemainingMinutes > 1) {
                quickSleepRemainingMinutes--
                btnQuickSleep.text = getString(R.string.quick_sleep_min_fmt, quickSleepRemainingMinutes)
                quickSleepHandler.postDelayed(this, 60 * 1000L)
            } else if (quickSleepRemainingMinutes == 1) {
                quickSleepRemainingMinutes = 0
                btnQuickSleep.text = "🌙"
                btnQuickSleep.background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_top_btn)
                btnQuickSleep.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
                putTvToSleep()
            }
        }
    }

    // Side Panel Inputs
    private lateinit var sidePanelInputs: View
    private lateinit var sidePanelDimmer: View
    private lateinit var btnInpHdmi2: TextView
    private lateinit var btnInpHdmi1: TextView
    private lateinit var btnInpHdmi3: TextView
    private lateinit var btnInpTv: TextView
    private lateinit var btnInpAv: TextView
    private lateinit var btnInpClose: TextView

    private lateinit var prefs: SharedPreferences
    private lateinit var appAdapter: AppAdapter
    private val displayedApps = mutableListOf<AppInfo>()

    private var isMoveMode = false
    private var moveIndex = -1
    private var isFavEditMode = false
    private var isHideEditMode = false

    // Idle Brightness Dimming & TV Sleep Standby
    private lateinit var idleDimOverlay: View
    private var isDimmed = false
    private val idleHandler = Handler(Looper.getMainLooper())
    private val dimRunnable = Runnable { showScreensaver() }
    private val sleepRunnable = Runnable { putTvToSleep() }

    // Ambient OLED Screensaver (Dark Cosmic Waves & Smooth Cross-Fade Clock)
    private lateinit var screensaverOverlay: View
    private lateinit var ambientWavesView: AmbientWavesView
    private lateinit var screensaverClockContainerA: View
    private lateinit var screensaverClockContainerB: View
    private lateinit var screensaverWeatherTextA: TextView
    private lateinit var screensaverWeatherTextB: TextView
    private var isContainerAActive = true
    private var isScreensaverActive = false
    private var screensaverPosIndex = 0
    private val screensaverDriftHandler = Handler(Looper.getMainLooper())
    private val screensaverDriftRunnable = object : Runnable {
        override fun run() {
            if (!isScreensaverActive || isFinishing || isDestroyed) return
            relocateScreensaverClock()
            screensaverDriftHandler.postDelayed(this, 35_000L)
        }
    }

    private val dimMinutesList = listOf(1, 2, 3, 5, 10, 0)
    private val dimPercentList = listOf(20, 30, 50)
    private val sleepHoursList = listOf(1, 2, 3, 4, 5, 6, 0)

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            loadAppsForCurrentTab()
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("gin_launcher_prefs", Context.MODE_PRIVATE)

        tvDate = findViewById(R.id.tvDate)
        tvWeather = findViewById(R.id.tvWeather)
        tvNamedayCz = findViewById(R.id.tvNamedayCz)
        tvNamedayRu = findViewById(R.id.tvNamedayRu)
        layoutNameDays = findViewById(R.id.layoutNameDays)
        layoutNameDays.visibility = if (getShowNameDays()) View.VISIBLE else View.GONE
        tvMoveHint = findViewById(R.id.tvMoveHint)
        rvApps = findViewById(R.id.rvApps)

        btnFavorites = findViewById(R.id.btnFavorites)
        btnAllApps = findViewById(R.id.btnAllApps)
        btnClearRam = findViewById(R.id.btnClearRam)
        btnInputs = findViewById(R.id.btnInputs)
        btnSettings = findViewById(R.id.btnSettings)
        btnQuickSleep = findViewById(R.id.btnQuickSleep)
        idleDimOverlay = findViewById(R.id.idleDimOverlay)

        // Screensaver elements
        screensaverOverlay = findViewById(R.id.screensaverOverlay)
        ambientWavesView = findViewById(R.id.ambientWavesView)
        screensaverClockContainerA = findViewById(R.id.screensaverClockContainerA)
        screensaverClockContainerB = findViewById(R.id.screensaverClockContainerB)
        screensaverWeatherTextA = findViewById(R.id.screensaverWeatherTextA)
        screensaverWeatherTextB = findViewById(R.id.screensaverWeatherTextB)
        screensaverOverlay.setOnClickListener {
            hideScreensaver()
            resetIdleTimers()
        }

        ivNetEthernet = findViewById(R.id.ivNetEthernet)
        ivNetWifi = findViewById(R.id.ivNetWifi)
        initNetworkMonitoring()
        tryAutoEnableAccessibility()

        // Side panel elements
        sidePanelInputs = findViewById(R.id.sidePanelInputs)
        sidePanelDimmer = findViewById(R.id.sidePanelDimmer)
        btnInpHdmi2 = findViewById(R.id.btnInpHdmi2)
        btnInpHdmi1 = findViewById(R.id.btnInpHdmi1)
        btnInpHdmi3 = findViewById(R.id.btnInpHdmi3)
        btnInpTv = findViewById(R.id.btnInpTv)
        btnInpAv = findViewById(R.id.btnInpAv)
        btnInpClose = findViewById(R.id.btnInpClose)

        updateDate()
        applyClockFormat()
        triggerAutostartIfNeeded()

        // Default: 7 columns in Favorites
        rvApps.layoutManager = GridLayoutManager(this, 7)
        rvApps.setHasFixedSize(true)
        (rvApps.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false

        appAdapter = AppAdapter(
            apps = displayedApps,
            onAppClick = { app, pos ->
                when {
                    isMoveMode -> finishMoveMode()
                    isFavEditMode -> toggleFavoriteInEditMode(app, pos)
                    isHideEditMode -> toggleHideInEditMode(app, pos)
                    else -> launchApp(app)
                }
            },
            onAppLongClick = { app, pos ->
                when {
                    isMoveMode -> finishMoveMode()
                    isFavEditMode -> finishFavEditMode(pos)
                    isHideEditMode -> finishHideEditMode(pos)
                    else -> showAppMenuDialog(app, pos)
                }
            }
        )
        rvApps.adapter = appAdapter

        // Top bar action buttons
        btnFavorites.setOnClickListener { switchTab(Tab.FAVORITES) }
        btnAllApps.setOnClickListener { switchTab(Tab.ALL_APPS) }
        btnClearRam.setOnClickListener { cleanMemory() }
        btnInputs.setOnClickListener { openNativeInputsMenu() }
        btnSettings.setOnClickListener { showLauncherSettingsDialog() }
        btnSettings.setOnLongClickListener {
            showLauncherSettingsDialog()
            true
        }
        btnQuickSleep.setOnClickListener { showQuickSleepDialog() }

        // Side panel inputs handlers
        btnInpHdmi2.setOnClickListener { switchTvInput("com.mediatek.select.HDMI2", "HW6"); closeInputsSidePanel() }
        btnInpHdmi1.setOnClickListener { switchTvInput("com.mediatek.select.HDMI1", "HW5"); closeInputsSidePanel() }
        btnInpHdmi3.setOnClickListener { switchTvInput("com.mediatek.select.HDMI3", "HW7"); closeInputsSidePanel() }
        btnInpTv.setOnClickListener { switchTvInput("com.mediatek.select.TV", "HW0"); closeInputsSidePanel() }
        btnInpAv.setOnClickListener { switchTvInput("com.mediatek.select.Composite", "HW9"); closeInputsSidePanel() }
        btnInpClose.setOnClickListener { closeInputsSidePanel() }
        sidePanelDimmer.setOnClickListener { closeInputsSidePanel() }

        // Procedural wallpapers (Linux Mint / Windows Vista Dark, rotates every 3h, 0 bytes disk cache)
        wallpaperManager = WallpaperManager(
            wallpaperBack = findViewById(R.id.wallpaperBack),
            wallpaperFront = findViewById(R.id.wallpaperFront)
        )

        // Live European Weather
        weatherManager = WeatherManager(tvWeather)

        // Name Days (Czech Svátek + Russian День ангела)
        nameDayManager = NameDayManager(tvNamedayCz, tvNamedayRu)

        // Auto-updater (checks after 3 min on launch & every 3 hours)
        updateManager = UpdateManager(this)

        loadAppsForCurrentTab()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        registerReceiver(packageReceiver, filter)
    }

    override fun onDestroy() {
        super.onDestroy()
        screensaverDriftHandler.removeCallbacks(screensaverDriftRunnable)
        idleHandler.removeCallbacks(dimRunnable)
        idleHandler.removeCallbacks(sleepRunnable)
        quickSleepHandler.removeCallbacks(quickSleepRunnable)
        unregisterReceiver(packageReceiver)
        connectivityCallback?.let {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            try { cm.unregisterNetworkCallback(it) } catch (_: Exception) {}
        }
    }

    override fun onResume() {
        super.onResume()
        tryAutoEnableAccessibility()
        updateDate()
        applyClockFormat()
        triggerAutostartIfNeeded()
        layoutNameDays.visibility = if (getShowNameDays()) View.VISIBLE else View.GONE
        updateNetworkStatus()
        wallpaperManager.startCycling()
        weatherManager.start()
        nameDayManager.start()
        updateManager.start()
        ensureStockLauncherSafety()
        undimScreen()
        resetIdleTimers()
        // Restore correct tab button highlight after returning from Settings or any overlay
        updateTabUi()
        loadAppsForCurrentTab()
        HomeInterceptorService.resumeFromSettings()
    }

    /**
     * Called when the Home button is pressed while the launcher is already the foreground task.
     * ACTION_MAIN + CATEGORY_HOME is re-delivered here via FLAG_ACTIVITY_SINGLE_TOP.
     * We switch to Favorites tab so the user always lands there on Home press.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val goHome = intent.getBooleanExtra("GO_TO_FAVORITES", false)
        val isHomeAction = intent.action == Intent.ACTION_MAIN &&
                intent.hasCategory(Intent.CATEGORY_HOME)
        if (goHome || isHomeAction) {
            if (currentTab != Tab.FAVORITES) {
                switchTab(Tab.FAVORITES)
            } else {
                // Already on Favorites — just scroll to top
                rvApps.scrollToPosition(0)
            }
        }
    }

    /**
     * Syncs tab button backgrounds with [currentTab].
     * Must be called in onResume so the highlight is correct after returning
     * from Settings dialogs or any other overlay that hid/showed the Activity.
     */
    private fun updateTabUi() {
        if (currentTab == Tab.FAVORITES) {
            btnFavorites.background = ContextCompat.getDrawable(this, R.drawable.bg_top_btn_active)
            btnAllApps.background = ContextCompat.getDrawable(this, R.drawable.bg_top_btn)
        } else {
            btnAllApps.background = ContextCompat.getDrawable(this, R.drawable.bg_top_btn_active)
            btnFavorites.background = ContextCompat.getDrawable(this, R.drawable.bg_top_btn)
        }
    }

    override fun onPause() {
        super.onPause()
        if (isScreensaverActive) hideScreensaver()
        screensaverDriftHandler.removeCallbacks(screensaverDriftRunnable)
        idleHandler.removeCallbacks(dimRunnable)
        idleHandler.removeCallbacks(sleepRunnable)
        wallpaperManager.stopCycling()
        weatherManager.stop()
        nameDayManager.stop()
        updateManager.stop()
        if (isMoveMode) finishMoveMode()
        if (isFavEditMode) finishFavEditMode()
        if (isHideEditMode) finishHideEditMode()
        if (sidePanelInputs.visibility == View.VISIBLE) closeInputsSidePanel()
    }

    private fun updateDate() {
        val sdf = SimpleDateFormat("EEEE, d MMMM", LanguageManager.getLocale(LanguageManager.getLanguage(this)))
        val formatted = sdf.format(Date())
        tvDate.text = formatted.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("ru")) else it.toString() }
    }

    private fun switchTab(tab: Tab) {
        if (currentTab == tab) return
        if (isMoveMode) finishMoveMode()
        if (isFavEditMode) finishFavEditMode()
        if (isHideEditMode) finishHideEditMode()
        currentTab = tab

        if (tab == Tab.FAVORITES) {
            btnFavorites.background = ContextCompat.getDrawable(this, R.drawable.bg_top_btn_active)
            btnAllApps.background = ContextCompat.getDrawable(this, R.drawable.bg_top_btn)
            // 7 columns for Favorites (fits 3 rows in height)
            rvApps.layoutManager = GridLayoutManager(this, 7)
            appAdapter.isCompactMode = false
        } else {
            btnAllApps.background = ContextCompat.getDrawable(this, R.drawable.bg_top_btn_active)
            btnFavorites.background = ContextCompat.getDrawable(this, R.drawable.bg_top_btn)
            // 8 columns for All Apps (fits 4 rows in height)
            rvApps.layoutManager = GridLayoutManager(this, 8)
            appAdapter.isCompactMode = true
        }

        loadAppsForCurrentTab()
        rvApps.scrollToPosition(0)
    }

    private fun openNativeInputsMenu() {
        try {
            val intent = Intent().apply {
                component = ComponentName(
                    "com.mediatek.wwtv.tvcenter",
                    "com.mediatek.wwtv.tvcenter.nav.inputpanel.InputsPanelActivity"
                )
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
        } catch (_: Exception) {
            try {
                val intent = Intent("android.media.tv.action.VIEW_INPUTS").apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivity(intent)
            } catch (_: Exception) {
                try {
                    val intent = Intent("android.settings.INPUT_SETTINGS").apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    startActivity(intent)
                } catch (_: Exception) {
                    try {
                        Runtime.getRuntime().exec("input keyevent 178")
                    } catch (_: Exception) {
                        Toast.makeText(this, "Не удалось открыть меню входов ТВ", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun openInputsSidePanel() {
        openNativeInputsMenu()
    }

    private fun closeInputsSidePanel() {
        sidePanelInputs.visibility = View.GONE
        sidePanelDimmer.visibility = View.GONE
        btnInputs.requestFocus()
    }

    private fun switchTvInput(actionName: String, hwId: String) {
        try {
            sendBroadcast(Intent(actionName))
        } catch (_: Exception) {}

        try {
            val uri = Uri.parse("content://android.media.tv/passthrough/com.mediatek.tvinput%2F.hdmi.HDMIInputService%2F$hwId")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                component = ComponentName("com.mediatek.wwtv.tvcenter", "com.mediatek.wwtv.tvcenter.nav.TurnkeyUiMainActivity")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
        } catch (_: Exception) {
            try {
                val inputIntent = Intent("android.media.tv.action.VIEW_INPUTS").apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivity(inputIntent)
            } catch (_: Exception) {}
        }
    }

    private fun loadAppsForCurrentTab() {
        val pm = packageManager
        val myPackage = packageName
        val rawApps = mutableListOf<AppInfo>()
        val seenPackages = mutableSetOf<String>()

        val globallyHiddenSet = prefs.getStringSet("globally_hidden_packages", emptySet()) ?: emptySet()
        val hiddenSet = if (currentTab == Tab.FAVORITES) {
            (prefs.getStringSet("hidden_packages", emptySet()) ?: emptySet()) + globallyHiddenSet
        } else {
            if (isHideEditMode) emptySet() else globallyHiddenSet
        }

        // 1. Query Leanback TV apps
        val tvIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) }
        for (info in pm.queryIntentActivities(tvIntent, 0)) {
            val pkg = info.activityInfo.packageName
            val label = info.loadLabel(pm).toString()
            if (pkg != myPackage && !isSystemIgnored(pkg, label) && !seenPackages.contains(pkg) && !hiddenSet.contains(pkg)) {
                rawApps.add(AppInfo(label, pkg, info.activityInfo.name, info.loadIcon(pm)))
                seenPackages.add(pkg)
            }
        }

        // 2. Query standard launcher apps
        val stdIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        for (info in pm.queryIntentActivities(stdIntent, 0)) {
            val pkg = info.activityInfo.packageName
            val label = info.loadLabel(pm).toString()
            if (pkg != myPackage && !isSystemIgnored(pkg, label) && !seenPackages.contains(pkg) && !hiddenSet.contains(pkg)) {
                rawApps.add(AppInfo(label, pkg, info.activityInfo.name, info.loadIcon(pm)))
                seenPackages.add(pkg)
            }
        }

        // Apply saved custom order for this tab
        val prefKey = if (currentTab == Tab.FAVORITES) "app_order_fav" else "app_order_all"
        val savedOrderStr = prefs.getString(prefKey, "") ?: ""
        val savedOrder = if (savedOrderStr.isNotEmpty()) savedOrderStr.split(",") else emptyList()
        val orderMap = savedOrder.withIndex().associate { it.value to it.index }

        rawApps.sortWith(compareBy(
            { orderMap[it.packageName] ?: Int.MAX_VALUE },
            { it.label.lowercase(Locale.getDefault()) }
        ))

        displayedApps.clear()
        displayedApps.addAll(rawApps)
        appAdapter.notifyDataSetChanged()
    }

    private fun saveAppOrder() {
        val prefKey = if (currentTab == Tab.FAVORITES) "app_order_fav" else "app_order_all"
        val orderString = displayedApps.joinToString(",") { it.packageName }
        prefs.edit().putString(prefKey, orderString).apply()
    }

    private fun isSystemIgnored(pkg: String, label: String): Boolean {
        val lowerPkg = pkg.lowercase(Locale.ROOT)
        val lowerLabel = label.lowercase(Locale.ROOT)

        // Hide headless ADB bridges, internal stubs, and OEM companion services lacking proper UI
        if (lowerPkg.contains("acbridge") || lowerLabel.contains("acbridge")) return true
        if (lowerPkg.contains("smartcenter") || lowerLabel.contains("smart center") || lowerLabel.contains("smart centre")) return true
        if (lowerPkg == "com.google.android.katniss") return true
        if (lowerPkg.startsWith("com.android.cts.")) return true

        return false
    }

    private fun launchApp(app: AppInfo) {
        try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(app.packageName, app.activityName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
            startActivity(intent)
        } catch (e: Exception) {
            val launchIntent = packageManager.getLaunchIntentForPackage(app.packageName)
            if (launchIntent != null) {
                startActivity(launchIntent)
            } else {
                Toast.makeText(this, "Не удалось открыть: ${app.label}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openSettings() {
        try {
            HomeInterceptorService.pauseForSettings()
            val intent = Intent(Settings.ACTION_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Не удалось открыть настройки", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAppMenuDialog(app: AppInfo, pos: Int) {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_app_menu)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        dialog.findViewById<ImageView>(R.id.dialogAppIcon).setImageDrawable(app.icon)
        dialog.findViewById<TextView>(R.id.dialogAppName).text = app.label

        // 1. Move
        dialog.findViewById<View>(R.id.btnMenuMove).setOnClickListener {
            dialog.dismiss()
            startMoveMode(pos)
        }

        // 2. Add/Remove Favorites (All Apps tab) / Hide from Favorites (Favorites tab)
        val btnAddFav = dialog.findViewById<View>(R.id.btnMenuAddFav)
        val btnHide = dialog.findViewById<View>(R.id.btnMenuHide)
        val btnHideApps = dialog.findViewById<View>(R.id.btnMenuHideApps)

        if (currentTab == Tab.FAVORITES) {
            btnAddFav.visibility = View.GONE
            btnHideApps.visibility = View.GONE
            btnHide.visibility = View.VISIBLE
            btnHide.setOnClickListener {
                dialog.dismiss()
                hideApp(app, pos)
            }
        } else {
            btnHide.visibility = View.GONE
            btnAddFav.visibility = View.VISIBLE
            btnHideApps.visibility = View.VISIBLE
            btnAddFav.setOnClickListener {
                dialog.dismiss()
                startFavEditMode(pos)
            }
            btnHideApps.setOnClickListener {
                dialog.dismiss()
                startHideEditMode(pos)
            }
        }

        // 3. Uninstall
        dialog.findViewById<View>(R.id.btnMenuUninstall).setOnClickListener {
            dialog.dismiss()
            uninstallApp(app)
        }

        // 4. Info / Properties (Bottom in both tabs)
        dialog.findViewById<View>(R.id.btnMenuInfo).setOnClickListener {
            dialog.dismiss()
            openAppDetails(app)
        }

        dialog.show()
    }

    private fun uninstallApp(app: AppInfo) {
        HomeInterceptorService.pauseForUpdate()

        // 1. Try explicit ACTION_UNINSTALL_PACKAGE or ACTION_DELETE with NEW_TASK
        @Suppress("DEPRECATION")
        val uninstallActions = listOf(Intent.ACTION_UNINSTALL_PACKAGE, Intent.ACTION_DELETE)
        val installerPackages = listOf(
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            null
        )

        for (action in uninstallActions) {
            for (instPkg in installerPackages) {
                try {
                    val intent = Intent(action, Uri.parse("package:${app.packageName}")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        putExtra(Intent.EXTRA_RETURN_RESULT, false)
                        if (instPkg != null) {
                            `package` = instPkg
                        }
                    }
                    if (intent.resolveActivity(packageManager) != null) {
                        startActivity(intent)
                        return
                    }
                } catch (_: Exception) {}
            }
        }

        // 2. Fallback: PackageInstaller.uninstall() API (with InstallReceiver handling STATUS_PENDING_USER_ACTION)
        try {
            val callbackIntent = Intent(this, InstallReceiver::class.java).apply {
                action = InstallReceiver.ACTION_UNINSTALL_STATUS
                `package` = packageName
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(this, app.packageName.hashCode(), callbackIntent, flags)
            packageManager.packageInstaller.uninstall(app.packageName, pendingIntent.intentSender)
            return
        } catch (_: Exception) {}

        // 3. Fallback: Open Application Details screen in Android TV Settings where "Uninstall" button is located
        openAppDetails(app)
    }

    private fun openAppDetails(app: AppInfo) {
        HomeInterceptorService.pauseForUpdate()
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${app.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "Не удалось открыть свойства: ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startFavEditMode(pos: Int) {
        isFavEditMode = true
        val hiddenSet = (prefs.getStringSet("hidden_packages", emptySet()) ?: emptySet()).toSet()
        appAdapter.hiddenPackages = hiddenSet
        appAdapter.isFavEditMode = true
        tvMoveHint.text = "⭐ ИЗБРАННОЕ: OK — выбрать / убрать | Назад — готово"
        tvMoveHint.visibility = View.VISIBLE
        appAdapter.notifyDataSetChanged()
        if (pos in displayedApps.indices) {
            rvApps.post {
                val vh = rvApps.findViewHolderForAdapterPosition(pos)
                vh?.itemView?.findViewById<View>(R.id.cardContainer)?.requestFocus()
            }
        }
    }

    private fun toggleFavoriteInEditMode(app: AppInfo, pos: Int) {
        val hiddenSet = (prefs.getStringSet("hidden_packages", emptySet()) ?: emptySet()).toMutableSet()
        if (hiddenSet.contains(app.packageName)) {
            hiddenSet.remove(app.packageName)
        } else {
            hiddenSet.add(app.packageName)
        }
        prefs.edit().putStringSet("hidden_packages", hiddenSet).apply()
        appAdapter.hiddenPackages = hiddenSet
        appAdapter.notifyItemChanged(pos)
        rvApps.post {
            val vh = rvApps.findViewHolderForAdapterPosition(pos)
            vh?.itemView?.findViewById<View>(R.id.cardContainer)?.requestFocus()
        }
    }

    private fun finishFavEditMode(focusPos: Int = -1) {
        if (!isFavEditMode) return
        isFavEditMode = false
        appAdapter.isFavEditMode = false
        tvMoveHint.visibility = View.GONE
        appAdapter.notifyDataSetChanged()
        if (focusPos in displayedApps.indices) {
            rvApps.post {
                val vh = rvApps.findViewHolderForAdapterPosition(focusPos)
                vh?.itemView?.findViewById<View>(R.id.cardContainer)?.requestFocus()
            }
        }
        Toast.makeText(this, "Избранное сохранено", Toast.LENGTH_SHORT).show()
    }

    private fun startHideEditMode(pos: Int) {
        isHideEditMode = true
        val globalHidden = (prefs.getStringSet("globally_hidden_packages", emptySet()) ?: emptySet()).toSet()
        appAdapter.globallyHiddenPackages = globalHidden
        appAdapter.isHideEditMode = true
        tvMoveHint.text = "🚫 СКРЫТЬ ПРИЛОЖЕНИЯ: OK — скрыть / вернуть | Назад — готово"
        tvMoveHint.visibility = View.VISIBLE
        loadAppsForCurrentTab()
        appAdapter.notifyDataSetChanged()
        if (pos in displayedApps.indices) {
            rvApps.post {
                val vh = rvApps.findViewHolderForAdapterPosition(pos)
                vh?.itemView?.findViewById<View>(R.id.cardContainer)?.requestFocus()
            }
        }
    }

    private fun toggleHideInEditMode(app: AppInfo, pos: Int) {
        val globalHidden = (prefs.getStringSet("globally_hidden_packages", emptySet()) ?: emptySet()).toMutableSet()
        val willHide = !globalHidden.contains(app.packageName)
        if (willHide) {
            globalHidden.add(app.packageName)
            // Try disabling package via root if available (non-blocking)
            tryDisablePackageSystem(app.packageName, true)
        } else {
            globalHidden.remove(app.packageName)
            tryDisablePackageSystem(app.packageName, false)
        }
        prefs.edit().putStringSet("globally_hidden_packages", globalHidden).apply()
        appAdapter.globallyHiddenPackages = globalHidden
        appAdapter.notifyItemChanged(pos)
        rvApps.post {
            val vh = rvApps.findViewHolderForAdapterPosition(pos)
            vh?.itemView?.findViewById<View>(R.id.cardContainer)?.requestFocus()
        }
    }

    private fun finishHideEditMode(focusPos: Int = -1) {
        if (!isHideEditMode) return
        isHideEditMode = false
        appAdapter.isHideEditMode = false
        tvMoveHint.visibility = View.GONE
        loadAppsForCurrentTab()
        if (focusPos in displayedApps.indices) {
            rvApps.post {
                val vh = rvApps.findViewHolderForAdapterPosition(focusPos)
                vh?.itemView?.findViewById<View>(R.id.cardContainer)?.requestFocus()
            }
        }
        Toast.makeText(this, "Список приложений обновлен", Toast.LENGTH_SHORT).show()
    }

    private fun tryDisablePackageSystem(pkg: String, disable: Boolean) {
        Thread {
            try {
                val cmd = if (disable) "pm disable-user --user 0 $pkg" else "pm enable $pkg"
                Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            } catch (_: Exception) {}
        }.start()
    }

    private fun hideApp(app: AppInfo, pos: Int) {
        val hiddenSet = (prefs.getStringSet("hidden_packages", emptySet()) ?: emptySet()).toMutableSet()
        hiddenSet.add(app.packageName)
        prefs.edit().putStringSet("hidden_packages", hiddenSet).apply()

        displayedApps.removeAt(pos)
        appAdapter.notifyItemRemoved(pos)
        saveAppOrder()
        Toast.makeText(this, "${app.label} скрыто из Избранного", Toast.LENGTH_SHORT).show()
    }

    private fun startMoveMode(pos: Int) {
        isMoveMode = true
        moveIndex = pos
        appAdapter.movingPosition = pos
        appAdapter.notifyItemChanged(pos)
        tvMoveHint.text = "РЕЖИМ ПЕРЕМЕЩЕНИЯ: стрелки для сдвига, OK для фиксации"
        tvMoveHint.visibility = View.VISIBLE
    }

    private fun finishMoveMode() {
        if (!isMoveMode) return
        isMoveMode = false
        val finalPos = moveIndex
        moveIndex = -1
        appAdapter.movingPosition = null
        tvMoveHint.visibility = View.GONE
        saveAppOrder()
        appAdapter.notifyDataSetChanged()
        if (finalPos in displayedApps.indices) {
            rvApps.post {
                val vh = rvApps.findViewHolderForAdapterPosition(finalPos)
                vh?.itemView?.findViewById<View>(R.id.cardContainer)?.requestFocus()
            }
        }
        Toast.makeText(this, "Позиция сохранена", Toast.LENGTH_SHORT).show()
    }

    // =========================================================================
    // Idle Screen Dimming & TV Sleep Standby
    // =========================================================================
    private fun getDimTimeoutMinutes(): Int = prefs.getInt("idle_dim_minutes", 1)
    private fun getDimPercent(): Int {
        val pct = prefs.getInt("idle_dim_percent", 20)
        return if (pct in dimPercentList) pct else 20
    }
    private fun getSleepTimeoutHours(): Int = prefs.getInt("sleep_timeout_hours", 3)
    private fun getShowNameDays(): Boolean = prefs.getBoolean("show_namedays", true)

    private fun formatDimMinutes(min: Int): String = when (min) {
        0 -> "Отключено"
        1 -> "1 мин"
        else -> "$min мин"
    }

    private fun formatDimPercent(pct: Int): String = when (pct) {
        20 -> "20% (по умолчанию)"
        30 -> "30%"
        50 -> "50%"
        else -> "20% (по умолчанию)"
    }

    private fun formatSleepHours(hours: Int): String = when (hours) {
        0 -> "Отключено"
        1 -> "1 час"
        2, 4 -> "$hours часа"
        3 -> "3 часа (по умолчанию)"
        else -> "$hours часов"
    }

    private fun dimScreen(fullBlack: Boolean = false) {
        if (isFinishing || isDestroyed || isMoveMode || isFavEditMode) return
        if (isDimmed && !fullBlack) return
        isDimmed = true

        val alpha = if (fullBlack) 1.0f else {
            val pct = getDimPercent()
            (1.0f - (pct / 100f)).coerceIn(0.1f, 0.95f)
        }

        idleDimOverlay.visibility = View.VISIBLE
        idleDimOverlay.animate()
            .alpha(alpha)
            .setDuration(1200)
            .start()

        try {
            val lp = window.attributes
            lp.screenBrightness = if (fullBlack) 0.0f else (getDimPercent() / 100f).coerceIn(0.05f, 1.0f)
            window.attributes = lp
        } catch (_: Exception) {}
    }

    private fun undimScreen() {
        if (!isDimmed) return
        isDimmed = false
        idleDimOverlay.animate()
            .alpha(0f)
            .setDuration(300)
            .withEndAction {
                if (!isDimmed) idleDimOverlay.visibility = View.GONE
            }
            .start()

        try {
            val lp = window.attributes
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = lp
        } catch (_: Exception) {}
    }

    // =========================================================================
    // Ambient OLED Screensaver (Dark Flowing Waves & Smooth Cross-Fade Clock)
    // =========================================================================
    private fun showScreensaver() {
        if (isFinishing || isDestroyed || isMoveMode || isFavEditMode || isScreensaverActive) return
        isScreensaverActive = true

        // Update weather subtitle if available
        try {
            val weatherStr = tvWeather.text?.toString() ?: ""
            val hasWeather = weatherStr.isNotEmpty() && !weatherStr.contains("Загрузка")
            screensaverWeatherTextA.text = if (hasWeather) weatherStr else ""
            screensaverWeatherTextA.visibility = if (hasWeather) View.VISIBLE else View.GONE
            screensaverWeatherTextB.text = if (hasWeather) weatherStr else ""
            screensaverWeatherTextB.visibility = if (hasWeather) View.VISIBLE else View.GONE
        } catch (_: Exception) {}

        // Center clock container A initially with full visibility, container B invisible
        isContainerAActive = true
        screensaverClockContainerA.translationX = 0f
        screensaverClockContainerA.translationY = 0f
        screensaverClockContainerA.alpha = 1.0f
        screensaverClockContainerB.alpha = 0f

        // Start living dark ethereal wave strands
        ambientWavesView.start()

        screensaverOverlay.alpha = 0f
        screensaverOverlay.visibility = View.VISIBLE
        screensaverOverlay.animate()
            .alpha(1.0f)
            .setDuration(900L)
            .start()

        screensaverDriftHandler.removeCallbacks(screensaverDriftRunnable)
        screensaverDriftHandler.postDelayed(screensaverDriftRunnable, 35_000L)
    }

    private fun hideScreensaver() {
        if (!isScreensaverActive) return
        isScreensaverActive = false
        screensaverDriftHandler.removeCallbacks(screensaverDriftRunnable)
        screensaverClockContainerA.animate().cancel()
        screensaverClockContainerB.animate().cancel()
        ambientWavesView.stop()

        screensaverOverlay.animate()
            .alpha(0f)
            .setDuration(250L)
            .withEndAction {
                if (!isScreensaverActive) {
                    screensaverOverlay.visibility = View.GONE
                }
            }
            .start()
    }

    private fun relocateScreensaverClock() {
        if (!isScreensaverActive || isFinishing || isDestroyed) return
        val root = screensaverOverlay

        val screenW = root.width.toFloat()
        val screenH = root.height.toFloat()
        if (screenW <= 100f || screenH <= 100f) return

        // 9 balanced, aesthetic anchor offsets from center (safe margins ~12-16% from edges)
        val positions = arrayOf(
            Pair(0f, 0f),                                        // Center
            Pair(0f, -screenH * 0.14f),                          // Upper Center
            Pair(0f, screenH * 0.13f),                           // Lower Center
            Pair(-screenW * 0.17f, -screenH * 0.04f),            // Left Center
            Pair(screenW * 0.17f, -screenH * 0.04f),             // Right Center
            Pair(-screenW * 0.15f, -screenH * 0.12f),            // Upper Left
            Pair(screenW * 0.15f, -screenH * 0.12f),             // Upper Right
            Pair(-screenW * 0.15f, screenH * 0.11f),             // Lower Left
            Pair(screenW * 0.15f, screenH * 0.11f)              // Lower Right
        )

        // Advance to a different position
        screensaverPosIndex = (screensaverPosIndex + 1 + (Math.random() * (positions.size - 2)).toInt()) % positions.size
        val target = positions[screensaverPosIndex]

        val outgoing = if (isContainerAActive) screensaverClockContainerA else screensaverClockContainerB
        val incoming = if (isContainerAActive) screensaverClockContainerB else screensaverClockContainerA
        isContainerAActive = !isContainerAActive

        // Prepare incoming container at new position with alpha 0
        incoming.translationX = target.first
        incoming.translationY = target.second
        incoming.alpha = 0f

        // True simultaneous 3.0s cinematic cross-dissolve: outgoing fades out, incoming fades in
        outgoing.animate()
            .alpha(0f)
            .setDuration(3000L)
            .setInterpolator(android.view.animation.AccelerateDecelerateInterpolator())
            .start()

        incoming.animate()
            .alpha(1.0f)
            .setDuration(3000L)
            .setInterpolator(android.view.animation.AccelerateDecelerateInterpolator())
            .start()
    }

    private fun putTvToSleep() {
        if (isFinishing || isDestroyed) return

        // 1. Dim screen to total black first to preserve display and prevent flicker
        dimScreen(fullBlack = true)

        // 2. Global Accessibility Action: Lock Screen / Standby
        if (HomeInterceptorService.putToSleep()) {
            return
        }

        // 3. Fallback: input keyevent 223 (KEYCODE_SLEEP)
        try {
            Runtime.getRuntime().exec("input keyevent 223")
            return
        } catch (_: Exception) {}

        // 4. Fallback: input keyevent 26 (KEYCODE_POWER)
        try {
            Runtime.getRuntime().exec("input keyevent 26")
        } catch (_: Exception) {}
    }

    private fun tryAutoEnableAccessibility() {
        if (HomeInterceptorService.isServiceActive()) return
        try {
            val current = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
            val myService = "$packageName/${HomeInterceptorService::class.java.canonicalName}"
            if (!current.contains(myService)) {
                val updated = if (current.isEmpty()) myService else "$current:$myService"
                Settings.Secure.putString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, updated)
                Settings.Secure.putInt(contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
                Log.i("GIN-Launcher", "Auto-enabled HomeInterceptorService via secure settings")
            }
        } catch (_: Exception) {}

        try {
            Runtime.getRuntime().exec(arrayOf(
                "su", "-c",
                "appops set $packageName ACCESS_RESTRICTED_SETTINGS allow && settings put secure enabled_accessibility_services com.gincz.ginlauncher/com.gincz.ginlauncher.HomeInterceptorService && settings put secure accessibility_enabled 1"
            ))
        } catch (_: Exception) {}
    }

    private fun showPowerMenuDialog() {
        val options = arrayOf(
            "🔄  Перезагрузить ТВ",
            "Выключить ТВ"
        )
        AlertDialog.Builder(this)
            .setTitle("Управление питанием")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> executeReboot()
                    1 -> executePowerOff()
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun executeReboot() {
        tryAutoEnableAccessibility()

        // 1. Try native system Power Dialog first
        if (HomeInterceptorService.showPowerDialog()) {
            return
        }

        // 2. Open native Android TV About / Restart dialog where PowerManager.reboot is properly invoked
        try {
            HomeInterceptorService.pauseForSettings()
            val aboutIntent = Intent().apply {
                component = ComponentName("com.android.tv.settings", "com.android.tv.settings.about.AboutActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(aboutIntent)
            Toast.makeText(this, "Выберите «Перезагрузить» в меню", Toast.LENGTH_SHORT).show()
            return
        } catch (_: Exception) {}

        Toast.makeText(this, "🔄 Перезагрузка...", Toast.LENGTH_SHORT).show()

        // 3. Try root / su reboot
        try {
            Runtime.getRuntime().exec(arrayOf("su", "-c", "reboot"))
        } catch (_: Exception) {}

        // 4. Try PowerManager reboot
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.reboot(null)
        } catch (_: Exception) {}
    }

    private fun executePowerOff() {
        tryAutoEnableAccessibility()

        // 1. Try native system Power Dialog first
        if (HomeInterceptorService.showPowerDialog()) {
            return
        }

        Toast.makeText(this, "⏻ Выключение...", Toast.LENGTH_SHORT).show()

        // 2. Try root / su shutdown
        try {
            Runtime.getRuntime().exec(arrayOf("su", "-c", "reboot -p"))
        } catch (_: Exception) {}

        // 3. Fallback: Deep Standby / Lock Screen via Accessibility
        if (!HomeInterceptorService.putToSleep()) {
            dimScreen(fullBlack = true)
        }
    }

    private fun showAccessibilityOrSettingsPrompt(forReboot: Boolean) {
        val actionName = if (forReboot) "перезагрузки" else "выключения"
        AlertDialog.Builder(this)
            .setTitle("Управление питанием")
            .setMessage("Для $actionName с пульта требуется включить службу GIN-TV-Launcher в Спец. возможностях ТВ.")
            .setPositiveButton("Включить службу") { _, _ ->
                tryAutoEnableAccessibility()
                try {
                    HomeInterceptorService.pauseForSettings()
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    startActivity(intent)
                    Toast.makeText(this, "Включите GIN-TV-Launcher в списке служб", Toast.LENGTH_LONG).show()
                } catch (_: Exception) {
                    openSettings()
                }
            }
            .setNeutralButton("Настройки ТВ") { _, _ ->
                try {
                    HomeInterceptorService.pauseForSettings()
                    val intent = Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    startActivity(intent)
                } catch (_: Exception) {
                    openSettings()
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun ensureStockLauncherSafety() {
        try {
            val state = packageManager.getApplicationEnabledSetting("com.google.android.tvlauncher")
            if (state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER) {
                Log.w("GIN-Launcher", "CRITICAL: com.google.android.tvlauncher is DISABLED! Re-enabling for Google Cast safety...")
                try {
                    Runtime.getRuntime().exec(arrayOf("su", "-c", "pm enable com.google.android.tvlauncher"))
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    private fun resetIdleTimers() {
        idleHandler.removeCallbacks(dimRunnable)
        idleHandler.removeCallbacks(sleepRunnable)

        if (!isFinishing && !isDestroyed) {
            val dimMinutes = getDimTimeoutMinutes()
            if (dimMinutes > 0) {
                idleHandler.postDelayed(dimRunnable, dimMinutes * 60 * 1000L)
            }

            val sleepHours = getSleepTimeoutHours()
            if (sleepHours > 0) {
                idleHandler.postDelayed(sleepRunnable, sleepHours * 60 * 60 * 1000L)
            }
        }
    }

    private fun showLauncherSettingsDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_launcher_settings)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val btnAndroid = dialog.findViewById<View>(R.id.btnSettingAndroid)
        val btnPowerMenu = dialog.findViewById<View>(R.id.btnSettingPowerMenu)
        val btnAutostart = dialog.findViewById<View>(R.id.btnSettingAutostart)
        val tvAutostartVal = dialog.findViewById<TextView>(R.id.tvSettingAutostartVal)
        val btnClockFormat = dialog.findViewById<View>(R.id.btnSettingClockFormat)
        val tvClockFormatVal = dialog.findViewById<TextView>(R.id.tvSettingClockFormatVal)
        val btnNetworkSpeed = dialog.findViewById<View>(R.id.btnSettingNetworkSpeed)
        val btnClearCache = dialog.findViewById<View>(R.id.btnSettingClearCache)
        val btnRemoteButtons = dialog.findViewById<View>(R.id.btnSettingRemoteButtons)
        val tvRemoteButtonsVal = dialog.findViewById<TextView>(R.id.tvSettingRemoteButtonsVal)
        val btnDimTimeout = dialog.findViewById<View>(R.id.btnSettingDimTimeout)
        val tvDimTimeoutVal = dialog.findViewById<TextView>(R.id.tvSettingDimTimeoutVal)
        val btnDimPercent = dialog.findViewById<View>(R.id.btnSettingDimPercent)
        val tvDimPercentVal = dialog.findViewById<TextView>(R.id.tvSettingDimPercentVal)
        val btnSleepTimeout = dialog.findViewById<View>(R.id.btnSettingSleepTimeout)
        val tvSleepTimeoutVal = dialog.findViewById<TextView>(R.id.tvSettingSleepTimeoutVal)
        val btnWallpaper = dialog.findViewById<View>(R.id.btnSettingWallpaper)
        val tvWallpaperVal = dialog.findViewById<TextView>(R.id.tvSettingWallpaperVal)
        val btnNameDays = dialog.findViewById<View>(R.id.btnSettingNameDays)
        val tvNameDaysVal = dialog.findViewById<TextView>(R.id.tvSettingNameDaysVal)
        val btnLanguage = dialog.findViewById<View>(R.id.btnSettingLanguage)
        val tvLanguageVal = dialog.findViewById<TextView>(R.id.tvSettingLanguageVal)
        val btnAdFilter = dialog.findViewById<View>(R.id.btnSettingAdFilter)
        val tvAdFilterVal = dialog.findViewById<TextView>(R.id.tvSettingAdFilterVal)
        val btnResetAll = dialog.findViewById<View>(R.id.btnSettingResetAll)
        val btnUpdate = dialog.findViewById<View>(R.id.btnSettingUpdate)
        val tvVersion = dialog.findViewById<TextView>(R.id.tvSettingVersion)

        // Populate initial labels
        val configuredButtons = RemoteKeyMapper.getConfiguredCount(this)
        tvRemoteButtonsVal.text = if (configuredButtons > 0) getString(R.string.setting_configured_fmt, configuredButtons) else getString(R.string.setting_configure)
        tvDimTimeoutVal.text = formatDimMinutes(getDimTimeoutMinutes())
        tvDimPercentVal.text = formatDimPercent(getDimPercent())
        tvSleepTimeoutVal.text = formatSleepHours(getSleepTimeoutHours())
        tvWallpaperVal.text = wallpaperManager.getSelectedCategoriesLabel()
        tvNameDaysVal.text = if (getShowNameDays()) getString(R.string.setting_show) else getString(R.string.setting_hidden)
        tvAutostartVal.text = getAutostartLabel(getAutostartPackage())
        tvClockFormatVal.text = getClockFormatLabel()
        tvLanguageVal.text = LanguageManager.getDisplayName(LanguageManager.getLanguage(this))

        val isAdFilterOn = isAdGuardDnsActive()
        tvAdFilterVal.text = if (isAdFilterOn) getString(R.string.setting_on) else getString(R.string.setting_off)
        tvAdFilterVal.setTextColor(if (isAdFilterOn) ContextCompat.getColor(this, R.color.accent_cyan) else ContextCompat.getColor(this, R.color.text_secondary))
        tvVersion.text = "🔄  GIN-Launcher ${updateManager.getCurrentVersionName()}"

        // 1. Android Settings
        btnAndroid.setOnClickListener {
            dialog.dismiss()
            openSettings()
        }

        // Reboot & Power Off (Единая кнопка меню питания - сразу нативный диалог ТВ)
        btnPowerMenu.setOnClickListener {
            dialog.dismiss()
            tryAutoEnableAccessibility()
            if (!HomeInterceptorService.showPowerDialog()) {
                showPowerMenuDialog()
            }
        }

        // Language Switcher (EN / RU / CS — persisted in SharedPreferences across updates)
        btnLanguage.setOnClickListener {
            showLanguagePickerDialog {
                dialog.dismiss()
                recreate()
            }
        }

        // 1.5 Remote Control Buttons Remapping (4 programmable slots)
        btnRemoteButtons.setOnClickListener {
            showRemoteButtonsDialog {
                val count = RemoteKeyMapper.getConfiguredCount(this)
                tvRemoteButtonsVal.text = if (count > 0) getString(R.string.setting_configured_fmt, count) else getString(R.string.setting_configure)
            }
        }

        // Вариант В: Автостарт приложения
        btnAutostart.setOnClickListener {
            showAutostartPickerDialog {
                tvAutostartVal.text = getAutostartLabel(getAutostartPackage())
            }
        }

        // Вариант Д: Формат часов
        btnClockFormat.setOnClickListener {
            showClockFormatDialog {
                tvClockFormatVal.text = getClockFormatLabel()
            }
        }

        // Вариант Г: Диагностика сети / Скорость
        btnNetworkSpeed.setOnClickListener {
            dialog.dismiss()
            val launchIntent = packageManager.getLaunchIntentForPackage("com.gincz.speedtest")
            if (launchIntent != null) {
                startActivity(launchIntent)
            } else {
                showInstallGinIpDialog()
            }
        }

        // Очистка памяти / кэша
        btnClearCache.setOnClickListener {
            cleanMemory()
        }

        // 2. Dimming Timeout cycle [1, 2, 3, 5, 10, 0]
        btnDimTimeout.setOnClickListener {
            val current = getDimTimeoutMinutes()
            val nextIdx = (dimMinutesList.indexOf(current) + 1) % dimMinutesList.size
            val nextVal = dimMinutesList[nextIdx]
            prefs.edit().putInt("idle_dim_minutes", nextVal).apply()
            tvDimTimeoutVal.text = formatDimMinutes(nextVal)
            resetIdleTimers()
        }

        // 3. Dimming Brightness Percent cycle [20, 30, 50]
        btnDimPercent.setOnClickListener {
            val current = getDimPercent()
            val currentIdx = dimPercentList.indexOf(current).let { if (it >= 0) it else 0 }
            val nextIdx = (currentIdx + 1) % dimPercentList.size
            val nextVal = dimPercentList[nextIdx]
            prefs.edit().putInt("idle_dim_percent", nextVal).apply()
            tvDimPercentVal.text = formatDimPercent(nextVal)
        }

        // 4. TV Sleep Timeout cycle [1, 2, 3, 4, 5, 6, 0]
        btnSleepTimeout.setOnClickListener {
            val current = getSleepTimeoutHours()
            val nextIdx = (sleepHoursList.indexOf(current) + 1) % sleepHoursList.size
            val nextVal = sleepHoursList[nextIdx]
            prefs.edit().putInt("sleep_timeout_hours", nextVal).apply()
            tvSleepTimeoutVal.text = formatSleepHours(nextVal)
            resetIdleTimers()
        }

        // 5. Wallpaper Category Picker
        btnWallpaper.setOnClickListener {
            showWallpaperPickerDialog(tvWallpaperVal)
        }

        // 6. Name Days / Svátek visibility toggle
        btnNameDays.setOnClickListener {
            val nextVal = !getShowNameDays()
            prefs.edit().putBoolean("show_namedays", nextVal).apply()
            tvNameDaysVal.text = if (nextVal) getString(R.string.setting_show) else getString(R.string.setting_hidden)
            layoutNameDays.visibility = if (nextVal) View.VISIBLE else View.GONE
        }

        // 6.5. Ad Filter (Native System Private DNS via DoT) toggle
        btnAdFilter.setOnClickListener {
            val currentlyActive = isAdGuardDnsActive()
            val newActive = !currentlyActive
            setAdGuardDnsActive(newActive)
            tvAdFilterVal.text = if (newActive) getString(R.string.setting_on) else getString(R.string.setting_off)
            tvAdFilterVal.setTextColor(if (newActive) ContextCompat.getColor(this, R.color.accent_cyan) else ContextCompat.getColor(this, R.color.text_secondary))
            val msg = if (newActive) getString(R.string.ad_filter_on_toast) else getString(R.string.ad_filter_off_toast)
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        // 7. Launcher Version & Update Check
        // Reset layout & hidden apps (preserves chosen language)
        btnResetAll?.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_reset_title))
                .setMessage(getString(R.string.dialog_reset_message))
                .setPositiveButton(getString(R.string.setting_reset_all)) { _, _ ->
                    val globalHidden = prefs.getStringSet("globally_hidden_packages", emptySet()) ?: emptySet()
                    Thread {
                        for (pkg in globalHidden) {
                            try {
                                Runtime.getRuntime().exec(arrayOf("su", "-c", "pm enable $pkg"))
                            } catch (_: Exception) {}
                        }
                    }.start()
                    prefs.edit()
                        .remove("globally_hidden_packages")
                        .remove("hidden_packages")
                        .remove("app_order_fav")
                        .remove("app_order_all")
                        .apply()
                    dialog.dismiss()
                    loadAppsForCurrentTab()
                    Toast.makeText(this, getString(R.string.dialog_reset_done), Toast.LENGTH_LONG).show()
                }
                .setNegativeButton(getString(R.string.dialog_cancel), null)
                .show()
        }

        btnUpdate.setOnClickListener {
            dialog.dismiss()
            updateManager.checkNow()
        }

        dialog.show()
    }

    // =========================================================================
    // Language Switcher Helpers (v058)
    // =========================================================================
    private fun showLanguagePickerDialog(onChanged: () -> Unit) {
        val codes = LanguageManager.supportedCodes
        val labels = LanguageManager.getDisplayNames()
        val currentCode = LanguageManager.getLanguage(this)
        val checkedItem = codes.indexOf(currentCode).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.language_dialog_title))
            .setSingleChoiceItems(labels, checkedItem) { dlg, which ->
                val selectedCode = codes[which]
                if (selectedCode != currentCode) {
                    LanguageManager.setLanguage(this, selectedCode)
                    val localizedCtx = LanguageManager.wrapContext(this)
                    Toast.makeText(
                        localizedCtx,
                        localizedCtx.getString(R.string.language_switched, labels[which]),
                        Toast.LENGTH_SHORT
                    ).show()
                    dlg.dismiss()
                    onChanged()
                } else {
                    dlg.dismiss()
                }
            }
            .setNegativeButton(getString(R.string.dialog_cancel), null)
            .show()
    }

    // =========================================================================
    // Autostart App Helpers (v039)
    // =========================================================================
    private fun getAutostartPackage(): String = prefs.getString("autostart_package", "") ?: ""

    private fun setAutostartPackage(pkg: String) {
        prefs.edit().putString("autostart_package", pkg).apply()
    }

    private fun getAutostartLabel(pkg: String): String {
        return when (pkg) {
            "com.gincz.gintv" -> "GIN-TV"
            "cz.gin.cinema" -> "GIN-Cinema"
            "cz.gin.tube" -> "GIN-Tube"
            "org.smarttube.stable" -> "SmartTube"
            "" -> getString(R.string.setting_off)
            else -> {
                try {
                    val ai = packageManager.getApplicationInfo(pkg, 0)
                    packageManager.getApplicationLabel(ai).toString()
                } catch (_: Exception) {
                    pkg
                }
            }
        }
    }

    private fun showAutostartPickerDialog(onSelected: () -> Unit) {
        val options = arrayOf(
            getString(R.string.autostart_off_desktop),
            "GIN-TV",
            "GIN-Cinema",
            "GIN-Tube",
            "SmartTube",
            getString(R.string.autostart_other_app)
        )
        val currentPkg = getAutostartPackage()
        val checkedItem = when (currentPkg) {
            "" -> 0
            "com.gincz.gintv" -> 1
            "cz.gin.cinema" -> 2
            "cz.gin.tube" -> 3
            "org.smarttube.stable" -> 4
            else -> -1
        }

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.autostart_title))
            .setSingleChoiceItems(options, checkedItem) { dlg, which ->
                when (which) {
                    0 -> {
                        setAutostartPackage("")
                        onSelected()
                        dlg.dismiss()
                        Toast.makeText(this, getString(R.string.autostart_disabled_toast), Toast.LENGTH_SHORT).show()
                    }
                    1 -> {
                        setAutostartPackage("com.gincz.gintv")
                        onSelected()
                        dlg.dismiss()
                        Toast.makeText(this, getString(R.string.autostart_set_toast, "GIN-TV"), Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        setAutostartPackage("cz.gin.cinema")
                        onSelected()
                        dlg.dismiss()
                        Toast.makeText(this, getString(R.string.autostart_set_toast, "GIN-Cinema"), Toast.LENGTH_SHORT).show()
                    }
                    3 -> {
                        setAutostartPackage("cz.gin.tube")
                        onSelected()
                        dlg.dismiss()
                        Toast.makeText(this, getString(R.string.autostart_set_toast, "GIN-Tube"), Toast.LENGTH_SHORT).show()
                    }
                    4 -> {
                        setAutostartPackage("org.smarttube.stable")
                        onSelected()
                        dlg.dismiss()
                        Toast.makeText(this, getString(R.string.autostart_set_toast, "SmartTube"), Toast.LENGTH_SHORT).show()
                    }
                    5 -> {
                        dlg.dismiss()
                        showAllAppsAutostartPicker(onSelected)
                    }
                }
            }
            .setNegativeButton(getString(R.string.dialog_cancel), null)
            .show()
    }

    private fun showAllAppsAutostartPicker(onSelected: () -> Unit) {
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val tvIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        }
        val resolveList = (pm.queryIntentActivities(mainIntent, 0) + pm.queryIntentActivities(tvIntent, 0))
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase(Locale.getDefault()) }

        val names = resolveList.map { it.loadLabel(pm).toString() }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Выберите приложение для автозапуска")
            .setItems(names) { _, idx ->
                val selected = resolveList[idx]
                setAutostartPackage(selected.activityInfo.packageName)
                onSelected()
                Toast.makeText(this, "Автозапуск: ${names[idx]}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun triggerAutostartIfNeeded() {
        if (hasAutostartTriggered) return
        hasAutostartTriggered = true
        val pkg = getAutostartPackage()
        if (pkg.isNotEmpty()) {
            CoroutineScope(Dispatchers.Main).launch {
                delay(1500)
                try {
                    val intent = packageManager.getLaunchIntentForPackage(pkg)
                    if (intent != null) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(intent)
                    }
                } catch (e: Exception) {
                    Log.e("MainActivity", "Autostart error for $pkg", e)
                }
            }
        }
    }

    // =========================================================================
    // Clock Format Helpers (v039)
    // =========================================================================
    private fun getClockFormat(): String = prefs.getString("clock_format", "24h") ?: "24h"

    private fun setClockFormat(format: String) {
        prefs.edit().putString("clock_format", format).apply()
    }

    private fun getClockFormatLabel(): String {
        return when (getClockFormat()) {
            "seconds" -> "Секунды (ЧЧ:ММ:СС)"
            "12h" -> "12ч (ЧЧ:ММ AM/PM)"
            else -> "24ч (ЧЧ:ММ)"
        }
    }

    private fun applyClockFormat() {
        try {
            val clockView = findViewById<TextClock>(R.id.clockView) ?: return
            val ssClockViewA = findViewById<TextClock>(R.id.screensaverClockViewA)
            val ssClockViewB = findViewById<TextClock>(R.id.screensaverClockViewB)
            val layoutDateWeather = findViewById<LinearLayout>(R.id.layoutDateWeather)
            val rightInfoContainer = findViewById<LinearLayout>(R.id.rightInfoContainer)
            val isSeconds = getClockFormat() == "seconds"

            // Adjust clock font size: -10% for seconds format (32sp * 0.9 = 28.8sp)
            clockView.setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                if (isSeconds) 28.8f else 32.0f
            )

            // Adjust spacing to the left of the clock:
            // Default marginEnd is 16dp; when seconds, reduced by 2x to 8dp
            layoutDateWeather?.let { ldw ->
                (ldw.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                    val density = resources.displayMetrics.density
                    val marginEndDp = if (isSeconds) 8 else 16
                    lp.marginEnd = (marginEndDp * density).toInt()
                    ldw.layoutParams = lp
                }
            }

            // Adjust spacing to the right of the clock (distance to right screen edge):
            // Default distance is 24dp (from parent padding); when seconds, reduced by 2x to 12dp
            rightInfoContainer?.let { ric ->
                (ric.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                    val density = resources.displayMetrics.density
                    val marginEndDp = if (isSeconds) -12 else 0
                    lp.marginEnd = (marginEndDp * density).toInt()
                    ric.layoutParams = lp
                }
            }

            when (getClockFormat()) {
                "seconds" -> {
                    clockView.format24Hour = "HH:mm:ss"
                    clockView.format12Hour = "hh:mm:ss a"
                    ssClockViewA?.format24Hour = "HH:mm:ss"
                    ssClockViewA?.format12Hour = "hh:mm:ss a"
                    ssClockViewB?.format24Hour = "HH:mm:ss"
                    ssClockViewB?.format12Hour = "hh:mm:ss a"
                }
                "12h" -> {
                    clockView.format24Hour = "hh:mm a"
                    clockView.format12Hour = "hh:mm a"
                    ssClockViewA?.format24Hour = "hh:mm a"
                    ssClockViewA?.format12Hour = "hh:mm a"
                    ssClockViewB?.format24Hour = "hh:mm a"
                    ssClockViewB?.format12Hour = "hh:mm a"
                }
                else -> {
                    clockView.format24Hour = "HH:mm"
                    clockView.format12Hour = "hh:mm a"
                    ssClockViewA?.format24Hour = "HH:mm"
                    ssClockViewA?.format12Hour = "hh:mm a"
                    ssClockViewB?.format24Hour = "HH:mm"
                    ssClockViewB?.format12Hour = "hh:mm a"
                }
            }
        } catch (_: Exception) {}
    }

    private fun showClockFormatDialog(onSelected: () -> Unit) {
        val options = arrayOf(
            "Классический 24ч (ЧЧ:ММ)",
            "С секундами (ЧЧ:ММ:СС)",
            "12-часовой (ЧЧ:ММ AM/PM)"
        )
        val current = getClockFormat()
        val checked = when (current) {
            "seconds" -> 1
            "12h" -> 2
            else -> 0
        }

        AlertDialog.Builder(this)
            .setTitle("⏰ Формат часов в шапке")
            .setSingleChoiceItems(options, checked) { dlg, which ->
                val chosen = when (which) {
                    1 -> "seconds"
                    2 -> "12h"
                    else -> "24h"
                }
                setClockFormat(chosen)
                applyClockFormat()
                onSelected()
                dlg.dismiss()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun isAdGuardDnsActive(): Boolean {
        return try {
            val mode = Settings.Global.getString(contentResolver, "private_dns_mode")
            val spec = Settings.Global.getString(contentResolver, "private_dns_specifier")
            mode == "hostname" && spec?.contains("adguard", ignoreCase = true) == true
        } catch (e: Exception) {
            val prefs = getSharedPreferences("gin_launcher_dns_state", Context.MODE_PRIVATE)
            prefs.getBoolean("adguard_enabled", false)
        }
    }

    private fun setAdGuardDnsActive(enabled: Boolean) {
        try {
            if (enabled) {
                Settings.Global.putString(contentResolver, "private_dns_mode", "hostname")
                Settings.Global.putString(contentResolver, "private_dns_specifier", ADGUARD_DNS_HOST)
            } else {
                Settings.Global.putString(contentResolver, "private_dns_mode", "off")
                Settings.Global.putString(contentResolver, "private_dns_specifier", "")
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Failed to toggle Private DNS directly: ${e.message}")
        }
        try {
            val prefs = getSharedPreferences("gin_launcher_dns_state", Context.MODE_PRIVATE)
            prefs.edit().putBoolean("adguard_enabled", enabled).apply()
        } catch (_: Exception) {}
    }



    private fun showWallpaperPickerDialog(tvLabel: TextView) {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_wallpaper_picker)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val pendingSelection = wallpaperManager.getSelectedCategories().toMutableSet()

        val catItems = listOf(
            Triple(R.id.wpCatNature, "nature", "🌲  Природа"),
            Triple(R.id.wpCatFlowers, "flowers", "🌸  Цветы"),
            Triple(R.id.wpCatSpace, "space", "🌌  Космос"),
            Triple(R.id.wpCatEarth, "earth", "🌍  Земля"),
            Triple(R.id.wpCatAbstract, "abstract", "🎨  Абстракция"),
            Triple(R.id.wpCatNaruto, "naruto", "🍥  Наруто"),
            Triple(R.id.wpCatCities, "cities", "🏙️  Города"),
            Triple(R.id.wpCatOcean, "ocean", "🌊  Океан"),
            Triple(R.id.wpCatCars, "cars", "🚗  Автомобили"),
            Triple(R.id.wpCatAnimals, "animals", "🦁  Животные"),
            Triple(R.id.wpCatProcedural, "procedural", "🖥️  Градиенты (Оригинал)")
        )

        val btnRandomAll = dialog.findViewById<TextView>(R.id.wpCatRandom)
        val btnApply = dialog.findViewById<TextView>(R.id.btnWallpaperApply)

        fun refreshUi() {
            for ((viewId, catKey, baseTitle) in catItems) {
                val tv = dialog.findViewById<TextView>(viewId) ?: continue
                val isSelected = catKey in pendingSelection
                tv.text = if (isSelected) "☑  $baseTitle" else "☐  $baseTitle"
                tv.setTextColor(
                    when {
                        isSelected && catKey == "naruto" -> Color.parseColor("#FF9100")
                        isSelected -> Color.parseColor("#00E5FF")
                        else -> Color.parseColor("#B3FFFFFF")
                    }
                )
            }
            val allPhotoSelected = pendingSelection.containsAll(WallpaperManager.PHOTO_CATEGORY_KEYS)
            btnRandomAll?.text = if (allPhotoSelected) {
                "☑  🎲  Все фото-категории"
            } else {
                "☐  🎲  Выбрать все категории"
            }
            btnRandomAll?.setTextColor(
                if (allPhotoSelected) Color.parseColor("#00E5FF") else Color.WHITE
            )
            btnApply?.text = "✓  Применить (${pendingSelection.size}) и обновить обои"
        }

        for ((viewId, catKey, _) in catItems) {
            dialog.findViewById<TextView>(viewId)?.setOnClickListener {
                if (catKey in pendingSelection) {
                    if (pendingSelection.size <= 1) {
                        Toast.makeText(this, "Выберите хотя бы одну категорию", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    pendingSelection.remove(catKey)
                } else {
                    pendingSelection.add(catKey)
                }
                refreshUi()
            }
        }

        btnRandomAll?.setOnClickListener {
            if (pendingSelection.containsAll(WallpaperManager.PHOTO_CATEGORY_KEYS)) {
                pendingSelection.clear()
                pendingSelection.add("space")
            } else {
                pendingSelection.addAll(WallpaperManager.PHOTO_CATEGORY_KEYS)
            }
            refreshUi()
        }

        btnApply?.setOnClickListener {
            dialog.dismiss()
            wallpaperManager.setSelectedCategories(pendingSelection)
            val label = wallpaperManager.getSelectedCategoriesLabel()
            tvLabel.text = label
            Toast.makeText(this, "Обои: $label", Toast.LENGTH_SHORT).show()
        }

        refreshUi()
        dialog.show()
    }

    // =========================================================================
    // Remote Control Buttons Remapping (4 Slots + Kill Background Apps)
    // =========================================================================
    private fun showRemoteButtonsDialog(onUpdated: () -> Unit) {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_remote_buttons)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val btnAccStatus = dialog.findViewById<View>(R.id.btnAccessibilityStatus)
        val tvAccStatusVal = dialog.findViewById<TextView>(R.id.tvAccessibilityStatusVal)

        val slotViews = listOf(
            Triple(1, dialog.findViewById<View>(R.id.btnRemoteSlot1), Pair(dialog.findViewById<TextView>(R.id.tvRemoteSlot1Key), dialog.findViewById<TextView>(R.id.tvRemoteSlot1App))),
            Triple(2, dialog.findViewById<View>(R.id.btnRemoteSlot2), Pair(dialog.findViewById<TextView>(R.id.tvRemoteSlot2Key), dialog.findViewById<TextView>(R.id.tvRemoteSlot2App))),
            Triple(3, dialog.findViewById<View>(R.id.btnRemoteSlot3), Pair(dialog.findViewById<TextView>(R.id.tvRemoteSlot3Key), dialog.findViewById<TextView>(R.id.tvRemoteSlot3App))),
            Triple(4, dialog.findViewById<View>(R.id.btnRemoteSlot4), Pair(dialog.findViewById<TextView>(R.id.tvRemoteSlot4Key), dialog.findViewById<TextView>(R.id.tvRemoteSlot4App)))
        )

        val btnKillOthers = dialog.findViewById<View>(R.id.btnRemoteKillOthersToggle)
        val tvKillOthersVal = dialog.findViewById<TextView>(R.id.tvRemoteKillOthersVal)
        val btnClose = dialog.findViewById<View>(R.id.btnRemoteDialogClose)

        fun refreshUI() {
            val isAccActive = HomeInterceptorService.isServiceActive()
            if (isAccActive) {
                tvAccStatusVal.text = "Активен ✓"
                tvAccStatusVal.setTextColor(Color.parseColor("#00E676"))
            } else {
                tvAccStatusVal.text = "Включить в Спец. возможностях ➔"
                tvAccStatusVal.setTextColor(Color.parseColor("#FFD600"))
            }

            for ((slot, _, labels) in slotViews) {
                val (tvKey, tvApp) = labels
                val m = RemoteKeyMapper.getMapping(this, slot)
                if (m.targetPackage.isNotEmpty() && (m.keyCode != 0 || m.scanCode != 0 || m.interceptedPackage.isNotEmpty())) {
                    tvKey.text = "Кнопка: ${m.keyLabel}"
                    tvApp.text = "🚀 ${m.targetLabel}"
                    tvApp.setTextColor(Color.parseColor("#00E5FF"))
                } else {
                    tvKey.text = "Нажмите OK для записи кнопки"
                    tvApp.text = "Не назначено"
                    tvApp.setTextColor(Color.parseColor("#80FFFFFF"))
                }
            }

            val killEnabled = RemoteKeyMapper.isKillOthersGlobalEnabled(this)
            tvKillOthersVal.text = if (killEnabled) "ВКЛ (Очистка RAM)" else "ВЫКЛ"
            tvKillOthersVal.setTextColor(if (killEnabled) Color.parseColor("#00E676") else Color.parseColor("#FF5252"))
            onUpdated()
        }

        refreshUI()

        btnAccStatus.setOnClickListener {
            try {
                // Attempt automatic root enabling first if available
                Runtime.getRuntime().exec(arrayOf(
                    "su", "-c",
                    "settings put secure enabled_accessibility_services com.gincz.ginlauncher/com.gincz.ginlauncher.HomeInterceptorService && settings put secure accessibility_enabled 1"
                ))
            } catch (_: Exception) {}

            try {
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivity(intent)
                Toast.makeText(this, "Включите службу GIN-TV-Launcher в Специальных возможностях", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                openSettings()
            }
        }

        for ((slot, btnView, _) in slotViews) {
            btnView.setOnClickListener {
                showKeyCaptureDialog(slot) {
                    refreshUI()
                }
            }
            btnView.setOnLongClickListener {
                RemoteKeyMapper.clearMapping(this, slot)
                refreshUI()
                Toast.makeText(this, "Кнопка $slot сброшена", Toast.LENGTH_SHORT).show()
                true
            }
        }

        btnKillOthers.setOnClickListener {
            val next = !RemoteKeyMapper.isKillOthersGlobalEnabled(this)
            RemoteKeyMapper.setKillOthersGlobalEnabled(this, next)
            refreshUI()
        }

        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        dialog.setOnDismissListener {
            onUpdated()
        }

        dialog.show()
    }

    private fun showKeyCaptureDialog(slot: Int, onCapturedAndSaved: () -> Unit) {
        val captureDialog = Dialog(this)
        captureDialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        captureDialog.setContentView(R.layout.dialog_key_capture)
        captureDialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val tvTitle = captureDialog.findViewById<TextView>(R.id.tvCaptureTitle)
        val btnClear = captureDialog.findViewById<View>(R.id.btnCaptureClearSlot)
        val btnCancel = captureDialog.findViewById<View>(R.id.btnCaptureCancel)

        tvTitle.text = RemoteKeyMapper.getSlotColorIndicator(slot)

        val currentMapping = RemoteKeyMapper.getMapping(this, slot)
        if (currentMapping.targetPackage.isNotEmpty()) {
            btnClear.visibility = View.VISIBLE
            btnClear.setOnClickListener {
                RemoteKeyMapper.recordingCallback = null
                RemoteKeyMapper.clearMapping(this, slot)
                captureDialog.dismiss()
                onCapturedAndSaved()
                Toast.makeText(this, "Кнопка $slot очищена", Toast.LENGTH_SHORT).show()
            }
        }

        btnCancel.setOnClickListener {
            RemoteKeyMapper.recordingCallback = null
            HomeInterceptorService.syncKeyFilter()
            captureDialog.dismiss()
        }

        captureDialog.setOnCancelListener {
            RemoteKeyMapper.recordingCallback = null
            HomeInterceptorService.syncKeyFilter()
        }

        captureDialog.setOnDismissListener {
            RemoteKeyMapper.recordingCallback = null
            HomeInterceptorService.syncKeyFilter()
        }

        // Also intercept direct key events arriving at the dialog window
        captureDialog.setOnKeyListener { _, keyCode, event ->
            if (RemoteKeyMapper.isReservedKey(keyCode)) {
                false
            } else {
                RemoteKeyMapper.handleKeyEvent(this, event)
            }
        }

        // Register callback for button press
        RemoteKeyMapper.recordingCallback = { keyCode, scanCode, keyLabel, interceptedPkg ->
            HomeInterceptorService.syncKeyFilter()
            if (captureDialog.isShowing) {
                captureDialog.dismiss()
            }
            Toast.makeText(this, "Зафиксирована: $keyLabel. Выберите приложение!", Toast.LENGTH_SHORT).show()
            showAppPickerForRemoteSlot(slot, keyCode, scanCode, keyLabel, interceptedPkg, onCapturedAndSaved)
        }
        HomeInterceptorService.syncKeyFilter()

        captureDialog.show()
    }

    private fun showAppPickerForRemoteSlot(
        slot: Int,
        keyCode: Int,
        scanCode: Int,
        keyLabel: String,
        interceptedPkg: String,
        onSaved: () -> Unit
    ) {
        val pickerDialog = Dialog(this)
        pickerDialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        pickerDialog.setContentView(R.layout.dialog_all_apps)
        pickerDialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val tvTitle = pickerDialog.findViewById<TextView>(R.id.dialogAllAppsTitle)
        val btnClose = pickerDialog.findViewById<View>(R.id.btnCloseAllApps)
        val rvGrid = pickerDialog.findViewById<RecyclerView>(R.id.rvAllAppsGrid)

        tvTitle.text = "Выберите приложение для кнопки $slot ($keyLabel)"
        btnClose.setOnClickListener { pickerDialog.dismiss() }

        val allApps = getAllInstalledLaunchableApps()
        rvGrid.layoutManager = GridLayoutManager(this, 5)
        rvGrid.setHasFixedSize(true)

        rvGrid.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val v = LayoutInflater.from(parent.context).inflate(R.layout.item_all_app, parent, false)
                return object : RecyclerView.ViewHolder(v) {}
            }

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val app = allApps[position]
                val iconView = holder.itemView.findViewById<ImageView>(R.id.allAppIcon)
                val nameView = holder.itemView.findViewById<TextView>(R.id.allAppName)
                val container = holder.itemView.findViewById<View>(R.id.allAppContainer)

                iconView.setImageDrawable(app.icon)
                nameView.text = app.label

                container.setOnClickListener {
                    val mapping = ButtonMapping(
                        slot = slot,
                        keyCode = keyCode,
                        scanCode = scanCode,
                        keyLabel = keyLabel,
                        interceptedPackage = interceptedPkg,
                        targetPackage = app.packageName,
                        targetLabel = app.label,
                        killBackgroundApps = true
                    )
                    RemoteKeyMapper.saveMapping(this@MainActivity, mapping)
                    pickerDialog.dismiss()
                    onSaved()
                    Toast.makeText(
                        this@MainActivity,
                        "✅ Назначено: $keyLabel ➔ ${app.label}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            override fun getItemCount(): Int = allApps.size
        }

        pickerDialog.show()
    }

    private fun getAllInstalledLaunchableApps(): List<AppInfo> {
        val pm = packageManager
        val myPackage = packageName
        val list = mutableListOf<AppInfo>()
        val seen = mutableSetOf<String>()

        val tvIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) }
        for (info in pm.queryIntentActivities(tvIntent, 0)) {
            val pkg = info.activityInfo.packageName
            val label = info.loadLabel(pm).toString()
            if (pkg != myPackage && !isSystemIgnored(pkg, label) && !seen.contains(pkg)) {
                list.add(AppInfo(label, pkg, info.activityInfo.name, info.loadIcon(pm)))
                seen.add(pkg)
            }
        }

        val stdIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        for (info in pm.queryIntentActivities(stdIntent, 0)) {
            val pkg = info.activityInfo.packageName
            val label = info.loadLabel(pm).toString()
            if (pkg != myPackage && !isSystemIgnored(pkg, label) && !seen.contains(pkg)) {
                list.add(AppInfo(label, pkg, info.activityInfo.name, info.loadIcon(pm)))
                seen.add(pkg)
            }
        }

        list.sortBy { it.label.lowercase(Locale.getDefault()) }
        return list
    }

    // =========================================================================
    // RAM Cleaner & Optimization
    // =========================================================================
    private fun cleanMemory() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val miBefore = ActivityManager.MemoryInfo()
        am.getMemoryInfo(miBefore)
        val availBeforeMb = miBefore.availMem / (1024 * 1024)
        val totalMb = miBefore.totalMem / (1024 * 1024)

        val procs = am.runningAppProcesses ?: emptyList()
        for (p in procs) {
            val pkg = p.pkgList?.firstOrNull() ?: continue
            if (pkg != packageName && !pkg.startsWith("com.android.") && !pkg.startsWith("com.google.android.gms")) {
                am.killBackgroundProcesses(pkg)
            }
        }
        System.gc()
        Runtime.getRuntime().gc()

        val miAfter = ActivityManager.MemoryInfo()
        am.getMemoryInfo(miAfter)
        val availAfterMb = miAfter.availMem / (1024 * 1024)
        val freedMb = (availAfterMb - availBeforeMb).coerceAtLeast(0)

        btnClearRam.animate()
            .rotationBy(360f)
            .scaleX(1.2f)
            .scaleY(1.2f)
            .setDuration(350)
            .withEndAction {
                btnClearRam.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200).start()
            }
            .start()

        val msg = if (freedMb > 0) {
            "Очищено RAM: ${freedMb} МБ | Свободно: ${availAfterMb} МБ из ${totalMb} МБ"
        } else {
            "RAM оптимизирована | Свободно: ${availAfterMb} МБ из ${totalMb} МБ"
        }
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    // =========================================================================
    // Quick Sleep Timer Dropdown
    // =========================================================================
    private fun showQuickSleepDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_quick_sleep)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val btn30 = dialog.findViewById<View>(R.id.btnSleep30)
        val btn60 = dialog.findViewById<View>(R.id.btnSleep60)
        val btn90 = dialog.findViewById<View>(R.id.btnSleep90)
        val btn120 = dialog.findViewById<View>(R.id.btnSleep120)
        val btn180 = dialog.findViewById<View>(R.id.btnSleep180)
        val btnCancel = dialog.findViewById<View>(R.id.btnSleepCancel)

        if (quickSleepRemainingMinutes > 0) {
            btnCancel.visibility = View.VISIBLE
            btnCancel.setOnClickListener {
                dialog.dismiss()
                cancelQuickSleep()
            }
        } else {
            btnCancel.visibility = View.GONE
        }

        val startTimer: (Int) -> Unit = { minutes ->
            dialog.dismiss()
            startQuickSleep(minutes)
        }

        btn30.setOnClickListener { startTimer(30) }
        btn60.setOnClickListener { startTimer(60) }
        btn90.setOnClickListener { startTimer(90) }
        btn120.setOnClickListener { startTimer(120) }
        btn180.setOnClickListener { startTimer(180) }

        dialog.show()
    }

    private fun startQuickSleep(minutes: Int) {
        quickSleepHandler.removeCallbacks(quickSleepRunnable)
        quickSleepRemainingMinutes = minutes
        btnQuickSleep.text = "🌙 ${minutes}м"
        btnQuickSleep.background = ContextCompat.getDrawable(this, R.drawable.bg_sleep_active)
        btnQuickSleep.setTextColor(Color.parseColor("#FFD600"))

        quickSleepHandler.postDelayed(quickSleepRunnable, 60 * 1000L)
        Toast.makeText(this, "Таймер сна: $minutes мин", Toast.LENGTH_SHORT).show()
    }

    private fun cancelQuickSleep() {
        quickSleepHandler.removeCallbacks(quickSleepRunnable)
        quickSleepRemainingMinutes = 0
        btnQuickSleep.text = "🌙"
        btnQuickSleep.background = ContextCompat.getDrawable(this, R.drawable.bg_top_btn)
        btnQuickSleep.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        Toast.makeText(this, "Таймер сна отключен", Toast.LENGTH_SHORT).show()
    }

    // =========================================================================
    // Network Monitoring (Ethernet & Wi-Fi)
    // =========================================================================
    private fun initNetworkMonitoring() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        updateNetworkStatus()

        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()

            connectivityCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    runOnUiThread { updateNetworkStatus() }
                }

                override fun onLost(network: Network) {
                    runOnUiThread { updateNetworkStatus() }
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    runOnUiThread { updateNetworkStatus() }
                }
            }
            cm.registerNetworkCallback(request, connectivityCallback!!)
        } catch (_: Exception) {}
    }

    private fun updateNetworkStatus() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        var hasEthernet = false
        var hasWifi = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val all = cm.allNetworks
            for (n in all) {
                val caps = cm.getNetworkCapabilities(n) ?: continue
                if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) hasEthernet = true
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) hasWifi = true
                }
            }
        } else {
            @Suppress("DEPRECATION")
            val active = cm.activeNetworkInfo
            if (active != null && active.isConnected) {
                if (active.type == ConnectivityManager.TYPE_ETHERNET) hasEthernet = true
                if (active.type == ConnectivityManager.TYPE_WIFI) hasWifi = true
            }
        }

        // Ethernet UI (Windows 10 style: 100% white when connected, 30% opacity when disconnected)
        ivNetEthernet.clearColorFilter()
        ivNetEthernet.alpha = if (hasEthernet) 1.0f else 0.30f

        // Wi-Fi UI (Windows 10 style: 100% white when connected, 30% opacity when disconnected, no red slash)
        ivNetWifi.clearColorFilter()
        ivNetWifi.alpha = if (hasWifi) 1.0f else 0.30f
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (isScreensaverActive) {
            hideScreensaver()
        }
        if (isDimmed) {
            undimScreen()
        }
        resetIdleTimers()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (isScreensaverActive) {
                hideScreensaver()
                resetIdleTimers()
                return true // Consume key on wake-up so the user just wakes the screen
            }
            if (isDimmed) {
                undimScreen()
                resetIdleTimers()
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    return true // Consume back key on wake-up to prevent unintended navigation
                }
            } else {
                resetIdleTimers()
            }
        }
        if (RemoteKeyMapper.handleKeyEvent(this, event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (sidePanelInputs.visibility == View.VISIBLE) {
            if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                closeInputsSidePanel()
                return true
            }
        }

        if (isFavEditMode && keyCode == KeyEvent.KEYCODE_BACK) {
            finishFavEditMode()
            return true
        }

        if (isHideEditMode && keyCode == KeyEvent.KEYCODE_BACK) {
            finishHideEditMode()
            return true
        }

        if (isMoveMode) {
            val columns = if (currentTab == Tab.FAVORITES) 7 else 8
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (moveIndex > 0) swapCards(moveIndex, moveIndex - 1)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (moveIndex < displayedApps.size - 1) swapCards(moveIndex, moveIndex + 1)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    if (moveIndex - columns >= 0) swapCards(moveIndex, moveIndex - columns)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (moveIndex + columns < displayedApps.size) swapCards(moveIndex, moveIndex + columns)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BACK -> {
                    finishMoveMode()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun swapCards(from: Int, to: Int) {
        Collections.swap(displayedApps, from, to)
        moveIndex = to
        appAdapter.movingPosition = to
        appAdapter.notifyItemMoved(from, to)
        rvApps.scrollToPosition(to)
    }

    // =========================================================================
    // GIN-IP Auto-Install Engine (v040)
    // =========================================================================
    private fun showInstallGinIpDialog() {
        AlertDialog.Builder(this)
            .setTitle("🌐 GIN-IP SpeedTest")
            .setMessage("Приложение диагностики сети и скорости не установлено.\n\nСкачать и установить GIN-IP SpeedTest сейчас?")
            .setPositiveButton("📥 Скачать и установить") { _, _ ->
                downloadAndInstallGinIp()
            }
            .setNeutralButton("Настройки Wi-Fi") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    })
                } catch (_: Exception) {
                    openSettings()
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun downloadAndInstallGinIp() {
        Toast.makeText(this, "⏳ Скачивание GIN-IP SpeedTest...", Toast.LENGTH_SHORT).show()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val apkUrl = "https://gincz.com/GIN-IP.apk"
                val dir = File(cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(dir, "gin_ip_install.apk")

                val url = java.net.URL("$apkUrl?t=${System.currentTimeMillis()}")
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.instanceFollowRedirects = true
                conn.connect()

                if (conn.responseCode == 200) {
                    conn.inputStream.use { input ->
                        apkFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@MainActivity, "📦 Установка GIN-IP...", Toast.LENGTH_SHORT).show()
                        installDownloadedApk(apkFile)
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@MainActivity, "Ошибка скачивания: HTTP ${conn.responseCode}", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Ошибка: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun installDownloadedApk(apkFile: File) {
        // 1. Root silent install if available
        try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "pm install -r \"${apkFile.absolutePath}\""))
            val exitCode = process.waitFor()
            if (exitCode == 0) {
                Toast.makeText(this, "✅ GIN-IP SpeedTest успешно установлен!", Toast.LENGTH_SHORT).show()
                val launchIntent = packageManager.getLaunchIntentForPackage("com.gincz.speedtest")
                if (launchIntent != null) startActivity(launchIntent)
                return
            }
        } catch (_: Exception) {}

        // 2. Intent install via FileProvider
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Запустите установку: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (sidePanelInputs.visibility == View.VISIBLE) {
            closeInputsSidePanel()
        } else if (isMoveMode) {
            finishMoveMode()
        } else if (isFavEditMode) {
            finishFavEditMode()
        } else if (isHideEditMode) {
            finishHideEditMode()
        } else if (currentTab == Tab.ALL_APPS) {
            switchTab(Tab.FAVORITES)
        }
    }
}
