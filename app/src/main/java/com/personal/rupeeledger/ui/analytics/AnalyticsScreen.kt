package com.personal.rupeeledger.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.calculator.FinanceCalculator
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.MicroEarningKind
import com.personal.rupeeledger.domain.model.MicroEarningStatus
import com.personal.rupeeledger.domain.model.TransactionType
import com.personal.rupeeledger.ui.MainUiState
import com.personal.rupeeledger.ui.components.ChartPoint
import com.personal.rupeeledger.ui.components.DonutBreakdownChart
import com.personal.rupeeledger.ui.components.DonutSlice
import com.personal.rupeeledger.ui.components.FintechCard
import com.personal.rupeeledger.ui.components.SimpleBarChart
import com.personal.rupeeledger.ui.components.SimpleLineChart
import com.personal.rupeeledger.ui.components.earthyChartPalette
import com.personal.rupeeledger.ui.components.expenseColor
import com.personal.rupeeledger.ui.components.incomeColor
import com.personal.rupeeledger.ui.theme.MothersSavingsTint
import com.personal.rupeeledger.ui.theme.MutedOlive
import com.personal.rupeeledger.ui.theme.SoftBeige
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun AnalyticsScreen(state: MainUiState) {
    val tabs = listOf("Overview", "Income", "Expenses", "Savings", "Micro-Earnings")
    var selectedTab by remember { mutableIntStateOf(0) }
    val snapshot = state.snapshot
    val zone = ZoneId.systemDefault()
    val dayFmt = DateTimeFormatter.ofPattern("dd MMM")
    val palette = earthyChartPalette()
    val oliveColor = MaterialTheme.colorScheme.primary
    val mothersChartColor = MothersSavingsTint

    val bankSeries = remember(state.accounts, state.transactions) {
        FinanceCalculator.computeDailyBankBalanceSeries(state.accounts, state.transactions, days = 30, zoneId = zone)
            .map { ChartPoint(it.first.format(dayFmt), it.second) }
    }
    val mothersSeries = remember(state.transactions) {
        FinanceCalculator.computeDailyBucketSeries(FinancialBucket.MOTHERS_SAVINGS, state.transactions, days = 30, zoneId = zone)
            .map { ChartPoint(it.first.format(dayFmt), it.second) }
    }
    val mySavingsSeries = remember(state.transactions) {
        FinanceCalculator.computeDailyBucketSeries(FinancialBucket.MY_SAVINGS, state.transactions, days = 30, zoneId = zone)
            .map { ChartPoint(it.first.format(dayFmt), it.second) }
    }

    val incomeBars = remember(state.transactions) {
        buildDailyBars(state.transactions.filter { it.type == TransactionType.INCOME }.map { it.timestamp to it.amountPaise }, 14, zone)
    }
    val expenseBars = remember(state.transactions) {
        buildDailyBars(state.transactions.filter { it.type == TransactionType.EXPENSE }.map { it.timestamp to it.amountPaise }, 14, zone)
    }
    val microBars = remember(state.microEntries) {
        buildDailyBars(
            state.microEntries.filter { it.kind == MicroEarningKind.CASH && it.status != MicroEarningStatus.PENDING }
                .map { it.timestamp to it.amountPaise },
            14,
            zone
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Analytics", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Based strictly on your actual recorded history (no projected income)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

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
            0 -> {
                item {
                    FintechCard {
                        Text("Overall Financial Snapshot", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        OverviewRow("Actual Bank Balance", CurrencyFormatter.formatInr(snapshot.totalBankBalancePaise), MaterialTheme.colorScheme.primary)
                        OverviewRow("Total Income (Bank)", CurrencyFormatter.formatInr(snapshot.totalGainedPaise), incomeColor())
                        OverviewRow("Total Expenses", CurrencyFormatter.formatInr(snapshot.totalSpentPaise), expenseColor())
                        OverviewRow("Net Financial Change", CurrencyFormatter.formatInr(snapshot.netChangePaise, showPlusSign = true))
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        OverviewRow(state.prefs.mothersSavingsLabel, CurrencyFormatter.formatInr(snapshot.mothersSavings.currentBalancePaise))
                        OverviewRow(state.prefs.mySavingsLabel, CurrencyFormatter.formatInr(snapshot.mySavings.currentBalancePaise))
                        OverviewRow("Total Savings", CurrencyFormatter.formatInr(snapshot.totalSavingsPaise), incomeColor())
                        OverviewRow("Available to Spend", CurrencyFormatter.formatInr(snapshot.availableToSpend.currentBalancePaise), oliveColor)
                        OverviewRow("Unallocated Bank Funds", CurrencyFormatter.formatInr(snapshot.unallocatedBankFunds.currentBalancePaise))
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        OverviewRow("Off-Bank Platform Wallets", CurrencyFormatter.formatInr(snapshot.microEarnings.currentPlatformWalletPaise))
                        OverviewRow("Pending Micro-Rewards", CurrencyFormatter.formatInr(snapshot.microEarnings.totalPendingCashPaise))
                    }
                }
                item {
                    FintechCard {
                        Text("Bank Balance Trend (30 Days)", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        SimpleLineChart(points = bankSeries, lineColor = MaterialTheme.colorScheme.primary)
                    }
                }
                item {
                    FintechCard {
                        Text("Where Your Bank Money Sits", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(10.dp))
                        DonutBreakdownChart(
                            slices = listOf(
                                DonutSlice(state.prefs.mothersSavingsLabel, snapshot.mothersSavings.currentBalancePaise.coerceAtLeast(0L), palette[2]),
                                DonutSlice(state.prefs.mySavingsLabel, snapshot.mySavings.currentBalancePaise.coerceAtLeast(0L), palette[1]),
                                DonutSlice("Available to Spend", snapshot.availableToSpend.currentBalancePaise.coerceAtLeast(0L), palette[0]),
                                DonutSlice("Unallocated", snapshot.unallocatedBankFunds.currentBalancePaise.coerceAtLeast(0L), palette[5])
                            ),
                            centerLabel = "Bank",
                            centerValue = CurrencyFormatter.formatInr(snapshot.totalBankBalancePaise)
                        )
                    }
                }
            }

            1 -> {
                val bySource = state.transactions
                    .filter { it.type == TransactionType.INCOME }
                    .groupBy { it.sourceOrMerchant.ifBlank { it.category } }
                    .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
                    .entries.sortedByDescending { it.value }
                item {
                    FintechCard {
                        Text("Total Income", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(CurrencyFormatter.formatInr(snapshot.totalGainedPaise), style = MaterialTheme.typography.headlineMedium, color = incomeColor())
                        Spacer(Modifier.height(12.dp))
                        Text("Daily Income (Last 14 Days)", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        SimpleBarChart(bars = incomeBars, barColor = incomeColor())
                    }
                }
                item {
                    FintechCard {
                        Text("Income by Source", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(10.dp))
                        DonutBreakdownChart(
                            slices = bySource.mapIndexed { i, e -> DonutSlice(e.key, e.value, palette[i % palette.size]) },
                            centerLabel = "Income",
                            centerValue = CurrencyFormatter.formatInr(snapshot.totalGainedPaise)
                        )
                    }
                }
            }

            2 -> {
                val byCategory = state.transactions
                    .filter { it.type == TransactionType.EXPENSE }
                    .groupBy { it.category }
                    .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
                    .entries.sortedByDescending { it.value }
                item {
                    FintechCard {
                        Text("Total Expenses", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(CurrencyFormatter.formatInr(snapshot.totalSpentPaise), style = MaterialTheme.typography.headlineMedium, color = expenseColor())
                        Spacer(Modifier.height(12.dp))
                        Text("Daily Spending (Last 14 Days)", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        SimpleBarChart(bars = expenseBars, barColor = expenseColor())
                    }
                }
                item {
                    FintechCard {
                        Text("Spending by Category", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(10.dp))
                        DonutBreakdownChart(
                            slices = byCategory.mapIndexed { i, e -> DonutSlice(e.key, e.value, palette[i % palette.size]) },
                            centerLabel = "Spent",
                            centerValue = CurrencyFormatter.formatInr(snapshot.totalSpentPaise)
                        )
                    }
                }
            }

            3 -> {
                item {
                    FintechCard {
                        Text("${state.prefs.mothersSavingsLabel} Growth (30 Days)", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "In: ${CurrencyFormatter.formatInr(snapshot.mothersSavings.totalInPaise)} • Out: ${CurrencyFormatter.formatInr(snapshot.mothersSavings.totalOutPaise)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        SimpleLineChart(points = mothersSeries, lineColor = mothersChartColor)
                    }
                }
                item {
                    FintechCard {
                        Text("${state.prefs.mySavingsLabel} Growth (30 Days)", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "In: ${CurrencyFormatter.formatInr(snapshot.mySavings.totalInPaise)} • Out: ${CurrencyFormatter.formatInr(snapshot.mySavings.totalOutPaise)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        SimpleLineChart(points = mySavingsSeries, lineColor = oliveColor)
                    }
                }
                if (snapshot.goalProgressList.isNotEmpty()) {
                    item {
                        FintechCard {
                            Text("Goal Progress", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(10.dp))
                            snapshot.goalProgressList.forEach { gp ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(gp.goal.name, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${CurrencyFormatter.formatInr(gp.currentSavedPaise)} / ${CurrencyFormatter.formatInr(gp.goal.targetAmountPaise)}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { gp.progressFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(MaterialTheme.shapes.small)
                                )
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }

            4 -> {
                val micro = snapshot.microEarnings
                item {
                    FintechCard {
                        Text("Micro-Earnings Activity (14 Days)", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Received: ${CurrencyFormatter.formatInr(micro.totalReceivedCashPaise)} • Pending: ${CurrencyFormatter.formatInr(micro.totalPendingCashPaise)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        SimpleBarChart(bars = microBars, barColor = incomeColor())
                    }
                }
                item {
                    FintechCard {
                        Text("Platform-Wise Breakdown", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(10.dp))
                        DonutBreakdownChart(
                            slices = micro.sourceSummaries.mapIndexed { i, s ->
                                DonutSlice(s.source.name, s.lifetimeCashPaise, palette[i % palette.size])
                            },
                            centerLabel = "Lifetime",
                            centerValue = CurrencyFormatter.formatInr(micro.totalLifetimeCashPaise)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}

private fun buildDailyBars(
    entries: List<Pair<Long, Long>>,
    days: Int,
    zone: ZoneId
): List<ChartPoint> {
    val today = LocalDate.now(zone)
    val start = today.minusDays((days - 1).toLong())
    val sums = mutableMapOf<LocalDate, Long>()
    for ((ts, amt) in entries) {
        val d = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()
        if (!d.isBefore(start) && !d.isAfter(today)) {
            sums[d] = (sums[d] ?: 0L) + amt
        }
    }
    val fmt = DateTimeFormatter.ofPattern("d/M")
    val out = mutableListOf<ChartPoint>()
    var cur = start
    while (!cur.isAfter(today)) {
        out.add(ChartPoint(cur.format(fmt), sums[cur] ?: 0L))
        cur = cur.plusDays(1)
    }
    return out
}
