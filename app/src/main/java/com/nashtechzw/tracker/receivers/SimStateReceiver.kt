package com.nashtechzw.tracker.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nashtechzw.tracker.security.SimMonitor

class SimStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "android.intent.action.SIM_STATE_CHANGED") {
            val prefs = context.getSharedPreferences("nash_tracker_prefs", Context.MODE_PRIVATE)
            val deviceId = prefs.getString("device_id", null) ?: return
            SimMonitor(context).checkForSimChange(deviceId)
        }
    }
}
