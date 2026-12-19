package com.personal.rupeeledger.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.model.BankAccount
import com.personal.rupeeledger.domain.model.DetectionMethod
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.TransactionType
import com.personal.rupeeledger.ui.theme.ChartPaletteDark
import com.personal.rupeeledger.ui.theme.ChartPaletteLight
import com.personal.rupeeledger.ui.theme.ExpenseRed
import com.personal.rupeeledger.ui.theme.ExpenseRedDark
import com.personal.rupeeledger.ui.theme.IncomeGreen
import com.personal.rupeeledger.ui.theme.IncomeGreenDark
import com.personal.rupeeledger.ui.theme.NeutralTransfer
import com.personal.rupeeledger.ui.theme.NeutralTransferDark
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM, hh:mm a").withZone(ZoneId.systemDefault())
private val shortDateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy").withZone(ZoneId.systemDefault())

fun formatTimestamp(millis: Long): String = dateTimeFormatter.format(Instant.ofEpochMilli(millis))
fun formatShortDate(millis: Long): String = shortDateFormatter.format(Instant.ofEpochMilli(millis))

@Composable
fun isAppDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
fun incomeColor(): Color = if (isAppDark()) IncomeGreenDark else IncomeGreen

@Composable
fun expenseColor(): Color = if (isAppDark()) ExpenseRedDark else ExpenseRed

@Composable
fun transferColor(): Color = if (isAppDark()) NeutralTransferDark else NeutralTransfer

@Composable
fun earthyChartPalette(): List<Color> = if (isAppDark()) ChartPaletteDark else ChartPaletteLight

@Composable
fun FintechCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.85f),
    cornerRadius: Dp = 22.dp,
    padding: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clip(shape).clickable { onClick() } else it },
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = if (borderColor.alpha > 0f) BorderStroke(1.dp, borderColor) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isAppDark()) 0.dp else 1.dp)
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onAction() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun PillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(12.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TransactionRow(
    tx: LedgerTransaction,
    accounts: List<BankAccount>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isIncomeLike = tx.type == TransactionType.INCOME ||
        (tx.type == TransactionType.RECONCILIATION_ADJUSTMENT && tx.isCredit)
    val isExpenseLike = tx.type == TransactionType.EXPENSE ||
        (tx.type == TransactionType.RECONCILIATION_ADJUSTMENT && !tx.isCredit)
    val isPlatformWithdrawal = tx.type == TransactionType.PLATFORM_TO_BANK_WITHDRAWAL

    val accent = when {
        isIncomeLike -> incomeColor()
        isExpenseLike -> expenseColor()
        else -> transferColor()
    }
    val icon = when {
        tx.type == TransactionType.INCOME -> Icons.Rounded.SouthWest
        tx.type == TransactionType.EXPENSE -> Icons.Rounded.ArrowOutward
        tx.type == TransactionType.PLATFORM_TO_BANK_WITHDRAWAL -> Icons.Outlined.CardGiftcard
        tx.type == TransactionType.RECONCILIATION_ADJUSTMENT -> Icons.Outlined.SyncAlt
        else -> Icons.Rounded.SwapHoriz
    }
    val amountText = when {
        isIncomeLike -> CurrencyFormatter.formatInr(tx.amountPaise, showPlusSign = true)
        isExpenseLike -> "-${CurrencyFormatter.formatInr(tx.amountPaise)}"
        isPlatformWithdrawal -> "→ ${CurrencyFormatter.formatInr(tx.amountPaise)}"
        else -> CurrencyFormatter.formatInr(tx.amountPaise)
    }

    val accountName = tx.accountId?.let { id -> accounts.firstOrNull { it.id == id }?.name }
    val subtitleParts = buildList {
        add(tx.category)
        if (!accountName.isNullOrBlank()) add(accountName)
        else if (tx.sourceOrMerchant.isNotBlank()) add(tx.sourceOrMerchant)
    }

    val bucketHint = when {
        tx.type == TransactionType.SAVINGS_CONTRIBUTION ||
            tx.type == TransactionType.SAVINGS_WITHDRAWAL ||
            tx.type == TransactionType.INTERNAL_TRANSFER ->
            "${tx.fromBucket?.displayName.orEmpty()} → ${tx.toBucket?.displayName.orEmpty()}"
        tx.splits.isNotEmpty() -> "Split (${tx.splits.size} buckets)"
        tx.type == TransactionType.INCOME -> tx.toBucket?.displayName ?: FinancialBucket.UNALLOCATED.displayName
        tx.type == TransactionType.EXPENSE -> tx.fromBucket?.displayName ?: FinancialBucket.AVAILABLE_TO_SPEND.displayName
        tx.type == TransactionType.PLATFORM_TO_BANK_WITHDRAWAL -> "Transfer from ${tx.sourceOrMerchant}"
        else -> tx.type.displayName
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = tx.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (tx.detectionMethod == DetectionMethod.NOTIFICATION_AUTO ||
                    tx.detectionMethod == DetectionMethod.NOTIFICATION_CONFIRMED
                ) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        contentDescription = "Detected automatically",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${subtitleParts.joinToString("  ·  ")}  ·  ${formatTimestamp(tx.timestamp)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = bucketHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = amountText,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent
        )
    }
}

@Composable
fun EmptyStateMessage(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 26.dp, horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
