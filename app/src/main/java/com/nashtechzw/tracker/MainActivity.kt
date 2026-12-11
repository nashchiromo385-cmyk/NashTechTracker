package com.nashtechzw.tracker

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.firebase.database.FirebaseDatabase

class MainActivity : AppCompatActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        startTrackingIfPaired()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val etPairingCode = findViewById<EditText>(R.id.etPairingCode)
        val btnActivate = findViewById<Button>(R.id.btnActivate)
        val tvStatus = findViewById<TextView>(R.id.tvStatus)

        val prefs = getSharedPreferences("nashtech_prefs", MODE_PRIVATE)
        val savedCode = prefs.getString("pairing_code", null)
        if (!savedCode.isNullOrBlank()) {
            etPairingCode.setText(savedCode)
            tvStatus.text = "Status: Paired ($savedCode)"
            requestNeededPermissions()
        }

        btnActivate.setOnClickListener {
            val code = etPairingCode.text.toString().trim().uppercase()
            if (code.isEmpty()) {
                tvStatus.text = "Status: Nyora pairing code kutanga"
                return@setOnClickListener
            }

            prefs.edit().putString("pairing_code", code).apply()
            tvStatus.text = "Status: Connecting to Nash Tech Zw..."
package com.nashtechzw.tracker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.firebase.database.FirebaseDatabase
import com.nashtechzw.tracker.security.SimMonitor

class MainActivity : AppCompatActivity() {

    private val requiredSecurityPermissions by lazy {
        buildList {
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    private var pendingDeviceIdForSimLock: String? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val deviceId = pendingDeviceIdForSimLock
        pendingDeviceIdForSimLock = null
        if (deviceId != null && hasPhoneStatePermission()) {
            SimMonitor(this).saveAuthorizedSims(deviceId)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep your existing layout & setup code here
    }

    private fun hasPhoneStatePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Call this when the user completes device registration / saves their security PIN.
     * Example PIN format for SMS recovery: NASHTRACK#LOC#1234
     */
    fun activateSecuritySetup(deviceId: String, ownerPin: String) {
        val cleanDeviceId = deviceId.trim()
        val cleanPin = ownerPin.trim()
        if (cleanDeviceId.isEmpty() || cleanPin.isEmpty()) return

        val prefs = getSharedPreferences("nash_tracker_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("device_id", cleanDeviceId)
            .putString("owner_pin", cleanPin)
            .apply()

        // Optional: store PIN metadata or security status in Firebase
        FirebaseDatabase.getInstance().reference
            .child("devices").child(cleanDeviceId).child("security")
            .child("smsPinConfigured").setValue(true)

        if (hasPhoneStatePermission()) {
            SimMonitor(this).saveAuthorizedSims(cleanDeviceId)
        } else {
            pendingDeviceIdForSimLock = cleanDeviceId
            permissionLauncher.launch(requiredSecurityPermissions)
        }
    }
}

            val dbRef = FirebaseDatabase.getInstance().getReference("devices/$code")
            dbRef.child("pairedAt").setValue(System.currentTimeMillis())
            dbRef.child("model").setValue("${Build.MANUFACTURER} ${Build.MODEL}")
            dbRef.child("status").setValue("active")

            requestNeededPermissions()
        }
    }

    private fun requestNeededPermissions() {
        val needed = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isEmpty()) {
            startTrackingIfPaired()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun startTrackingIfPaired() {
        val prefs = getSharedPreferences("nashtech_prefs", MODE_PRIVATE)
        val code = prefs.getString("pairing_code", null)
        if (!code.isNullOrBlank()) {
            val serviceIntent = Intent(this, TrackingService::class.java).apply {
                putExtra("pairing_code", code)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            findViewById<TextView>(R.id.tvStatus).text = "Status: Protected ($code)"
        }
    }
}
