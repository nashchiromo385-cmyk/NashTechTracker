package com.nashtechzw.tracker

import android.Manifest
import android.content.Context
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

            val dbRef = FirebaseDatabase.getInstance().getReference("devices/$code")
            dbRef.child("pairedAt").setValue(System.currentTimeMillis())
            dbRef.child("model").setValue("${Build.MANUFACTURER}${Build.MODEL}")
            dbRef.child("status").setValue("active")

            requestNeededPermissions()
        }
    }

    private fun hasPhoneStatePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestNeededPermissions
