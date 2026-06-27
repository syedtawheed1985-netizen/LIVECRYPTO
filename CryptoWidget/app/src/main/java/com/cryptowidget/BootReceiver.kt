package com.cryptowidget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Receives BOOT_COMPLETED broadcast.
 * Alarms are cleared on reboot — this re-schedules the 5-min refresh
 * so the widget stays live 24/7 after the phone restarts.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        Log.d("BootReceiver", "Boot/update detected — rescheduling widget alarm")

        // Only schedule if there are active widget instances
        val manager = AppWidgetManager.getInstance(context)
        val widgetIds = manager.getAppWidgetIds(
            ComponentName(context, CryptoWidgetProvider::class.java)
        )

        if (widgetIds.isNotEmpty()) {
            WidgetScheduler.schedule(context)
            // Trigger immediate refresh so widget shows fresh data after reboot
            val serviceIntent = Intent(context, WidgetRefreshService::class.java)
            context.startForegroundService(serviceIntent)
            Log.d("BootReceiver", "Rescheduled for ${widgetIds.size} widget(s)")
        }
    }
}
