package com.personal.rupeeledger.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.model.DetectedNotification
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.SavingsGoalProgress
import com.personal.rupeeledger.ui.MainUiState
import com.personal.rupeeledger.ui.components.EmptyStateMessage
import com.personal.rupeeledger.ui.components.TransactionRow
import com.personal.rupeeledger.ui.components.expenseColor
import com.personal.rupeeledger.ui.components.incomeColor
import com.personal.rupeeledger.ui.components.isAppDark
import com.personal.rupeeledger.ui.theme.AmberContainerDark
import com.personal.rupeeledger.ui.theme.AmberContainerLight
import com.personal.rupeeledger.ui.theme.AmberWarning
import com.personal.rupeeledger.ui.theme.AmberWarningDark
import com.personal.rupeeledger.ui.theme.BlueAccent
import com.personal.rupeeledger.ui.theme.BlueAccentDark
import com.personal.rupeeledger.ui.theme.BlueContainerDark
import com.personal.rupeeledger.ui.theme.BlueContainerLight
import com.personal.rupeeledger.ui.theme.MothersSavingsBgDark
import com.personal.rupeeledger.ui.theme.MothersSavingsBgLight
import com.personal.rupeeledger.ui.theme.MothersSavingsTint
import com.personal.rupeeledger.ui.theme.MothersSavingsTintDark
import com.personal.rupeeledger.ui.theme.MySavingsBgDark
import com.personal.rupeeledger.ui.theme.MySavingsBgLight
import com.personal.rupeeledger.ui.theme.DarkLinenInset
import com.personal.rupeeledger.ui.theme.DarkSageCard
import com.personal.rupeeledger.ui.theme.ExpenseContainerDark
import com.personal.rupeeledger.ui.theme.ExpenseContainerLight
import com.personal.rupeeledger.ui.theme.PaleSageWash
import com.personal.rupeeledger.ui.theme.WarmLinenCard

