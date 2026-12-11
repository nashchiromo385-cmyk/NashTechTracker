package com.nashtechzw.tracker.receivers

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.database.FirebaseDatabase

class SmsCommandReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val prefs = context.getSharedPreferences("nash_tracker_prefs", Context.MODE_PRIVATE)
        val savedPin = prefs.getString("owner_pin", null) ?: return
        val deviceId = prefs.getString("device_id", "unknown_device") ?: "unknown_device"

        for (sms in messages) {
            val sender = sms.originatingAddress ?: continue
            val body = sms.messageBody?.trim() ?: continue

            // Expected format: NASHTRACK#LOC#1234
            val parts = body.split("#")
            if (parts.size == 3 &&
                parts[0].equals("NASHTRACK", ignoreCase = true) &&
                parts[1].equals("LOC", ignoreCase = true) &&
                parts[2] == savedPin
            ) {
                sendLocationSms(context, sender, deviceId)
            }
        }
    }

    private fun sendLocationSms(context: Context, replyToNumber: String, deviceId: String) {
        val hasFine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasSendSms = ContextCompat.checkSelfPermission(
            context, Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasSendSms || (!hasFine && !hasCoarse)) return

        val fusedClient = LocationServices.getFusedLocationProviderClient(context)
        val cts = CancellationTokenSource()

        fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    dispatchSmsAndLog(context, replyToNumber, deviceId, loc.latitude, loc.longitude)
                } else {
                    fusedClient.lastLocation.addOnSuccessListener { cached ->
                        if (cached != null) {
                            dispatchSmsAndLog(context, replyToNumber, deviceId, cached.latitude, cached.longitude)
                        } else {
                            sendSms(context, replyToNumber, "NashTech: GPS fix unavailable right now.")
                        }
                    }
                }
            }
    }

    private fun dispatchSmsAndLog(
        context: Context,
        replyToNumber: String,
        deviceId: String,
        lat: Double,
        lng: Double
    ) {
        val mapsLink = "https://maps.google.com/?q=$lat,$lng"
        val replyText = "NashTech Alert ($deviceId): Lat $lat, Lng $lng | $mapsLink"
        sendSms(context, replyToNumber, replyText)

        val logEntry = mapOf(
            "requestedBy" to replyToNumber,
            "latitude" to lat,
            "longitude" to lng,
            "mapsUrl" to mapsLink,
            "timestamp" to System.currentTimeMillis()
        )
        FirebaseDatabase.getInstance().reference
            .child("devices").child(deviceId).child("smsPings").push()
            .setValue(logEntry)
    }

    private fun sendSms(context: Context, phoneNumber: String, message: String) {
        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
        smsManager.sendTextMessage(phoneNumber, null, message, null, null)
    }
}
