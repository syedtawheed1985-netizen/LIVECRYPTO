package com.cryptowidget

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.*

/**
 * Main launcher activity — opened when user taps the app icon OR taps the widget.
 *
 * Lets the user:
 *  1. Enter their Binance read-only API key (optional — only needed to auto-sync balances)
 *  2. Manually enter coin quantities
 *  3. Save → triggers immediate widget refresh
 *  4. Test Connection → verifies Binance API is reachable
 */
class ConfigActivity : AppCompatActivity() {

    private val uiScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private lateinit var etApiKey: EditText
    private lateinit var etApiSecret: EditText
    private lateinit var etBtc: EditText
    private lateinit var etEth: EditText
    private lateinit var etBnb: EditText
    private lateinit var etSol: EditText
    private lateinit var etXrp: EditText
    private lateinit var btnSave: Button
    private lateinit var btnTest: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_config)

        bindViews()
        loadSavedValues()
        setupClickListeners()
    }

    override fun onDestroy() {
        uiScope.cancel()
        super.onDestroy()
    }

    // ── View binding ─────────────────────────────────────────────────────────

    private fun bindViews() {
        etApiKey    = findViewById(R.id.et_api_key)
        etApiSecret = findViewById(R.id.et_api_secret)
        etBtc       = findViewById(R.id.et_btc)
        etEth       = findViewById(R.id.et_eth)
        etBnb       = findViewById(R.id.et_bnb)
        etSol       = findViewById(R.id.et_sol)
        etXrp       = findViewById(R.id.et_xrp)
        btnSave     = findViewById(R.id.btn_save)
        btnTest     = findViewById(R.id.btn_test)
    }

    private fun loadSavedValues() {
        // Load previously saved API key (masked)
        val savedKey = PrefsManager.getApiKey(this)
        if (savedKey.isNotBlank()) {
            etApiKey.setText(savedKey)
            etApiSecret.hint = "Secret saved (tap to change)"
        }

        // Load holdings
        val configs = PrefsManager.getCoinConfigs(this)
        val map = configs.associateBy { it.symbol }
        etBtc.setText(if (map["BTC"]?.qty != 0.0) "%.4f".format(map["BTC"]?.qty) else "")
        etEth.setText(if (map["ETH"]?.qty != 0.0) "%.4f".format(map["ETH"]?.qty) else "")
        etBnb.setText(if (map["BNB"]?.qty != 0.0) "%.4f".format(map["BNB"]?.qty) else "")
        etSol.setText(if (map["SOL"]?.qty != 0.0) "%.4f".format(map["SOL"]?.qty) else "")
        etXrp.setText(if (map["XRP"]?.qty != 0.0) "%.4f".format(map["XRP"]?.qty) else "")
    }

    // ── Click listeners ───────────────────────────────────────────────────────

    private fun setupClickListeners() {
        btnSave.setOnClickListener { saveAndRefresh() }
        btnTest.setOnClickListener { testConnection() }
    }

    private fun saveAndRefresh() {
        val apiKey    = etApiKey.text.toString().trim()
        val apiSecret = etApiSecret.text.toString().trim()
        val btc = etBtc.text.toString().toDoubleOrNull() ?: 0.0
        val eth = etEth.text.toString().toDoubleOrNull() ?: 0.0
        val bnb = etBnb.text.toString().toDoubleOrNull() ?: 0.0
        val sol = etSol.text.toString().toDoubleOrNull() ?: 0.0
        val xrp = etXrp.text.toString().toDoubleOrNull() ?: 0.0

        // Validate
        if (btc + eth + bnb + sol + xrp == 0.0) {
            toast("⚠ Enter at least one holding quantity")
            return
        }

        // Save
        if (apiKey.isNotBlank()) {
            PrefsManager.saveCredentials(this, apiKey, apiSecret)
        }
        PrefsManager.saveHoldings(this, btc, eth, bnb, sol, xrp)

        // Ensure scheduler is running
        WidgetScheduler.schedule(this)

        // Trigger immediate widget refresh
        val refreshIntent = android.content.Intent(this, WidgetRefreshService::class.java)
        startForegroundService(refreshIntent)

        toast("✅ Saved! Widget will refresh in a moment.")
        Log.d("ConfigActivity", "Holdings saved: BTC=$btc ETH=$eth BNB=$bnb SOL=$sol XRP=$xrp")
    }

    private fun testConnection() {
        btnTest.isEnabled = false
        btnTest.text = "Testing…"

        uiScope.launch {
            val result = withContext(Dispatchers.IO) {
                BinanceRepository.fetchTickers(listOf("BTCUSDT", "ETHUSDT"))
            }
            btnTest.isEnabled = true
            btnTest.text = "Test Connection"

            result.fold(
                onSuccess = { tickers ->
                    val btcPrice = tickers.find { it.symbol == "BTCUSDT" }?.lastPrice
                    toast("✅ Connected! BTC = \$${"%.2f".format(btcPrice)}")
                },
                onFailure = { err ->
                    toast("❌ Connection failed: ${err.message}")
                }
            )
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }
}
