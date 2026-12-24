package com.example.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AnalyticsBucket
import com.example.domain.CategoryBreakdown
import com.example.domain.Formatters
import com.example.ui.theme.CatatTheme

@Composable
fun CashflowBarChart(
    buckets: List<AnalyticsBucket>,
    periodSubtitle: String,
    modifier: Modifier = Modifier,
) {
    val semantic = CatatTheme.semantic
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = periodSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ChartLegendDot(color = semantic.income, label = "Pemasukan")
                ChartLegendDot(color = semantic.expense, label = "Pengeluaran")
            }
        }
        Spacer(Modifier.height(12.dp))

        if (buckets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Belum ada transaksi untuk ditampilkan pada grafik.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return
        }

        val maxVal = buckets.maxOf { maxOf(it.income, it.expense) }.coerceAtLeast(1L)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Maks: ${Formatters.formatRupiah(maxVal, compact = true)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Satuan: Rupiah",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))

        val visibleBuckets = buckets.takeLast(8)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
        ) {
            val chartHeight = size.height - 8.dp.toPx()
            // Horizontal guide lines
            for (i in 0..3) {
                val y = chartHeight * (i / 3f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            val groupWidth = size.width / visibleBuckets.size.coerceAtLeast(1)
            val barWidth = (groupWidth * 0.28f).coerceIn(6.dp.toPx(), 20.dp.toPx())
            val barGap = 3.dp.toPx()
            val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())

            visibleBuckets.forEachIndexed { idx, bucket ->
                val centerX = groupWidth * idx + groupWidth / 2f
                val incHeight = (bucket.income.toFloat() / maxVal.toFloat()) * (chartHeight - 6.dp.toPx())
                val expHeight = (bucket.expense.toFloat() / maxVal.toFloat()) * (chartHeight - 6.dp.toPx())

                if (bucket.income > 0L) {
                    val h = incHeight.coerceAtLeast(4.dp.toPx())
                    drawRoundRect(
                        color = semantic.income,
                        topLeft = Offset(centerX - barWidth - barGap / 2f, chartHeight - h),
                        size = Size(barWidth, h),
                        cornerRadius = radius,
                    )
                }
                if (bucket.expense > 0L) {
                    val h = expHeight.coerceAtLeast(4.dp.toPx())
                    drawRoundRect(
                        color = semantic.expense,
                        topLeft = Offset(centerX + barGap / 2f, chartHeight - h),
                        size = Size(barWidth, h),
                        cornerRadius = radius,
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            visibleBuckets.forEach { bucket ->
                Text(
                    text = bucket.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun SpendingTrendLineChart(
    buckets: List<AnalyticsBucket>,
    modifier: Modifier = Modifier,
) {
    val semantic = CatatTheme.semantic
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier.fillMaxWidth()) {
        if (buckets.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Minimal 2 titik waktu diperlukan untuk menampilkan grafik garis tren pengeluaran.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return
        }

        val visible = buckets.takeLast(10)
        val maxExpense = visible.maxOf { it.expense }.coerceAtLeast(1L)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Puncak: ${Formatters.formatRupiah(maxExpense, compact = true)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChartLegendDot(color = semantic.expense, label = "Tren Pengeluaran")
        }
        Spacer(Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp),
        ) {
            val h = size.height - 12.dp.toPx()
            val padX = 12.dp.toPx()
            val usableW = (size.width - padX * 2).coerceAtLeast(1f)
            val stepX = usableW / (visible.size - 1).coerceAtLeast(1)

            for (i in 0..2) {
                val y = h * (i / 2f)
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }

            val points = visible.mapIndexed { idx, bucket ->
                val x = padX + idx * stepX
                val y = h - (bucket.expense.toFloat() / maxExpense.toFloat()) * (h - 10.dp.toPx())
                Offset(x, y)
            }

            val fillPath = Path().apply {
                moveTo(points.first().x, h)
                points.forEach { lineTo(it.x, it.y) }
                lineTo(points.last().x, h)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(semantic.expense.copy(alpha = 0.28f), Color.Transparent),
                    startY = 0f,
                    endY = h,
                ),
            )

            val strokePath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    lineTo(points[i].x, points[i].y)
                }
            }
            drawPath(
                path = strokePath,
                color = semantic.expense,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )

            points.forEach { pt ->
                drawCircle(color = semantic.expense, radius = 4.dp.toPx(), center = pt)
                drawCircle(color = Color.White, radius = 2.dp.toPx(), center = pt)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            visible.forEach { b ->
                Text(
                    text = b.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun CategoryDonutChart(
    items: List<CategoryBreakdown>,
    totalAmount: Long,
    centerLabel: String,
    modifier: Modifier = Modifier,
) {
    val palette = CatatTheme.semantic.chartPalette
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    if (items.isEmpty() || totalAmount <= 0L) {
        Text(
            text = "Belum ada komposisi kategori pada periode ini.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 12.dp),
        )
        return
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier.size(132.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 20.dp.toPx()
                val arcSize = Size(size.width - strokeW, size.height - strokeW)
                val topLeft = Offset(strokeW / 2f, strokeW / 2f)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW),
                )

                if (items.size == 1) {
                    drawArc(
                        color = palette[0],
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt),
                    )
                } else {
                    val gapDegrees = 1.5f
                    var startAngle = -90f
                    var consumed = 0f
                    items.forEachIndexed { idx, item ->
                        val remaining = (360f - consumed).coerceAtLeast(0f)
                        if (remaining <= 0.1f) return@forEachIndexed
                        val rawSweep = (item.totalAmount.toFloat() / totalAmount.toFloat()) * 360f
                        val sweep = if (idx == items.lastIndex) {
                            remaining
                        } else {
                            rawSweep.coerceIn(2f, remaining)
                        }
                        val drawnSweep = (sweep - gapDegrees).coerceAtLeast(0.5f)
                        drawArc(
                            color = palette[idx % palette.size],
                            startAngle = startAngle,
                            sweepAngle = drawnSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Butt),
                        )
                        startAngle += sweep
                        consumed += sweep
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = centerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = Formatters.formatRupiah(totalAmount, compact = true),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.take(5).forEachIndexed { idx, item ->
                val color = palette[idx % palette.size]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(color),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = item.categoryName,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = Formatters.formatPercent(item.percentage),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = Formatters.formatRupiah(item.totalAmount, compact = true),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
