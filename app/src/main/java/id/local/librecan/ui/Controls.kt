package id.local.librecan.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.local.librecan.ui.theme.LocalLibreCanColors
import kotlin.math.roundToInt

/**
 * Tactile ruler-tick slider with fine - / + step buttons (44dp minimum touch targets).
 * Inspired by Open UI 1902100962 (Edits Timer Slider Sheet).
 * Sends zero BLE commands while sliding; parent sheet commits on OK/Apply.
 */
@Composable
fun StepSlider(
    label: String,
    valueText: String,
    rangeText: String,
    value: Float,
    min: Float,
    max: Float,
    step: Float,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val haptic = LocalHapticFeedback.current
    val safeMax = if (max > min) max else min + step
    val clamped = value.coerceIn(min, safeMax)

    fun snap(raw: Float): Float {
        val snapped = min + ((raw - min) / step).roundToInt() * step
        return snapped.coerceIn(min, safeMax)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) c.ink else c.inkTertiary
                )
                Text(
                    text = rangeText,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkTertiary
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) c.accent else c.inkTertiary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StepButton(
                symbol = "-",
                enabled = enabled && clamped > min,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onValueChange(snap(clamped - step))
                }
            )
            Column(modifier = Modifier.weight(1f)) {
                Slider(
                    value = clamped,
                    onValueChange = { onValueChange(snap(it)) },
                    valueRange = min..safeMax,
                    enabled = enabled,
                    colors = SliderDefaults.colors(
                        thumbColor = c.accent,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = c.panel
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                // Tactile ruler tick scale under slider
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .padding(horizontal = 10.dp)
                ) {
                    val ticks = 16
                    for (i in 0..ticks) {
                        val x = size.width * (i.toFloat() / ticks)
                        val isMajor = i % 4 == 0
                        val tickH = if (isMajor) size.height else size.height * 0.5f
                        drawLine(
                            color = if (isMajor) c.cardBorder else c.divider,
                            start = Offset(x, 0f),
                            end = Offset(x, tickH),
                            strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
            StepButton(
                symbol = "+",
                enabled = enabled && clamped < safeMax,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onValueChange(snap(clamped + step))
                }
            )
        }
    }
}

@Composable
private fun StepButton(
    symbol: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val c = LocalLibreCanColors.current
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) c.panel else c.panel.copy(alpha = 0.5f))
            .border(1.dp, if (enabled) c.cardBorder else c.divider, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) c.ink else c.inkTertiary
        )
    }
}

/**
 * Spring-animated sliding pill segmented switcher.
 * Adapted from Open UI 1147233961 (GO Club Graph Switch).
 */
@Composable
fun SlidingSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return
    val c = LocalLibreCanColors.current
    val haptic = LocalHapticFeedback.current
    val safeIdx = selectedIndex.coerceIn(0, options.lastIndex)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(100.dp))
            .background(c.panel)
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / options.size
        val pillOffset by animateDpAsState(
            targetValue = segmentWidth * safeIdx,
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMedium
            ),
            label = "segmentPillOffset"
        )

        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(100.dp))
                .background(c.surfaceSoft)
                .border(1.dp, c.divider, RoundedCornerShape(100.dp))
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { idx, label ->
                val active = idx == safeIdx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(100.dp))
                        .clickable {
                            if (!active) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) c.ink else c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Soft pulsing BLE radar indicator for active scanning.
 * Adapted from Open UI 1416473494 (DJI Mimo Device Connection Sheet).
 */
@Composable
fun BleRadarCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val infinite = rememberInfiniteTransition(label = "bleRadar")
    val ring1 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = CubicBezierEasing(0.15f, 0.7f, 0.35f, 1f)),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring1"
    )
    val ring2 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, delayMillis = 900, easing = CubicBezierEasing(0.15f, 0.7f, 0.35f, 1f)),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceSoft)
            .border(1.dp, c.divider, RoundedCornerShape(16.dp))
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.size(84.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f
                listOf(ring1, ring2).forEach { p ->
                    val r = maxR * (0.34f + 0.64f * p)
                    val alpha = (1f - p).coerceIn(0f, 1f) * 0.55f
                    drawCircle(
                        color = c.accent.copy(alpha = alpha),
                        radius = r,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(c.accentTint),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    val w = size.width
                    val h = size.height
                    drawCircle(c.accent, radius = 2.2.dp.toPx(), center = Offset(w / 2f, h * 0.74f))
                    val arc1 = androidx.compose.ui.graphics.Path().apply {
                        moveTo(w * 0.28f, h * 0.52f)
                        quadraticTo(w / 2f, h * 0.28f, w * 0.72f, h * 0.52f)
                    }
                    val arc2 = androidx.compose.ui.graphics.Path().apply {
                        moveTo(w * 0.14f, h * 0.34f)
                        quadraticTo(w / 2f, h * 0.04f, w * 0.86f, h * 0.34f)
                    }
                    drawPath(arc1, c.accent, style = stroke)
                    drawPath(arc2, c.accent, style = stroke)
                }
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = c.ink,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = c.inkSecondary,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Calm floating empty state card with restrained vertical motion.
 * Adapted from Open UI 1119899933 (Family Empty State).
 */
@Composable
fun CalmEmptyStateCard(
    title: String,
    subtitle: String,
    iconType: Int = 0, // 0 = bolt/device, 1 = gauge/monitor, 2 = chart/history
    actionContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val infinite = rememberInfiniteTransition(label = "emptyBob")
    val bobY by infinite.animateFloat(
        initialValue = 0f,
        targetValue = -4f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bobY"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceSoft)
            .border(1.dp, c.divider, RoundedCornerShape(16.dp))
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .offset(y = bobY.dp)
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.panel),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(24.dp)) {
                val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                val w = size.width
                val h = size.height
                when (iconType) {
                    1 -> {
                        drawCircle(c.inkSecondary, radius = w * 0.40f, center = Offset(w / 2f, h / 2f), style = stroke)
                        drawLine(c.inkSecondary, Offset(w / 2f, h / 2f), Offset(w * 0.72f, h * 0.28f), 2.dp.toPx(), StrokeCap.Round)
                    }
                    2 -> {
                        val p = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.14f, h * 0.72f)
                            lineTo(w * 0.40f, h * 0.48f)
                            lineTo(w * 0.62f, h * 0.60f)
                            lineTo(w * 0.86f, h * 0.26f)
                        }
                        drawPath(p, c.inkSecondary, style = stroke)
                        drawLine(c.inkSecondary, Offset(w * 0.14f, h * 0.84f), Offset(w * 0.86f, h * 0.84f), 1.6.dp.toPx(), StrokeCap.Round)
                    }
                    else -> {
                        val bolt = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.56f, h * 0.12f)
                            lineTo(w * 0.24f, h * 0.54f)
                            lineTo(w * 0.50f, h * 0.54f)
                            lineTo(w * 0.44f, h * 0.88f)
                            lineTo(w * 0.76f, h * 0.46f)
                            lineTo(w * 0.50f, h * 0.46f)
                            close()
                        }
                        drawPath(bolt, c.inkSecondary, style = stroke)
                    }
                }
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = c.ink,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = c.inkSecondary,
            textAlign = TextAlign.Center
        )
        if (actionContent != null) {
            Box(modifier = Modifier.padding(top = 6.dp)) {
                actionContent()
            }
        }
    }
}
