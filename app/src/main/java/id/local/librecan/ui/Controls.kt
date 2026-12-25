package id.local.librecan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.local.librecan.ui.theme.LocalLibreCanColors
import kotlin.math.roundToInt

/**
 * Reusable slider with fine - / + step buttons (44dp minimum touch targets).
 * Sends zero BLE commands while sliding; parent dialog commits on OK/Apply.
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
    val safeMax = if (max > min) max else min + step
    val clamped = value.coerceIn(min, safeMax)

    fun snap(raw: Float): Float {
        val snapped = min + ((raw - min) / step).roundToInt() * step
        return snapped.coerceIn(min, safeMax)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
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
                onClick = { onValueChange(snap(clamped - step)) }
            )
            Slider(
                value = clamped,
                onValueChange = { onValueChange(snap(it)) },
                valueRange = min..safeMax,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = c.accent,
                    activeTrackColor = c.accent,
                    inactiveTrackColor = c.divider
                ),
                modifier = Modifier.weight(1f)
            )
            StepButton(
                symbol = "+",
                enabled = enabled && clamped < safeMax,
                onClick = { onValueChange(snap(clamped + step)) }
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
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) c.surfaceSoft else c.panel)
            .border(1.dp, if (enabled) c.cardBorder else c.divider, RoundedCornerShape(8.dp))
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
