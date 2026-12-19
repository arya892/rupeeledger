package com.personal.rupeeledger.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.ui.components.FintechCard

@Composable
fun OnboardingScreen(
    onComplete: (
        profileName: String,
        bankName: String,
        accountSuffix: String,
        openingBalancePaise: Long,
        mothersInitialPaise: Long,
        mySavingsInitialPaise: Long,
        availableToSpendInitialPaise: Long
    ) -> Unit
) {
    var profileName by remember { mutableStateOf("") }
    var bankName by remember { mutableStateOf("SBI") }
    var accountSuffix by remember { mutableStateOf("") }
    var openingBalanceText by remember { mutableStateOf("") }
    var mothersText by remember { mutableStateOf("") }
    var mySavingsText by remember { mutableStateOf("") }
    var spendableText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val openingPaise = CurrencyFormatter.parseRupeesToPaise(openingBalanceText) ?: 0L
    val mothersPaise = CurrencyFormatter.parseRupeesToPaise(mothersText) ?: 0L
    val mySavingsPaise = CurrencyFormatter.parseRupeesToPaise(mySavingsText) ?: 0L
    val spendablePaise = CurrencyFormatter.parseRupeesToPaise(spendableText) ?: 0L
    val allocatedTotal = mothersPaise + mySavingsPaise + spendablePaise
    val remainingUnallocated = openingPaise - allocatedTotal

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.AccountBalance,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                "Welcome to RupeeLedger",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                "Your personal, offline-first finance tracker for Indian Rupees (₹). " +
                    "No fake balances, no assumed monthly income — start with your real bank balance.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FintechCard {
                Text("1. Primary Bank Account", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it },
                    label = { Text("Your Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it },
                        label = { Text("Bank Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = accountSuffix,
                        onValueChange = { accountSuffix = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("Last 4 digits") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = openingBalanceText,
                    onValueChange = { openingBalanceText = it; errorMsg = null },
                    label = { Text("Actual Current Bank Balance (₹)") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Do not include survey rewards, pending earnings, or gift cards here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FintechCard {
                Text("2. Optional Starting Allocations", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Split your current bank balance into separate categories now, or leave blank and allocate anytime later.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = mothersText,
                    onValueChange = { mothersText = it; errorMsg = null },
                    label = { Text("Mother's Savings (₹, protected)") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = mySavingsText,
                    onValueChange = { mySavingsText = it; errorMsg = null },
                    label = { Text("My Savings (₹, protected)") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = spendableText,
                    onValueChange = { spendableText = it; errorMsg = null },
                    label = { Text("Available to Spend (₹)") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Unallocated Bank Funds:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        CurrencyFormatter.formatInr(remainingUnallocated),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (remainingUnallocated < 0L) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    "All records stay locally on your phone. You never enter bank passwords, UPI PINs, or OTPs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            errorMsg?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    when {
                        openingBalanceText.isNotBlank() && CurrencyFormatter.parseRupeesToPaise(openingBalanceText) == null ->
                            errorMsg = "Please enter a valid opening bank balance."
                        openingPaise < 0L ->
                            errorMsg = "Opening bank balance cannot be negative."
                        mothersPaise < 0L || mySavingsPaise < 0L || spendablePaise < 0L ->
                            errorMsg = "Allocations cannot be negative."
                        allocatedTotal > openingPaise ->
                            errorMsg = "Total allocations exceed your bank balance by ${CurrencyFormatter.formatInr(allocatedTotal - openingPaise)}."
                        else -> onComplete(
                            profileName.trim(),
                            bankName.trim().ifBlank { "SBI" },
                            accountSuffix.trim(),
                            openingPaise,
                            mothersPaise,
                            mySavingsPaise,
                            spendablePaise
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Start Tracking", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
