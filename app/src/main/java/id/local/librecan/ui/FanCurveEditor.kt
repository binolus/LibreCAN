package id.local.librecan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.local.librecan.protocol.AppLang
import id.local.librecan.protocol.ConfigState
import id.local.librecan.ui.theme.LocalLibreCanColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class FanAxisMode { TEMP, CURRENT }

data class FanCurveDraft(
    val initialSpeed: Int,      // LFS 20-200
    val maxSpeed: Int,          // MFS 200-255
    val tempAccel: Int,         // UFS 2-20
    val currentAccel: Float,    // AFS 0.1-3.0
    val silentEnabled: Boolean, // MUE 0/1
    val silentMaxFan: Int,      // MUF 50-200
    val silentMaxCurrent: Int   // MUA 5-255
)

object FanCurveMath {
    /**
     * Approximate fan response curve (0..255) mapped from firmware curve registers.
     * Note: Exact internal PWM formula runs inside charger MCU firmware; this is an estimate.
     */
    fun estimateCurve(
        draft: FanCurveDraft,
        axis: FanAxisMode,
        maxCurrent: Float = 30f,
        points: Int = 25
    ): List<Pair<Float, Float>> {
        val lfs = draft.initialSpeed.coerceIn(20, 200).toFloat()
        val mfs = draft.maxSpeed.coerceIn(200, 255).toFloat()
        val ceiling = if (draft.silentEnabled) {
            minOf(mfs, draft.silentMaxFan.coerceIn(50, 200).toFloat())
        } else mfs
        val floor = minOf(lfs, ceiling)

        val xMin = if (axis == FanAxisMode.TEMP) 25f else 0f
        val xMax = if (axis == FanAxisMode.TEMP) 85f else maxCurrent.coerceAtLeast(10f)

        return (0 until points).map { idx ->
            val ratio = idx.toFloat() / (points - 1).coerceAtLeast(1)
            val x = xMin + ratio * (xMax - xMin)
            val raw = when (axis) {
                FanAxisMode.TEMP -> {
                    val deltaT = (x - 30f).coerceAtLeast(0f)
                    lfs + deltaT * (draft.tempAccel.coerceIn(2, 20) * 0.55f)
                }
                FanAxisMode.CURRENT -> {
                    lfs + x * (draft.currentAccel.coerceIn(0.1f, 3.0f) * 3.8f)
                }
            }
            x to raw.coerceIn(floor, ceiling)
        }
    }
}

