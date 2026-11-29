package com.gincz.ginlauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import android.widget.Toast

class InstallReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_INSTALL_STATUS = "com.gincz.ginlauncher.INSTALL_STATUS"
        const val ACTION_UNINSTALL_STATUS = "com.gincz.ginlauncher.UNINSTALL_STATUS"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != ACTION_INSTALL_STATUS && action != ACTION_UNINSTALL_STATUS) return
        val isUninstall = (action == ACTION_UNINSTALL_STATUS)

        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
        Log.i("InstallReceiver", "PackageInstaller ($action) status: $status, message: $message")

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmationIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmationIntent != null) {
                    confirmationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(confirmationIntent)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                val msg = if (isUninstall) "Приложение успешно удалено" else "GIN-Launcher успешно обновлен!"
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                HomeInterceptorService.isUpdateInProgress = false
            }
            PackageInstaller.STATUS_FAILURE,
            PackageInstaller.STATUS_FAILURE_ABORTED,
            PackageInstaller.STATUS_FAILURE_BLOCKED,
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_INVALID,
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                Log.e("InstallReceiver", "Operation failed ($status): $message")
                HomeInterceptorService.isUpdateInProgress = false
                if (status != PackageInstaller.STATUS_FAILURE_ABORTED) {
                    val errPrefix = if (isUninstall) "Нельзя удалить системное приложение" else "Ошибка установки: $message"
                    Toast.makeText(context, errPrefix, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
