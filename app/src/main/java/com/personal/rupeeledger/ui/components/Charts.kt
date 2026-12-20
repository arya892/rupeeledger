package com.personal.rupeeledger.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter

data class ChartPoint(val label: String, val valuePaise: Long)
data class DonutSlice(val label: String, val valuePaise: Long, val color: Color)

@Composable
fun SimpleLineChart(
    points: List<ChartPoint>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    heightDp: Int = 150
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(heightDp.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "No data recorded yet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val minVal = points.minOf { it.valuePaise }.coerceAtLeast(0L)
    val maxVal = points.maxOf { it.valuePaise }.let { if (it <= minVal) minVal + 100L else it }
    val range = (maxVal - minVal).toFloat()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Peak: ${CurrencyFormatter.formatInr(points.maxOf { it.valuePaise })}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Latest: ${CurrencyFormatter.formatInr(points.last().valuePaise)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = lineColor
            )
        }
        Spacer(Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp.dp)
        ) {
            val w = size.width
            val h = size.height
            val padTop = 10f
            val padBottom = 10f
            val chartH = (h - padTop - padBottom).coerceAtLeast(1f)

            // Subtle horizontal gridlines
            for (i in 0..2) {
                val y = padTop + chartH * (i / 2f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f
                )
            }

            if (points.size == 1) {
                val y = padTop + chartH * (1f - (points[0].valuePaise - minVal) / range)
                drawCircle(color = lineColor, radius = 7f, center = Offset(w / 2f, y))
                return@Canvas
            }

            val stepX = w / (points.size - 1).toFloat()
            val linePath = Path()
            val areaPath = Path()

            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val normalized = ((pt.valuePaise.coerceAtLeast(0L) - minVal).toFloat() / range).coerceIn(0f, 1f)
                val y = padTop + chartH * (1f - normalized)
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    areaPath.moveTo(x, h - padBottom)
                    areaPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    areaPath.lineTo(x, y)
                }
                if (idx == points.lastIndex) {
                    areaPath.lineTo(x, h - padBottom)
                    areaPath.close()
                }
            }

            drawPath(
                path = areaPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.16f), Color.Transparent),
                    startY = padTop,
                    endY = h
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 3.8f, cap = StrokeCap.Round)
            )
            val lastNorm = ((points.last().valuePaise.coerceAtLeast(0L) - minVal).toFloat() / range).coerceIn(0f, 1f)
            drawCircle(
                color = lineColor,
                radius = 6f,
                center = Offset(w, padTop + chartH * (1f - lastNorm))
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(points.first().label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (points.size > 2) {
                Text(points[points.size / 2].label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(points.last().label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SimpleBarChart(
    bars: List<ChartPoint>,
    barColor: Color,
    modifier: Modifier = Modifier,
    heightDp: Int = 148
) {
    val maxVal = bars.maxOfOrNull { it.valuePaise } ?: 0L
    if (bars.isEmpty() || maxVal <= 0L) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(heightDp.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "No activity yet — bars spring to life once you add entries!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val haptic = LocalHapticFeedback.current
    var selectedIdx by remember(bars) { mutableStateOf<Int?>(null) }
    val growth = remember(bars) { Animatable(0f) }
    LaunchedEffect(bars) {
        growth.snapTo(0f)
        growth.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow)
        )
    }

    val totalVal = bars.sumOf { it.valuePaise }
    val selected = selectedIdx?.let { bars.getOrNull(it) }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val pillBg = if (selected != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)

    Column(modifier = modifier.fillMaxWidth()) {
        // Animated interactive callout pill above the bars
        AnimatedContent(
            targetState = selected,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
            label = "bar_callout"
        ) { sel ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = pillBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (sel != null) {
                        val pct = if (totalVal > 0L) ((sel.valuePaise.toDouble() / totalVal.toDouble()) * 100).toInt() else 0
                        Text(
                            text = "${sel.label}  ·  ${CurrencyFormatter.formatInr(sel.valuePaise)} ($pct%)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (sel.valuePaise == maxVal) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Text(
                                    "Peak",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        } else {
                            Text(
                                "Tap to reset",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            "Tap any bar to inspect",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Total ${CurrencyFormatter.formatInr(totalVal)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp.dp)
                .pointerInput(bars) {
                    detectTapGestures { offset ->
                        val slotW = size.width / bars.size.toFloat()
                        val idx = (offset.x / slotW).toInt().coerceIn(0, bars.lastIndex)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedIdx = if (selectedIdx == idx) null else idx
                    }
                }
        ) {
            val slotW = size.width / bars.size.toFloat()
            val baseBarW = (slotW * 0.58f).coerceIn(8f, 48f)
            val topPad = 14f
            val chartH = (size.height - topPad).coerceAtLeast(1f)
            val anim = growth.value

            bars.forEachIndexed { i, pt ->
                val isSel = selectedIdx == i
                val isDim = selectedIdx != null && !isSel
                val barW = if (isSel) (baseBarW * 1.14f).coerceAtMost(slotW * 0.88f) else baseBarW
                val x = i * slotW + (slotW - barW) / 2f
                val lift = if (isSel) 6f else 0f

                drawRoundRect(
                    color = trackColor.copy(alpha = if (isDim) 0.3f else 0.62f),
                    topLeft = Offset(x, topPad - lift),
                    size = Size(barW, chartH),
                    cornerRadius = CornerRadius(10f, 10f)
                )
                val fraction = (pt.valuePaise.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val barH = (chartH * fraction * anim).coerceAtLeast(if (pt.valuePaise > 0L) 6f * anim else 0f)
                if (barH > 0f) {
                    drawRoundRect(
                        color = if (isDim) barColor.copy(alpha = 0.32f) else barColor,
                        topLeft = Offset(x, topPad - lift + chartH - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val step = (bars.size / 6).coerceAtLeast(1)
            bars.forEachIndexed { idx, pt ->
                if (idx % step == 0 || idx == bars.lastIndex) {
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selectedIdx == idx) FontWeight.Bold else FontWeight.Normal,
                        color = if (selectedIdx == idx) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun DonutBreakdownChart(
    slices: List<DonutSlice>,
    centerLabel: String,
    centerValue: String,
    modifier: Modifier = Modifier
) {
    val active = slices.filter { it.valuePaise > 0L }
    val total = active.sumOf { it.valuePaise }
    if (total <= 0L) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(120.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "No breakdown data yet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(modifier = Modifier.size(128.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(120.dp)) {
                var startAngle = -90f
                active.forEach { slice ->
                    val sweep = (slice.valuePaise.toFloat() / total.toFloat()) * 360f
                    drawArc(
                        color = slice.color,
                        startAngle = startAngle,
                        sweepAngle = sweep.coerceAtLeast(1f),
                        useCenter = false,
                        style = Stroke(width = 24f, cap = StrokeCap.Butt)
                    )
                    startAngle += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    centerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    centerValue,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            active.sortedByDescending { it.valuePaise }.take(6).forEach { slice ->
                val pct = ((slice.valuePaise.toDouble() / total.toDouble()) * 100).toInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(slice.color)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${CurrencyFormatter.formatInr(slice.valuePaise)} ($pct%)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
