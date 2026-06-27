package com.cryptowidget

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Fetches live price data from Binance's PUBLIC API.
 *
 * ┌─────────────────────────────────────────────────────────────────┐
 * │  IMPORTANT: Price fetching uses the PUBLIC Binance REST API.   │
 * │  No API key is required for /api/v3/ticker/24hr.               │
 * │  API key is only needed if you want to auto-sync holdings       │
 * │  from your actual Binance account balance (optional).           │
 * └─────────────────────────────────────────────────────────────────┘
 *
 * Endpoints used:
 *   GET https://api.binance.com/api/v3/ticker/24hr?symbols=["BTCUSDT","ETHUSDT",...]
 *
 * Returns: lastPrice, priceChangePercent for each symbol
 */
object BinanceRepository {

    private const val TAG = "BinanceRepo"
    private const val BASE_URL = "https://api.binance.com"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /**
     * Fetch 24hr ticker stats for given pairs.
     * Runs synchronously — call from background thread only.
     *
     * @param pairs list of Binance symbols e.g. ["BTCUSDT","ETHUSDT"]
     * @return Result<List<TickerData>> — success or failure with message
     */
    fun fetchTickers(pairs: List<String>): Result<List<TickerData>> {
        return try {
            // Build URL: /api/v3/ticker/24hr?symbols=["BTCUSDT","ETHUSDT"]
            val symbolsParam = pairs.joinToString(",", prefix = "[\"", postfix = "\"]",
                separator = "\",\"")
            val url = "$BASE_URL/api/v3/ticker/24hr?symbols=$symbolsParam&type=MINI"

            Log.d(TAG, "Fetching: $url")

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "CryptoDeskWidget/1.0")
                .get()
                .build()

            val response = client.newCall(request).execute()

            if (!response.isSuccessful) {
                return Result.failure(Exception("HTTP ${response.code}: ${response.message}"))
            }

            val body = response.body?.string()
                ?: return Result.failure(Exception("Empty response body"))

            val tickers = parseTickers(body)
            Log.d(TAG, "Fetched ${tickers.size} tickers successfully")
            Result.success(tickers)

        } catch (e: Exception) {
            Log.e(TAG, "Fetch failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Build a full PortfolioSnapshot from coin configs.
     * Uses public Binance API — no API key needed.
     */
    fun buildSnapshot(configs: List<CoinConfig>): Result<PortfolioSnapshot> {
        val pairs = configs.map { it.pair }
        val tickersResult = fetchTickers(pairs)

        return tickersResult.map { tickers ->
            val tickerMap = tickers.associateBy { it.symbol }

            val coinData = configs.mapNotNull { cfg ->
                val ticker = tickerMap[cfg.pair] ?: return@mapNotNull null
                CoinDisplayData(
                    symbol = cfg.symbol,
                    color  = cfg.color,
                    qty    = cfg.qty,
                    price  = ticker.lastPrice,
                    changePercent = ticker.priceChangePercent
                )
            }

            // Total portfolio value
            val totalValue = coinData.sumOf { it.valueUsd }

            // 24h P&L: for each coin, calculate how much value changed in 24h
            // valueNow = qty * price
            // value24hAgo = qty * (price / (1 + changePct/100))
            val totalPnl = coinData.sumOf { coin ->
                val priceNow = coin.price
                val price24hAgo = priceNow / (1.0 + coin.changePercent / 100.0)
                coin.qty * (priceNow - price24hAgo)
            }

            // Previous total value (before 24h change)
            val prevTotal = totalValue - totalPnl
            val totalPnlPct = if (prevTotal > 0) (totalPnl / prevTotal) * 100.0 else 0.0

            PortfolioSnapshot(
                coins = coinData,
                totalValueUsd = totalValue,
                totalPnl24hUsd = totalPnl,
                totalPnl24hPct = totalPnlPct
            )
        }
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private fun parseTickers(json: String): List<TickerData> {
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj: JSONObject = arr.getJSONObject(i)
                TickerData(
                    symbol              = obj.getString("symbol"),
                    lastPrice           = obj.getString("lastPrice").toDouble(),
                    priceChangePercent  = obj.getString("priceChangePercent").toDouble()
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Parse error: ${e.message}", e)
            emptyList()
        }
    }
}
