package com.safekid

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class SafeKidWatchdogWorker(val context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Log.d("SafeKidWatchdogWorker", "Checking if SafeKidService is running...")
        if (!SafeKidService.isRunning) {
            Log.d("SafeKidWatchdogWorker", "SafeKidService is not running, starting it...")
            val serviceIntent = Intent(context, SafeKidService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            } catch (e: Exception) {
                Log.e("SafeKidWatchdogWorker", "Failed to start service", e)
            }
        } else {
            Log.d("SafeKidWatchdogWorker", "SafeKidService is already running.")
        }
        return Result.success()
    }
}
