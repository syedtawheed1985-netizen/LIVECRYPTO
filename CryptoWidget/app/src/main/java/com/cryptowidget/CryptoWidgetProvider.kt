package com.cryptowidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The AppWidgetProvider is the entry point for all widget events:
 *  - onUpdate: system triggers periodic refresh (30-min floor from OS)
 *  - ACTION_REFRESH: our WorkManager/AlarmManager fires every 5 minutes
 *  - BOOT_COMPLETED: re-registers alarms after device reboot
 *
 * Actual data fetching happens in WidgetRefreshService (background thread).
 * This class only applies RemoteViews to the widget host.
 */
class CryptoWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH = "com.cryptowidget.ACTION_REFRESH"

        /**
         * Called by WidgetRefreshService after fetching fresh data.
         * Applies the snapshot to all active widget instances.
         */
        fun updateWidgetWithSnapshot(
            context: Context,
            snapshot: PortfolioSnapshot,
            isError: Boolean = false
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, CryptoWidgetProvider::class.java)
            )
            ids.forEach { id ->
                val views = buildRemoteViews(context, snapshot, isError)
                manager.updateAppWidget(id, views)
            }
        }

        /**
         * Show a loading / stale-data state while refresh is in progress.
         */
        fun showLoadingState(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, CryptoWidgetProvider::class.java)
            )
            // Try to show cached data while loading
            val cached = PrefsManager.loadSnapshot(context)
            ids.forEach { id ->
                val views = if (cached != null) {
                    buildRemoteViews(context, cached, false).also { v ->
                        v.setTextViewText(R.id.tv_last_updated, "Updating…")
                    }
                } else {
                    buildSkeletonViews(context)
                }
                manager.updateAppWidget(id, views)
            }
        }

        // ── RemoteViews builder ──────────────────────────────────────────────

        private fun buildRemoteViews(
            context: Context,
            snapshot: PortfolioSnapshot,
            isError: Boolean
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_layout)

            // ── Tap widget → open app ──
            val openIntent = Intent(context, ConfigActivity::class.java)
            val openPi = PendingIntent.getActivity(
                context, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPi)

            // ── Tap refresh icon → manual refresh ──
            val refreshIntent = Intent(context, CryptoWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(
                context, 1, refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.iv_refresh, refreshPi)

            // ── Total value ──
            views.setTextViewText(R.id.tv_total_value, snapshot.formattedTotal())

            // ── P&L ──
            val pnlColor = if (snapshot.isPnlPositive()) "#00C076" else "#FF4D4D"
            val pnlText = "${snapshot.formattedPnl()} (${"%.2f".format(snapshot.totalPnl24hPct)}%)"
            views.setTextViewText(R.id.tv_total_pnl, pnlText)
            views.setTextColor(R.id.tv_total_pnl, Color.parseColor(pnlColor))

            // ── Last updated time ──
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(Date(snapshot.lastUpdatedMs))
            views.setTextViewText(R.id.tv_last_updated, "Updated $timeStr")

            // ── Error state ──
            views.setViewVisibility(
                R.id.tv_error,
                if (isError) android.view.View.VISIBLE else android.view.View.GONE
            )

            // ── Coin rows ──
            val rowIds = listOf(R.id.row_coin1, R.id.row_coin2, R.id.row_coin3,
                                R.id.row_coin4, R.id.row_coin5)

            snapshot.coins.forEachIndexed { index, coin ->
                if (index >= rowIds.size) return@forEachIndexed
                val rowId = rowIds[index]

                // Within an <include>, child view IDs are directly addressable
                views.setTextViewText(R.id.coin_symbol, coin.symbol)
                views.setTextViewText(R.id.coin_price, coin.formattedPrice())
                views.setTextViewText(R.id.coin_qty, coin.formattedQty())
                views.setTextViewText(R.id.coin_change, coin.formattedChange())

                val changeColor = if (coin.isPositive) "#00C076" else "#FF4D4D"
                val badgeDrawable = if (coin.isPositive) R.drawable.badge_green else R.drawable.badge_red

                views.setTextColor(R.id.coin_change, Color.parseColor(changeColor))
                views.setInt(R.id.coin_change, "setBackgroundResource", badgeDrawable)

                // Colour dot
                views.setInt(R.id.coin_dot, "setColorFilter", Color.parseColor(coin.color))
            }

            return views
        }

        private fun buildSkeletonViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_layout)
            views.setTextViewText(R.id.tv_total_value, "$—,———")
            views.setTextViewText(R.id.tv_total_pnl, "…")
            views.setTextViewText(R.id.tv_last_updated, "Loading…")
            return views
        }
    }

    // ── Lifecycle callbacks ───────────────────────────────────────────────────

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        // Trigger a background refresh; WorkManager handles scheduling
        triggerRefresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH ||
            intent.action == Intent.ACTION_BOOT_COMPLETED) {
            triggerRefresh(context)
        }
    }

    override fun onEnabled(context: Context) {
        // First widget added — start the 5-min scheduler
        WidgetScheduler.schedule(context)
        triggerRefresh(context)
    }

    override fun onDisabled(context: Context) {
        // Last widget removed — cancel scheduler to save battery
        WidgetScheduler.cancel(context)
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private fun triggerRefresh(context: Context) {
        showLoadingState(context)
        val serviceIntent = Intent(context, WidgetRefreshService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
    }
}
