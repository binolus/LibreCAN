package id.local.librecan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
 * Interactive full-width telemetry line chart:
 * - Tap or scrub horizontally to inspect any recorded point (time, V, A, W, Temp, and status/fault label).
 * - Marks hard faults in red and non-fatal status/warning events (e.g. E5 AC lost, E11 auto-shutdown) in amber.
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

    var selectedIdx by remember { mutableStateOf<Int?>(null) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    LaunchedEffect(samples.size, samples.firstOrNull()?.timestampMs, samples.lastOrNull()?.timestampMs) {
        selectedIdx = null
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
        // Summary strip
        Text(
            text = "Min ${"%.1f".format(Locale.US, rawMin)} · Avg ${"%.1f".format(Locale.US, avg)} · Max ${"%.1f".format(Locale.US, rawMax)} ${metric.unit}",
            style = MaterialTheme.typography.bodySmall,
            color = c.inkSecondary
        )

        // Inspected point pill banner (Open UI 1057392718 Gentler Streak style)
        val picked = selectedIdx?.let { samples.getOrNull(it) }
        if (picked != null) {
            val isHard = CanProtocol.isHardFaultCode(picked.faultCode)
            val isWarn = picked.faultCode > 0 && !isHard
            val cardBg = when {
                isHard -> c.errorBg
                isWarn -> c.warnTint
                else -> c.panel
            }
            val badgeFg = when {
                isHard -> c.error
                isWarn -> c.warn
                else -> c.accent
            }
            val badgeBg = when {
                isHard || isWarn -> c.surfaceSoft
                else -> c.accentTint
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(cardBg)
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
                        color = badgeFg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .background(badgeBg)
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
                        color = if (isHard) c.error else c.warn
                    )
                }
            }
        } else {
            Text(
                text = if (isId) {
                    "Geser atau ketuk grafik untuk cek detail tiap titik."
                } else {
                    "Drag or tap across the chart to inspect any point."
                },
                style = MaterialTheme.typography.bodySmall,
                color = c.inkTertiary
            )
        }

        // Full-width interactive chart canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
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
        ) {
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

            // Mark recorded events on the curve: red for hard faults, amber for status/warning (E5/E11)
            samples.forEachIndexed { idx, s ->
                if (s.faultCode > 0) {
                    val fx = w * (idx.toFloat() / (values.size - 1))
                    val fy = h - ((values[idx] - padMin) / range) * h
                    val eventColor = if (CanProtocol.isHardFaultCode(s.faultCode)) c.error else c.warn
                    drawCircle(color = eventColor, radius = 4.5.dp.toPx(), center = Offset(fx, fy))
                }
            }

            // Active scrub crosshair + highlighted point dot
            val activeIdx = selectedIdx
            if (activeIdx != null && activeIdx in values.indices) {
                val sx = w * (activeIdx.toFloat() / (values.size - 1))
                val sy = h - ((values[activeIdx] - padMin) / range) * h
                val code = samples[activeIdx].faultCode
                val dotColor = when {
                    CanProtocol.isHardFaultCode(code) -> c.error
                    code > 0 -> c.warn
                    else -> lineColor
                }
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
