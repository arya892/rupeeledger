package com.personal.rupeeledger.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.model.BankAccount
import com.personal.rupeeledger.domain.model.ThemeMode
import com.personal.rupeeledger.service.FinanceNotificationListenerService
import com.personal.rupeeledger.ui.MainUiState
import com.personal.rupeeledger.ui.components.FintechCard
import com.personal.rupeeledger.ui.components.PillBadge
import com.personal.rupeeledger.ui.components.incomeColor
import com.personal.rupeeledger.util.BiometricHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    onOpenReconciliation: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenAllocationRules: () -> Unit,
    onOpenMicroEarnings: () -> Unit,
    onOpenWallets: () -> Unit,
    onUpdateProfileName: (String) -> Unit,
    onUpdateTheme: (ThemeMode) -> Unit,
    onUpdateAppLock: (Boolean) -> Unit,
    onUpdateAutoDetect: (Boolean) -> Unit,
    onUpdateAutoRecordHigh: (Boolean) -> Unit,
    onUpdateDetectUpi: (Boolean) -> Unit,
    onUpdateDetectSms: (Boolean) -> Unit,
    onUpdateDetectRewards: (Boolean) -> Unit,
    onUpdateSavingsLabels: (String, String) -> Unit,
    onSaveBankAccount: (BankAccount) -> Unit,
    onExportJson: suspend () -> String,
    onExportCsv: suspend () -> String,
    onRestoreJson: (String, (Result<Int>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var notifAccessGranted by remember {
        mutableStateOf(FinanceNotificationListenerService.isNotificationAccessGranted(context))
    }
    var showAddBank by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showLabelsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        notifAccessGranted = FinanceNotificationListenerService.isNotificationAccessGranted(context)
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val data = onExportJson()
                    context.contentResolver.openOutputStream(uri)?.use { it.write(data.toByteArray()) }
                }.onSuccess {
                    Toast.makeText(context, "JSON backup saved", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val data = onExportCsv()
                    context.contentResolver.openOutputStream(uri)?.use { it.write(data.toByteArray()) }
                }.onSuccess {
                    Toast.makeText(context, "CSV exported", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val restoreJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                }.onSuccess { raw ->
                    if (raw.isNotBlank()) {
                        onRestoreJson(raw) { res ->
                            val msg = res.fold(
                                onSuccess = { "Restored $it records" },
                                onFailure = { "Invalid backup: ${it.message}" }
                            )
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    if (showAddBank) {
        var name by remember { mutableStateOf("") }
        var institution by remember { mutableStateOf("") }
        var suffix by remember { mutableStateOf("") }
        var openingText by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAddBank = false },
            title = { Text("Add Bank Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Account Name (e.g. HDFC)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = institution, onValueChange = { institution = it }, label = { Text("Institution (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = suffix, onValueChange = { suffix = it.filter { c -> c.isDigit() }.take(4) }, label = { Text("Last 4 digits (optional)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = openingText, onValueChange = { openingText = it }, label = { Text("Actual Opening Balance (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        val opening = CurrencyFormatter.parseRupeesToPaise(openingText) ?: 0L
                        onSaveBankAccount(
                            BankAccount(
                                name = name.trim(),
                                institution = institution.trim(),
                                accountSuffix = suffix.trim(),
                                openingBalancePaise = opening,
                                isPrimary = state.accounts.isEmpty()
                            )
                        )
                        showAddBank = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddBank = false }) { Text("Cancel") } }
        )
    }

    if (showProfileDialog) {
        var name by remember { mutableStateOf(state.prefs.profileName) }
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = { Text("Personal Profile") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Your Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { onUpdateProfileName(name); showProfileDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showProfileDialog = false }) { Text("Cancel") } }
        )
    }

    if (showLabelsDialog) {
        var mLabel by remember { mutableStateOf(state.prefs.mothersSavingsLabel) }
        var myLabel by remember { mutableStateOf(state.prefs.mySavingsLabel) }
        AlertDialog(
            onDismissRequest = { showLabelsDialog = false },
            title = { Text("Savings Category Labels") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = mLabel, onValueChange = { mLabel = it }, label = { Text("First Protected Savings") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = myLabel, onValueChange = { myLabel = it }, label = { Text("Second Protected Savings") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = { onUpdateSavingsLabels(mLabel, myLabel); showLabelsDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showLabelsDialog = false }) { Text("Cancel") } }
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
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
        }

        // Quick Financial Modules
        item {
            FintechCard {
                Text("Finance Tools", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                SettingsNavRow(Icons.Rounded.SyncAlt, "Bank Reconciliation", "Match recorded vs actual SBI balance", onOpenReconciliation)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                SettingsNavRow(Icons.Rounded.Flag, "Savings Goals", "${state.goals.size} active goal(s)", onOpenGoals)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                SettingsNavRow(Icons.Rounded.Tune, "Allocation Rules", "Optional source-based rules", onOpenAllocationRules)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                SettingsNavRow(Icons.Rounded.MonetizationOn, "Micro-Earnings Sources", "${state.microSources.size} platform(s)", onOpenMicroEarnings)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                SettingsNavRow(
                    Icons.Rounded.AccountBalance,
                    "Wallets & Gift Cards",
                    "${state.walletSnapshot.activeWalletCount} wallet(s)  ·  ${state.walletSnapshot.activeGiftCardCount} card(s)",
                    onOpenWallets
                )
            }
        }

        // Profile & Currency
        item {
            FintechCard {
                Text("Profile & Preferences", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                SettingsNavRow(
                    Icons.Rounded.AccountBalance,
                    "Personal Profile",
                    state.prefs.profileName.ifBlank { "Tap to set name" } + " • Currency: INR (₹)",
                    { showProfileDialog = true }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                SettingsNavRow(
                    Icons.Rounded.Tune,
                    "Savings Category Names",
                    "${state.prefs.mothersSavingsLabel} & ${state.prefs.mySavingsLabel}",
                    { showLabelsDialog = true }
                )
            }
        }

        // Bank Accounts Management
        item {
            FintechCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Bank Accounts", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    TextButton(onClick = { showAddBank = true }) { Text("+ Add") }
                }
                state.snapshot.bankBalances.forEachIndexed { idx, bb ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                bb.account.name + (if (bb.account.accountSuffix.isNotBlank()) " ••${bb.account.accountSuffix}" else ""),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Opening: ${CurrencyFormatter.formatInr(bb.account.openingBalancePaise)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            CurrencyFormatter.formatInr(bb.currentBalancePaise),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (idx < state.snapshot.bankBalances.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    }
                }
            }
        }

        // Automatic Notification Detection
        item {
            FintechCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.NotificationsActive, null, tint = MaterialTheme.colorScheme.secondary)
                        Text("Transaction Detection", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    PillBadge(
                        text = if (notifAccessGranted) "Enabled" else "Off",
                        containerColor = if (notifAccessGranted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                        contentColor = if (notifAccessGranted) incomeColor() else MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Uses Android NotificationListenerService strictly locally on-device. " +
                        "This is NOT direct bank API access — some silent or battery-restricted alerts may be missed. " +
                        "OTPs, PINs, CVVs, and unrelated notifications are always ignored.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { FinanceNotificationListenerService.openNotificationAccessSettings(context) },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (notifAccessGranted) "Manage Access" else "Enable Access") }
                    OutlinedButton(
                        onClick = { notifAccessGranted = FinanceNotificationListenerService.isNotificationAccessGranted(context) }
                    ) { Text("Refresh") }
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow("Auto-detect financial alerts", state.prefs.autoDetectEnabled, onUpdateAutoDetect)
                ToggleRow("Auto-record HIGH confidence alerts", state.prefs.autoRecordHighConfidence, onUpdateAutoRecordHigh)
                ToggleRow("Detect UPI apps (GPay/PhonePe/Paytm)", state.prefs.detectUpiApps, onUpdateDetectUpi)
                ToggleRow("Detect bank SMS alerts", state.prefs.detectBankSms, onUpdateDetectSms)
                ToggleRow("Detect reward / survey apps", state.prefs.detectRewardApps, onUpdateDetectRewards)
            }
        }

        // Theme & Security
        item {
            FintechCard {
                Text("Appearance & Security", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.prefs.themeMode == mode,
                            onClick = { onUpdateTheme(mode) },
                            label = { Text(mode.displayName) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                val canBio = remember { BiometricHelper.canAuthenticate(context) }
                ToggleRow(
                    label = if (canBio) "Biometric / Device Lock" else "App Lock (not configured on device)",
                    checked = state.prefs.appLockEnabled && canBio,
                    onCheckedChange = { if (canBio) onUpdateAppLock(it) }
                )
            }
        }

        // Export & Backup
        item {
            FintechCard {
                Text("Data Export, Backup & Restore", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Your data works 100% offline. Back up locally anytime as JSON or export a CSV spreadsheet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                SettingsNavRow(Icons.Rounded.Download, "Export CSV Spreadsheet", "All ledger & micro-earning records") {
                    exportCsvLauncher.launch("rupeeledger_export.csv")
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                SettingsNavRow(Icons.Rounded.Download, "Create JSON Backup", "Full database backup file") {
                    exportJsonLauncher.launch("rupeeledger_backup.json")
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                SettingsNavRow(Icons.Rounded.Restore, "Restore JSON Backup", "Replaces local records from backup") {
                    restoreJsonLauncher.launch(arrayOf("application/json", "*/*"))
                }
            }
        }
    }
}

@Composable
private fun SettingsNavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
