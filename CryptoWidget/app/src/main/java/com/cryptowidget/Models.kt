package com.cryptowidget

/**
 * Represents one coin in the user's portfolio.
 * @param symbol  Binance ticker symbol e.g. "BTC"
 * @param pair    Trading pair for price fetch e.g. "BTCUSDT"
 * @param color   Hex color string for the dot indicator
 * @param qty     How many coins the user holds (set in ConfigActivity)
 */
data class CoinConfig(
    val symbol: String,
    val pair: String,
    val color: String,
    val qty: Double
)

/**
 * Live price data returned by Binance /api/v3/ticker/24hr
 */
data class TickerData(
    val symbol: String,
    val lastPrice: Double,
    val priceChangePercent: Double
)

/**
 * Combined display data for one row in the widget
 */
data class CoinDisplayData(
    val symbol: String,
    val color: String,
    val qty: Double,
    val price: Double,
    val changePercent: Double
) {
    val valueUsd: Double get() = qty * price
    val isPositive: Boolean get() = changePercent >= 0

    fun formattedPrice(): String {
        return if (price >= 1.0) "$${"%,.2f".format(price)}"
        else "${"$%.4f".format(price)}"
    }

    fun formattedChange(): String {
        val sign = if (isPositive) "+" else ""
        return "$sign${"%.2f".format(changePercent)}%"
    }

    fun formattedQty(): String = "%.4f".format(qty)

    fun formattedValue(): String = "$${"%,.2f".format(valueUsd)}"
}

/**
 * Aggregated portfolio snapshot
 */
data class PortfolioSnapshot(
    val coins: List<CoinDisplayData>,
    val totalValueUsd: Double,
    val totalPnl24hUsd: Double,
    val totalPnl24hPct: Double,
    val lastUpdatedMs: Long = System.currentTimeMillis()
) {
    fun formattedTotal(): String = "$${"%,.2f".format(totalValueUsd)}"

    fun formattedPnl(): String {
        val sign = if (totalPnl24hUsd >= 0) "+" else ""
        return "$sign${"$%,.2f".format(totalPnl24hUsd)}"
    }

    fun isPnlPositive(): Boolean = totalPnl24hUsd >= 0
}
