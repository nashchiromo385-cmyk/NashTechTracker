package com.nashtechzw.tracker.security

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.google.firebase.database.FirebaseDatabase

class SimMonitor(private val context: Context) {

    private val prefs = context.getSharedPreferences("nash_sim_prefs", Context.MODE_PRIVATE)
    private val db = FirebaseDatabase.getInstance().reference

    private fun getActiveSubscriptions(): List<SubscriptionInfo> {
        val hasPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return emptyList()

        val subManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SubscriptionManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
        }

        return subManager?.activeSubscriptionInfoList ?: emptyList()
    }

    /** Call once during device registration to lock in authorized SIM(s). */
    fun saveAuthorizedSims(deviceId: String) {
        val subs = getActiveSubscriptions()
        val ids = subs.map { it.subscriptionId }.toSet()
        prefs.edit()
            .putStringSet("authorized_sub_ids", ids.map { it.toString() }.toSet())
            .apply()

        val simSummary = subs.map {
            mapOf(
                "slotIndex" to it.simSlotIndex,
                "carrierName" to (it.carrierName?.toString() ?: "Unknown"),
                "subscriptionId" to it.subscriptionId
            )
        }
        db.child("devices").child(deviceId).child("security").child("authorizedSims")
            .setValue(simSummary)
    }

    /** Call on SIM_STATE_CHANGED or periodic service heartbeat. */
    fun checkForSimChange(deviceId: String) {
        val authorizedIds = prefs.getStringSet("authorized_sub_ids", emptySet())
            ?.mapNotNull { it.toIntOrNull() }
            ?.toSet()
            ?: return

        val currentSubs = getActiveSubscriptions()
        val currentIds = currentSubs.map { it.subscriptionId }.toSet()

        val unauthorizedDetected = currentIds.any { it !in authorizedIds }
        val authorizedMissing = authorizedIds.isNotEmpty() && currentIds.intersect(authorizedIds).isEmpty()

        if (unauthorizedDetected || authorizedMissing) {
            val alertId = db.child("devices").child(deviceId).child("alerts").push().key ?: return
            val carriers = currentSubs.joinToString(", ") {
                "Slot ${it.simSlotIndex + 1}: ${it.carrierName ?: "Unknown"}"
            }.ifEmpty { "No active SIM (SIM removed)" }

            val alertPayload = mapOf(
                "type" to "SIM_CHANGED",
                "message" to "SIM change detected ($carriers)",
                "carriers" to carriers,
                "timestamp" to System.currentTimeMillis(),
                "resolved" to false
            )

            db.child("devices").child(deviceId).child("alerts").child(alertId).setValue(alertPayload)
            db.child("devices").child(deviceId).child("status").child("simTampered").setValue(true)
        }
    }
}
