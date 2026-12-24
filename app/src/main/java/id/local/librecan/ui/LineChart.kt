package id.local.librecan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import id.local.librecan.data.ChartMetric
import id.local.librecan.data.HistorySample
import id.local.librecan.ui.theme.LocalLibreCanColors

@Composable
fun TelemetryLineChart(
    samples: List<HistorySample>,
    metric: ChartMetric,
    lineColor: Color,
    emptyText: String,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    if (samples.size < 2) {
        Text(
            text = emptyText,
            style = MaterialTheme.typography.bodyMedium,
            color = c.inkSecondary,
            modifier = modifier.padding(vertical = 28.dp)
        )
        return
    }

    val values = samples.map { metric.extract(it) }
    val rawMin = values.minOrNull() ?: 0f
    val rawMax = values.maxOrNull() ?: 1f
    val span = (rawMax - rawMin).coerceAtLeast(1f)
    val padMin = (rawMin - span * 0.1f).coerceAtLeast(0f)
    val padMax = rawMax + span * 0.1f
    val range = (padMax - padMin).coerceAtLeast(0.1f)
    val avg = values.average().toFloat()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Min ${"%.1f".format(rawMin)} ${metric.unit}",
                style = MaterialTheme.typography.bodySmall,
                color = c.inkSecondary
            )
            Text(
                text = "Avg ${"%.1f".format(avg)} ${metric.unit}",
                style = MaterialTheme.typography.bodySmall,
                color = c.ink
            )
            Text(
                text = "Max ${"%.1f".format(rawMax)} ${metric.unit}",
                style = MaterialTheme.typography.bodySmall,
                color = c.inkSecondary
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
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
            val lastY = h - ((values.last() - padMin) / range) * h
            drawCircle(
                color = lineColor,
                radius = 4.dp.toPx(),
                center = Offset(w, lastY)
            )
        }
    }
}
