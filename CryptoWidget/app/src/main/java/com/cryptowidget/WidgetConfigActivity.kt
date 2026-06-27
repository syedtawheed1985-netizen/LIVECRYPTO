package com.cryptowidget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * Widget configuration activity shown when the user long-presses
 * the home screen → Widgets → CryptoDesk → Add.
 *
 * We simply forward to ConfigActivity so the user sets up their
 * holdings using the same UI, then return the widget ID to the
 * home screen launcher to complete widget placement.
 */
class WidgetConfigActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Default result = cancelled (widget placement aborted)
        setResult(RESULT_CANCELED)

        // Extract the widget ID from the intent
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        // If already configured, just confirm and finish
        if (PrefsManager.getCoinConfigs(this).any { it.qty > 0 }) {
            confirmWidget()
            return
        }

        // Not configured yet — launch ConfigActivity, finish this one
        val intent = Intent(this, ConfigActivity::class.java)
        startActivity(intent)
        confirmWidget()
    }

    private fun confirmWidget() {
        // Tell the launcher: widget is ready, go ahead and place it
        val resultValue = Intent().apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
        setResult(RESULT_OK, resultValue)

        // Trigger initial refresh
        WidgetScheduler.schedule(this)
        val refreshIntent = Intent(this, WidgetRefreshService::class.java)
        startForegroundService(refreshIntent)

        finish()
    }
}
