# RupeeLedger — Personal Finance Tracker (Native Android)

A native, offline-first Android application built with **Kotlin, Jetpack Compose, Material 3, Room, DataStore, Kotlin Coroutines/Flow, MVVM**, and **NotificationListenerService** for accurate Indian Rupee (`₹`) tracking.

## Core Financial Guarantees

1. **Integer paise arithmetic** (`Long`) everywhere — zero floating-point rounding drift.
2. **Exact reconciliation invariant**:
   `Mother's Savings + My Savings + Available to Spend + Unallocated Bank Funds == Actual Tracked Bank Balance`
3. **Independent protected savings**: `Mother's Savings` and `My Savings` are strictly separate and are **never** automatically deducted to cover an expense. Moving money out requires explicit confirmation.
4. **No double-counting**:
   - Internal transfers and savings allocations never change Bank Balance, Total Gained, or Total Spent.
   - Micro-Earnings (even ₹5 / ₹10) live in an independent off-bank module.
   - Pending rewards are excluded from received balances and platform wallets.
   - Reward points are tracked separately from ₹ cash.
   - Gift-card redemptions never inflate bank balance.
   - Withdrawing from a tracked platform wallet into SBI is recorded as a **transfer** (`PLATFORM_TO_BANK_WITHDRAWAL`), never as new income a second time.
5. **Single source of truth**: Editing or deleting any transaction immediately recalculates all dependent bank, savings, spending, and goal balances.

## Features

- **Onboarding**: Starts with your real SBI (or primary bank) opening balance and optional starting allocations — zero fictional data.
- **Home Dashboard** (exact order): Total Account Balance → Total Gained & Total Spent → Mother's Savings → My Savings → Available to Spend → Micro-Earnings shortcut → Recent Transactions.
- **Transactions**: Full ledger with search, time/type/category filters, daily grouping, edit, delete with confirmation, and pending alert review queue.
- **Micro-Earnings**: Sources management, cash/wallet/points/gift-card tracking, daily/weekly/monthly totals, 30-day accumulation & platform breakdown charts, mark received, redeem as gift card, withdraw to bank (as transfer).
- **Analytics**: Overview, Income, Expenses, Savings (growth curves + goals), and Micro-Earnings — zero fake income projections.
- **Savings Goals**: Optional goals linked to Mother's Savings or My Savings.
- **Bank Balance Reconciliation**: Compare actual SBI balance against recorded balance, verify every rupee, create explicit adjustments (never silently alter history).
- **Allocation Rules**: Optional source-based percentage or fixed-amount split rules.
- **Settings**: Profile, multiple bank accounts, notification detection settings, savings category labels, CSV export, JSON backup & restore, Light/Dark/System themes, and optional Biometric/Device Lock.

## How to Enable Automatic Transaction Detection

1. Open **RupeeLedger → Settings → Transaction Detection**.
2. Tap **Enable Access** — Android opens *Notification access*.
3. Toggle **RupeeLedger Transaction Detector** ON and allow access.
4. Return to the app and tap **Refresh** (badge changes to **Enabled**).
5. On phones with aggressive battery management (Xiaomi/MIUI, OnePlus/ColorOS, Realme, Oppo, Vivo, Samsung), set **Battery usage → Unrestricted** for RupeeLedger so Android keeps the listener active.

### Important Privacy & Technical Limitations

- Notification access is **not** direct bank API access; it can only read alerts that banks/UPI/SMS apps actually post.
- Processing is **100% local on-device**. Only allowlisted financial/SMS/reward apps are checked.
- Messages containing OTPs, MPINs, UPI PINs, CVVs, passwords, or promotional spam are immediately rejected.
- By default, detected alerts enter the **Pending Review** queue for confirmation. You can optionally enable auto-recording for `HIGH` confidence alerts in Settings.
- Manual entry and Bank Balance Reconciliation remain available anytime as a reliable backup.

## Build & Install

### Prerequisites
- JDK 17
- Android SDK (`platforms;android-34`, `build-tools;34.0.0`, `platform-tools`)
- Gradle 8.7 (or Android Studio Koala+)

### Commands
```powershell
# Run unit tests
.\gradlew.bat testDebugUnitTest

# Build debug APK
.\gradlew.bat assembleDebug
```

The installable APK is generated at:
`app\build\outputs\apk\debug\app-debug.apk`

### Installing on an Android Phone
1. Copy `app-debug.apk` to your phone (USB, Drive, or WhatsApp self-chat).
2. Tap the APK file and allow **Install unknown apps** for your file manager/browser if prompted.
3. Open **RupeeLedger** and enter your real SBI balance.

Or via USB debugging:
```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
