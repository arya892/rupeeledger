package com.personal.rupeeledger.ui.allocation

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import com.personal.rupeeledger.domain.model.AllocationMode
import com.personal.rupeeledger.domain.model.AllocationRule
import com.personal.rupeeledger.domain.model.AllocationRuleSplit
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.ui.MainUiState
import com.personal.rupeeledger.ui.components.EmptyStateMessage
import com.personal.rupeeledger.ui.components.FintechCard

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AllocationRulesScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSaveRule: (AllocationRule) -> Unit,
    onDeleteRule: (AllocationRule) -> Unit
) {
    var showAdd by remember { mutableStateOf(false) }

    fun label(b: FinancialBucket) = when (b) {
        FinancialBucket.MOTHERS_SAVINGS -> state.prefs.mothersSavingsLabel
        FinancialBucket.MY_SAVINGS -> state.prefs.mySavingsLabel
        else -> b.displayName
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var keyword by remember { mutableStateOf("") }
        var bucket by remember { mutableStateOf(FinancialBucket.MOTHERS_SAVINGS) }
        var mode by remember { mutableStateOf(AllocationMode.PERCENTAGE) }
        var valueText by remember { mutableStateOf("100") }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("New Allocation Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Optional rule suggesting where incoming money goes when sender/title matches a keyword. Never forced — you can override anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Rule Name") },
                        placeholder = { Text("e.g. From Mother") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        label = { Text("Sender Keywords (comma-separated)") },
                        placeholder = { Text("e.g. mom, mother, amma") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Allocate To", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            FinancialBucket.MOTHERS_SAVINGS,
                            FinancialBucket.MY_SAVINGS,
                            FinancialBucket.AVAILABLE_TO_SPEND
                        ).forEach { b ->
                            FilterChip(
                                selected = bucket == b,
                                onClick = { bucket = b },
                                label = { Text(label(b), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AllocationMode.entries.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { mode = m },
                                label = { Text(m.displayName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = valueText,
                        onValueChange = { valueText = it; err = null },
                        label = { Text(if (mode == AllocationMode.PERCENTAGE) "Percentage (1-100)" else "Fixed Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = if (mode == AllocationMode.PERCENTAGE) {
                        valueText.toLongOrNull()?.takeIf { it in 1L..100L } ?: 0L
                    } else {
                        CurrencyFormatter.parseRupeesToPaise(valueText) ?: 0L
                    }
                    when {
                        name.isBlank() || keyword.isBlank() -> err = "Enter rule name and keyword"
                        v <= 0L -> err = "Enter a valid percentage (1–100) or amount"
                        else -> {
                            onSaveRule(
                                AllocationRule(
                                    name = name.trim(),
                                    sourceKeyword = keyword.trim(),
                                    splits = listOf(AllocationRuleSplit(bucket, mode, v)),
                                    isEnabled = true
                                )
                            )
                            showAdd = false
                        }
                    }
                }) { Text("Save Rule") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Allocation Rules") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAdd = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) { Icon(Icons.Rounded.Add, contentDescription = "Add rule") }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.rules.isEmpty()) {
                item {
                    FintechCard {
                        EmptyStateMessage(
                            icon = Icons.Rounded.Tune,
                            title = "No allocation rules yet",
                            subtitle = "Rules are completely optional. Create one to suggest allocations for recurring senders."
                        )
                    }
                }
            } else {
                state.rules.forEach { rule ->
                    item(key = rule.id) {
                        FintechCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rule.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("Matches: ${rule.sourceKeyword}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        rule.splits.joinToString(" • ") { s ->
                                            val amountLabel = if (s.mode == AllocationMode.PERCENTAGE) "${s.value}%"
                                            else CurrencyFormatter.formatInr(s.value)
                                            "$amountLabel → ${label(s.bucket)}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = rule.isEnabled,
                                        onCheckedChange = { onSaveRule(rule.copy(isEnabled = it)) }
                                    )
                                    IconButton(onClick = { onDeleteRule(rule) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
