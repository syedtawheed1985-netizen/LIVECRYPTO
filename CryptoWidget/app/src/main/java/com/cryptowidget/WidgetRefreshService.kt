package com.cryptowidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*

/**
 * Foreground Service that performs the actual Binance API call.
 *
 * Why a foreground service?
 * Samsung's aggressive battery optimisation (App Sleep / Deep Sleep) kills
 * background work. A foreground service with a silent notification keeps the
 * process alive long enough to complete the network call.
 * The notification is silent, minimal-priority — essentially invisible.
 *
 * Flow:
 *  1. Widget / WorkManager triggers this service
 *  2. Service starts, shows silent foreground notification
 *  3. Coroutine fetches prices from Binance
 *  4. On success: saves to prefs, calls CryptoWidgetProvider.updateWidgetWithSnapshot()
 *  5. On failure: shows cached data with error indicator
 *  6. Service stops itself
 */
class WidgetRefreshService : Service() {

    companion object {
        private const val TAG = "WidgetRefreshService"
        private const val CHANNEL_ID = "cryptodesk_refresh"
        private const val NOTIF_ID = 1001
    }

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIF_ID, buildSilentNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "Refresh triggered")
        serviceScope.launch {
            try {
                refresh()
            } finally {
                stopSelf()
            }
        }
        return START_NOT_STICKY // Don't restart if killed — next alarm will trigger again
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    // ── Core refresh logic ────────────────────────────────────────────────────

    private fun refresh() {
        val configs = PrefsManager.getCoinConfigs(this)

        // Skip if no holdings configured
        if (configs.all { it.qty == 0.0 }) {
            Log.d(TAG, "No holdings configured — skipping fetch")
            val cached = PrefsManager.loadSnapshot(this)
            if (cached != null) {
                CryptoWidgetProvider.updateWidgetWithSnapshot(this, cached)
            }
            return
        }

        // Fetch live prices (no auth needed for public ticker)
        val result = BinanceRepository.buildSnapshot(configs)

        result.fold(
            onSuccess = { snapshot ->
                Log.d(TAG, "Refresh success — total: ${snapshot.formattedTotal()}")
                PrefsManager.saveSnapshot(this, snapshot)
                CryptoWidgetProvider.updateWidgetWithSnapshot(this, snapshot, isError = false)
            },
            onFailure = { error ->
                Log.e(TAG, "Refresh failed: ${error.message}")
                // Show cached data with error indicator
                val cached = PrefsManager.loadSnapshot(this)
                if (cached != null) {
                    CryptoWidgetProvider.updateWidgetWithSnapshot(this, cached, isError = true)
                } else {
                    // No cache — widget stays in skeleton state
                }
            }
        )
    }

    // ── Notification helpers ──────────────────────────────────────────────────

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Portfolio Refresh",
            NotificationManager.IMPORTANCE_MIN   // Silent, no sound, no heads-up
        ).apply {
            description = "Background data refresh for CryptoDesk widget"
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun buildSilentNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("CryptoDesk")
            .setContentText("Refreshing portfolio…")
            .setSmallIcon(R.drawable.ic_widget_icon)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }
}
