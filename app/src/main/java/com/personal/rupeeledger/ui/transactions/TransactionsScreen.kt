package com.personal.rupeeledger.ui.transactions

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.model.DetectedNotification
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.TimeRange
import com.personal.rupeeledger.domain.model.TransactionType
import com.personal.rupeeledger.ui.MainUiState
import com.personal.rupeeledger.ui.components.EmptyStateMessage
import com.personal.rupeeledger.ui.components.FintechCard
import com.personal.rupeeledger.ui.components.TransactionRow
import com.personal.rupeeledger.ui.components.formatTimestamp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun TransactionsScreen(
    state: MainUiState,
    onAddTransaction: () -> Unit,
    onOpenTransfer: () -> Unit,
    onEditTransaction: (LedgerTransaction) -> Unit,
    onDeleteTransaction: (Long) -> Unit,
    onReviewNotification: (DetectedNotification) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<TransactionType?>(null) }
    var selectedRange by remember { mutableStateOf(TimeRange.ALL) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var inspectingTx by remember { mutableStateOf<LedgerTransaction?>(null) }
    var confirmingDeleteTx by remember { mutableStateOf<LedgerTransaction?>(null) }

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)

    val allCategories = remember(state.transactions) {
        state.transactions.map { it.category }.distinct().sorted()
    }

    val filtered = remember(state.transactions, searchQuery, selectedType, selectedRange, selectedCategory) {
        state.transactions.filter { tx ->
            val matchesQuery = searchQuery.isBlank() ||
                tx.title.contains(searchQuery, ignoreCase = true) ||
                tx.category.contains(searchQuery, ignoreCase = true) ||
                tx.sourceOrMerchant.contains(searchQuery, ignoreCase = true) ||
                tx.notes.contains(searchQuery, ignoreCase = true) ||
                tx.referenceId?.contains(searchQuery, ignoreCase = true) == true
            val matchesType = selectedType == null || tx.type == selectedType
            val matchesCat = selectedCategory == null || tx.category == selectedCategory
            val txDate = Instant.ofEpochMilli(tx.timestamp).atZone(zone).toLocalDate()
            val matchesRange = when (selectedRange) {
                TimeRange.DAILY -> txDate == today
                TimeRange.WEEKLY -> !txDate.isBefore(today.minusDays(6))
                TimeRange.MONTHLY -> txDate.year == today.year && txDate.month == today.month
                TimeRange.ALL -> true
            }
            matchesQuery && matchesType && matchesCat && matchesRange
        }
    }

    val grouped = remember(filtered, selectedRange) {
        val headerFmt = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy")
        filtered.groupBy { tx ->
            Instant.ofEpochMilli(tx.timestamp).atZone(zone).toLocalDate().format(headerFmt)
        }
    }

    // Detail dialog
    inspectingTx?.let { tx ->
        val accName = tx.accountId?.let { id -> state.accounts.firstOrNull { it.id == id }?.name }.orEmpty()
        AlertDialog(
            onDismissRequest = { inspectingTx = null },
            title = { Text(tx.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        CurrencyFormatter.formatInr(tx.amountPaise, showDecimalsWhenZero = true),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text("Type: ${tx.type.displayName}", style = MaterialTheme.typography.bodyMedium)
                    Text("Date: ${formatTimestamp(tx.timestamp)}", style = MaterialTheme.typography.bodyMedium)
                    Text("Category: ${tx.category}", style = MaterialTheme.typography.bodyMedium)
                    if (tx.sourceOrMerchant.isNotBlank()) Text("Source: ${tx.sourceOrMerchant}", style = MaterialTheme.typography.bodyMedium)
                    if (accName.isNotBlank()) Text("Account: $accName", style = MaterialTheme.typography.bodyMedium)
                    tx.fromBucket?.let { Text("From: ${it.displayName}", style = MaterialTheme.typography.bodyMedium) }
                    tx.toBucket?.let { Text("To: ${it.displayName}", style = MaterialTheme.typography.bodyMedium) }
                    if (tx.splits.isNotEmpty()) {
                        Text(
                            "Splits: " + tx.splits.joinToString(", ") { "${it.bucket.displayName}: ${CurrencyFormatter.formatInr(it.amountPaise)}" },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Text("Method: ${tx.detectionMethod.displayName}", style = MaterialTheme.typography.bodyMedium)
                    tx.referenceId?.let { Text("Ref / UTR: $it", style = MaterialTheme.typography.bodySmall) }
                    if (tx.notes.isNotBlank()) Text("Notes: ${tx.notes}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (tx.type == TransactionType.INCOME || tx.type == TransactionType.EXPENSE) {
                        TextButton(onClick = {
                            inspectingTx = null
                            onEditTransaction(tx)
                        }) {
                            Icon(Icons.Rounded.Edit, null, Modifier.padding(end = 4.dp))
                            Text("Edit")
                        }
                    }
                    TextButton(onClick = {
                        confirmingDeleteTx = tx
                        inspectingTx = null
                    }) {
                        Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.padding(end = 4.dp))
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectingTx = null }) { Text("Close") }
            }
        )
    }

    confirmingDeleteTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { confirmingDeleteTx = null },
            title = { Text("Delete Transaction?") },
            text = {
                Text("Delete \"${tx.title}\" (${CurrencyFormatter.formatInr(tx.amountPaise)})? All dependent bank and savings balances will recalculate immediately.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteTransaction(tx.id)
                        confirmingDeleteTx = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDeleteTx = null }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddTransaction,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add transaction")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Transactions", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "${filtered.size} recorded entr${if (filtered.size == 1) "y" else "ies"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onOpenTransfer) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Allocate / Transfer")
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search name, source, category, ref...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                )
            }

            // Time range filters
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimeRange.entries.forEach { range ->
                        FilterChip(
                            selected = selectedRange == range,
                            onClick = { selectedRange = range },
                            label = { Text(range.displayName) }
                        )
                    }
                }
            }

            // Type filters
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedType == null,
                        onClick = { selectedType = null },
                        label = { Text("All Types") }
                    )
                    listOf(
                        TransactionType.INCOME,
                        TransactionType.EXPENSE,
                        TransactionType.SAVINGS_CONTRIBUTION,
                        TransactionType.SAVINGS_WITHDRAWAL,
                        TransactionType.INTERNAL_TRANSFER,
                        TransactionType.PLATFORM_TO_BANK_WITHDRAWAL,
                        TransactionType.RECONCILIATION_ADJUSTMENT
                    ).forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = if (selectedType == type) null else type },
                            label = { Text(type.displayName) }
                        )
                    }
                }
            }

            if (allCategories.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("All Categories") }
                        )
                        allCategories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                }
            }

            // Pending Notification Queue
            if (state.pendingNotifications.isNotEmpty()) {
                item {
                    FintechCard(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    ) {
                        Text(
                            "Pending Review (${state.pendingNotifications.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.height(6.dp))
                        state.pendingNotifications.forEach { alert ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(alert.senderOrMerchant, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${alert.appName} • ${if (alert.isCredit) "+" else "-"}${CurrencyFormatter.formatInr(alert.amountPaise)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { onReviewNotification(alert) }) {
                                    Text("Review")
                                }
                            }
                        }
                    }
                }
            }

            if (grouped.isEmpty()) {
                item {
                    FintechCard {
                        EmptyStateMessage(
                            icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                            title = "No matching transactions",
                            subtitle = "Try clearing your filters or record a new transaction."
                        )
                    }
                }
            } else {
                grouped.forEach { (dateHeader, items) ->
                    item(key = "hdr_$dateHeader") {
                        Text(
                            text = dateHeader,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                        )
                    }
                    item(key = "grp_$dateHeader") {
                        FintechCard {
                            items.forEachIndexed { idx, tx ->
                                TransactionRow(
                                    tx = tx,
                                    accounts = state.accounts,
                                    onClick = { inspectingTx = tx }
                                )
                                if (idx < items.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
