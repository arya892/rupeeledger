package com.personal.rupeeledger.ui.reconciliation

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.ui.MainUiState
import com.personal.rupeeledger.ui.components.FintechCard
import com.personal.rupeeledger.ui.components.expenseColor
import com.personal.rupeeledger.ui.components.formatTimestamp
import com.personal.rupeeledger.ui.components.incomeColor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReconciliationScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onReconcile: (
        accountId: Long,
        enteredActualPaise: Long,
        recordedPaise: Long,
        createAdjustment: Boolean,
        note: String,
        targetBucket: FinancialBucket
    ) -> Unit
) {
    val snapshot = state.snapshot
    val bankBalances = snapshot.bankBalances
    var selectedAccountId by remember(bankBalances) {
        mutableStateOf(bankBalances.firstOrNull { it.account.isPrimary }?.account?.id ?: bankBalances.firstOrNull()?.account?.id)
    }
    val selectedBalance = bankBalances.firstOrNull { it.account.id == selectedAccountId }
    var actualInput by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var confirmAdjustDialog by remember { mutableStateOf(false) }

    val enteredPaise = CurrencyFormatter.parseRupeesToPaise(actualInput)
    val diffPaise = if (enteredPaise != null && selectedBalance != null) {
        enteredPaise - selectedBalance.currentBalancePaise
    } else null

    if (confirmAdjustDialog && selectedBalance != null && enteredPaise != null && diffPaise != null) {
        AlertDialog(
            onDismissRequest = { confirmAdjustDialog = false },
            title = { Text("Create Reconciliation Adjustment?") },
            text = {
                Text(
                    "Your historical transactions will NEVER be modified silently.\n\n" +
                        "This will add one explicit Reconciliation Adjustment of " +
                        "${CurrencyFormatter.formatInr(diffPaise, showPlusSign = true)} to " +
                        "${selectedBalance.account.name} (in Unallocated Bank Funds) so your ledger matches your real bank balance " +
                        "${CurrencyFormatter.formatInr(enteredPaise)}."
                )
            },
            confirmButton = {
                Button(onClick = {
                    onReconcile(
                        selectedBalance.account.id,
                        enteredPaise,
                        selectedBalance.currentBalancePaise,
                        true,
                        note.trim(),
                        FinancialBucket.UNALLOCATED
                    )
                    actualInput = ""
                    note = ""
                    confirmAdjustDialog = false
                }) { Text("Create Adjustment") }
            },
            dismissButton = {
                TextButton(onClick = { confirmAdjustDialog = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Bank Reconciliation") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Internal Ledger Reconciliation Check
            item {
                val allocatedSum = snapshot.mothersSavings.currentBalancePaise +
                    snapshot.mySavings.currentBalancePaise +
                    snapshot.availableToSpend.currentBalancePaise +
                    snapshot.unallocatedBankFunds.currentBalancePaise
                FintechCard(
                    borderColor = (if (snapshot.isReconciled) incomeColor() else expenseColor()).copy(alpha = 0.35f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            if (snapshot.isReconciled) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                            null,
                            tint = if (snapshot.isReconciled) incomeColor() else expenseColor()
                        )
                        Text(
                            if (snapshot.isReconciled) "Every rupee is accounted for" else "Ledger mismatch detected",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    ReconLine(state.prefs.mothersSavingsLabel, snapshot.mothersSavings.currentBalancePaise)
                    ReconLine(state.prefs.mySavingsLabel, snapshot.mySavings.currentBalancePaise)
                    ReconLine("Available to Spend", snapshot.availableToSpend.currentBalancePaise)
                    ReconLine("Unallocated Bank Funds", snapshot.unallocatedBankFunds.currentBalancePaise)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    ReconLine("Sum of Allocations", allocatedSum, bold = true)
                    ReconLine("Actual Tracked Bank Funds", snapshot.totalBankBalancePaise, bold = true, valueColor = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Spacer(Modifier.height(8.dp))
                    Text("Separate / Off-Bank Funds (not in bank balance)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    ReconLine("Platform Wallets", snapshot.microEarnings.currentPlatformWalletPaise)
                    ReconLine("Pending Micro-Rewards", snapshot.microEarnings.totalPendingCashPaise)
                    ReconLine("Gift Cards Redeemed", snapshot.microEarnings.totalGiftCardValuePaise)
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Reward Points", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${snapshot.microEarnings.totalRewardPoints} pts", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Manual Bank Balance Check
            if (bankBalances.isNotEmpty()) {
                item {
                    FintechCard {
                        Text("Verify Against Real Bank Balance", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Open your SBI / bank app and enter the exact balance shown. We compare it with your ledger without silently changing history.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        if (bankBalances.size > 1) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                bankBalances.forEach { bb ->
                                    FilterChip(
                                        selected = selectedAccountId == bb.account.id,
                                        onClick = { selectedAccountId = bb.account.id },
                                        label = { Text(bb.account.name) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        selectedBalance?.let { bb ->
                            ReconLine("Recorded ${bb.account.name} Balance", bb.currentBalancePaise, bold = true)
                            bb.account.lastReconciledAt?.let { ts ->
                                Text(
                                    "Last checked: ${formatTimestamp(ts)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = actualInput,
                                onValueChange = { actualInput = it },
                                label = { Text("Actual Balance in ${bb.account.name} App (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            if (diffPaise != null) {
                                Text(
                                    text = if (diffPaise == 0L) "Exact match! No discrepancy."
                                    else "Difference: ${CurrencyFormatter.formatInr(diffPaise, showPlusSign = true)} " +
                                        "(${if (diffPaise > 0) "bank has more — possibly a missing income" else "bank has less — possibly a missing expense or duplicate credit"})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (diffPaise == 0L) incomeColor() else expenseColor()
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = { Text("Note (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (diffPaise == 0L && enteredPaise != null) {
                                    Button(
                                        onClick = {
                                            onReconcile(bb.account.id, enteredPaise, bb.currentBalancePaise, false, note.trim(), FinancialBucket.UNALLOCATED)
                                            actualInput = ""
                                            note = ""
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Mark Balanced") }
                                } else if (diffPaise != null && enteredPaise != null) {
                                    OutlinedButton(
                                        onClick = {
                                            onReconcile(bb.account.id, enteredPaise, bb.currentBalancePaise, false, note.trim(), FinancialBucket.UNALLOCATED)
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Just Log Check") }
                                    Button(
                                        onClick = { confirmAdjustDialog = true },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Adjust Ledger") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReconLine(
    label: String,
    paise: Long,
    bold: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            CurrencyFormatter.formatInr(paise, showDecimalsWhenZero = true),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = valueColor
        )
    }
}
