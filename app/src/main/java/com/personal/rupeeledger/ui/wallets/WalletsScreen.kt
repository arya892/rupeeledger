package com.personal.rupeeledger.ui.wallets

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.calculator.WalletCalculator
import com.personal.rupeeledger.domain.model.BalanceSourceStatus
import com.personal.rupeeledger.domain.model.DEFAULT_WALLET_PLATFORMS
import com.personal.rupeeledger.domain.model.DigitalWallet
import com.personal.rupeeledger.domain.model.ExpiryFilter
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.GiftCard
import com.personal.rupeeledger.domain.model.GiftCardStatus
import com.personal.rupeeledger.domain.model.WalletAnalyticsRange
import com.personal.rupeeledger.domain.model.WalletTransaction
import com.personal.rupeeledger.domain.model.WalletTxType
import com.personal.rupeeledger.domain.model.WalletType
import com.personal.rupeeledger.ui.MainUiState
import com.personal.rupeeledger.ui.components.ChartPoint
import com.personal.rupeeledger.ui.components.EmptyStateMessage
import com.personal.rupeeledger.ui.components.FintechCard
import com.personal.rupeeledger.ui.components.PillBadge
import com.personal.rupeeledger.ui.components.SectionHeader
import com.personal.rupeeledger.ui.components.SimpleBarChart
import com.personal.rupeeledger.ui.components.SimpleLineChart
import com.personal.rupeeledger.ui.components.expenseColor
import com.personal.rupeeledger.ui.components.formatShortDate
import com.personal.rupeeledger.ui.components.formatTimestamp
import com.personal.rupeeledger.ui.components.incomeColor
import com.personal.rupeeledger.ui.components.isAppDark
import com.personal.rupeeledger.ui.components.transferColor
import com.personal.rupeeledger.ui.theme.AmberContainerDark
import com.personal.rupeeledger.ui.theme.AmberContainerLight
import com.personal.rupeeledger.ui.theme.AmberWarning
import com.personal.rupeeledger.ui.theme.AmberWarningDark
import com.personal.rupeeledger.util.ExpiryReminderHelper
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WalletsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onOpenWalletDetail: (Long) -> Unit,
    onAddWallet: (DigitalWallet) -> Unit,
    onUpdateWallet: (DigitalWallet, Long) -> Unit,
    onUpdateBalance: (Long, Long, String) -> Unit,
    onDeleteWallet: (DigitalWallet) -> Unit,
    onTransferToBank: (DigitalWallet, Long, Long, FinancialBucket, String) -> Unit,
    onAddGiftCard: (GiftCard) -> Unit,
    onRedeemGiftCard: (Long, Long, String, String) -> Unit,
    onMarkCardExpired: (GiftCard) -> Unit,
    onDeleteGiftCard: (GiftCard) -> Unit,
    onUpdateWalletTx: (WalletTransaction) -> Unit,
    onDeleteWalletTx: (WalletTransaction) -> Unit
) {
    val context = LocalContext.current
    val dark = isAppDark()
    val snap = state.walletSnapshot
    val tabs = listOf("Overview", "Gift Cards", "History", "Analytics")
    var selectedTab by remember { mutableIntStateOf(0) }

    var showAddWallet by remember { mutableStateOf(false) }
    var editingWallet by remember { mutableStateOf<DigitalWallet?>(null) }
    var showAddCard by remember { mutableStateOf(false) }
    var redeemingCard by remember { mutableStateOf<GiftCard?>(null) }
    var expiryFilter by remember { mutableStateOf(ExpiryFilter.ALL) }
    var historyQuery by remember { mutableStateOf("") }
    var historyPlatform by remember { mutableStateOf<String?>(null) }
    var historyType by remember { mutableStateOf<WalletTxType?>(null) }
    var editingTx by remember { mutableStateOf<WalletTransaction?>(null) }
    var deletingTx by remember { mutableStateOf<WalletTransaction?>(null) }
    var analyticsRange by remember { mutableStateOf(WalletAnalyticsRange.MONTHLY) }

    if (showAddWallet || editingWallet != null) {
        WalletFormDialog(
            existing = editingWallet,
            onDismiss = { showAddWallet = false; editingWallet = null },
            onSave = { wallet ->
                if (editingWallet == null) onAddWallet(wallet)
                else onUpdateWallet(wallet, editingWallet!!.currentBalancePaise)
                showAddWallet = false
                editingWallet = null
            }
        )
    }

    if (showAddCard) {
        AddGiftCardDialog(
            wallets = state.wallets.filter { it.walletType.isMonetaryEligible },
            onDismiss = { showAddCard = false },
            onSave = { card -> onAddGiftCard(card); showAddCard = false }
        )
    }

    redeemingCard?.let { card ->
        RedeemGiftCardDialog(
            card = card,
            onDismiss = { redeemingCard = null },
            onConfirm = { amt, desc, note ->
                onRedeemGiftCard(card.id, amt, desc, note)
                redeemingCard = null
            }
        )
    }

    editingTx?.let { tx ->
        EditWalletTxDialog(
            tx = tx,
            onDismiss = { editingTx = null },
            onSave = { onUpdateWalletTx(it); editingTx = null }
        )
    }

    deletingTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { deletingTx = null },
            title = { Text("Delete Wallet Record?") },
            text = { Text("Delete \"${tx.description}\" (${CurrencyFormatter.formatInr(tx.amountPaise)})? Linked wallet/voucher balance will revert cleanly.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = { onDeleteWalletTx(tx); deletingTx = null }
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deletingTx = null }) { Text("Cancel") } }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text("Wallets & Gift Cards", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Separate from SBI bank & savings",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (snap.expiringSoonCount > 0) {
                        IconButton(onClick = {
                            val ok = ExpiryReminderHelper.notifyExpiringSoon(context, snap.expiringSoonCards)
                            Toast.makeText(
                                context,
                                if (ok) "Expiry reminder sent" else "Grant notification permission in Settings for alerts",
                                Toast.LENGTH_SHORT
                            ).show()
                        }) {
                            Icon(Icons.Outlined.NotificationsActive, contentDescription = "Send expiry reminder")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { if (selectedTab == 1) showAddCard = true else showAddWallet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = if (selectedTab == 1) "Add gift card" else "Add wallet")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top KPI Overview (sage green card matching Warm Minimal design system)
            item {
                FintechCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    cornerRadius = 24.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "TOTAL TRACKED WALLET VALUE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PillBadge(
                            text = "Off-Bank",
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        CurrencyFormatter.formatInr(snap.totalEligibleValuePaise, showDecimalsWhenZero = true),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Wallets ${CurrencyFormatter.formatInr(snap.totalCashWalletValuePaise)}  ·  Gift cards ${CurrencyFormatter.formatInr(snap.totalEligibleGiftCardValuePaise)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        WalletKpi("Active Wallets", snap.activeWalletCount.toString())
                        WalletKpi("Active Cards", snap.activeGiftCardCount.toString())
                        WalletKpi("Redeemed", CurrencyFormatter.formatInr(snap.totalRedeemedPaise))
                        WalletKpi(
                            "Expiring Soon",
                            snap.expiringSoonCount.toString(),
                            highlight = snap.expiringSoonCount > 0
                        )
                    }
                    if (snap.totalUnknownPointsCount > 0L) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Plus ${snap.totalUnknownPointsCount} reward pts (unknown ₹ value — excluded from total)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Section Tabs
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tabs.forEachIndexed { idx, label ->
                        FilterChip(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            label = { Text(label) }
                        )
                    }
                }
            }

            when (selectedTab) {
                // ---- TAB 0: OVERVIEW & WALLETS ----
                0 -> {
                    item {
                        FintechCard {
                            Text("Wallet & Gift Card Distribution", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Proportional to eligible active balances only",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            InteractiveWalletDonutChart(
                                segments = snap.donutSegments,
                                totalEligiblePaise = snap.totalEligibleValuePaise
                            )
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Your Digital Wallets",
                            actionLabel = "+ Add Wallet",
                            onAction = { showAddWallet = true }
                        )
                    }

                    if (state.wallets.isEmpty()) {
                        item {
                            FintechCard {
                                EmptyStateMessage(
                                    icon = Icons.Outlined.AccountBalanceWallet,
                                    title = "No wallets added yet",
                                    subtitle = "Track Amazon Pay, Zomato, Myntra, Flipkart, BookMyShow, or any custom platform."
                                )
                                Button(
                                    onClick = { showAddWallet = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Add Your First Wallet") }
                            }
                        }
                    } else {
                        state.wallets.forEach { wallet ->
                            item(key = "w_${wallet.id}") {
                                WalletListCard(
                                    wallet = wallet,
                                    onClick = { onOpenWalletDetail(wallet.id) },
                                    onEdit = { editingWallet = wallet }
                                )
                            }
                        }
                    }
                }

                // ---- TAB 1: GIFT CARDS & VOUCHERS ----
                1 -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Gift Cards & Vouchers", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { showAddCard = true }) { Text("+ Add Card") }
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ExpiryFilter.entries.forEach { f ->
                                FilterChip(
                                    selected = expiryFilter == f,
                                    onClick = { expiryFilter = f },
                                    label = { Text(f.displayName) }
                                )
                            }
                        }
                    }

                    val todayDay = LocalDate.now().toEpochDay()
                    val filteredCards = state.giftCards.filter { card ->
                        val eff = WalletCalculator.effectiveStatus(card, todayDay)
                        when (expiryFilter) {
                            ExpiryFilter.ALL -> true
                            ExpiryFilter.EXPIRING_SOON -> WalletCalculator.isExpiringSoon(card, todayDay)
                            ExpiryFilter.ACTIVE -> eff == GiftCardStatus.ACTIVE
                            ExpiryFilter.PARTIALLY_REDEEMED -> eff == GiftCardStatus.PARTIALLY_REDEEMED
                            ExpiryFilter.EXPIRED -> eff == GiftCardStatus.EXPIRED
                            ExpiryFilter.FULLY_REDEEMED -> eff == GiftCardStatus.FULLY_REDEEMED
                        }
                    }

                    if (filteredCards.isEmpty()) {
                        item {
                            FintechCard {
                                EmptyStateMessage(
                                    icon = Icons.Outlined.CardGiftcard,
                                    title = "No gift cards or vouchers",
                                    subtitle = "Add multiple gift cards per platform and track partial redemptions & expiry dates."
                                )
                                if (state.giftCards.isEmpty()) {
                                    Button(
                                        onClick = { showAddCard = true },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Add Gift Card / Voucher") }
                                }
                            }
                        }
                    } else {
                        filteredCards.forEach { card ->
                            item(key = "gc_${card.id}") {
                                GiftCardItemCard(
                                    card = card,
                                    dark = dark,
                                    onRedeem = { redeemingCard = card },
                                    onMarkExpired = { onMarkCardExpired(card) },
                                    onDelete = { onDeleteGiftCard(card) }
                                )
                            }
                        }
                    }
                }

                // ---- TAB 2: WALLET TRANSACTION HISTORY ----
                2 -> {
                    item {
                        OutlinedTextField(
                            value = historyQuery,
                            onValueChange = { historyQuery = it },
                            placeholder = { Text("Search description, platform, notes...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium
                        )
                    }
                    val platforms = state.walletTransactions.map { it.platform }.distinct().sorted()
                    if (platforms.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(selected = historyPlatform == null, onClick = { historyPlatform = null }, label = { Text("All Platforms") })
                                platforms.forEach { p ->
                                    FilterChip(selected = historyPlatform == p, onClick = { historyPlatform = if (historyPlatform == p) null else p }, label = { Text(p) })
                                }
                            }
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(selected = historyType == null, onClick = { historyType = null }, label = { Text("All Types") })
                            WalletTxType.entries.forEach { t ->
                                FilterChip(selected = historyType == t, onClick = { historyType = if (historyType == t) null else t }, label = { Text(t.displayName) })
                            }
                        }
                    }

                    val filteredTx = state.walletTransactions.filter { tx ->
                        val q = historyQuery.isBlank() ||
                            tx.description.contains(historyQuery, ignoreCase = true) ||
                            tx.platform.contains(historyQuery, ignoreCase = true) ||
                            tx.notes.contains(historyQuery, ignoreCase = true)
                        val p = historyPlatform == null || tx.platform == historyPlatform
                        val t = historyType == null || tx.type == historyType
                        q && p && t
                    }

                    if (filteredTx.isEmpty()) {
                        item {
                            FintechCard {
                                EmptyStateMessage(
                                    icon = Icons.Outlined.ReceiptLong,
                                    title = "No wallet transactions yet",
                                    subtitle = "Updates, gift cards, redemptions, and bank transfers appear here."
                                )
                            }
                        }
                    } else {
                        item {
                            FintechCard {
                                filteredTx.forEachIndexed { idx, tx ->
                                    WalletTxRow(
                                        tx = tx,
                                        onEdit = { editingTx = tx },
                                        onDelete = { deletingTx = tx }
                                    )
                                    if (idx < filteredTx.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                    }
                                }
                            }
                        }
                    }
                }

                // ---- TAB 3: WALLET ANALYTICS ----
                3 -> {
                    item {
                        FintechCard {
                            Text("Summary Statistics", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(10.dp))
                            SummaryKv("Total Amount Added", CurrencyFormatter.formatInr(snap.totalAddedPaise))
                            SummaryKv("Total Amount Redeemed", CurrencyFormatter.formatInr(snap.totalRedeemedPaise))
                            SummaryKv("Current Eligible Value", CurrencyFormatter.formatInr(snap.totalEligibleValuePaise))
                            SummaryKv("Active Wallets", snap.activeWalletCount.toString())
                            SummaryKv("Active Gift Cards", snap.activeGiftCardCount.toString())
                            SummaryKv("Upcoming Expirations", snap.expiringSoonCount.toString())
                            SummaryKv("Expired Vouchers", snap.expiredGiftCardCount.toString())
                        }
                    }
                    item {
                        FintechCard {
                            Text("Wallet Value Over Time", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                WalletAnalyticsRange.entries.forEach { r ->
                                    FilterChip(
                                        selected = analyticsRange == r,
                                        onClick = { analyticsRange = r },
                                        label = { Text(r.displayName) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            val series = remember(state.walletTransactions, analyticsRange) {
                                WalletCalculator.computeValueOverTime(state.walletTransactions, analyticsRange)
                                    .map { ChartPoint(it.label, it.valuePaise) }
                            }
                            SimpleLineChart(points = series, lineColor = MaterialTheme.colorScheme.primary)
                        }
                    }
                    item {
                        FintechCard {
                            Text("Monthly Redemptions", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(10.dp))
                            val bars = remember(state.walletTransactions) {
                                WalletCalculator.computeMonthlyRedemptions(state.walletTransactions)
                                    .map { ChartPoint(it.label, it.valuePaise) }
                            }
                            SimpleBarChart(bars = bars, barColor = expenseColor())
                        }
                    }
                    item {
                        FintechCard {
                            Text("Current Distribution", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(10.dp))
                            InteractiveWalletDonutChart(
                                segments = snap.donutSegments,
                                totalEligiblePaise = snap.totalEligibleValuePaise
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WalletDetailScreen(
    wallet: DigitalWallet,
    state: MainUiState,
    onBack: () -> Unit,
    onUpdateBalance: (Long, String) -> Unit,
    onEditWallet: (DigitalWallet) -> Unit,
    onTransferToBank: (Long, Long, FinancialBucket, String) -> Unit,
    onDeleteWallet: () -> Unit,
    onDeleteTx: (WalletTransaction) -> Unit
) {
    var showBalanceUpdate by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var showTransfer by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val walletTxs = remember(state.walletTransactions, wallet.id) {
        state.walletTransactions.filter { it.walletId == wallet.id }
    }

    if (showBalanceUpdate) {
        var balText by remember {
            mutableStateOf(
                if (wallet.walletType.isMonetaryEligible) CurrencyFormatter.toPlainRupeesString(wallet.currentBalancePaise)
                else wallet.rewardPointsCount.toString()
            )
        }
        var note by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showBalanceUpdate = false },
            title = { Text("Update ${wallet.name} Balance") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Updates are manual — RupeeLedger never pretends to directly connect to ${wallet.platform}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = balText,
                        onValueChange = { balText = it; err = null },
                        label = { Text(if (wallet.walletType.isMonetaryEligible) "Latest Balance (₹)" else "Latest Points") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (wallet.walletType.isMonetaryEligible) {
                        val p = CurrencyFormatter.parseRupeesToPaise(balText)
                        if (p == null || p < 0L) { err = "Enter a valid non-negative balance"; return@Button }
                        onUpdateBalance(p, note.trim())
                    } else {
                        val pts = balText.toLongOrNull()
                        if (pts == null || pts < 0L) { err = "Enter valid non-negative points"; return@Button }
                        onEditWallet(wallet.copy(rewardPointsCount = pts, balanceSourceStatus = BalanceSourceStatus.MANUAL))
                    }
                    showBalanceUpdate = false
                }) { Text("Save Balance") }
            },
            dismissButton = { TextButton(onClick = { showBalanceUpdate = false }) { Text("Cancel") } }
        )
    }

    if (showEdit) {
        WalletFormDialog(
            existing = wallet,
            onDismiss = { showEdit = false },
            onSave = { onEditWallet(it); showEdit = false }
        )
    }

    if (showTransfer && state.accounts.isNotEmpty()) {
        var amtText by remember { mutableStateOf(CurrencyFormatter.toPlainRupeesString(wallet.currentBalancePaise)) }
        var bankId by remember { mutableStateOf(state.accounts.firstOrNull { it.isPrimary }?.id ?: state.accounts.first().id) }
        var targetBucket by remember { mutableStateOf(FinancialBucket.UNALLOCATED) }
        var note by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showTransfer = false },
            title = { Text("Transfer to Bank Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Recorded as an internal transfer (not new income twice). Available: ${CurrencyFormatter.formatInr(wallet.currentBalancePaise)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = amtText,
                        onValueChange = { amtText = it; err = null },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Bank Account", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.accounts.forEach { acc ->
                            FilterChip(selected = bankId == acc.id, onClick = { bankId = acc.id }, label = { Text(acc.name) })
                        }
                    }
                    Text("Allocate To", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FinancialBucket.entries.forEach { b ->
                            FilterChip(selected = targetBucket == b, onClick = { targetBucket = b }, label = { Text(b.displayName, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val p = CurrencyFormatter.parseRupeesToPaise(amtText) ?: 0L
                    when {
                        p <= 0L -> err = "Enter a valid positive amount"
                        p > wallet.currentBalancePaise -> err = "Exceeds wallet balance"
                        else -> { onTransferToBank(p, bankId, targetBucket, note.trim()); showTransfer = false }
                    }
                }) { Text("Transfer") }
            },
            dismissButton = { TextButton(onClick = { showTransfer = false }) { Text("Cancel") } }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete Wallet?") },
            text = { Text("Delete \"${wallet.name}\" and its transaction history? Your SBI bank balance and savings are unaffected.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = { onDeleteWallet(); confirmDelete = false; onBack() }
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text(wallet.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { showEdit = true }) { Icon(Icons.Rounded.Edit, contentDescription = "Edit") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                FintechCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(wallet.platform, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        PillBadge(
                            text = wallet.balanceSourceStatus.displayName,
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (wallet.walletType.isMonetaryEligible) CurrencyFormatter.formatInr(wallet.currentBalancePaise, showDecimalsWhenZero = true)
                        else "${wallet.rewardPointsCount} pts",
                        style = MaterialTheme.typography.displaySmall
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${wallet.walletType.displayName}  ·  Updated ${formatTimestamp(wallet.lastUpdated)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (wallet.notes.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(wallet.notes, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { showBalanceUpdate = true }, modifier = Modifier.weight(1f)) {
                            Text("Update Balance")
                        }
                        if (wallet.walletType.isMonetaryEligible && wallet.currentBalancePaise > 0L && state.accounts.isNotEmpty()) {
                            OutlinedButton(onClick = { showTransfer = true }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.SwapHoriz, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("To Bank")
                            }
                        }
                    }
                }
            }

            item { SectionHeader(title = "Transaction History") }
            item {
                FintechCard {
                    if (walletTxs.isEmpty()) {
                        EmptyStateMessage(
                            icon = Icons.Outlined.ReceiptLong,
                            title = "No activity yet",
                            subtitle = "Balance updates and transfers for this wallet appear here."
                        )
                    } else {
                        walletTxs.forEachIndexed { idx, tx ->
                            WalletTxRow(tx = tx, onEdit = null, onDelete = { onDeleteTx(tx) })
                            if (idx < walletTxs.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletListCard(
    wallet: DigitalWallet,
    onClick: () -> Unit,
    onEdit: () -> Unit
) {
    FintechCard(onClick = onClick) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.AccountBalanceWallet, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(wallet.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${wallet.platform}  ·  ${wallet.balanceSourceStatus.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (wallet.walletType.isMonetaryEligible) CurrencyFormatter.formatInr(wallet.currentBalancePaise, showDecimalsWhenZero = true)
                    else "${wallet.rewardPointsCount} pts",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (!wallet.isActive) {
                    Text("Inactive", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit wallet", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GiftCardItemCard(
    card: GiftCard,
    dark: Boolean,
    onRedeem: () -> Unit,
    onMarkExpired: () -> Unit,
    onDelete: () -> Unit
) {
    val eff = WalletCalculator.effectiveStatus(card)
    val expiringSoon = WalletCalculator.isExpiringSoon(card)
    val progress = if (card.originalValuePaise > 0L) {
        (card.remainingValuePaise.toFloat() / card.originalValuePaise.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val badgeBg = when {
        eff == GiftCardStatus.EXPIRED -> MaterialTheme.colorScheme.errorContainer
        expiringSoon -> if (dark) AmberContainerDark else AmberContainerLight
        eff == GiftCardStatus.FULLY_REDEEMED -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val badgeFg = when {
        eff == GiftCardStatus.EXPIRED -> expenseColor()
        expiringSoon -> if (dark) AmberWarningDark else AmberWarning
        eff == GiftCardStatus.FULLY_REDEEMED -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primary
    }

    FintechCard(
        containerColor = if (eff == GiftCardStatus.ACTIVE || eff == GiftCardStatus.PARTIALLY_REDEEMED) MaterialTheme.colorScheme.surface
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(card.voucherName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    buildString {
                        append(card.platform)
                        card.expiryEpochDay?.let {
                            append("  ·  Exp ${LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("dd MMM yyyy"))}")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PillBadge(
                text = if (expiringSoon) "Expiring Soon" else eff.displayName,
                containerColor = badgeBg,
                contentColor = badgeFg
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Remaining: ${CurrencyFormatter.formatInr(card.remainingValuePaise)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("of ${CurrencyFormatter.formatInr(card.originalValuePaise)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50)),
            color = if (eff == GiftCardStatus.EXPIRED) expenseColor() else MaterialTheme.colorScheme.primary
        )
        if (card.includedInWalletId != null) {
            Spacer(Modifier.height(6.dp))
            Text("Included inside linked wallet balance (excluded from double count)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (eff == GiftCardStatus.ACTIVE || eff == GiftCardStatus.PARTIALLY_REDEEMED) {
                    OutlinedButton(onClick = onRedeem, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                        Text("Redeem", style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(onClick = onMarkExpired) { Text("Mark Expired", style = MaterialTheme.typography.labelSmall) }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete card", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun WalletTxRow(
    tx: WalletTransaction,
    onEdit: (() -> Unit)?,
    onDelete: () -> Unit
) {
    val accent = if (tx.isInflow) incomeColor() else if (tx.type == WalletTxType.TRANSFER_TO_BANK) transferColor() else expenseColor()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(tx.description, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                "${tx.platform}  ·  ${tx.type.displayName}  ·  ${formatShortDate(tx.timestamp)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Remaining: ${CurrencyFormatter.formatInr(tx.remainingBalancePaise)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = "${if (tx.isInflow) "+" else "-"}${CurrencyFormatter.formatInr(tx.amountPaise)}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent
        )
        if (onEdit != null) {
            IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun WalletKpi(label: String, value: String, highlight: Boolean = false) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) expenseColor() else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SummaryKv(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalletFormDialog(
    existing: DigitalWallet?,
    onDismiss: () -> Unit,
    onSave: (DigitalWallet) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var platform by remember { mutableStateOf(existing?.platform ?: "Amazon Pay") }
    var walletType by remember { mutableStateOf(existing?.walletType ?: WalletType.CASH_WALLET) }
    var balanceText by remember {
        mutableStateOf(
            existing?.let {
                if (it.walletType.isMonetaryEligible) CurrencyFormatter.toPlainRupeesString(it.currentBalancePaise)
                else it.rewardPointsCount.toString()
            }.orEmpty()
        )
    }
    var sourceStatus by remember { mutableStateOf(existing?.balanceSourceStatus ?: BalanceSourceStatus.MANUAL) }
    var isActive by remember { mutableStateOf(existing?.isActive ?: true) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing != null) "Edit Wallet" else "Add Digital Wallet") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it; err = null }, label = { Text("Wallet Name") }, placeholder = { Text("e.g. Amazon Pay Wallet") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Platform (tap or type custom below)", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DEFAULT_WALLET_PLATFORMS.forEach { p ->
                        FilterChip(selected = platform.equals(p, ignoreCase = true), onClick = { platform = p }, label = { Text(p, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                OutlinedTextField(value = platform, onValueChange = { platform = it }, label = { Text("Platform Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Wallet Type", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WalletType.entries.forEach { t ->
                        FilterChip(selected = walletType == t, onClick = { walletType = t }, label = { Text(t.displayName, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it; err = null },
                    label = { Text(if (walletType.isMonetaryEligible) "Current Balance (₹)" else "Reward Points Count") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Verification Status", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BalanceSourceStatus.entries.forEach { s ->
                        FilterChip(selected = sourceStatus == s, onClick = { sourceStatus = s }, label = { Text(s.displayName, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Active wallet", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank() || platform.isBlank()) { err = "Enter wallet name and platform"; return@Button }
                if (walletType.isMonetaryEligible) {
                    val paise = if (balanceText.isBlank()) 0L else CurrencyFormatter.parseRupeesToPaise(balanceText)
                    if (paise == null || paise < 0L) { err = "Enter a valid non-negative balance"; return@Button }
                    onSave(
                        DigitalWallet(
                            id = existing?.id ?: 0L,
                            name = name.trim(),
                            platform = platform.trim(),
                            walletType = walletType,
                            currentBalancePaise = paise,
                            rewardPointsCount = 0L,
                            dateAdded = existing?.dateAdded ?: System.currentTimeMillis(),
                            notes = notes.trim(),
                            isActive = isActive,
                            balanceSourceStatus = sourceStatus
                        )
                    )
                } else {
                    val pts = if (balanceText.isBlank()) 0L else balanceText.toLongOrNull()
                    if (pts == null || pts < 0L) { err = "Enter valid non-negative points"; return@Button }
                    onSave(
                        DigitalWallet(
                            id = existing?.id ?: 0L,
                            name = name.trim(),
                            platform = platform.trim(),
                            walletType = walletType,
                            currentBalancePaise = 0L,
                            rewardPointsCount = pts,
                            dateAdded = existing?.dateAdded ?: System.currentTimeMillis(),
                            notes = notes.trim(),
                            isActive = isActive,
                            balanceSourceStatus = sourceStatus
                        )
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddGiftCardDialog(
    wallets: List<DigitalWallet>,
    onDismiss: () -> Unit,
    onSave: (GiftCard) -> Unit
) {
    var platform by remember { mutableStateOf("Amazon") }
    var voucherName by remember { mutableStateOf("") }
    var originalText by remember { mutableStateOf("") }
    var expiryText by remember { mutableStateOf("") }
    var isVoucher by remember { mutableStateOf(false) }
    var linkedWalletId by remember { mutableStateOf<Long?>(null) }
    var notes by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Gift Card / Voucher") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DEFAULT_WALLET_PLATFORMS.forEach { p ->
                        FilterChip(selected = platform.equals(p, ignoreCase = true), onClick = { platform = p }, label = { Text(p, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                OutlinedTextField(value = platform, onValueChange = { platform = it }, label = { Text("Platform") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = voucherName, onValueChange = { voucherName = it; err = null }, label = { Text("Voucher / Card Name") }, placeholder = { Text("e.g. Birthday Gift Card") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = originalText, onValueChange = { originalText = it; err = null }, label = { Text("Original Value (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = expiryText, onValueChange = { expiryText = it; err = null }, label = { Text("Expiry Date (YYYY-MM-DD, optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !isVoucher, onClick = { isVoucher = false }, label = { Text("Gift Card") })
                    FilterChip(selected = isVoucher, onClick = { isVoucher = true }, label = { Text("Voucher") })
                }
                if (wallets.isNotEmpty()) {
                    Text("Avoid double counting (optional link)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = linkedWalletId == null, onClick = { linkedWalletId = null }, label = { Text("Separate card", style = MaterialTheme.typography.labelSmall) })
                        wallets.forEach { w ->
                            FilterChip(selected = linkedWalletId == w.id, onClick = { linkedWalletId = w.id }, label = { Text("In ${w.name}", style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val orig = CurrencyFormatter.parseRupeesToPaise(originalText) ?: 0L
                val expiryDay = if (expiryText.isBlank()) null else runCatching { LocalDate.parse(expiryText.trim()).toEpochDay() }.getOrElse {
                    err = "Use YYYY-MM-DD format for expiry date"; return@Button
                }
                when {
                    platform.isBlank() || voucherName.isBlank() -> err = "Enter platform and voucher name"
                    orig <= 0L -> err = "Enter a valid positive value"
                    else -> onSave(
                        GiftCard(
                            platform = platform.trim(),
                            voucherName = voucherName.trim(),
                            originalValuePaise = orig,
                            remainingValuePaise = orig,
                            expiryEpochDay = expiryDay,
                            isVoucher = isVoucher,
                            notes = notes.trim(),
                            includedInWalletId = linkedWalletId
                        )
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RedeemGiftCardDialog(
    card: GiftCard,
    onDismiss: () -> Unit,
    onConfirm: (Long, String, String) -> Unit
) {
    var amountText by remember { mutableStateOf(CurrencyFormatter.toPlainRupeesString(card.remainingValuePaise)) }
    var desc by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Redeem ${card.voucherName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Remaining: ${CurrencyFormatter.formatInr(card.remainingValuePaise)}. Partial redemption is supported; never counts as new bank income.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(value = amountText, onValueChange = { amountText = it; err = null }, label = { Text("Amount to Redeem (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Order / Description (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Notes (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val p = CurrencyFormatter.parseRupeesToPaise(amountText) ?: 0L
                when {
                    p <= 0L -> err = "Enter a positive amount"
                    p > card.remainingValuePaise -> err = "Cannot exceed remaining balance"
                    else -> onConfirm(p, desc.trim(), note.trim())
                }
            }) { Text("Redeem") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditWalletTxDialog(
    tx: WalletTransaction,
    onDismiss: () -> Unit,
    onSave: (WalletTransaction) -> Unit
) {
    var desc by remember { mutableStateOf(tx.description) }
    var amountText by remember { mutableStateOf(CurrencyFormatter.toPlainRupeesString(tx.amountPaise)) }
    var notes by remember { mutableStateOf(tx.notes) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Wallet Record") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = amountText, onValueChange = { amountText = it; err = null }, label = { Text("Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val p = CurrencyFormatter.parseRupeesToPaise(amountText) ?: 0L
                if (p <= 0L) { err = "Enter a positive amount"; return@Button }
                onSave(tx.copy(description = desc.trim().ifBlank { tx.description }, amountPaise = p, notes = notes.trim()))
            }) { Text("Update") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
