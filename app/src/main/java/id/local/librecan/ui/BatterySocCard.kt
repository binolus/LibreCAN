package id.local.librecan.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.local.librecan.protocol.AppLang
import id.local.librecan.ui.theme.LocalLibreCanColors
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Large DJI-styled horizontal battery SOC visual card with smooth charging shimmer
 * when actively charging (stops calmly in standby).
 */
@Composable
fun BatterySocCard(
    socPercent: Float,
    isCharging: Boolean,
    outputPowerW: Float,
    etaText: String?,
    lang: AppLang,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val isId = lang == AppLang.ID
    val clampedSoc = socPercent.coerceIn(0f, 100f)
    val animatedFill by animateFloatAsState(
        targetValue = clampedSoc / 100f,
        animationSpec = tween(durationMillis = 450),
        label = "batteryFill"
    )

    val fillColor = when {
        clampedSoc >= 60f -> c.ok
        clampedSoc >= 25f -> c.accent
        clampedSoc >= 15f -> c.warn
        else -> c.error
    }

    val shimmerProgress = if (isCharging) {
        val infinite = rememberInfiniteTransition(label = "chargeWave")
        val p by infinite.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1700, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmerX"
        )
        p
    } else {
        -1f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceSoft)
            .border(1.dp, c.divider, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Text(
                    text = if (isId) "Est. SOC Baterai" else "Est. Battery SOC",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${clampedSoc.roundToInt()}",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-1.0).sp,
                        color = c.ink
                    )
                    Text(
                        text = "%",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isCharging) {
                        if (isId) "Mengisi · %.0f W".format(Locale.US, outputPowerW)
                        else "Charging · %.0f W".format(Locale.US, outputPowerW)
                    } else {
                        if (isId) "Siaga" else "Standby"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isCharging) fillColor else c.inkSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(if (isCharging) c.okTint else c.panel)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
                if (!etaText.isNullOrBlank()) {
                    Text(
                        text = etaText,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkTertiary
                    )
                }
            }
        }

        // Large horizontal battery housing with terminal cap + subtle animated charge sweep
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            val capWidth = 9.dp.toPx()
            val capGap = 4.dp.toPx()
            val bodyWidth = (size.width - capWidth - capGap).coerceAtLeast(1f)
            val bodyHeight = size.height
            val outerRadius = 12.dp.toPx()
            val strokeW = 2.dp.toPx()
            val inset = 5.dp.toPx()

            // Outer battery casing
            drawRoundRect(
                color = c.panel,
                topLeft = Offset(0f, 0f),
                size = Size(bodyWidth, bodyHeight),
                cornerRadius = CornerRadius(outerRadius, outerRadius)
            )
            drawRoundRect(
                color = if (isCharging) fillColor.copy(alpha = 0.65f) else c.cardBorder,
                topLeft = Offset(strokeW / 2f, strokeW / 2f),
                size = Size(bodyWidth - strokeW, bodyHeight - strokeW),
                cornerRadius = CornerRadius(outerRadius, outerRadius),
                style = Stroke(width = strokeW)
            )

            // Positive terminal cap on right
            val capHeight = bodyHeight * 0.44f
            val capTop = (bodyHeight - capHeight) / 2f
            drawRoundRect(
                color = if (isCharging) fillColor.copy(alpha = 0.65f) else c.cardBorder,
                topLeft = Offset(bodyWidth + capGap, capTop),
                size = Size(capWidth, capHeight),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )

            // Inner fill bar
            val innerWidth = (bodyWidth - inset * 2f).coerceAtLeast(1f)
            val innerHeight = (bodyHeight - inset * 2f).coerceAtLeast(1f)
            val fillWidth = (innerWidth * animatedFill).coerceAtLeast(0f)
            val innerRadius = 8.dp.toPx()

            if (fillWidth > 1f) {
                val clipShape = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(inset, inset, inset + fillWidth, inset + innerHeight),
                            cornerRadius = CornerRadius(innerRadius, innerRadius)
                        )
                    )
                }
                clipPath(clipShape) {
                    drawRect(
                        color = fillColor,
                        topLeft = Offset(inset, inset),
                        size = Size(fillWidth, innerHeight)
                    )

                    // Subtle moving highlight wave only when actively charging
                    if (isCharging && shimmerProgress > -0.4f) {
                        val bandWidth = (innerWidth * 0.34f).coerceAtLeast(36.dp.toPx())
                        val waveCenter = inset + shimmerProgress * innerWidth
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.32f),
                                    Color.Transparent
                                ),
                                startX = waveCenter - bandWidth / 2f,
                                endX = waveCenter + bandWidth / 2f
                            ),
                            topLeft = Offset(inset, inset),
                            size = Size(fillWidth, innerHeight)
                        )
                    }
                }
            }

            // Subtle 25 / 50 / 75% architectural tick guides
            for (step in 1..3) {
                val tickX = inset + innerWidth * (step / 4f)
                drawLine(
                    color = c.canvas.copy(alpha = 0.40f),
                    start = Offset(tickX, inset + 4.dp.toPx()),
                    end = Offset(tickX, inset + innerHeight - 4.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )
            }
        }
    }
}