@Composable
fun HomeScreen(
    state: MainUiState,
    onAddIncome: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenTransfer: (from: FinancialBucket, to: FinancialBucket) -> Unit,
    onOpenMicroEarnings: () -> Unit,
    onOpenWallets: () -> Unit,
    onOpenReconciliation: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenAllTransactions: () -> Unit,
    onTransactionClick: (LedgerTransaction) -> Unit,
    onReviewNotification: (DetectedNotification) -> Unit
) {
    val snapshot = state.snapshot
    val dark = isAppDark()
    val mothersLabel = state.prefs.mothersSavingsLabel
    val mySavingsLabel = state.prefs.mySavingsLabel
    val primaryBank = state.accounts.firstOrNull { it.isPrimary } ?: state.accounts.firstOrNull()

    val sageAccent = MaterialTheme.colorScheme.primary
    val oliveAccent = if (dark) BlueAccentDark else BlueAccent
    val oliveSoftBg = if (dark) BlueContainerDark else BlueContainerLight
    val linenSurface = if (dark) DarkLinenInset else WarmLinenCard
    val softBeigeBg = if (dark) MothersSavingsBgDark else MothersSavingsBgLight
    val mothersTint = if (dark) MothersSavingsTintDark else MothersSavingsTint
    val paleSageBg = if (dark) MySavingsBgDark else MySavingsBgLight
    val gainedCardBg = if (dark) DarkSageCard else PaleSageWash
    val spentCardBg = if (dark) ExpenseContainerDark else ExpenseContainerLight
    val hairline = MaterialTheme.colorScheme.outline.copy(alpha = if (dark) 0.7f else 0.85f)

    val mothersGoals = snapshot.goalProgressList.filter { it.goal.linkedBucket == FinancialBucket.MOTHERS_SAVINGS }
    val mySavingsGoals = snapshot.goalProgressList.filter { it.goal.linkedBucket == FinancialBucket.MY_SAVINGS }
    val recentTransactions = state.transactions.take(8)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Calm Editorial Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (state.prefs.profileName.isNotBlank()) "Hello, ${state.prefs.profileName}" else "RupeeLedger",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = primaryBank?.let {
                            buildString {
                                append(it.name)
                                if (it.accountSuffix.isNotBlank()) append("  •• ${it.accountSuffix}")
                                append("  ·  Personal Ledger")
                            }
                        } ?: "Calm Personal Finance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (snapshot.isReconciled) paleSageBg
                    else if (dark) AmberContainerDark else AmberContainerLight,
                    border = BorderStroke(1.dp, hairline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onOpenReconciliation() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (snapshot.isReconciled) sageAccent
                                    else if (dark) AmberWarningDark else AmberWarning
                                )
                        )
                        Text(
                            text = if (snapshot.isReconciled) "Balanced" else "Check",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (snapshot.isReconciled) sageAccent
                            else if (dark) AmberWarningDark else AmberWarning
                        )
                    }
                }
            }
        }

        // Pending detected notification banner (subtle olive-linen, only when alerts exist)
        if (state.pendingNotifications.isNotEmpty()) {
            item {
                val first = state.pendingNotifications.first()
                WarmSurfaceCard(
                    backgroundColor = oliveSoftBg,
                    borderColor = hairline,
                    padding = 16.dp,
                    onClick = { onReviewNotification(first) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Notifications,
                                contentDescription = null,
                                tint = oliveAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${state.pendingNotifications.size} alert${if (state.pendingNotifications.size > 1) "s" else ""} waiting for review",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${first.appName} · ${if (first.isCredit) "+" else "-"}${CurrencyFormatter.formatInr(first.amountPaise)} · ${first.senderOrMerchant}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = oliveAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // ---- A. TOTAL ACCOUNT BALANCE ----
        item {
            WarmSurfaceCard(
                backgroundColor = MaterialTheme.colorScheme.surface,
                borderColor = hairline,
                cornerRadius = 26.dp,
                padding = 22.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "TOTAL ACCOUNT BALANCE",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Reconcile",
                        style = MaterialTheme.typography.labelMedium,
                        color = sageAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenReconciliation() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = CurrencyFormatter.formatInr(snapshot.totalBankBalancePaise, showDecimalsWhenZero = true),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Actual tracked bank funds  ·  Excludes rewards & pending earnings",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(18.dp))
                // Quiet tonal unallocated strip
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = linenSurface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenTransfer(FinancialBucket.UNALLOCATED, FinancialBucket.MY_SAVINGS) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Unallocated bank funds",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                CurrencyFormatter.formatInr(snapshot.unallocatedBankFunds.currentBalancePaise),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                Icons.Rounded.SwapHoriz,
                                contentDescription = "Allocate",
                                tint = sageAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onAddIncome,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = sageAccent,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Income", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onAddExpense,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, hairline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(Icons.Rounded.ArrowOutward, null, Modifier.size(16.dp), tint = expenseColor())
                        Spacer(Modifier.width(6.dp))
                        Text("Expense", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        // ---- B. TOTAL GAINED AND TOTAL SPENT ----
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WarmSurfaceCard(
                    modifier = Modifier.weight(1f),
                    backgroundColor = gainedCardBg,
                    borderColor = Color.Transparent,
                    cornerRadius = 22.dp,
                    padding = 18.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(incomeColor().copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.SouthWest, null, tint = incomeColor(), modifier = Modifier.size(14.dp))
                        }
                        Text(
                            "Total Gained",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = CurrencyFormatter.formatInr(snapshot.totalGainedPaise),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = incomeColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "Actual bank inflows",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                WarmSurfaceCard(
                    modifier = Modifier.weight(1f),
                    backgroundColor = spentCardBg,
                    borderColor = Color.Transparent,
                    cornerRadius = 22.dp,
                    padding = 18.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(expenseColor().copy(alpha = 0.13f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.ArrowOutward, null, tint = expenseColor(), modifier = Modifier.size(14.dp))
                        }
                        Text(
                            "Total Spent",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = CurrencyFormatter.formatInr(snapshot.totalSpentPaise),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = expenseColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "Actual expenses",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ---- C. MOTHER'S SAVINGS (SOFT BEIGE PROTECTED CARD) ----
        item {
            CalmSavingsCard(
                title = mothersLabel,
                subtitle = "Protected savings  ·  Separate & never pocket money",
                icon = Icons.Outlined.Spa,
                balancePaise = snapshot.mothersSavings.currentBalancePaise,
                contributionsPaise = snapshot.mothersSavings.totalInPaise,
                withdrawalsPaise = snapshot.mothersSavings.totalOutPaise,
                goals = mothersGoals,
                cardColor = softBeigeBg,
                accentColor = mothersTint,
                iconBgColor = MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.18f else 0.72f),
                trackColor = MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.2f else 0.65f),
                dividerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                onAllocate = { onOpenTransfer(FinancialBucket.UNALLOCATED, FinancialBucket.MOTHERS_SAVINGS) },
                onGoals = onOpenGoals
            )
        }

        // ---- D. MY SAVINGS (PALE SAGE GREEN PROTECTED CARD) ----
        item {
            CalmSavingsCard(
                title = mySavingsLabel,
                subtitle = "Personal earnings  ·  Independent savings",
                icon = Icons.Outlined.Savings,
                balancePaise = snapshot.mySavings.currentBalancePaise,
                contributionsPaise = snapshot.mySavings.totalInPaise,
                withdrawalsPaise = snapshot.mySavings.totalOutPaise,
                goals = mySavingsGoals,
                cardColor = paleSageBg,
                accentColor = sageAccent,
                iconBgColor = MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.18f else 0.72f),
                trackColor = MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.2f else 0.65f),
                dividerColor = sageAccent.copy(alpha = 0.16f),
                onAllocate = { onOpenTransfer(FinancialBucket.UNALLOCATED, FinancialBucket.MY_SAVINGS) },
                onGoals = onOpenGoals
            )
        }

        // ---- E. AVAILABLE TO SPEND (WARM IVORY + MUTED OLIVE, NO BLUE) ----
        item {
            val allocatedIn = snapshot.availableToSpend.totalInPaise
            val spentOut = snapshot.availableToSpend.totalOutPaise
            val remaining = snapshot.availableToSpend.currentBalancePaise
            val usedFraction = if (allocatedIn > 0L) (spentOut.toFloat() / allocatedIn.toFloat()).coerceIn(0f, 1f) else 0f

            WarmSurfaceCard(
                backgroundColor = MaterialTheme.colorScheme.surface,
                borderColor = hairline,
                cornerRadius = 24.dp,
                padding = 20.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(oliveSoftBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.AccountBalanceWallet,
                                contentDescription = null,
                                tint = oliveAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text("Available to Spend", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Everyday spending allocation",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "+ Allocate",
                        style = MaterialTheme.typography.labelLarge,
                        color = oliveAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenTransfer(FinancialBucket.UNALLOCATED, FinancialBucket.AVAILABLE_TO_SPEND) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = CurrencyFormatter.formatInr(remaining),
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (remaining < 0L) expenseColor() else oliveAccent
                )
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { usedFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = if (remaining < 0L) expenseColor() else oliveAccent,
                    trackColor = linenSurface
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Allocated", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(2.dp))
                        Text(CurrencyFormatter.formatInr(allocatedIn), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Spent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(2.dp))
                        Text(CurrencyFormatter.formatInr(spentOut), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = expenseColor())
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Remaining", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            CurrencyFormatter.formatInr(remaining),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (remaining < 0L) expenseColor() else oliveAccent
                        )
                    }
                }
                if (remaining < 0L) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (dark) AmberContainerDark else AmberContainerLight
                    ) {
                        Text(
                            "Spending exceeded allocation. Protected savings were never touched automatically.",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (dark) AmberWarningDark else AmberWarning,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // Subtle Micro-Earnings Module Strip (explicitly Off-Bank)
        item {
            val micro = snapshot.microEarnings
            WarmSurfaceCard(
                backgroundColor = linenSurface,
                borderColor = hairline,
                cornerRadius = 20.dp,
                padding = 16.dp,
                onClick = onOpenMicroEarnings
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.Eco,
                            contentDescription = null,
                            tint = sageAccent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Micro-Earnings", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Text(
                                    "Off-Bank",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Wallet ${CurrencyFormatter.formatInr(micro.currentPlatformWalletPaise)}  ·  " +
                                "Pending ${CurrencyFormatter.formatInr(micro.totalPendingCashPaise)}  ·  " +
                                "Lifetime ${CurrencyFormatter.formatInr(micro.totalLifetimeCashPaise)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Subtle Wallets & Gift Cards Module Strip (explicitly Off-Bank)
        item {
            val wSnap = state.walletSnapshot
            WarmSurfaceCard(
                backgroundColor = softBeigeBg,
                borderColor = hairline,
                cornerRadius = 20.dp,
                padding = 16.dp,
                onClick = onOpenWallets
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.22f else 0.78f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.AccountBalanceWallet,
                            contentDescription = null,
                            tint = mothersTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Wallets & Gift Cards", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.22f else 0.78f)
                            ) {
                                Text(
                                    "Off-Bank",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Total ${CurrencyFormatter.formatInr(wSnap.totalEligibleValuePaise)}  ·  " +
                                "${wSnap.activeWalletCount} wallet(s)  ·  ${wSnap.activeGiftCardCount} card(s)" +
                                if (wSnap.expiringSoonCount > 0) "  ·  ${wSnap.expiringSoonCount} expiring" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // ---- F. RECENT TRANSACTIONS ----
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Recent Transactions",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    "See all",
                    style = MaterialTheme.typography.labelLarge,
                    color = sageAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenAllTransactions() }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }

        item {
            WarmSurfaceCard(
                backgroundColor = MaterialTheme.colorScheme.surface,
                borderColor = hairline,
                cornerRadius = 24.dp,
                padding = 16.dp
            ) {
                if (recentTransactions.isEmpty()) {
                    EmptyStateMessage(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        title = "No transactions yet",
                        subtitle = "Tap Income or Expense above to record your first real entry."
                    )
                } else {
                    recentTransactions.forEachIndexed { idx, tx ->
                        TransactionRow(
                            tx = tx,
                            accounts = state.accounts,
                            onClick = { onTransactionClick(tx) }
                        )
                        if (idx < recentTransactions.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 4.dp),
                                color = hairline.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WarmSurfaceCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color,
    borderColor: Color,
    cornerRadius: androidx.compose.ui.unit.Dp = 22.dp,
    padding: androidx.compose.ui.unit.Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clip(RoundedCornerShape(cornerRadius)).clickable { onClick() } else it },
        shape = RoundedCornerShape(cornerRadius),
        color = backgroundColor,
        border = if (borderColor.alpha > 0f) BorderStroke(1.dp, borderColor) else null,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

@Composable
private fun CalmSavingsCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    balancePaise: Long,
    contributionsPaise: Long,
    withdrawalsPaise: Long,
    goals: List<SavingsGoalProgress>,
    cardColor: Color,
    accentColor: Color,
    iconBgColor: Color,
    trackColor: Color,
    dividerColor: Color,
    onAllocate: () -> Unit,
    onGoals: () -> Unit
) {
    WarmSurfaceCard(
        backgroundColor = cardColor,
        borderColor = Color.Transparent,
        cornerRadius = 24.dp,
        padding = 20.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(iconBgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                }
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Icon(Icons.Outlined.Shield, contentDescription = "Protected", tint = accentColor, modifier = Modifier.size(14.dp))
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = "+ Add",
                style = MaterialTheme.typography.labelLarge,
                color = accentColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onAllocate() }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = CurrencyFormatter.formatInr(balancePaise),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Contributions", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(CurrencyFormatter.formatInr(contributionsPaise), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = incomeColor())
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Withdrawals", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(CurrencyFormatter.formatInr(withdrawalsPaise), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        if (goals.isNotEmpty()) {
            val topGoal = goals.first()
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = dividerColor)
            Spacer(Modifier.height(10.dp))
            Column(modifier = Modifier.clickable { onGoals() }) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Goal · ${topGoal.goal.name}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("${(topGoal.progressFraction * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = accentColor)
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { topGoal.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50)),
                    color = accentColor,
                    trackColor = trackColor
                )
            }
        }
    }
}