@Composable
fun FanCurveDialog(
    config: ConfigState,
    lang: AppLang,
    onDismiss: () -> Unit,
    onApply: (FanCurveDraft) -> Unit
) {
    val c = LocalLibreCanColors.current
    val isId = lang == AppLang.ID

    var axis by remember { mutableStateOf(FanAxisMode.TEMP) }
    var lfs by remember { mutableIntStateOf(config.fanInitialSpeed.coerceIn(20, 200)) }
    var mfs by remember { mutableIntStateOf(config.fanMaxSpeed.coerceIn(200, 255)) }
    var ufs by remember { mutableIntStateOf(config.fanTempAccel.coerceIn(2, 20)) }
    var afs by remember { mutableFloatStateOf(config.fanCurrentAccel.coerceIn(0.1f, 3.0f)) }
    var silentOn by remember { mutableStateOf(config.silentEnabled) }
    var muf by remember { mutableIntStateOf(config.silentMaxFan.coerceIn(50, 200)) }
    var mua by remember { mutableIntStateOf(config.silentMaxCurrent.coerceIn(5, 255)) }

    val maxCurrentAxis = config.limits.maxCurrent.coerceAtLeast(10f)
    val draft = FanCurveDraft(lfs, mfs, ufs, afs, silentOn, muf, mua)
    val curvePoints = remember(draft, axis, maxCurrentAxis) {
        FanCurveMath.estimateCurve(draft, axis, maxCurrent = maxCurrentAxis)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(if (isId) "Editor Kurva Kipas" else "Fan Curve Editor")
                Text(
                    text = if (isId) {
                        "Estimasi kurva (PWM asli diatur firmware). Geser titik atau slider lalu klik Terapkan."
                    } else {
                        "Estimated curve (actual PWM runs in firmware). Drag points or sliders, then tap Apply."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick 1-tap presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PresetPill(
                        text = if (isId) "Hening" else "Quiet",
                        onClick = {
                            lfs = 45; mfs = 210; ufs = 5; afs = 0.8f; silentOn = true; muf = 100
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PresetPill(
                        text = if (isId) "Standar" else "Balanced",
                        onClick = {
                            lfs = 80; mfs = 235; ufs = 8; afs = 1.4f; silentOn = false
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PresetPill(
                        text = if (isId) "Dingin" else "Cool",
                        onClick = {
                            lfs = 130; mfs = 255; ufs = 14; afs = 2.4f; silentOn = false
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Axis switcher (Temp vs Current)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AxisChip(
                        label = if (isId) "Sumbu Suhu (UFS)" else "Temp Axis (UFS)",
                        selected = axis == FanAxisMode.TEMP,
                        onClick = { axis = FanAxisMode.TEMP },
                        modifier = Modifier.weight(1f)
                    )
                    AxisChip(
                        label = if (isId) "Sumbu Arus (AFS)" else "Current Axis (AFS)",
                        selected = axis == FanAxisMode.CURRENT,
                        onClick = { axis = FanAxisMode.CURRENT },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Interactive curve canvas (drag left handle = LFS, right handle = MFS)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(164.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceSoft)
                        .border(1.dp, c.divider, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    var activeHandle by remember { mutableIntStateOf(0) } // 1=start(LFS), 2=peak(MFS)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val startX = 0f
                                        val endX = w
                                        activeHandle = if (abs(offset.x - startX) < abs(offset.x - endX)) 1 else 2
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        val pct = (1f - (change.position.y / h)).coerceIn(0f, 1f)
                                        val rawSpeed = (pct * 255f).roundToInt()
                                        if (activeHandle == 1) {
                                            lfs = rawSpeed.coerceIn(20, 200)
                                        } else if (activeHandle == 2) {
                                            mfs = rawSpeed.coerceIn(200, 255)
                                        }
                                    },
                                    onDragEnd = { activeHandle = 0 },
                                    onDragCancel = { activeHandle = 0 }
                                )
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        for (i in 0..4) {
                            val y = h * (i / 4f)
                            drawLine(c.divider, Offset(0f, y), Offset(w, y), 1.dp.toPx())
                        }

                        // Silent ceiling dashed line
                        if (silentOn) {
                            val ceilY = h * (1f - (muf / 255f))
                            drawLine(
                                color = c.warn,
                                start = Offset(0f, ceilY),
                                end = Offset(w, ceilY),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                            )
                        }

                        val path = Path()
                        val fill = Path()
                        curvePoints.forEachIndexed { idx, (_, speed) ->
                            val x = w * (idx.toFloat() / (curvePoints.size - 1))
                            val y = h * (1f - (speed / 255f))
                            if (idx == 0) {
                                path.moveTo(x, y)
                                fill.moveTo(x, h)
                                fill.lineTo(x, y)
                            } else {
                                path.lineTo(x, y)
                                fill.lineTo(x, y)
                            }
                        }
                        fill.lineTo(w, h)
                        fill.close()
                        drawPath(fill, c.accent.copy(alpha = 0.14f))
                        drawPath(
                            path,
                            color = c.accent,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )

                        // Draggable handles: Start (LFS) and Peak (MFS)
                        val startY = h * (1f - (lfs / 255f))
                        val endY = h * (1f - (mfs / 255f))
                        drawCircle(c.accent, 6.dp.toPx(), Offset(0f, startY))
                        drawCircle(c.canvas, 3.dp.toPx(), Offset(0f, startY))
                        drawCircle(c.accent, 6.dp.toPx(), Offset(w, endY))
                        drawCircle(c.canvas, 3.dp.toPx(), Offset(w, endY))
                    }
                }

                // Axis range caption
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (axis == FanAxisMode.TEMP) "25 °C" else "0 A",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkTertiary
                    )
                    Text(
                        text = if (isId) "Estimasi 0-255" else "Estimate 0-255",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary
                    )
                    Text(
                        text = if (axis == FanAxisMode.TEMP) "85 °C" else "${maxCurrentAxis.roundToInt()} A",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkTertiary
                    )
                }

                // Fine sliders
                StepSlider(
                    label = if (isId) "Kipas Awal (LFS)" else "Initial Fan (LFS)",
                    valueText = "$lfs",
                    rangeText = "20-200",
                    value = lfs.toFloat(),
                    min = 20f,
                    max = 200f,
                    step = 5f,
                    onValueChange = { lfs = it.roundToInt() }
                )
                StepSlider(
                    label = if (isId) "Kipas Maksimum (MFS)" else "Max Fan (MFS)",
                    valueText = "$mfs",
                    rangeText = "200-255",
                    value = mfs.toFloat(),
                    min = 200f,
                    max = 255f,
                    step = 5f,
                    onValueChange = { mfs = it.roundToInt() }
                )
                if (axis == FanAxisMode.TEMP) {
                    StepSlider(
                        label = if (isId) "Akselerasi Suhu (UFS)" else "Temp Accel (UFS)",
                        valueText = "$ufs",
                        rangeText = "2-20",
                        value = ufs.toFloat(),
                        min = 2f,
                        max = 20f,
                        step = 1f,
                        onValueChange = { ufs = it.roundToInt() }
                    )
                } else {
                    StepSlider(
                        label = if (isId) "Akselerasi Arus (AFS)" else "Current Accel (AFS)",
                        valueText = "%.1f".format(Locale.US, afs),
                        rangeText = "0.1-3.0",
                        value = afs,
                        min = 0.1f,
                        max = 3.0f,
                        step = 0.1f,
                        onValueChange = { afs = (it * 10f).roundToInt() / 10f }
                    )
                }

                HorizontalDivider(color = c.divider)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isId) "Mode Hening (Plafon MUF)" else "Silent Mode (MUF Ceiling)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.ink
                    )
                    Switch(checked = silentOn, onCheckedChange = { silentOn = it })
                }

                if (silentOn) {
                    StepSlider(
                        label = if (isId) "Maks Kipas Hening (MUF)" else "Silent Max Fan (MUF)",
                        valueText = "$muf",
                        rangeText = "50-200",
                        value = muf.toFloat(),
                        min = 50f,
                        max = 200f,
                        step = 5f,
                        onValueChange = { muf = it.roundToInt() }
                    )
                    StepSlider(
                        label = if (isId) "Maks Arus Hening (MUA)" else "Silent Max Current (MUA)",
                        valueText = "$mua A",
                        rangeText = "5-255 A",
                        value = mua.toFloat(),
                        min = 5f,
                        max = 255f,
                        step = 1f,
                        onValueChange = { mua = it.roundToInt() }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(draft) }) {
                Text(if (isId) "Terapkan" else "Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isId) "Batal" else "Cancel")
            }
        }
    )
}

@Composable
private fun PresetPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(c.panel)
            .border(1.dp, c.divider, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = c.ink)
    }
}

@Composable
private fun AxisChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) c.accentTint else c.surfaceSoft)
            .border(1.dp, if (selected) c.accent else c.divider, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) c.accent else c.inkSecondary
        )
    }
}
