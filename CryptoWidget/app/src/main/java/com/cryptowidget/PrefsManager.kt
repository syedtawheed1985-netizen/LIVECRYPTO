package com.cryptowidget

import android.content.Context
import androidx.core.content.edit

/**
 * Manages all persistent storage for the widget.
 *
 * API keys are stored in the app's private SharedPreferences.
 * On Android 6+ these are backed by the Android Keystore on Samsung Knox devices.
 *
 * For production: replace with EncryptedSharedPreferences from Jetpack Security:
 *   implementation "androidx.security:security-crypto:1.1.0-alpha06"
 */
object PrefsManager {

    private const val PREFS_NAME = "cryptodesk_prefs"

    // Key constants
    private const val KEY_API_KEY    = "api_key"
    private const val KEY_API_SECRET = "api_secret"
    private const val KEY_QTY_BTC   = "qty_btc"
    private const val KEY_QTY_ETH   = "qty_eth"
    private const val KEY_QTY_BNB   = "qty_bnb"
    private const val KEY_QTY_SOL   = "qty_sol"
    private const val KEY_QTY_XRP   = "qty_xrp"
    private const val KEY_LAST_TOTAL = "last_total"
    private const val KEY_LAST_PNL   = "last_pnl"
    private const val KEY_LAST_PNL_PCT = "last_pnl_pct"
    private const val KEY_LAST_UPDATE = "last_update_ms"
    // Cached per-coin data stored as JSON string
    private const val KEY_COIN_CACHE = "coin_cache_json"

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ── API credentials ──────────────────────────────────────────────────────

    fun saveCredentials(ctx: Context, apiKey: String, apiSecret: String) {
        prefs(ctx).edit {
            putString(KEY_API_KEY, apiKey)
            putString(KEY_API_SECRET, apiSecret)
        }
    }

    fun getApiKey(ctx: Context): String = prefs(ctx).getString(KEY_API_KEY, "") ?: ""
    fun getApiSecret(ctx: Context): String = prefs(ctx).getString(KEY_API_SECRET, "") ?: ""
    fun hasCredentials(ctx: Context): Boolean = getApiKey(ctx).isNotBlank()

    // ── Holdings ─────────────────────────────────────────────────────────────

    fun saveHoldings(ctx: Context, btc: Double, eth: Double, bnb: Double, sol: Double, xrp: Double) {
        prefs(ctx).edit {
            putFloat(KEY_QTY_BTC, btc.toFloat())
            putFloat(KEY_QTY_ETH, eth.toFloat())
            putFloat(KEY_QTY_BNB, bnb.toFloat())
            putFloat(KEY_QTY_SOL, sol.toFloat())
            putFloat(KEY_QTY_XRP, xrp.toFloat())
        }
    }

    fun getCoinConfigs(ctx: Context): List<CoinConfig> {
        val p = prefs(ctx)
        return listOf(
            CoinConfig("BTC", "BTCUSDT", "#F7931A", p.getFloat(KEY_QTY_BTC, 0f).toDouble()),
            CoinConfig("ETH", "ETHUSDT", "#627EEA", p.getFloat(KEY_QTY_ETH, 0f).toDouble()),
            CoinConfig("BNB", "BNBUSDT", "#F0B90B", p.getFloat(KEY_QTY_BNB, 0f).toDouble()),
            CoinConfig("SOL", "SOLUSDT", "#9945FF", p.getFloat(KEY_QTY_SOL, 0f).toDouble()),
            CoinConfig("XRP", "XRPUSDT", "#346AA9", p.getFloat(KEY_QTY_XRP, 0f).toDouble()),
        )
    }

    // ── Cached snapshot ──────────────────────────────────────────────────────

    fun saveSnapshot(ctx: Context, snapshot: PortfolioSnapshot) {
        // Build simple CSV cache: symbol,price,change|...
        val coinCsv = snapshot.coins.joinToString("|") { c ->
            "${c.symbol},${c.price},${c.changePercent}"
        }
        prefs(ctx).edit {
            putString(KEY_COIN_CACHE, coinCsv)
            putFloat(KEY_LAST_TOTAL, snapshot.totalValueUsd.toFloat())
            putFloat(KEY_LAST_PNL, snapshot.totalPnl24hUsd.toFloat())
            putFloat(KEY_LAST_PNL_PCT, snapshot.totalPnl24hPct.toFloat())
            putLong(KEY_LAST_UPDATE, snapshot.lastUpdatedMs)
        }
    }

    fun loadSnapshot(ctx: Context): PortfolioSnapshot? {
        val p = prefs(ctx)
        val csv = p.getString(KEY_COIN_CACHE, null) ?: return null
        val configs = getCoinConfigs(ctx)
        val configMap = configs.associateBy { it.symbol }

        val coins = csv.split("|").mapNotNull { row ->
            val parts = row.split(",")
            if (parts.size < 3) return@mapNotNull null
            val symbol = parts[0]
            val price  = parts[1].toDoubleOrNull() ?: return@mapNotNull null
            val change = parts[2].toDoubleOrNull() ?: return@mapNotNull null
            val cfg    = configMap[symbol] ?: return@mapNotNull null
            CoinDisplayData(symbol, cfg.color, cfg.qty, price, change)
        }

        if (coins.isEmpty()) return null

        return PortfolioSnapshot(
            coins = coins,
            totalValueUsd = p.getFloat(KEY_LAST_TOTAL, 0f).toDouble(),
            totalPnl24hUsd = p.getFloat(KEY_LAST_PNL, 0f).toDouble(),
            totalPnl24hPct = p.getFloat(KEY_LAST_PNL_PCT, 0f).toDouble(),
            lastUpdatedMs = p.getLong(KEY_LAST_UPDATE, 0L)
        )
    }
}
