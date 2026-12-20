package com.personal.rupeeledger.ui.microearnings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.MicroEarningEntry
import com.personal.rupeeledger.domain.model.MicroEarningKind
import com.personal.rupeeledger.domain.model.MicroEarningSource
import com.personal.rupeeledger.domain.model.MicroEarningStatus
import com.personal.rupeeledger.ui.MainUiState
import com.personal.rupeeledger.ui.components.ChartPoint
import com.personal.rupeeledger.ui.components.DonutBreakdownChart
import com.personal.rupeeledger.ui.components.DonutSlice
import com.personal.rupeeledger.ui.components.EmptyStateMessage
import com.personal.rupeeledger.ui.components.FintechCard
import com.personal.rupeeledger.ui.components.PillBadge
import com.personal.rupeeledger.ui.components.SectionHeader
import com.personal.rupeeledger.ui.components.SimpleLineChart
import com.personal.rupeeledger.ui.components.earthyChartPalette
import com.personal.rupeeledger.ui.components.formatShortDate
import com.personal.rupeeledger.ui.components.incomeColor
import com.personal.rupeeledger.ui.theme.AmberWarning
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MicroEarningsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSaveSource: (MicroEarningSource) -> Unit,
    onDeleteSource: (MicroEarningSource) -> Unit,
    onSaveEntry: (MicroEarningEntry) -> Unit,
    onSaveEntryWithSourceName: (String, MicroEarningEntry) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onMarkReceived: (MicroEarningEntry) -> Unit,
    onRedeemGiftCard: (MicroEarningEntry, Long) -> Unit,
    onWithdrawToBank: (MicroEarningSource, Long, Long, FinancialBucket, String?, String) -> Unit
) {
    val micro = state.snapshot.microEarnings
    var showAddSource by remember { mutableStateOf(false) }
    var editingSource by remember { mutableStateOf<MicroEarningSource?>(null) }
    var showAddEntry by remember { mutableStateOf(false) }
    var withdrawSource by remember { mutableStateOf<MicroEarningSource?>(null) }
    var redeemEntry by remember { mutableStateOf<MicroEarningEntry?>(null) }

    val zone = ZoneId.systemDefault()
    val chartLabelFmt = DateTimeFormatter.ofPattern("dd MMM")

    val accumulationSeries = remember(state.microEntries) {
        val today = LocalDate.now(zone)
        val start = today.minusDays(29)
        val dailyCash = mutableMapOf<LocalDate, Long>()
        var running = 0L
        for (e in state.microEntries) {
            if (e.kind == MicroEarningKind.CASH && e.status != MicroEarningStatus.PENDING) {
                val d = Instant.ofEpochMilli(e.timestamp).atZone(zone).toLocalDate()
                if (d.isBefore(start)) running += e.amountPaise
                else if (!d.isAfter(today)) dailyCash[d] = (dailyCash[d] ?: 0L) + e.amountPaise
            }
        }
        val pts = mutableListOf<ChartPoint>()
        var cur = start
        while (!cur.isAfter(today)) {
            running += dailyCash[cur] ?: 0L
            pts.add(ChartPoint(cur.format(chartLabelFmt), running))
            cur = cur.plusDays(1)
        }
        pts
    }

    val sliceColors = earthyChartPalette()
    val sourceSlices = micro.sourceSummaries.mapIndexed { idx, s ->
        DonutSlice(s.source.name, s.lifetimeCashPaise, sliceColors[idx % sliceColors.size])
    }

    // Add/Edit Source Dialog
    if (showAddSource || editingSource != null) {
        var name by remember { mutableStateOf(editingSource?.name.orEmpty()) }
        var desc by remember { mutableStateOf(editingSource?.description.orEmpty()) }
        var defaultKind by remember { mutableStateOf(editingSource?.defaultKind ?: MicroEarningKind.CASH) }
        var srcErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAddSource = false; editingSource = null },
            title = { Text(if (editingSource != null) "Edit Source" else "Add Earning Source") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; srcErr = null },
                        label = { Text("Platform / Source Name") },
                        placeholder = { Text("e.g. Google Opinion Rewards, Surveys") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Default Tracking Type", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MicroEarningKind.entries.forEach { k ->
                            FilterChip(
                                selected = defaultKind == k,
                                onClick = { defaultKind = k },
                                label = { Text(k.displayName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    srcErr?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isBlank()) {
                        srcErr = "Enter a platform or source name"
                        return@Button
                    }
                    onSaveSource(
                        MicroEarningSource(
                            id = editingSource?.id ?: 0L,
                            name = name.trim(),
                            description = desc.trim(),
                            defaultKind = defaultKind
                        )
                    )
                    showAddSource = false
                    editingSource = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (editingSource != null) {
                        TextButton(onClick = {
                            onDeleteSource(editingSource!!)
                            editingSource = null
                        }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { showAddSource = false; editingSource = null }) { Text("Cancel") }
                }
            }
        )
    }

    // Add Micro-Earning Entry Dialog (works in one step even when no sources exist yet!)
    if (showAddEntry) {
        var sourceNameText by remember { mutableStateOf(state.microSources.firstOrNull()?.name.orEmpty()) }
        var title by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("") }
        var pointsText by remember { mutableStateOf("") }
        var kind by remember { mutableStateOf(state.microSources.firstOrNull()?.defaultKind ?: MicroEarningKind.CASH) }
        var status by remember { mutableStateOf(MicroEarningStatus.RECEIVED) }
        var notes by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddEntry = false },
            title = { Text("Log Micro-Earning") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Kept strictly separate from your bank balance and savings. Type a new source name or tap an existing one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = sourceNameText,
                        onValueChange = { sourceNameText = it; err = null },
                        label = { Text("Source / Platform") },
                        placeholder = { Text("e.g. Google Opinion Rewards, Surveys") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.microSources.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.microSources.forEach { src ->
                                FilterChip(
                                    selected = sourceNameText.trim().equals(src.name, ignoreCase = true),
                                    onClick = { sourceNameText = src.name; kind = src.defaultKind; err = null },
                                    label = { Text(src.name, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                    Text("Type", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MicroEarningKind.entries.forEach { k ->
                            FilterChip(
                                selected = kind == k,
                                onClick = { kind = k; err = null },
                                label = { Text(k.displayName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    if (kind == MicroEarningKind.REWARD_POINTS) {
                        OutlinedTextField(
                            value = pointsText,
                            onValueChange = { pointsText = it.filter { c -> c.isDigit() }; err = null },
                            label = { Text("Reward Points") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it; err = null },
                            label = { Text("Amount (₹) — even ₹1 or ₹5") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Description (optional)") },
                        placeholder = { Text("e.g. Short survey, Daily bonus") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Status", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MicroEarningStatus.entries.forEach { s ->
                            FilterChip(
                                selected = status == s,
                                onClick = { status = s },
                                label = { Text(s.displayName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanSource = sourceNameText.trim()
                    if (cleanSource.isEmpty()) {
                        err = "Enter a source or platform name"
                        return@Button
                    }
                    val matching = state.microSources.firstOrNull { it.name.trim().equals(cleanSource, ignoreCase = true) }
                    if (kind == MicroEarningKind.REWARD_POINTS) {
                        val pts = pointsText.toLongOrNull() ?: 0L
                        if (pts <= 0L) {
                            err = "Enter valid points"
                            return@Button
                        }
                        val entry = MicroEarningEntry(
                            sourceId = matching?.id ?: 0L,
                            title = title.trim().ifBlank { "$cleanSource points" },
                            points = pts,
                            kind = kind,
                            status = status,
                            notes = notes.trim()
                        )
                        if (matching != null) onSaveEntry(entry) else onSaveEntryWithSourceName(cleanSource, entry)
                        showAddEntry = false
                    } else {
                        val paise = CurrencyFormatter.parseRupeesToPaise(amountText) ?: 0L
                        if (paise <= 0L) {
                            err = "Enter a valid amount greater than ₹0"
                            return@Button
                        }
                        val entry = MicroEarningEntry(
                            sourceId = matching?.id ?: 0L,
                            title = title.trim().ifBlank { "$cleanSource earning" },
                            amountPaise = paise,
                            redeemedAsGiftCardValuePaise = if (kind == MicroEarningKind.GIFT_CARD || status == MicroEarningStatus.REDEEMED) paise else 0L,
                            kind = kind,
                            status = status,
                            notes = notes.trim()
                        )
                        if (matching != null) onSaveEntry(entry) else onSaveEntryWithSourceName(cleanSource, entry)
                        showAddEntry = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddEntry = false }) { Text("Cancel") } }
        )
    }

    // Redeem as Gift Card dialog
    redeemEntry?.let { entry ->
        var gcText by remember { mutableStateOf(CurrencyFormatter.toPlainRupeesString(entry.amountPaise)) }
        AlertDialog(
            onDismissRequest = { redeemEntry = null },
            title = { Text("Redeem as Gift Card") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Marks this entry as redeemed into a gift card. Gift-card value is NEVER added to your bank balance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = gcText,
                        onValueChange = { gcText = it },
                        label = { Text("Gift-Card Value (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = CurrencyFormatter.parseRupeesToPaise(gcText) ?: entry.amountPaise
                    onRedeemGiftCard(entry, v)
                    redeemEntry = null
                }) { Text("Mark Redeemed") }
            },
            dismissButton = { TextButton(onClick = { redeemEntry = null }) { Text("Cancel") } }
        )
    }

    // Platform -> Bank Withdrawal Transfer Dialog
    withdrawSource?.let { source ->
        val summary = micro.sourceSummaries.firstOrNull { it.source.id == source.id }
        val walletAvail = summary?.currentWalletBalancePaise ?: 0L
        var amountText by remember { mutableStateOf(CurrencyFormatter.toPlainRupeesString(walletAvail.coerceAtLeast(0L))) }
        var refId by remember { mutableStateOf("") }
        var selectedBankId by remember { mutableStateOf(state.accounts.firstOrNull { it.isPrimary }?.id ?: state.accounts.firstOrNull()?.id) }
        var targetBucket by remember { mutableStateOf(FinancialBucket.UNALLOCATED) }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { withdrawSource = null },
            title = { Text("Withdraw ${source.name} to Bank") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Recorded as a TRANSFER (not new income again) so your money is never counted twice. " +
                            "Current platform wallet: ${CurrencyFormatter.formatInr(walletAvail)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it; err = null },
                        label = { Text("Withdrawal Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Target Bank", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.accounts.forEach { acc ->
                            FilterChip(
                                selected = selectedBankId == acc.id,
                                onClick = { selectedBankId = acc.id },
                                label = { Text(acc.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Text("Bank Allocation", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FinancialBucket.entries.forEach { b ->
                            FilterChip(
                                selected = targetBucket == b,
                                onClick = { targetBucket = b },
                                label = { Text(b.displayName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = refId,
                        onValueChange = { refId = it },
                        label = { Text("Reference / UTR (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountText) ?: 0L
                    when {
                        paise <= 0L -> err = "Enter a valid amount"
                        selectedBankId == null -> err = "Add a bank account first"
                        paise > walletAvail -> err = "Amount exceeds tracked wallet balance (${CurrencyFormatter.formatInr(walletAvail)})"
                        else -> {
                            onWithdrawToBank(
                                source, paise, selectedBankId!!, targetBucket,
                                refId.trim().takeIf { it.isNotEmpty() },
                                "Withdrawn from ${source.name} to bank"
                            )
                            withdrawSource = null
                        }
                    }
                }) { Text("Transfer to Bank") }
            },
            dismissButton = { TextButton(onClick = { withdrawSource = null }) { Text("Cancel") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = {
                    Column {
                        Text("Micro-Earnings", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Separate off-bank tracker",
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
                    TextButton(onClick = { showAddSource = true }) { Text("+ Source") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddEntry = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Log micro-earning")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Summary overview card (soft pale sage wash)
            item {
                FintechCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Lifetime Micro-Earnings", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        PillBadge(
                            text = "Not in bank",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        CurrencyFormatter.formatInr(micro.totalLifetimeCashPaise),
                        style = MaterialTheme.typography.displaySmall,
                        color = incomeColor()
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MiniStat("Received", CurrencyFormatter.formatInr(micro.totalReceivedCashPaise))
                        MiniStat("Pending", CurrencyFormatter.formatInr(micro.totalPendingCashPaise))
                        MiniStat("In Wallets", CurrencyFormatter.formatInr(micro.currentPlatformWalletPaise))
                    }
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MiniStat("Reward Points", "${micro.totalRewardPoints} pts")
                        MiniStat("Gift Cards", CurrencyFormatter.formatInr(micro.totalGiftCardValuePaise))
                        MiniStat("To Bank", CurrencyFormatter.formatInr(micro.totalWithdrawnToBankPaise))
                    }
                }
            }

            // Daily / Weekly / Monthly strip
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PeriodStatCard("Today", micro.todayCashPaise, Modifier.weight(1f))
                    PeriodStatCard("7 Days", micro.weekCashPaise, Modifier.weight(1f))
                    PeriodStatCard("This Month", micro.monthCashPaise, Modifier.weight(1f))
                }
            }

            // Accumulation chart
            item {
                FintechCard {
                    Text("Cumulative Accumulation (30 Days)", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    SimpleLineChart(points = accumulationSeries, lineColor = incomeColor())
                }
            }

            // Source breakdown chart
            if (sourceSlices.any { it.valuePaise > 0L }) {
                item {
                    FintechCard {
                        Text("Breakdown by Platform", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(10.dp))
                        DonutBreakdownChart(
                            slices = sourceSlices,
                            centerLabel = "Lifetime",
                            centerValue = CurrencyFormatter.formatInr(micro.totalLifetimeCashPaise)
                        )
                    }
                }
            }

            // Sources list
            item {
                SectionHeader(
                    title = "Platforms & Sources",
                    actionLabel = "+ Add",
                    onAction = { showAddSource = true }
                )
            }

            if (micro.sourceSummaries.isEmpty()) {
                item {
                    FintechCard {
                        EmptyStateMessage(
                            icon = Icons.Rounded.MonetizationOn,
                            title = "No earning sources added",
                            subtitle = "Add platforms where you earn small amounts (e.g., survey apps, cashback, rewards)."
                        )
                    }
                }
            } else {
                micro.sourceSummaries.forEach { summary ->
                    item(key = "src_${summary.source.id}") {
                        FintechCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(summary.source.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Wallet: ${CurrencyFormatter.formatInr(summary.currentWalletBalancePaise)} • " +
                                            "Pending: ${CurrencyFormatter.formatInr(summary.pendingCashPaise)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (summary.rewardPoints > 0L || summary.giftCardValuePaise > 0L) {
                                        Text(
                                            "Points: ${summary.rewardPoints} pts • Gift Cards: ${CurrencyFormatter.formatInr(summary.giftCardValuePaise)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                                IconButton(onClick = { editingSource = summary.source }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit source")
                                }
                            }
                            if (summary.currentWalletBalancePaise > 0L) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { withdrawSource = summary.source },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.AccountBalance, null, Modifier.padding(end = 6.dp))
                                    Text("Withdraw to Bank (Transfer)")
                                }
                            }
                        }
                    }
                }
            }

            // Recent Micro-Earning Entries
            item {
                SectionHeader(title = "Recent Entries")
            }
            if (state.microEntries.isEmpty()) {
                item {
                    FintechCard {
                        EmptyStateMessage(
                            icon = Icons.Rounded.CardGiftcard,
                            title = "No micro-earnings logged yet",
                            subtitle = "Tap + to log even ₹5 or ₹10 irregular earnings."
                        )
                    }
                }
            } else {
                item {
                    FintechCard {
                        val srcMap = state.microSources.associateBy { it.id }
                        state.microEntries.forEachIndexed { idx, entry ->
                            val srcName = srcMap[entry.sourceId]?.name ?: "Source"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "$srcName • ${entry.status.displayName} • ${formatShortDate(entry.timestamp)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (entry.kind == MicroEarningKind.REWARD_POINTS) "${entry.points} pts"
                                    else CurrencyFormatter.formatInr(entry.amountPaise),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (entry.status == MicroEarningStatus.PENDING) AmberWarning else incomeColor()
                                )
                                if (entry.status == MicroEarningStatus.PENDING) {
                                    IconButton(onClick = { onMarkReceived(entry) }) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Mark received", tint = incomeColor())
                                    }
                                } else if (entry.kind == MicroEarningKind.CASH && entry.status == MicroEarningStatus.RECEIVED) {
                                    IconButton(onClick = { redeemEntry = entry }) {
                                        Icon(Icons.Rounded.CardGiftcard, contentDescription = "Redeem as gift card", tint = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                                IconButton(onClick = { onDeleteEntry(entry.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (idx < state.microEntries.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PeriodStatCard(label: String, paise: Long, modifier: Modifier = Modifier) {
    FintechCard(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(CurrencyFormatter.formatInr(paise), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}
