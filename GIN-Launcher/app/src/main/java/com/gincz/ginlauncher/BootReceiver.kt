package com.gincz.ginlauncher

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        Log.i("BootReceiver", "Boot broadcast received: $action")

        val ctx = context ?: return
        try {
            val launchIntent = Intent(ctx, MainActivity::class.java).apply {
                this.action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            val pi = PendingIntent.getActivity(
                ctx, 0, launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            pi.send()
            Log.i("BootReceiver", "GIN-TV-Launcher MainActivity launched on boot via PendingIntent")
        } catch (e: Exception) {
            Log.e("BootReceiver", "Failed to launch MainActivity on boot: ${e.message}")
        }
    }
}
