package com.safekid

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "SafeKidBootReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.d(TAG, "Received broadcast action: $action")

        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.safekid.TRIGGER_WATCHDOG") {

            // Launch the foreground service
            val serviceIntent = Intent(context, SafeKidService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
                Log.d(TAG, "Service started from BootReceiver")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start service from BootReceiver", e)
            }

            // Also schedule the periodic watchdog worker
            scheduleWatchdog(context)
        }
    }

    private fun scheduleWatchdog(context: Context) {
        val watchdogRequest = PeriodicWorkRequestBuilder<SafeKidWatchdogWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "SafeKidWatchdog",
            ExistingPeriodicWorkPolicy.KEEP,
            watchdogRequest
        )
        Log.d(TAG, "Periodic watchdog worker scheduled")
    }
}
