package com.safekid

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class SafeKidAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "SafeKidAccessibility"
    }

    private lateinit var sharedPreferences: SharedPreferences
    private val handler = Handler(Looper.getMainLooper())
    private val bufferMap = HashMap<String, String>()
    private val runnableMap = HashMap<String, Runnable>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "Accessibility service connected")
        sharedPreferences = getSharedPreferences("SafeKidPrefs", Context.MODE_PRIVATE)
        NetworkUtils.init(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            return
        }

        // Check if enabled
        val enabled = sharedPreferences.getBoolean("keystroke_enabled", true)
        if (!enabled) {
            return
        }

        val packageName = event.packageName?.toString() ?: "unknown"
        if (packageName == "com.safekid") return // Don't log our own app
        
        val textList = event.text
        if (textList.isEmpty()) return
        val typedText = textList.joinToString(" ")
        if (typedText.trim().isEmpty()) return

        // Debounce implementation to gather words/sentences instead of single characters
        runnableMap[packageName]?.let { handler.removeCallbacks(it) }

        val sendRunnable = Runnable {
            sendKeystroke(packageName, typedText)
            bufferMap.remove(packageName)
            runnableMap.remove(packageName)
        }

        bufferMap[packageName] = typedText
        runnableMap[packageName] = sendRunnable
        handler.postDelayed(sendRunnable, 2000) // 2 second debounce
    }

    private fun sendKeystroke(packageName: String, text: String) {
        val appLabel = getAppName(packageName)
        val payload = JSONObject().apply {
            put("event", "keystroke")
            put("childId", NetworkUtils.childId)
            put("app", packageName)
            put("appName", appLabel)
            put("text", text)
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

    override fun onInterrupt() {
        Log.d(TAG, "Accessibility service interrupted")
    }
}
