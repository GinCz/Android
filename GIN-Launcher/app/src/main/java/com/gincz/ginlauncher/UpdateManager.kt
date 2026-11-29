package com.gincz.ginlauncher

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.*
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.Inet4Address
import java.util.concurrent.TimeUnit

class UpdateManager(private val context: Context) {

    private var job: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    companion object {
        private const val TAG = "UpdateManager"

        // High-availability mirrors prioritized for Russia & Worldwide
        // ru-tv.eu & cinema.gincz.com are direct IPv4 without Cloudflare proxy / IPv6 hangs
        private val MANIFEST_URLS = listOf(
            "https://ru-tv.eu/cinema_apk/launcher/version.json",
            "https://cinema.gincz.com/cinema_apk/launcher/version.json",
            "https://gincz.com/version.json"
        )

        private const val INITIAL_DELAY_MS = 3 * 60 * 1000L // 3 minutes after launch
        private const val PERIODIC_INTERVAL_MS = 3 * 60 * 60 * 1000L // every 3 hours
    }

    // High-performance OkHttpClient with strict IPv4-first/only resolution to eliminate IPv6 hangs
    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(object : Dns {
                override fun lookup(hostname: String): List<java.net.InetAddress> {
                    return try {
                        val addresses = Dns.SYSTEM.lookup(hostname)
                        val ipv4 = addresses.filter { it is Inet4Address }
                        if (ipv4.isNotEmpty()) ipv4 else addresses
                    } catch (e: Exception) {
                        Dns.SYSTEM.lookup(hostname)
                    }
                }
            })
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun start() {
        job?.cancel()
        job = scope.launch {
            delay(INITIAL_DELAY_MS)
            checkForUpdate(silent = true)

            while (isActive) {
                delay(PERIODIC_INTERVAL_MS)
                checkForUpdate(silent = true)
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    fun checkNow() {
        scope.launch {
            Toast.makeText(context, "⚡ Проверка обновлений...", Toast.LENGTH_SHORT).show()
            checkForUpdate(silent = false)
        }
    }

    private suspend fun checkForUpdate(silent: Boolean) {
        val currentCode = getCurrentVersionCode()

        val updateInfo = withContext(Dispatchers.IO) {
            fetchUpdateInfo()
        }

        if (updateInfo == null) {
            if (!silent) {
                Toast.makeText(context, "Не удалось проверить обновления. Проверьте сеть.", Toast.LENGTH_SHORT).show()
            }
            return
        }

        if (updateInfo.versionCode > currentCode && updateInfo.apkUrl.isNotEmpty()) {
            if (silent) {
                // Background check: show short notification toast
                Toast.makeText(
                    context,
                    "Доступно обновление GIN-Launcher: ${updateInfo.versionName}",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                // Manual check: show interactive TV confirmation dialog
                val act = context as? Activity
                if (act != null && !act.isFinishing && !act.isDestroyed) {
                    AlertDialog.Builder(act)
                        .setTitle("🚀 Найдено обновление ${updateInfo.versionName}")
                        .setMessage(
                            if (updateInfo.changelog.isNotBlank()) updateInfo.changelog
                            else "Доступна новая версия GIN-Launcher (${updateInfo.versionName})."
                        )
                        .setPositiveButton("Скачать и обновить") { _, _ ->
                            startDownloadAndInstall(updateInfo)
                        }
                        .setNegativeButton("Позже", null)
                        .show()
                } else {
                    startDownloadAndInstall(updateInfo)
                }
            }
        } else {
            if (!silent) {
                Toast.makeText(
                    context,
                    "У вас установлена последняя версия (${getCurrentVersionName()})",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun startDownloadAndInstall(updateInfo: UpdateInfo) {
        scope.launch {
            Toast.makeText(context, "Загрузка обновления ${updateInfo.versionName}...", Toast.LENGTH_SHORT).show()

            var lastToastProgress = 0
            val success = withContext(Dispatchers.IO) {
                downloadApkWithMirrors(updateInfo) { progress ->
                    if (progress - lastToastProgress >= 25 || progress == 100) {
                        lastToastProgress = progress
                        scope.launch(Dispatchers.Main) {
                            Toast.makeText(context, "Загрузка: $progress%", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            if (success) {
                Toast.makeText(
                    context,
                    "Обновление ${updateInfo.versionName} загружено. Запуск установки...",
                    Toast.LENGTH_LONG
                ).show()
                installApk()
            } else {
                Toast.makeText(context, "Ошибка скачивания обновления", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun fetchUpdateInfo(): UpdateInfo? {
        val cacheBuster = System.currentTimeMillis()
        val gson = Gson()

        for (baseUrl in MANIFEST_URLS) {
            val fullUrl = if (baseUrl.contains("?")) "$baseUrl&t=$cacheBuster" else "$baseUrl?t=$cacheBuster"
            try {
                val request = Request.Builder()
                    .url(fullUrl)
                    .header("User-Agent", "GIN-Launcher/v053 (Android TV)")
                    .header("Accept", "application/json")
                    .header("Cache-Control", "no-cache, no-store, must-revalidate")
                    .header("Pragma", "no-cache")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string() ?: return@use
                        val parsed = gson.fromJson(body, ManifestJsonModel::class.java)
                        if (parsed != null && (parsed.versionCode > 0 || parsed.ginLauncherVersionCode > 0)) {
                            val vCode = if (parsed.versionCode > 0) parsed.versionCode else parsed.ginLauncherVersionCode
                            val vName = parsed.versionName.ifBlank { parsed.ginLauncherVersionName }
                            val apk = parsed.apkUrl.ifBlank { parsed.ginLauncherApk }
                            val notes = parsed.changelog.ifBlank { parsed.releaseNotes }
                            return UpdateInfo(
                                versionCode = vCode,
                                versionName = vName,
                                apkUrl = apk,
                                changelog = notes
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to fetch update from $fullUrl: ${e.message}")
            }
        }
        return null
    }

    private fun getUpdateApkFile(): File {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.cacheDir, "updates").apply { mkdirs() }
        return File(dir, "ginlauncher_update.apk")
    }

    private fun downloadApkWithMirrors(
        updateInfo: UpdateInfo,
        onProgress: (Int) -> Unit
    ): Boolean {
        val primaryUrl = updateInfo.apkUrl
        val fileName = if (primaryUrl.contains("/")) primaryUrl.substringAfterLast("/") else "GIN-TV-Launcher.apk"

        // Candidate URLs in priority order: Primary, ru-tv.eu mirror, cinema.gincz.com mirror, gincz.com
        val downloadCandidates = mutableListOf<String>()
        if (primaryUrl.isNotBlank()) downloadCandidates.add(primaryUrl)
        downloadCandidates.add("https://ru-tv.eu/cinema_apk/$fileName")
        downloadCandidates.add("https://cinema.gincz.com/cinema_apk/$fileName")
        downloadCandidates.add("https://gincz.com/$fileName")

        val distinctUrls = downloadCandidates.distinct()

        for (url in distinctUrls) {
            val ok = tryDownloadSingleUrl(url, onProgress)
            if (ok) return true
        }
        return false
    }

    private fun tryDownloadSingleUrl(
        downloadUrl: String,
        onProgress: (Int) -> Unit
    ): Boolean {
        var input: InputStream? = null
        var output: FileOutputStream? = null

        return try {
            val destFile = getUpdateApkFile()
            if (destFile.exists()) destFile.delete()

            val nocacheUrl = if (downloadUrl.contains("?")) {
                "$downloadUrl&t=${System.currentTimeMillis()}"
            } else {
                "$downloadUrl?t=${System.currentTimeMillis()}"
            }

            val request = Request.Builder()
                .url(nocacheUrl)
                .header("User-Agent", "GIN-Launcher/v053 (Android TV)")
                .header("Accept", "application/vnd.android.package-archive, application/octet-stream")
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return false

                val body = response.body ?: return false
                val totalBytes = body.contentLength()

                input = body.byteStream()
                output = FileOutputStream(destFile)

                val buffer = ByteArray(32 * 1024) // Fast 32 KB streaming buffer
                var bytesRead: Int
                var totalRead = 0L

                while (input!!.read(buffer).also { bytesRead = it } != -1) {
                    output!!.write(buffer, 0, bytesRead)
                    totalRead += bytesRead
                    if (totalBytes > 0) {
                        val percent = ((totalRead * 100) / totalBytes).toInt().coerceIn(0, 100)
                        onProgress(percent)
                    }
                }
                output!!.flush()

                destFile.setReadable(true, false)
                destFile.setWritable(true, false)

                destFile.length() > 500_000 // Valid APK check
            }
        } catch (e: Exception) {
            Log.e(TAG, "Download failed from $downloadUrl: ${e.message}")
            false
        } finally {
            try { output?.close() } catch (_: Exception) {}
            try { input?.close() } catch (_: Exception) {}
        }
    }

    private fun installApk() {
        val apkFile = getUpdateApkFile()
        if (!apkFile.exists() || apkFile.length() < 500_000) {
            Toast.makeText(context, "Файл обновления не найден или поврежден", Toast.LENGTH_SHORT).show()
            return
        }

        // 1. Temporarily pause HomeInterceptorService to prevent stealing focus during installation
        HomeInterceptorService.pauseForUpdate()

        // 2. Try root silent install if device is rooted
        if (tryRootInstall(apkFile)) {
            Log.i(TAG, "Root install initiated")
            return
        }

        // 3. Verify unknown app sources permission
        if (!checkInstallPermission()) {
            return
        }

        // 4. Primary: Intent.ACTION_VIEW with FileProvider and explicit URI grants
        val intentStarted = installViaIntent(apkFile)
        if (intentStarted) {
            Log.i(TAG, "PackageInstaller intent started successfully")
            return
        }

        // 5. Fallback: PackageInstaller Session API
        val sessionStarted = installViaPackageInstallerSession(apkFile)
        if (!sessionStarted) {
            Toast.makeText(context, "Не удалось запустить установщик обновления", Toast.LENGTH_LONG).show()
        }
    }

    private fun tryRootInstall(apkFile: File): Boolean {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "pm install -r \"${apkFile.absolutePath}\""))
            val exitCode = process.waitFor()
            if (exitCode == 0) {
                Log.i(TAG, "Root install succeeded")
                Toast.makeText(context, "Обновление успешно установлено через root!", Toast.LENGTH_SHORT).show()
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun checkInstallPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!context.packageManager.canRequestPackageInstalls()) {
                Toast.makeText(
                    context,
                    "Включите разрешение 'Неизвестные приложения' для GIN-Launcher",
                    Toast.LENGTH_LONG
                ).show()
                openUnknownAppSourcesSettings()
                return false
            }
        }
        return true
    }

    private fun openUnknownAppSourcesSettings() {
        val intents = listOf(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES),
            Intent(Settings.ACTION_SECURITY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) {
            try {
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                context.startActivity(intent)
                return
            } catch (_: Exception) {}
        }
    }

    private fun installViaIntent(apkFile: File): Boolean {
        return try {
            apkFile.setReadable(true, false)
            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val knownInstallers = listOf(
                "com.google.android.packageinstaller",
                "com.android.packageinstaller",
                "com.google.android.apps.tv.launcherx",
                "com.android.systemui"
            )
            for (pkg in knownInstallers) {
                try {
                    context.grantUriPermission(pkg, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {}
            }

            val resInfoList = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            for (resolveInfo in resInfoList) {
                try {
                    context.grantUriPermission(
                        resolveInfo.activityInfo.packageName,
                        contentUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}
            }

            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Install via intent failed: ${e.message}", e)
            false
        }
    }

    private fun installViaPackageInstallerSession(apkFile: File): Boolean {
        return try {
            val packageInstaller = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                params.setInstallReason(PackageManager.INSTALL_REASON_USER)
            }
            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)

            apkFile.inputStream().use { input ->
                session.openWrite("ginlauncher_update", 0, apkFile.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }

            val callbackIntent = Intent(context, InstallReceiver::class.java).apply {
                action = InstallReceiver.ACTION_INSTALL_STATUS
                setPackage(context.packageName)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags)

            session.commit(pendingIntent.intentSender)
            session.close()
            true
        } catch (e: Exception) {
            Log.e(TAG, "PackageInstaller session failed: ${e.message}", e)
            false
        }
    }

    fun getCurrentVersionName(): String {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "v054"
        } catch (_: Exception) {
            "v054"
        }
    }

    private fun getCurrentVersionCode(): Int {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }
        } catch (_: Exception) {
            0
        }
    }

    data class UpdateInfo(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val changelog: String
    )

    private data class ManifestJsonModel(
        @SerializedName("versionCode") val versionCode: Int = 0,
        @SerializedName("version_code") val ginLauncherVersionCode: Int = 0,
        @SerializedName("versionName") val versionName: String = "",
        @SerializedName("version_name") val ginLauncherVersionName: String = "",
        @SerializedName("apkUrl") val apkUrl: String = "",
        @SerializedName("apk_url") val ginLauncherApk: String = "",
        @SerializedName("changelog") val changelog: String = "",
        @SerializedName("release_notes") val releaseNotes: String = ""
    )
}
