package com.personal.rupeeledger.ui.wallets

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.model.DonutSegment
import com.personal.rupeeledger.ui.components.earthyChartPalette
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Interactive circular donut chart showing eligible wallet & gift-card distribution.
 * Strictly renders real non-zero values; tapping a segment or legend row highlights it
 * and displays its name, ₹ value, and percentage in the center.
 */
@Composable
fun InteractiveWalletDonutChart(
    segments: List<DonutSegment>,
    totalEligiblePaise: Long,
    modifier: Modifier = Modifier,
    onSegmentTapped: ((DonutSegment?) -> Unit)? = null
) {
    val palette = earthyChartPalette()
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    var selectedId by remember(segments) { mutableStateOf<String?>(null) }
    val selected = segments.firstOrNull { it.id == selectedId }

    if (segments.isEmpty() || totalEligiblePaise <= 0L) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.size(156.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(144.dp)) {
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = 22.dp.toPx(), cap = StrokeCap.Butt)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Total Eligible", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        CurrencyFormatter.formatInr(0L, showDecimalsWhenZero = true),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "No eligible wallet or gift-card balances yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    // Precompute start & sweep angles for deterministic hit-testing.
    val arcBounds = remember(segments, totalEligiblePaise) {
        var angle = -90f
        segments.mapIndexed { idx, seg ->
            val sweep = ((seg.valuePaise.toDouble() / totalEligiblePaise.toDouble()) * 360.0).toFloat()
            val start = angle
            angle += sweep
            Triple(seg, start, sweep) to idx
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(216.dp),
            contentAlignment = Alignment.Center
        ) {
            val baseStrokeDp = 26.dp
            val activeStrokeDp = 34.dp
            val strokeAnim = animateDpAsState(
                targetValue = if (selected != null) activeStrokeDp else baseStrokeDp,
                animationSpec = tween(220),
                label = "donut_stroke"
            )

            Canvas(
                modifier = Modifier
                    .size(204.dp)
                    .pointerInput(arcBounds) {
                        detectTapGestures { offset ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = offset.x - cx
                            val dy = offset.y - cy
                            val dist = hypot(dx, dy)
                            val outerR = minOf(size.width, size.height) / 2f
                            val innerR = outerR - activeStrokeDp.toPx() - 16f

                            if (dist < innerR) {
                                // Tapping center clears selection
                                selectedId = null
                                onSegmentTapped?.invoke(null)
                                return@detectTapGestures
                            }
                            if (dist <= outerR + 12f) {
                                // Convert angle to match startAngle = -90 degrees (top clockwise)
                                var deg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
                                if (deg < -90f) deg += 360f
                                val hit = arcBounds.firstOrNull { (triple, _) ->
                                    val (_, start, sweep) = triple
                                    deg >= start && deg <= start + sweep
                                }?.first?.first
                                selectedId = if (hit?.id == selectedId) null else hit?.id
                                onSegmentTapped?.invoke(segments.firstOrNull { it.id == selectedId })
                            }
                        }
                    }
            ) {
                val inset = activeStrokeDp.toPx() / 2f + 2f
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)

                arcBounds.forEach { (triple, idx) ->
                    val (seg, start, sweep) = triple
                    val isSel = seg.id == selectedId
                    val baseColor = palette[idx % palette.size]
                    val drawColor = if (selectedId == null || isSel) baseColor else baseColor.copy(alpha = 0.34f)
                    val sw = if (isSel) strokeAnim.value.toPx() else baseStrokeDp.toPx()

                    drawArc(
                        color = drawColor,
                        startAngle = start,
                        sweepAngle = (sweep - if (segments.size > 1) 1.5f else 0f).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = sw, cap = StrokeCap.Butt)
                    )
                }
            }

            // Center label: either selected segment details OR combined eligible total
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(horizontal = 42.dp)
                    .clickable {
                        selectedId = null
                        onSegmentTapped?.invoke(null)
                    }
            ) {
                if (selected != null) {
                    Text(
                        text = selected.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = CurrencyFormatter.formatInr(selected.valuePaise),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${"%.1f".format(selected.percentage)}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = "Eligible Value",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = CurrencyFormatter.formatInr(totalEligiblePaise),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Tap slice to inspect",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Interactive Legend List
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            segments.forEachIndexed { idx, seg ->
                val isSel = seg.id == selectedId
                val color = palette[idx % palette.size]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            else MaterialTheme.colorScheme.surface
                        )
                        .clickable {
                            selectedId = if (isSel) null else seg.id
                            onSegmentTapped?.invoke(segments.firstOrNull { it.id == selectedId })
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = seg.label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${CurrencyFormatter.formatInr(seg.valuePaise)}  ·  ${"%.1f".format(seg.percentage)}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
