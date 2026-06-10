package com.safekid

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvServiceStatus: TextView
    private lateinit var tvDeviceInfo: TextView
    private lateinit var btnToggleService: Button

    private lateinit var btnContactsPerm: Button
    private lateinit var btnLocationPerm: Button
    private lateinit var btnAccessibilitySett: Button
    private lateinit var btnNotificationSett: Button
    private lateinit var btnUsageSett: Button
    private lateinit var tvLocationBgWarning: TextView

    companion object {
        private const val PERMISSIONS_REQUEST_CONTACTS = 100
        private const val PERMISSIONS_REQUEST_LOCATION = 101
        private const val PERMISSIONS_REQUEST_BACKGROUND_LOCATION = 102
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize UI Elements
        tvServiceStatus = findViewById(R.id.tv_service_status)
        tvDeviceInfo = findViewById(R.id.tv_device_info)
        btnToggleService = findViewById(R.id.btn_toggle_service)

        btnContactsPerm = findViewById(R.id.btn_contacts_permission)
        btnLocationPerm = findViewById(R.id.btn_location_permission)
        btnAccessibilitySett = findViewById(R.id.btn_accessibility_setting)
        btnNotificationSett = findViewById(R.id.btn_notification_setting)
        btnUsageSett = findViewById(R.id.btn_usage_setting)
        tvLocationBgWarning = findViewById(R.id.tv_location_bg_warning)

        NetworkUtils.init(this)
        tvDeviceInfo.text = "Child ID: ${NetworkUtils.childId}\nServer: ${NetworkUtils.serverUrl}"

        // Button Click Listeners
        btnToggleService.setOnClickListener {
            toggleProtectionService()
        }

        btnContactsPerm.setOnClickListener {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_CONTACTS),
                PERMISSIONS_REQUEST_CONTACTS
            )
        }

        btnLocationPerm.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    PERMISSIONS_REQUEST_LOCATION
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
                    PERMISSIONS_REQUEST_BACKGROUND_LOCATION
                )
            } else {
                Toast.makeText(this, "Location permissions already granted", Toast.LENGTH_SHORT).show()
            }
        }

        btnAccessibilitySett.setOnClickListener {
            try {
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(this, "Failed to open accessibility settings", Toast.LENGTH_SHORT).show()
            }
        }

        btnNotificationSett.setOnClickListener {
            try {
                val intent = Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(this, "Failed to open notification settings", Toast.LENGTH_SHORT).show()
            }
        }

        btnUsageSett.setOnClickListener {
            try {
                val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(this, "Failed to open usage access settings", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Hanya start kalau service belum running
        if (!SafeKidService.isRunning) {
            val intent = Intent(this, SafeKidService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        }
        updateDashboard()
    }

    private fun updateDashboard() {
        // Update Service status
        if (SafeKidService.isRunning) {
            tvServiceStatus.text = "ACTIVE"
            tvServiceStatus.setTextColor(Color.parseColor("#00C689"))
            tvServiceStatus.setBackgroundColor(Color.parseColor("#2600C689"))
            btnToggleService.text = "Restart Protection Service"
        } else {
            tvServiceStatus.text = "INACTIVE"
            tvServiceStatus.setTextColor(Color.parseColor("#FF6B72"))
            tvServiceStatus.setBackgroundColor(Color.parseColor("#26FF6B72"))
            btnToggleService.text = "Start Protection Service"
        }

        // 1. Contacts status
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            setButtonGranted(btnContactsPerm)
        } else {
            setButtonMissing(btnContactsPerm, "Grant")
        }

        // 2. Location status
        val fineLocation = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val bgLocation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        if (fineLocation && bgLocation) {
            setButtonGranted(btnLocationPerm)
            tvLocationBgWarning.visibility = View.GONE
        } else {
            setButtonMissing(btnLocationPerm, "Grant")
            if (fineLocation && !bgLocation) {
                tvLocationBgWarning.visibility = View.VISIBLE
            } else {
                tvLocationBgWarning.visibility = View.GONE
            }
        }

        // 3. Accessibility status
        if (isAccessibilityServiceEnabled(this, SafeKidAccessibilityService::class.java)) {
            setButtonGranted(btnAccessibilitySett)
        } else {
            setButtonMissing(btnAccessibilitySett, "Enable")
        }

        // 4. Notification status
        if (isNotificationServiceEnabled(this)) {
            setButtonGranted(btnNotificationSett)
        } else {
            setButtonMissing(btnNotificationSett, "Enable")
        }

        // 5. Usage access status
        if (isUsageStatsPermissionGranted(this)) {
            setButtonGranted(btnUsageSett)
        } else {
            setButtonMissing(btnUsageSett, "Enable")
        }
    }

    private fun setButtonGranted(btn: Button) {
        btn.text = "Active"
        btn.setTextColor(Color.parseColor("#00C689"))
        btn.setBackgroundColor(Color.parseColor("#1C2C28"))
        btn.isEnabled = false
    }

    private fun setButtonMissing(btn: Button, originalText: String) {
        btn.text = originalText
        btn.setTextColor(Color.parseColor("#FFFFFF"))
        btn.setBackgroundColor(Color.parseColor("#2E2E3A"))
        btn.isEnabled = true
    }

    private fun toggleProtectionService() {
        val serviceIntent = Intent(this, SafeKidService::class.java)
        try {
            if (SafeKidService.isRunning) {
                stopService(serviceIntent)
                Toast.makeText(this, "Stopping Protection...", Toast.LENGTH_SHORT).show()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            Toast.makeText(this, "SafeKid service initialized!", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Failed to toggle service: ${e.message}", Toast.LENGTH_LONG).show()
        }
        updateDashboard()
    }

    // Permission and Settings Check Helpers
    private fun isAccessibilityServiceEnabled(context: Context, serviceClass: Class<out AccessibilityService>): Boolean {
        val expectedComponentName = ComponentName(context, serviceClass)
        val enabledServicesSetting = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val colonSplitter = TextUtils.SimpleStringSplitter(':')
        colonSplitter.setString(enabledServicesSetting)
        while (colonSplitter.hasNext()) {
            val componentNameString = colonSplitter.next()
            val enabledService = ComponentName.unflattenFromString(componentNameString)
            if (enabledService != null && enabledService == expectedComponentName) {
                return true
            }
        }
        return false
    }

    private fun isNotificationServiceEnabled(context: Context): Boolean {
        val enabledListeners = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        val packageName = context.packageName
        return enabledListeners != null && enabledListeners.contains(packageName)
    }

    private fun isUsageStatsPermissionGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
        } else {
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSIONS_REQUEST_CONTACTS) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Contacts permission granted!", Toast.LENGTH_SHORT).show()
                // If service is running, start contacts dump
                if (SafeKidService.isRunning) {
                    val serviceIntent = Intent(this, SafeKidService::class.java)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(serviceIntent)
                    } else {
                        startService(serviceIntent)
                    }
                }
            } else {
                Toast.makeText(this, "Contacts permission denied.", Toast.LENGTH_SHORT).show()
            }
        } else if (requestCode == PERMISSIONS_REQUEST_LOCATION) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Location permission granted! Grant Background Location next.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Location permission denied.", Toast.LENGTH_SHORT).show()
            }
        } else if (requestCode == PERMISSIONS_REQUEST_BACKGROUND_LOCATION) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Background location permission granted!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Background location denied. App will only track location in foreground.", Toast.LENGTH_LONG).show()
            }
        }
        updateDashboard()
    }
}
