package com.personal.rupeeledger.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.personal.rupeeledger.domain.calculator.AllocationEngine
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.model.AllocationRule
import com.personal.rupeeledger.domain.model.AllocationSplit
import com.personal.rupeeledger.domain.model.BankAccount
import com.personal.rupeeledger.domain.model.DetectedNotification
import com.personal.rupeeledger.domain.model.DetectionMethod
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.FinancialSnapshot
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.MicroEarningSource
import com.personal.rupeeledger.domain.model.MicroEarningStatus
import com.personal.rupeeledger.domain.model.TransactionType
import com.personal.rupeeledger.ui.theme.AmberContainerLight
import com.personal.rupeeledger.ui.theme.AmberWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditTransactionDialog(
    initialType: TransactionType = TransactionType.EXPENSE,
    existing: LedgerTransaction? = null,
    accounts: List<BankAccount>,
    rules: List<AllocationRule>,
    snapshot: FinancialSnapshot,
    mothersLabel: String,
    mySavingsLabel: String,
    onDismiss: () -> Unit,
    onSave: (LedgerTransaction, Boolean) -> Unit,
    onWithdrawAndExpense: (FinancialBucket, Long, LedgerTransaction) -> Unit
) {
    var type by remember { mutableStateOf(existing?.type ?: initialType) }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var amountText by remember { mutableStateOf(existing?.let { CurrencyFormatter.toPlainRupeesString(it.amountPaise) }.orEmpty()) }
    var category by remember {
        mutableStateOf(
            existing?.category ?: if (initialType == TransactionType.INCOME) "General Income" else "Food & Dining"
        )
    }
    var sourceOrMerchant by remember { mutableStateOf(existing?.sourceOrMerchant.orEmpty()) }
    var selectedAccountId by remember {
        mutableStateOf(existing?.accountId ?: accounts.firstOrNull { it.isPrimary }?.id ?: accounts.firstOrNull()?.id)
    }
    var toBucket by remember { mutableStateOf(existing?.toBucket ?: FinancialBucket.UNALLOCATED) }
    var expenseFromBucket by remember { mutableStateOf(existing?.fromBucket ?: FinancialBucket.AVAILABLE_TO_SPEND) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var referenceId by remember { mutableStateOf(existing?.referenceId.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showSavingsConfirm by remember { mutableStateOf<Pair<FinancialBucket, LedgerTransaction>?>(null) }
    var applyMatchedRule by remember { mutableStateOf(true) }

    val parsedAmount = CurrencyFormatter.parseRupeesToPaise(amountText) ?: 0L
    val matchedRule = remember(sourceOrMerchant, title, rules, type) {
        if (type == TransactionType.INCOME) {
            AllocationEngine.findMatchingRule("$sourceOrMerchant $title", rules)
        } else null
    }
    val ruleSplits: List<AllocationSplit> = remember(parsedAmount, matchedRule, applyMatchedRule) {
        if (applyMatchedRule && matchedRule != null && parsedAmount > 0L) {
            AllocationEngine.computeSplits(parsedAmount, matchedRule)
        } else emptyList()
    }

    val incomeCategories = listOf("From Mother", "Earnings", "Gift", "Refund", "Bank Interest", "General Income")
    val expenseCategories = listOf("Food & Dining", "Groceries", "Transport", "Recharge & Bills", "Shopping", "Education", "Health", "General Expense")

    fun bucketLabel(b: FinancialBucket) = when (b) {
        FinancialBucket.MOTHERS_SAVINGS -> mothersLabel
        FinancialBucket.MY_SAVINGS -> mySavingsLabel
        else -> b.displayName
    }

    if (showSavingsConfirm != null) {
        val (savingsBucket, pendingTx) = showSavingsConfirm!!
        val shortfall = (pendingTx.amountPaise - snapshot.availableToSpend.currentBalancePaise).coerceAtLeast(0L)
        val withdrawNeeded = shortfall.coerceAtLeast(pendingTx.amountPaise.coerceAtMost(
            if (savingsBucket == FinancialBucket.MOTHERS_SAVINGS) snapshot.mothersSavings.currentBalancePaise
            else snapshot.mySavings.currentBalancePaise
        ))
        AlertDialog(
            onDismissRequest = { showSavingsConfirm = null },
            title = { Text("Confirm Savings Withdrawal") },
            text = {
                Text(
                    "Your Available to Spend balance (${CurrencyFormatter.formatInr(snapshot.availableToSpend.currentBalancePaise)}) " +
                        "is lower than this ${CurrencyFormatter.formatInr(pendingTx.amountPaise)} expense.\n\n" +
                        "Do you explicitly want to withdraw ${CurrencyFormatter.formatInr(shortfall)} from " +
                        "${bucketLabel(savingsBucket)} into Available to Spend and record the expense?\n\n" +
                        "Protected savings are never touched without your confirmation."
                )
            },
            confirmButton = {
                Button(onClick = {
                    val transferAmt = if (shortfall > 0L) shortfall else withdrawNeeded
                    onWithdrawAndExpense(savingsBucket, transferAmt, pendingTx)
                    showSavingsConfirm = null
                    onDismiss()
                }) { Text("Confirm Withdrawal") }
            },
            dismissButton = {
                TextButton(onClick = { showSavingsConfirm = null }) { Text("Cancel") }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing != null) "Edit Transaction" else "Add Transaction") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (existing == null || existing.type == TransactionType.INCOME || existing.type == TransactionType.EXPENSE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = type == TransactionType.EXPENSE,
                            onClick = {
                                type = TransactionType.EXPENSE
                                if (category in incomeCategories) category = "Food & Dining"
                            },
                            label = { Text("Expense") }
                        )
                        FilterChip(
                            selected = type == TransactionType.INCOME,
                            onClick = {
                                type = TransactionType.INCOME
                                if (category in expenseCategories) category = "General Income"
                            },
                            label = { Text("Income") }
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorMsg = null },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMsg = null },
                    label = { Text(if (type == TransactionType.INCOME) "Description / Sender" else "Description / Merchant") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = sourceOrMerchant,
                    onValueChange = { sourceOrMerchant = it },
                    label = { Text("Source / Sender (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (if (type == TransactionType.INCOME) incomeCategories else expenseCategories).forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                if (accounts.isNotEmpty()) {
                    Text("Bank Account", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        accounts.forEach { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = { selectedAccountId = acc.id },
                                label = { Text(acc.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                if (type == TransactionType.INCOME) {
                    if (matchedRule != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Rule matched: ${matchedRule.name}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    TextButton(onClick = { applyMatchedRule = !applyMatchedRule }) {
                                        Text(if (applyMatchedRule) "Disable" else "Apply")
                                    }
                                }
                                if (applyMatchedRule && ruleSplits.isNotEmpty()) {
                                    val splitText = ruleSplits.joinToString(", ") {
                                        "${bucketLabel(it.bucket)}: ${CurrencyFormatter.formatInr(it.amountPaise)}"
                                    }
                                    Text(splitText, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    if (!applyMatchedRule || matchedRule == null) {
                        Text("Allocate Incoming Money To", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FinancialBucket.entries.forEach { b ->
                                FilterChip(
                                    selected = toBucket == b,
                                    onClick = { toBucket = b },
                                    label = { Text(bucketLabel(b), style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                } else if (type == TransactionType.EXPENSE && existing == null) {
                    val avail = snapshot.availableToSpend.currentBalancePaise
                    Text(
                        "Deducted from Available to Spend (${CurrencyFormatter.formatInr(avail)} available)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (parsedAmount > avail) {
                        Surface(color = AmberContainerLight, shape = MaterialTheme.shapes.small) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    "Insufficient Available to Spend (${CurrencyFormatter.formatInr(parsedAmount - avail)} short). " +
                                        "Protected savings will NOT be touched automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberWarning
                                )
                                Spacer(Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = expenseFromBucket == FinancialBucket.AVAILABLE_TO_SPEND,
                                        onClick = { expenseFromBucket = FinancialBucket.AVAILABLE_TO_SPEND },
                                        label = { Text("Keep in Available", style = MaterialTheme.typography.labelSmall) }
                                    )
                                    if (snapshot.unallocatedBankFunds.currentBalancePaise > 0L) {
                                        FilterChip(
                                            selected = expenseFromBucket == FinancialBucket.UNALLOCATED,
                                            onClick = { expenseFromBucket = FinancialBucket.UNALLOCATED },
                                            label = { Text("Use Unallocated", style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = referenceId,
                    onValueChange = { referenceId = it },
                    label = { Text("UPI Ref / UTR (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (existing == null &&
                        type == TransactionType.EXPENSE &&
                        parsedAmount > snapshot.availableToSpend.currentBalancePaise &&
                        expenseFromBucket == FinancialBucket.AVAILABLE_TO_SPEND
                    ) {
                        TextButton(onClick = {
                            if (parsedAmount <= 0L) {
                                errorMsg = "Enter a valid positive amount"
                                return@TextButton
                            }
                            val tx = buildTx(
                                existing, title, parsedAmount, type, category, sourceOrMerchant,
                                selectedAccountId, expenseFromBucket, toBucket, ruleSplits, referenceId, notes
                            )
                            showSavingsConfirm = FinancialBucket.MY_SAVINGS to tx
                        }) {
                            Text("Use $mySavingsLabel", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Button(onClick = {
                        if (parsedAmount <= 0L) {
                            errorMsg = "Enter a valid amount greater than ₹0"
                            return@Button
                        }
                        if (title.isBlank()) {
                            errorMsg = "Please enter a short description"
                            return@Button
                        }
                        val tx = buildTx(
                            existing, title, parsedAmount, type, category, sourceOrMerchant,
                            selectedAccountId, expenseFromBucket, toBucket, ruleSplits, referenceId, notes
                        )
                        onSave(tx, existing != null)
                        onDismiss()
                    }) {
                        Text(if (existing != null) "Update" else "Save")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun buildTx(
    existing: LedgerTransaction?,
    title: String,
    amountPaise: Long,
    type: TransactionType,
    category: String,
    sourceOrMerchant: String,
    accountId: Long?,
    fromBucket: FinancialBucket,
    toBucket: FinancialBucket,
    splits: List<AllocationSplit>,
    referenceId: String,
    notes: String
): LedgerTransaction {
    return LedgerTransaction(
        id = existing?.id ?: 0L,
        title = title.trim(),
        amountPaise = amountPaise,
        timestamp = existing?.timestamp ?: System.currentTimeMillis(),
        type = type,
        category = category,
        sourceOrMerchant = sourceOrMerchant.trim(),
        accountId = accountId,
        targetAccountId = existing?.targetAccountId,
        fromBucket = if (type == TransactionType.EXPENSE) fromBucket else existing?.fromBucket,
        toBucket = if (type == TransactionType.INCOME && splits.isEmpty()) toBucket else existing?.toBucket,
        splits = if (type == TransactionType.INCOME) splits else existing?.splits.orEmpty(),
        isCredit = type == TransactionType.INCOME || (existing?.isCredit ?: true),
        microSourceId = existing?.microSourceId,
        linkedMicroEntryId = existing?.linkedMicroEntryId,
        referenceId = referenceId.trim().takeIf { it.isNotEmpty() },
        detectionMethod = existing?.detectionMethod ?: DetectionMethod.MANUAL,
        notificationSignature = existing?.notificationSignature,
        notes = notes.trim()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InternalTransferDialog(
    defaultFrom: FinancialBucket = FinancialBucket.UNALLOCATED,
    defaultTo: FinancialBucket = FinancialBucket.AVAILABLE_TO_SPEND,
    snapshot: FinancialSnapshot,
    accountId: Long?,
    mothersLabel: String,
    mySavingsLabel: String,
    onDismiss: () -> Unit,
    onConfirmTransfer: (String, Long, FinancialBucket, FinancialBucket, Long?, String) -> Unit
) {
    var fromBucket by remember { mutableStateOf(defaultFrom) }
    var toBucket by remember { mutableStateOf(defaultTo) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var confirmProtectedWithdrawal by remember { mutableStateOf(false) }

    fun label(b: FinancialBucket) = when (b) {
        FinancialBucket.MOTHERS_SAVINGS -> mothersLabel
        FinancialBucket.MY_SAVINGS -> mySavingsLabel
        else -> b.displayName
    }

    fun balanceOf(b: FinancialBucket): Long = when (b) {
        FinancialBucket.MOTHERS_SAVINGS -> snapshot.mothersSavings.currentBalancePaise
        FinancialBucket.MY_SAVINGS -> snapshot.mySavings.currentBalancePaise
        FinancialBucket.AVAILABLE_TO_SPEND -> snapshot.availableToSpend.currentBalancePaise
        FinancialBucket.UNALLOCATED -> snapshot.unallocatedBankFunds.currentBalancePaise
    }

    val amountPaise = CurrencyFormatter.parseRupeesToPaise(amountText) ?: 0L

    if (confirmProtectedWithdrawal) {
        AlertDialog(
            onDismissRequest = { confirmProtectedWithdrawal = false },
            title = { Text("Withdraw from ${label(fromBucket)}?") },
            text = {
                Text(
                    "You are moving ${CurrencyFormatter.formatInr(amountPaise)} from your protected savings " +
                        "(${label(fromBucket)}) to ${label(toBucket)}.\n\n" +
                        "This is an internal allocation transfer: your total bank balance, Total Gained, and Total Spent will NOT change."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onConfirmTransfer(
                            "${label(fromBucket)} → ${label(toBucket)}",
                            amountPaise, fromBucket, toBucket, accountId, note.trim()
                        )
                        onDismiss()
                    }
                ) { Text("Yes, Transfer") }
            },
            dismissButton = {
                TextButton(onClick = { confirmProtectedWithdrawal = false }) { Text("Cancel") }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Allocate / Transfer Money") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Internal transfers never change your bank balance, Total Gained, or Total Spent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("From", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FinancialBucket.entries.forEach { b ->
                        FilterChip(
                            selected = fromBucket == b,
                            onClick = { fromBucket = b; errorMsg = null },
                            label = {
                                Text(
                                    "${label(b)} (${CurrencyFormatter.formatInr(balanceOf(b))})",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
                Text("To", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FinancialBucket.entries.forEach { b ->
                        FilterChip(
                            selected = toBucket == b,
                            onClick = { toBucket = b; errorMsg = null },
                            label = { Text(label(b), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorMsg = null },
                    label = { Text("Amount (₹)") },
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
                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                when {
                    fromBucket == toBucket -> errorMsg = "Choose two different categories"
                    amountPaise <= 0L -> errorMsg = "Enter a valid amount"
                    amountPaise > balanceOf(fromBucket) -> errorMsg = "Not enough balance in ${label(fromBucket)}"
                    fromBucket.isProtectedSavings && !toBucket.isProtectedSavings -> confirmProtectedWithdrawal = true
                    else -> {
                        onConfirmTransfer(
                            "${label(fromBucket)} → ${label(toBucket)}",
                            amountPaise, fromBucket, toBucket, accountId, note.trim()
                        )
                        onDismiss()
                    }
                }
            }) { Text("Transfer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewDetectedNotificationDialog(
    detected: DetectedNotification,
    accounts: List<BankAccount>,
    microSources: List<MicroEarningSource>,
    mothersLabel: String,
    mySavingsLabel: String,
    onDismiss: () -> Unit,
    onConfirmBankTx: (
        accountId: Long?,
        type: TransactionType,
        category: String,
        title: String,
        fromBucket: FinancialBucket?,
        toBucket: FinancialBucket?
    ) -> Unit,
    onConfirmMicro: (sourceId: Long, status: MicroEarningStatus) -> Unit,
    onReject: () -> Unit
) {
    var title by remember { mutableStateOf(detected.senderOrMerchant.ifBlank { detected.title }) }
    var category by remember { mutableStateOf(detected.suggestedCategory) }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull { it.isPrimary }?.id ?: accounts.firstOrNull()?.id) }
    var selectedBucket by remember {
        mutableStateOf(
            detected.suggestedBucket ?: if (detected.isCredit) FinancialBucket.UNALLOCATED else FinancialBucket.AVAILABLE_TO_SPEND
        )
    }
    var sendToMicro by remember { mutableStateOf(detected.isReward && microSources.isNotEmpty()) }
    var selectedMicroSourceId by remember { mutableStateOf(microSources.firstOrNull()?.id) }

    fun bucketLabel(b: FinancialBucket) = when (b) {
        FinancialBucket.MOTHERS_SAVINGS -> mothersLabel
        FinancialBucket.MY_SAVINGS -> mySavingsLabel
        else -> b.displayName
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Review Detected Alert") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PillBadge(
                    text = "${detected.appName} • ${detected.confidence.name} confidence",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = "${if (detected.isCredit) "+" else "-"}${CurrencyFormatter.formatInr(detected.amountPaise)}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (detected.isCredit) incomeColor() else expenseColor()
                )
                if (!detected.referenceId.isNullOrBlank()) {
                    Text(
                        "Ref: ${detected.referenceId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider()
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Name / Party") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (detected.isCredit && microSources.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !sendToMicro,
                            onClick = { sendToMicro = false },
                            label = { Text("Bank Income") }
                        )
                        FilterChip(
                            selected = sendToMicro,
                            onClick = { sendToMicro = true },
                            label = { Text("Micro-Earning") }
                        )
                    }
                }

                if (sendToMicro && microSources.isNotEmpty()) {
                    Text("Platform Source", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        microSources.forEach { src ->
                            FilterChip(
                                selected = selectedMicroSourceId == src.id,
                                onClick = { selectedMicroSourceId = src.id },
                                label = { Text(src.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (accounts.isNotEmpty()) {
                        Text("Account", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            accounts.forEach { acc ->
                                FilterChip(
                                    selected = selectedAccountId == acc.id,
                                    onClick = { selectedAccountId = acc.id },
                                    label = { Text(acc.name, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                    Text(
                        if (detected.isCredit) "Allocate To" else "Deduct From",
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val options = if (detected.isCredit) FinancialBucket.entries
                        else listOf(FinancialBucket.AVAILABLE_TO_SPEND, FinancialBucket.UNALLOCATED)
                        options.forEach { b ->
                            FilterChip(
                                selected = selectedBucket == b,
                                onClick = { selectedBucket = b },
                                label = { Text(bucketLabel(b), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (sendToMicro && selectedMicroSourceId != null) {
                    onConfirmMicro(selectedMicroSourceId!!, MicroEarningStatus.RECEIVED)
                } else {
                    onConfirmBankTx(
                        selectedAccountId,
                        if (detected.isCredit) TransactionType.INCOME else TransactionType.EXPENSE,
                        category.ifBlank { detected.suggestedCategory },
                        title.ifBlank { detected.senderOrMerchant },
                        if (!detected.isCredit) selectedBucket else null,
                        if (detected.isCredit) selectedBucket else null
                    )
                }
                onDismiss()
            }) { Text("Confirm & Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onReject(); onDismiss() }) {
                    Text("Dismiss", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text("Later") }
            }
        }
    )
}
