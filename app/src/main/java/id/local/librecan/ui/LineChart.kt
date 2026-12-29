package id.local.librecan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.local.librecan.data.ChartMetric
import id.local.librecan.data.HistorySample
import id.local.librecan.protocol.AppLang
import id.local.librecan.protocol.CanProtocol
import id.local.librecan.ui.theme.LocalLibreCanColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive telemetry line chart:
 * - Zoom 1x / 2x / 4x with horizontal pan when zoomed in.
 * - Tap or scrub horizontally to inspect any recorded point (time, V, A, W, Temp, and fault label).
 * - Marks samples that recorded a hard fault with a red dot.
 */
@Composable
fun TelemetryLineChart(
    samples: List<HistorySample>,
    metric: ChartMetric,
    lineColor: Color,
    emptyText: String,
    lang: AppLang = AppLang.ID,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val haptic = LocalHapticFeedback.current
    val isId = lang == AppLang.ID
    if (samples.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.surfaceSoft)
                .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkSecondary
            )
        }
        return
    }

    var zoomFactor by remember { mutableIntStateOf(1) }
    var selectedIdx by remember { mutableStateOf<Int?>(null) }
    val scrollState = rememberScrollState()
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    LaunchedEffect(samples.size, samples.firstOrNull()?.timestampMs, samples.lastOrNull()?.timestampMs) {
        selectedIdx = null
        zoomFactor = 1
    }

    val values = remember(samples, metric) { samples.map { metric.extract(it) } }
    val rawMin = remember(values) { values.minOrNull() ?: 0f }
    val rawMax = remember(values) { values.maxOrNull() ?: 1f }
    val span = (rawMax - rawMin).coerceAtLeast(1f)
    val padMin = (rawMin - span * 0.1f).coerceAtLeast(0f)
    val padMax = rawMax + span * 0.1f
    val range = (padMax - padMin).coerceAtLeast(0.1f)
    val avg = remember(values) { values.average().toFloat() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceSoft)
            .border(1.dp, c.divider, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Summary + Zoom selector (1x / 2x / 4x)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Min ${"%.1f".format(Locale.US, rawMin)} · Avg ${"%.1f".format(Locale.US, avg)} · Max ${"%.1f".format(Locale.US, rawMax)} ${metric.unit}",
                style = MaterialTheme.typography.bodySmall,
                color = c.inkSecondary,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(1, 2, 4).forEach { z ->
                    val active = zoomFactor == z
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .background(if (active) c.accentTint else c.panel)
                            .border(1.dp, if (active) c.accent else c.divider, RoundedCornerShape(100.dp))
                            .clickable {
                                if (zoomFactor != z) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    zoomFactor = z
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${z}x",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) c.accent else c.inkSecondary
                        )
                    }
                }
            }
        }

        // Inspected point pill banner (Open UI 1057392718 Gentler Streak style)
        val picked = selectedIdx?.let { samples.getOrNull(it) }
        if (picked != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (picked.faultCode > 0) c.errorBg else c.panel)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${timeFmt.format(Date(picked.timestampMs))}  ·  ${"%.1f".format(Locale.US, metric.extract(picked))} ${metric.unit}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (picked.faultCode > 0) c.error else c.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .background(if (picked.faultCode > 0) c.surfaceSoft else c.accentTint)
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                    Text(
                        text = if (isId) "Tutup" else "Clear",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = c.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .clickable { selectedIdx = null }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "%.1f V · %.1f A · %.0f W · %.0f °C".format(
                        Locale.US,
                        picked.outputVoltage,
                        picked.outputCurrent,
                        picked.outputPower,
                        picked.outputTemp
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
                if (picked.faultCode > 0) {
                    Text(
                        text = CanProtocol.faultLabel(picked.faultCode, isId),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = c.error
                    )
                }
            }
        } else {
            Text(
                text = if (zoomFactor > 1) {
                    if (isId) "Geser grafik ke kanan/kiri, ketuk titik untuk detail."
                    else "Swipe left/right to pan, tap any point to inspect."
                } else {
                    if (isId) "Geser atau ketuk grafik untuk cek detail tiap titik."
                    else "Drag or tap across the chart to inspect any point."
                },
                style = MaterialTheme.typography.bodySmall,
                color = c.inkTertiary
            )
        }

        // Chart viewport: in 1x drag scrubs cursor; in 2x/4x swipe pans smoothly and tap selects point
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val chartWidth = maxWidth * zoomFactor
            val scrollModifier = if (zoomFactor > 1) {
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
            } else {
                Modifier.fillMaxWidth()
            }

            Box(modifier = scrollModifier) {
                val gestureModifier = if (zoomFactor == 1) {
                    Modifier
                        .width(chartWidth)
                        .height(184.dp)
                        .pointerInput(samples.size) {
                            detectTapGestures { pos ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val frac = (pos.x / w).coerceIn(0f, 1f)
                                val next = (frac * (samples.size - 1)).roundToInt().coerceIn(0, samples.lastIndex)
                                if (selectedIdx != next) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedIdx = next
                                }
                            }
                        }
                        .pointerInput(samples.size) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val frac = (change.position.x / w).coerceIn(0f, 1f)
                                val next = (frac * (samples.size - 1)).roundToInt().coerceIn(0, samples.lastIndex)
                                if (selectedIdx != next) {
                                    selectedIdx = next
                                }
                            }
                        }
                } else {
                    Modifier
                        .width(chartWidth)
                        .height(184.dp)
                        .pointerInput(samples.size, zoomFactor) {
                            detectTapGestures { pos ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val frac = (pos.x / w).coerceIn(0f, 1f)
                                val next = (frac * (samples.size - 1)).roundToInt().coerceIn(0, samples.lastIndex)
                                if (selectedIdx != next) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedIdx = next
                                }
                            }
                        }
                }

                Canvas(modifier = gestureModifier) {
                    val w = size.width
                    val h = size.height
                    val gridSteps = 4
                    for (i in 0..gridSteps) {
                        val y = h * (i.toFloat() / gridSteps)
                        drawLine(
                            color = c.divider,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val linePath = Path()
                    val fillPath = Path()
                    values.forEachIndexed { idx, v ->
                        val x = w * (idx.toFloat() / (values.size - 1))
                        val y = h - ((v - padMin) / range) * h
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, h)
                    fillPath.close()

                    drawPath(path = fillPath, color = lineColor.copy(alpha = 0.12f))
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Mark any fault sample directly on the curve in error red
                    samples.forEachIndexed { idx, s ->
                        if (s.faultCode > 0) {
                            val fx = w * (idx.toFloat() / (values.size - 1))
                            val fy = h - ((values[idx] - padMin) / range) * h
                            drawCircle(color = c.error, radius = 4.5.dp.toPx(), center = Offset(fx, fy))
                        }
                    }

                    // Active scrub crosshair + highlighted point dot
                    val activeIdx = selectedIdx
                    if (activeIdx != null && activeIdx in values.indices) {
                        val sx = w * (activeIdx.toFloat() / (values.size - 1))
                        val sy = h - ((values[activeIdx] - padMin) / range) * h
                        val dotColor = if (samples[activeIdx].faultCode > 0) c.error else lineColor
                        drawLine(
                            color = dotColor.copy(alpha = 0.7f),
                            start = Offset(sx, 0f),
                            end = Offset(sx, h),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                        )
                        drawCircle(color = dotColor, radius = 6.dp.toPx(), center = Offset(sx, sy))
                        drawCircle(color = c.canvas, radius = 3.dp.toPx(), center = Offset(sx, sy))
                    } else {
                        val lastY = h - ((values.last() - padMin) / range) * h
                        drawCircle(
                            color = lineColor,
                            radius = 4.dp.toPx(),
                            center = Offset(w, lastY)
                        )
                    }
                }
            }
        }

        // Start & end time labels underneath the chart
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = timeFmt.format(Date(samples.first().timestampMs)),
                style = MaterialTheme.typography.bodySmall,
                color = c.inkTertiary
            )
            Text(
                text = timeFmt.format(Date(samples.last().timestampMs)),
                style = MaterialTheme.typography.bodySmall,
                color = c.inkTertiary
            )
        }
    }
}
