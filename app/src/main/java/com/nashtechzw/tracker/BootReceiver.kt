package com.nashtechzw.tracker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = context.getSharedPreferences("nashtech_prefs", Context.MODE_PRIVATE)
            val code = prefs.getString("pairing_code", null)
            if (!code.isNullOrBlank()) {
                val serviceIntent = Intent(context, TrackingService::class.java).apply {
                    putExtra("pairing_code", code)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            }
        }
    }
}
