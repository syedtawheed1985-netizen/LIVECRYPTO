package com.cryptowidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

/**
 * Manages the exact 5-minute repeating alarm that drives widget refreshes.
 *
 * Android's WorkManager has a minimum interval of 15 minutes, so we use
 * AlarmManager with setExactAndAllowWhileIdle for 5-minute updates.
 *
 * ┌──────────────────────────────────────────────────────────────────┐
 * │  Samsung S26 Ultra note:                                        │
 * │  Samsung One UI may restrict exact alarms. The app requests     │
 * │  SCHEDULE_EXACT_ALARM permission (granted by default for newly  │
 * │  installed apps on Android 12+).                                │
 * │  If the user restricts battery optimisation, prompt them to     │
 * │  add CryptoDesk to the "Unrestricted" list in Battery settings. │
 * └──────────────────────────────────────────────────────────────────┘
 */
object WidgetScheduler {

    private const val TAG = "WidgetScheduler"
    private const val INTERVAL_MS = 5 * 60 * 1000L  // 5 minutes

    fun schedule(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildPendingIntent(context)

        val triggerAt = System.currentTimeMillis() + INTERVAL_MS

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Android 12+ requires SCHEDULE_EXACT_ALARM permission
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent
                    )
                    Log.d(TAG, "Exact alarm scheduled (Android 12+)")
                } else {
                    // Fall back to inexact — will fire within ~15 min
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent
                    )
                    Log.w(TAG, "Exact alarm not permitted — using inexact fallback")
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent
                )
                Log.d(TAG, "Exact alarm scheduled")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException scheduling alarm: ${e.message}")
            // Fallback
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildPendingIntent(context))
        Log.d(TAG, "Alarm cancelled")
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, CryptoWidgetProvider::class.java).apply {
            action = CryptoWidgetProvider.ACTION_REFRESH
        }
        return PendingIntent.getBroadcast(
            context,
            42,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
