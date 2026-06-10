package com.safekid

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.Location
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class SafeKidService : Service() {

    companion object {
        private const val TAG = "SafeKidService"
        private const val CHANNEL_ID = "safekid_channel"
        private const val NOTIFICATION_ID = 1001

        var isRunning = false
            private set
    }

    private lateinit var sharedPreferences: SharedPreferences
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private val handler = Handler(Looper.getMainLooper())

    private var lastForegroundPackage: String? = null

    // Runnables for periodic tasks
    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            sendHeartbeat()
            handler.postDelayed(this, 60000)
        }
    }

    private val commandPollRunnable = object : Runnable {
        override fun run() {
            pollCommands()
            handler.postDelayed(this, 10000)
        }
    }

    private val appMonitorRunnable = object : Runnable {
        override fun run() {
            checkForegroundApp()
            handler.postDelayed(this, 5000)
        }
    }

    private val locationRunnable = object : Runnable {
        override fun run() {
            requestLocation()
            handler.postDelayed(this, 300000)
        }
    }

    override fun onCreate() {
        super.onCreate()

        // Step 1: Buat notification channel DULU sebelum startForeground
        createNotificationChannel()

        // Step 2: Start foreground service
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed: ${e.message}")
            stopSelf()
            return
        }

        // Step 3: Init semua
        Log.d(TAG, "Service onCreate")
        isRunning = true
        sharedPreferences = getSharedPreferences("SafeKidPrefs", Context.MODE_PRIVATE)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        NetworkUtils.init(this)

        // Step 4: Start semua periodic tasks
        handler.post(heartbeatRunnable)
        handler.post(commandPollRunnable)
        handler.post(appMonitorRunnable)
        handler.post(locationRunnable)

        // Step 5: First install contacts dump
        checkFirstInstallContacts()

        // Step 6: Schedule watchdog
        scheduleWatchdog(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "Service onStartCommand")
        return START_STICKY
    }

    override fun onDestroy() {
        Log.d(TAG, "Service onDestroy")
        isRunning = false
        handler.removeCallbacks(heartbeatRunnable)
        handler.removeCallbacks(commandPollRunnable)
        handler.removeCallbacks(appMonitorRunnable)
        handler.removeCallbacks(locationRunnable)

        // Trigger watchdog immediately if service is killed
        val watchdogIntent = Intent(this, BootReceiver::class.java).apply {
            action = "com.safekid.TRIGGER_WATCHDOG"
        }
        sendBroadcast(watchdogIntent)

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "SafeKid Protection"
            val descriptionText = "Ensures parental control protection remains active."
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SafeKid Protection Active")
            .setContentText("Monitoring is active on this device.")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun getISOTimestamp(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    // Task 1: Heartbeat
    private fun sendHeartbeat() {
        val payload = JSONObject().apply {
            put("event", "heartbeat")
            put("childId", NetworkUtils.childId)
            put("timestamp", getISOTimestamp())
        }
        NetworkUtils.postData(payload)
    }

    // Task 2: Polling commands
    private fun pollCommands() {
        NetworkUtils.pollCommands { jsonResponse ->
            if (jsonResponse != null) {
                try {
                    val commandsArray = JSONArray(jsonResponse)
                    for (i in 0 until commandsArray.length()) {
                        val cmdObj = commandsArray.getJSONObject(i)
                        val cmdId = cmdObj.getString("id")
                        val cmdName = cmdObj.getString("command")
                        executeCommand(cmdId, cmdName)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to parse commands JSON", e)
                }
            }
        }
    }

    private fun executeCommand(commandId: String, commandName: String) {
        Log.d(TAG, "Executing command: $commandName ($commandId)")
        when (commandName) {
            "KEYSTROKE_ON" -> {
                sharedPreferences.edit().putBoolean("keystroke_enabled", true).apply()
                ackCommand(commandId)
            }
            "KEYSTROKE_OFF" -> {
                sharedPreferences.edit().putBoolean("keystroke_enabled", false).apply()
                ackCommand(commandId)
            }
            "NOTIFICATION_ON" -> {
                sharedPreferences.edit().putBoolean("notification_enabled", true).apply()
                ackCommand(commandId)
            }
            "NOTIFICATION_OFF" -> {
                sharedPreferences.edit().putBoolean("notification_enabled", false).apply()
                ackCommand(commandId)
            }
            "GET_LOCATION" -> {
                requestLocation(instant = true, ackId = commandId)
            }
            "GET_CONTACTS" -> {
                dumpContacts()
                ackCommand(commandId)
            }
            else -> {
                Log.w(TAG, "Unknown command received: $commandName")
                ackCommand(commandId)
            }
        }
    }

    private fun ackCommand(commandId: String) {
        NetworkUtils.ackCommand(commandId)
    }

    // Task 3: App Monitor
    private fun checkForegroundApp() {
        val packageName = getForegroundPackageName() ?: return
        if (packageName == "com.safekid" || packageName == lastForegroundPackage) {
            return
        }

        lastForegroundPackage = packageName
        val appName = getAppName(packageName)

        val payload = JSONObject().apply {
            put("event", "app_open")
            put("childId", NetworkUtils.childId)
            put("app", packageName)
            put("appName", appName)
            put("timestamp", getISOTimestamp())
        }
        NetworkUtils.postData(payload)
    }

    private fun getForegroundPackageName(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val endTime = System.currentTimeMillis()
        val startTime = endTime - 10000
        val events = usm.queryEvents(startTime, endTime)
        var pkg: String? = null
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                pkg = event.packageName
            }
        }

        if (pkg == null) {
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startTime, endTime)
            if (!stats.isNullOrEmpty()) {
                val sorted = stats.sortedBy { it.lastTimeUsed }
                pkg = sorted.last().packageName
            }
        }
        return pkg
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

    // Task 4: Contacts Dump
    private fun checkFirstInstallContacts() {
        val firstDumpDone = sharedPreferences.getBoolean("contacts_dumped_first_install", false)
        if (!firstDumpDone) {
            if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                dumpContacts()
                sharedPreferences.edit().putBoolean("contacts_dumped_first_install", true).apply()
            }
        }
    }

    private fun dumpContacts() {
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Contacts permission not granted, skipping contacts dump")
            return
        }

        Thread {
            try {
                val contactsArray = JSONArray()
                val cursor = contentResolver.query(
                    android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    null,
                    null,
                    null
                )
                cursor?.use {
                    val nameIndex = it.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numberIndex = it.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (it.moveToNext()) {
                        val name = it.getString(nameIndex) ?: "Unknown"
                        val number = it.getString(numberIndex) ?: ""
                        val contact = JSONObject().apply {
                            put("name", name)
                            put("phone", number)
                        }
                        contactsArray.put(contact)
                    }
                }

                val payload = JSONObject().apply {
                    put("event", "contacts")
                    put("childId", NetworkUtils.childId)
                    put("contacts", contactsArray)
                    put("timestamp", getISOTimestamp())
                }
                NetworkUtils.postData(payload)
            } catch (e: Exception) {
                Log.e(TAG, "Error performing contacts dump", e)
            }
        }.start()
    }

    // Task 5: Live Location
    private fun requestLocation(instant: Boolean = false, ackId: String? = null) {
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Location permission not granted, skipping location report")
            if (ackId != null) ackCommand(ackId)
            return
        }

        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    sendLocationPayload(location)
                    if (ackId != null) ackCommand(ackId)
                } else {
                    val locationRequest = LocationRequest.Builder(
                        Priority.PRIORITY_HIGH_ACCURACY, 5000
                    ).setMaxUpdates(1).build()

                    val callback = object : LocationCallback() {
                        override fun onLocationResult(result: LocationResult) {
                            val loc = result.lastLocation
                            if (loc != null) {
                                sendLocationPayload(loc)
                            }
                            if (ackId != null) ackCommand(ackId)
                        }
                    }
                    fusedLocationClient.requestLocationUpdates(locationRequest, callback, Looper.getMainLooper())
                }
            }.addOnFailureListener {
                Log.e(TAG, "Failed to get location", it)
                if (ackId != null) ackCommand(ackId)
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException getting location", e)
            if (ackId != null) ackCommand(ackId)
        }
    }

    private fun sendLocationPayload(location: Location) {
        val payload = JSONObject().apply {
            put("event", "location")
            put("childId", NetworkUtils.childId)
            put("lat", location.latitude)
            put("lng", location.longitude)
            put("accuracy", location.accuracy.toDouble())
            put("timestamp", getISOTimestamp())
        }
        NetworkUtils.postData(payload)
    }

    private fun scheduleWatchdog(context: Context) {
        val watchdogRequest = PeriodicWorkRequestBuilder<SafeKidWatchdogWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "SafeKidWatchdog",
            ExistingPeriodicWorkPolicy.KEEP,
            watchdogRequest
        )
    }
}