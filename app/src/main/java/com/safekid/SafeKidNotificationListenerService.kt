package com.safekid

import android.app.Notification
import android.content.Context
import android.content.SharedPreferences
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class SafeKidNotificationListenerService : NotificationListenerService() {

    companion object {
        private const val TAG = "SafeKidNotification"
    }

    private lateinit var sharedPreferences: SharedPreferences

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Notification listener created")
        sharedPreferences = getSharedPreferences("SafeKidPrefs", Context.MODE_PRIVATE)
        NetworkUtils.init(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val enabled = sharedPreferences.getBoolean("notification_enabled", true)
        if (!enabled) {
            return
        }

        val packageName = sbn.packageName ?: return
        if (packageName == "com.safekid") return // Skip our own notifications

        val extras = sbn.notification.extras ?: return
        val title = extras.getString(Notification.EXTRA_TITLE) ?: ""
        val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        if (title.isEmpty() && body.isEmpty()) {
            return // Skip empty notifications
        }

        val appLabel = getAppName(packageName)

        val payload = JSONObject().apply {
            put("event", "notification")
            put("childId", NetworkUtils.childId)
            put("app", packageName)
            put("appName", appLabel)
            put("title", title)
            put("body", body)
            put("timestamp", getISOTimestamp())
        }
        NetworkUtils.postData(payload)
    }

    private fun getAppName(packageName: String): String {
        return try {
            val pm = packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        } catch (e: Exception) {
            packageName
        }
    }

    private fun getISOTimestamp(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }
}
