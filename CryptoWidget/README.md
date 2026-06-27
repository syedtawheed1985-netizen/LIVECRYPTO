# CryptoDesk — Samsung Galaxy Widget
### Live crypto portfolio on your S26 Ultra home screen, 24/7

---

## What it does

A native Android home screen widget that shows:
- **Total portfolio value** in USD
- **24h P&L** (profit/loss in $ and %)
- **Individual coin prices** — BTC, ETH, BNB, SOL, XRP
- **% change per coin** with green/red badges
- **Auto-refresh every 5 minutes**, survives screen-off and Doze

---

## How to build & install

### Prerequisites
- Android Studio Hedgehog (2023.1.1) or newer
- JDK 17
- Android SDK 34

### Steps
```bash
# 1. Open project in Android Studio
File → Open → select the CryptoWidget/ folder

# 2. Sync Gradle
Android Studio will auto-prompt — click "Sync Now"

# 3. Connect your Samsung S26 Ultra via USB
# Enable Developer Options → USB Debugging

# 4. Run
Click ▶ Run (Shift+F10)
```

---

## Setup on your phone

### First-time setup
1. Open the **CryptoDesk** app
2. Enter your coin quantities (how much BTC, ETH, BNB, SOL, XRP you hold)
3. Optionally enter a Binance **read-only API key** (for auto-sync of balances)
4. Tap **Save & Add Widget to Home**

### Add widget to home screen
1. Long-press your home screen → **Widgets**
2. Scroll to **CryptoDesk Portfolio Widget**
3. Drag to your preferred position (recommended: 4×3 cells)

---

## API Key setup (optional but recommended)

The widget fetches **live prices** using Binance's **public API** — no login required.

Your API key is only used if you want the widget to **auto-read your actual Binance balances** instead of manually entering quantities.

### Create a safe read-only key on Binance:
1. Log into Binance → **Account** → **API Management**
2. Create new API → label it "CryptoDesk Widget"
3. **Enable only:** "Read Info" (Enable Reading)
4. **Disable everything else:** No Spot trading, no withdrawal, no futures
5. Restrict to your device IP for extra security
6. Copy the API Key and Secret into the app

---

## Samsung-specific: Keep widget alive 24/7

Samsung One UI aggressively sleeps apps. Follow these steps to ensure 5-minute refresh works:

### Battery optimisation (REQUIRED)
```
Settings → Battery → Background usage limits
→ Never sleeping apps → Add CryptoDesk
```

### Exact alarms (Android 12+)
```
Settings → Apps → CryptoDesk → Battery
→ Unrestricted (allow background activity)
```

### If widget still doesn't update:
```
Settings → Apps → CryptoDesk → Permissions
→ Alarms & Reminders → Allow
```

---

## Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                    Home Screen                              │
│   ┌─────────────────────────────────────────────────┐      │
│   │  CryptoDesk Widget (RemoteViews)                │      │
│   │  Total: $XX,XXX  │  24h: +$XXX (+2.3%)         │      │
│   │  BTC  $67,432  0.4821  +2.34%                   │      │
│   │  ETH   $3,512  3.2150  -1.12%                   │      │
│   └─────────────────────────────────────────────────┘      │
└─────────────────────────────────────────────────────────────┘
         ↑ RemoteViews.updateAppWidget()
         │
┌────────────────────┐    ┌──────────────────────────────┐
│ CryptoWidgetProvider│    │ AlarmManager (exact, 5 min)  │
│ (AppWidgetProvider) │◄───│ Survives Doze via            │
│                     │    │ setExactAndAllowWhileIdle    │
└────────────────────┘    └──────────────────────────────┘
         │
         ▼ startForegroundService()
┌────────────────────┐
│ WidgetRefreshService│  (Foreground Service — survives Samsung sleep)
│                     │
│  Coroutine (IO)     │
│       │             │
│       ▼             │
│ BinanceRepository   │──► GET /api/v3/ticker/24hr (public, no auth)
│                     │    Returns: lastPrice, priceChangePercent
│       │             │
│       ▼             │
│ PrefsManager.save() │
└────────────────────┘
         │
         ▼
┌────────────────────┐
│ updateWidgetWith   │──► RemoteViews applied to all widget instances
│ Snapshot()         │
└────────────────────┘

On reboot:
BootReceiver → re-schedules AlarmManager → resumes 5-min cycle
```

---

## Data source

**Binance Public REST API** — no authentication required for price data:
```
GET https://api.binance.com/api/v3/ticker/24hr?symbols=["BTCUSDT","ETHUSDT","BNBUSDT","SOLUSDT","XRPUSDT"]
```
- Rate limit: 40 requests/second (we use 1 request per 5 minutes — well within limits)
- Data: `lastPrice`, `priceChangePercent`

---

## File structure

```
CryptoWidget/
├── app/src/main/
│   ├── java/com/cryptowidget/
│   │   ├── Models.kt                 ← Data classes
│   │   ├── PrefsManager.kt           ← Encrypted local storage
│   │   ├── BinanceRepository.kt      ← Binance API client
│   │   ├── CryptoWidgetProvider.kt   ← AppWidgetProvider (widget brain)
│   │   ├── WidgetRefreshService.kt   ← Foreground service (background fetch)
│   │   ├── WidgetScheduler.kt        ← AlarmManager 5-min scheduler
│   │   ├── BootReceiver.kt           ← Re-schedules alarm after reboot
│   │   ├── ConfigActivity.kt         ← Setup screen (launch icon)
│   │   └── WidgetConfigActivity.kt   ← Widget placement config
│   └── res/
│       ├── layout/
│       │   ├── widget_layout.xml      ← Main widget RemoteViews layout
│       │   ├── widget_coin_row.xml    ← Per-coin row
│       │   └── activity_config.xml   ← App config screen
│       ├── xml/crypto_widget_info.xml ← Widget metadata
│       └── drawable/                  ← Backgrounds, icons, badges
└── README.md
```

---

## Adding more coins

In `BinanceRepository.kt`, the coins come from `PrefsManager.getCoinConfigs()`.
To add USDT, DOGE, or any other Binance-listed coin:

1. Add an `EditText` in `activity_config.xml`
2. Add a `KEY_QTY_XXX` constant and save/load logic in `PrefsManager.kt`
3. Add the `CoinConfig("XXX", "XXXUSDT", "#colorhex", qty)` in `getCoinConfigs()`
4. Add a `<include layout="@layout/widget_coin_row" android:id="@+id/row_coinX" />` in `widget_layout.xml`
5. Map the new row ID in `CryptoWidgetProvider.kt`'s `rowIds` list

---

*CryptoDesk is not affiliated with Binance. Price data is sourced from Binance's public API.*
