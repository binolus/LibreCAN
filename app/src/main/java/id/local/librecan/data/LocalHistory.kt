package id.local.librecan.data

import id.local.librecan.protocol.CanProtocol
import id.local.librecan.protocol.ChargerTelemetry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HistorySample(
    val timestampMs: Long,
    val outputVoltage: Float,
    val outputCurrent: Float,
    val outputPower: Float,
    val outputTemp: Float,
    val inputVoltage: Float,
    val inputCurrent: Float,
    val socPercent: Float,
    val sessionAh: Float,
    val sessionWh: Float,
    val faultCode: Int = 0,
    val deviceId: String = ""
)

data class DailySummary(
    val dayKey: String,        // yyyy-MM-dd (local time)
    val sampleCount: Int,
    val peakPowerW: Float,
    val peakTempC: Float,
    val energyWh: Float,
    val acEnergyWh: Float = EnergyMath.estimateAcWh(energyWh, 0f),
    val chargeAh: Float,
    val durationMin: Int,
    val faultCount: Int
)

data class ChargeSessionSummary(
    val sessionKey: String,    // "${startMs}_${endMs}"
    val dayKey: String,        // yyyy-MM-dd (local time of startMs)
    val startMs: Long,
    val endMs: Long,
    val sampleCount: Int,
    val peakPowerW: Float,
    val peakTempC: Float,
    val energyWh: Float,
    val acEnergyWh: Float = EnergyMath.estimateAcWh(energyWh, 0f),
    val chargeAh: Float,
    val durationMin: Int,
    val faultCount: Int,
    val deviceId: String = ""
)

data class HourlySummary(
    val hour: Int,             // 0..23
    val sampleCount: Int,
    val avgVoltage: Float,
    val avgCurrent: Float,
    val avgPower: Float,
    val avgTemp: Float,
    val avgSoc: Float,
    val faultCount: Int
) {
    fun metricValue(metric: ChartMetric): Float = when (metric) {
        ChartMetric.OV -> avgVoltage
        ChartMetric.OA -> avgCurrent
        ChartMetric.OW -> avgPower
        ChartMetric.OT -> avgTemp
        ChartMetric.SOC -> avgSoc
    }
}

enum class ChartMetric(val label: String, val unit: String) {
    OV("V Out", "V"),
    OA("I Out", "A"),
    OW("P Out", "W"),
    OT("Temp", "°C"),
    SOC("SOC", "%");

    fun extract(s: HistorySample): Float = when (this) {
        OV -> s.outputVoltage
        OA -> s.outputCurrent
        OW -> s.outputPower
        OT -> s.outputTemp
        SOC -> s.socPercent
    }
}

object LocalHistoryCsv {
    fun toCsv(samples: List<HistorySample>): String {
        val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("timestamp,ov_v,oa_a,ow_w,ot_c,iv_v,ia_a,soc_pct,session_ah,session_wh,fault_code")
        for (s in samples) {
            sb.append(timeFormat.format(Date(s.timestampMs))).append(',')
                .append("%.2f".format(Locale.US, s.outputVoltage)).append(',')
                .append("%.2f".format(Locale.US, s.outputCurrent)).append(',')
                .append("%.1f".format(Locale.US, s.outputPower)).append(',')
                .append("%.1f".format(Locale.US, s.outputTemp)).append(',')
                .append("%.1f".format(Locale.US, s.inputVoltage)).append(',')
                .append("%.2f".format(Locale.US, s.inputCurrent)).append(',')
                .append("%.0f".format(Locale.US, s.socPercent)).append(',')
                .append("%.3f".format(Locale.US, s.sessionAh)).append(',')
                .append("%.2f".format(Locale.US, s.sessionWh)).append(',')
                .append(s.faultCode)
                .appendLine()
        }
        return sb.toString()
    }

    fun fromTelemetry(
        t: ChargerTelemetry,
        deviceId: String = "",
        faultCode: Int = 0
    ): HistorySample = HistorySample(
        timestampMs = t.timestampMs,
        outputVoltage = t.outputVoltage,
        outputCurrent = t.outputCurrent,
        outputPower = t.outputPower,
        outputTemp = t.outputTemp,
        inputVoltage = t.inputVoltage,
        inputCurrent = t.inputCurrent,
        socPercent = t.socPercent,
        sessionAh = t.sessionAh,
        sessionWh = t.sessionWh,
        faultCode = faultCode,
        deviceId = deviceId
    )
}

object EnergyMath {
    const val DEFAULT_EFFICIENCY_PERCENT = 95.0f

    fun dcKwh(dcWh: Float): Float = (dcWh.coerceAtLeast(0f)) / 1000f

    fun estimateAcWh(dcWh: Float, efficiencyPercent: Float): Float {
        if (dcWh <= 0f) return 0f
        val eff = if (efficiencyPercent in 60f..99.5f) efficiencyPercent else DEFAULT_EFFICIENCY_PERCENT
        return dcWh / (eff / 100f)
    }

    fun acKwh(dcWh: Float, efficiencyPercent: Float): Float =
        estimateAcWh(dcWh, efficiencyPercent) / 1000f

    fun estimateSessionEfficiencyPercent(samples: List<HistorySample>): Float {
        var sumOutW = 0.0
        var sumInW = 0.0
        for (s in samples) {
            if (s.outputPower > 20f && s.inputVoltage > 50f && s.inputCurrent > 0.1f) {
                val inW = (s.inputVoltage * s.inputCurrent).toDouble()
                val ratio = s.outputPower.toDouble() / inW
                if (ratio in 0.60..0.995) {
                    sumOutW += s.outputPower.toDouble()
                    sumInW += inW
                }
            }
        }
        return if (sumInW > 0.0) ((sumOutW / sumInW) * 100.0).toFloat() else DEFAULT_EFFICIENCY_PERCENT
    }
}

object ElectricityCost {
    fun estimateIdr(energyWh: Float, tariffPerKwh: Int): Long {
        if (energyWh <= 0f || tariffPerKwh <= 0) return 0L
        return kotlin.math.round((energyWh / 1000.0) * tariffPerKwh).toLong()
    }

    fun formatIdr(rupiah: Long): String {
        val sign = if (rupiah < 0) "-" else ""
        val digits = kotlin.math.abs(rupiah).toString()
        val sb = StringBuilder()
        for (i in digits.indices) {
            if (i > 0 && (digits.length - i) % 3 == 0) sb.append('.')
            sb.append(digits[i])
        }
        return "${sign}Rp $sb"
    }
}

enum class EtaMode { AUTO_EST_SOC, MOTOR_SOC_PRECISION }

data class MotorSocCalibration(
    val startSocPercent: Int,
    val startSessionAh: Float,
    val deviceAddress: String,
    val savedAtMs: Long
)

object MotorSocCalibrationPolicy {
    const val MAX_AGE_MS = 12 * 60 * 60_000L
    const val AH_RESET_TOLERANCE = 0.1f

    fun shouldInvalidate(
        cal: MotorSocCalibration,
        connectedAddress: String,
        hasFullTelemetry: Boolean,
        currentSessionAh: Float,
        nowMs: Long
    ): Boolean {
        if (nowMs - cal.savedAtMs > MAX_AGE_MS) return true
        if (connectedAddress.isNotBlank() &&
            cal.deviceAddress.isNotBlank() &&
            !connectedAddress.equals(cal.deviceAddress, ignoreCase = true)
        ) {
            return true
        }
        if (hasFullTelemetry && currentSessionAh + AH_RESET_TOLERANCE < cal.startSessionAh) {
            return true
        }
        return false
    }
}

data class ChargeEtaResult(
    val minutesRemaining: Int,
    val remainingAh: Float,
    val effectiveSocPercent: Float,
    val mode: EtaMode
)

/**
 * Dual-mode charging time estimator (CC + CV taper):
 * - AUTO_EST_SOC: uses charger's voltage-estimated SOC + configured battery capacity (Ah).
 * - MOTOR_SOC_PRECISION: uses user's starting motor/BMS SOC (%) minus real delivered session Ah.
 */
object ChargeEtaCalculator {
    private const val CV_KNEE_PERCENT = 85f
    private const val CV_TAPER_FROM_CC = 1.75f
    private const val CV_TAPER_IN_CV = 1.30f

    fun estimate(
        capacityAh: Float,
        currentA: Float,
        outputOn: Boolean,
        chargerEstSoc: Float,
        targetSoc: Int = 100,
        motorStartSoc: Int? = null,
        motorStartSessionAh: Float = 0f,
        currentSessionAh: Float = 0f
    ): ChargeEtaResult? {
        if (!outputOn || capacityAh <= 0f || currentA < 0.8f) return null
        val safeTarget = targetSoc.coerceIn(50, 100).toFloat()

        val mode: EtaMode
        val effectiveSoc: Float
        val remainingAh: Float

        if (motorStartSoc != null) {
            mode = EtaMode.MOTOR_SOC_PRECISION
            val startSoc = motorStartSoc.coerceIn(0, 99).toFloat()
            val delivered = (currentSessionAh - motorStartSessionAh).coerceAtLeast(0f)
            val neededFromStart = capacityAh * ((safeTarget - startSoc).coerceAtLeast(0f) / 100f)
            remainingAh = (neededFromStart - delivered).coerceAtLeast(0f)
            effectiveSoc = (startSoc + (delivered / capacityAh) * 100f).coerceIn(0f, 100f)
        } else {
            mode = EtaMode.AUTO_EST_SOC
            effectiveSoc = chargerEstSoc.coerceIn(0f, 100f)
            remainingAh = capacityAh * ((safeTarget - effectiveSoc).coerceAtLeast(0f) / 100f)
        }

        if (remainingAh <= 0.05f || effectiveSoc >= safeTarget) {
            return ChargeEtaResult(0, 0f, effectiveSoc, mode)
        }

        val totalHours = if (effectiveSoc >= CV_KNEE_PERCENT) {
            // Already inside CV taper region; current is already tapering down
            (remainingAh / currentA) * CV_TAPER_IN_CV
        } else {
            val ccEndSoc = minOf(safeTarget, CV_KNEE_PERCENT)
            val ccSpan = (ccEndSoc - effectiveSoc).coerceAtLeast(0f)
            val cvSpan = (safeTarget - ccEndSoc).coerceAtLeast(0f)
            val totalSpan = (ccSpan + cvSpan).coerceAtLeast(0.01f)
            val ccAh = remainingAh * (ccSpan / totalSpan)
            val cvAh = remainingAh * (cvSpan / totalSpan)
            (ccAh / currentA) + ((cvAh / currentA) * CV_TAPER_FROM_CC)
        }

        val minutes = kotlin.math.round(totalHours * 60f).toInt().coerceIn(1, 24 * 60)
        return ChargeEtaResult(
            minutesRemaining = minutes,
            remainingAh = remainingAh,
            effectiveSocPercent = effectiveSoc,
            mode = mode
        )
    }

    fun formatDuration(minutes: Int, isIndonesian: Boolean): String {
        if (minutes <= 0) return if (isIndonesian) "Hampir penuh" else "Almost full"
        val h = minutes / 60
        val m = minutes % 60
        return if (isIndonesian) {
            when {
                h > 0 && m > 0 -> "~${h}j ${m}m"
                h > 0 -> "~${h} jam"
                else -> "~${m} mnt"
            }
        } else {
            when {
                h > 0 && m > 0 -> "~${h}h ${m}m"
                h > 0 -> "~${h}h"
                else -> "~${m} min"
            }
        }
    }
}

/**
 * Segments chronological telemetry samples into real physical charging sessions,
 * preventing Wh/Ah double-counting across BLE reconnects or continuous non-reset counters.
 */
object HistoryAggregator {
    const val SESSION_GAP_MS = 20 * 60_000L
    private const val WH_RESET_TOLERANCE = 15f
    private const val AH_RESET_TOLERANCE = 0.2f

    fun buildChargeSessions(samplesAsc: List<HistorySample>): List<ChargeSessionSummary> {
        if (samplesAsc.isEmpty()) return emptyList()
        val sorted = if (isSortedByTime(samplesAsc)) samplesAsc else samplesAsc.sortedBy { it.timestampMs }
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        // Split into physical session groups
        val groups = mutableListOf<MutableList<HistorySample>>()
        var current = mutableListOf(sorted.first())
        groups.add(current)

        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val cur = sorted[i]
            val deviceChanged = prev.deviceId.isNotEmpty() && cur.deviceId.isNotEmpty() && prev.deviceId != cur.deviceId
            val longGap = (cur.timestampMs - prev.timestampMs) > SESSION_GAP_MS
            val whReset = prev.sessionWh > 20f && (cur.sessionWh + WH_RESET_TOLERANCE) < prev.sessionWh
            val ahReset = prev.sessionAh > 0.3f && (cur.sessionAh + AH_RESET_TOLERANCE) < prev.sessionAh

            if (deviceChanged || longGap || whReset || ahReset) {
                current = mutableListOf(cur)
                groups.add(current)
            } else {
                current.add(cur)
            }
        }

        // Compute delivered Wh/Ah per physical session (subtracting prior end baseline if counter kept climbing across a gap)
        val lastEndWhByDevice = hashMapOf<String, Float>()
        val lastEndAhByDevice = hashMapOf<String, Float>()
        val sessions = mutableListOf<ChargeSessionSummary>()

        for (group in groups) {
            val first = group.first()
            val last = group.last()
            val devKey = first.deviceId
            val maxWh = group.maxOf { it.sessionWh }.coerceAtLeast(0f)
            val maxAh = group.maxOf { it.sessionAh }.coerceAtLeast(0f)

            val prevEndWh = lastEndWhByDevice[devKey] ?: 0f
            val prevEndAh = lastEndAhByDevice[devKey] ?: 0f

            // If counter did NOT reset since the previous session of this device, count only the incremental delta
            val continuedWh = prevEndWh > 20f && (first.sessionWh + WH_RESET_TOLERANCE) >= prevEndWh
            val continuedAh = prevEndAh > 0.3f && (first.sessionAh + AH_RESET_TOLERANCE) >= prevEndAh

            val deliveredWh = if (continuedWh) (maxWh - prevEndWh).coerceAtLeast(0f) else maxWh
            val deliveredAh = if (continuedAh) (maxAh - prevEndAh).coerceAtLeast(0f) else maxAh
            val sessionEffPct = EnergyMath.estimateSessionEfficiencyPercent(group)
            val deliveredAcWh = EnergyMath.estimateAcWh(deliveredWh, sessionEffPct)

            lastEndWhByDevice[devKey] = maxWh
            lastEndAhByDevice[devKey] = maxAh

            val durMin = if (last.timestampMs > first.timestampMs) {
                ((last.timestampMs - first.timestampMs) / 60_000L).toInt().coerceAtLeast(1)
            } else 0

            sessions.add(
                ChargeSessionSummary(
                    sessionKey = "${first.timestampMs}_${last.timestampMs}",
                    dayKey = dayFmt.format(Date(first.timestampMs)),
                    startMs = first.timestampMs,
                    endMs = last.timestampMs,
                    sampleCount = group.size,
                    peakPowerW = group.maxOf { it.outputPower },
                    peakTempC = group.maxOf { it.outputTemp },
                    energyWh = deliveredWh,
                    acEnergyWh = deliveredAcWh,
                    chargeAh = deliveredAh,
                    durationMin = durMin,
                    faultCount = group.count { CanProtocol.isHardFaultCode(it.faultCode) },
                    deviceId = devKey
                )
            )
        }

        return sessions.sortedByDescending { it.startMs }
    }

    fun buildDailySummaries(samplesAsc: List<HistorySample>): List<DailySummary> {
        val sessions = buildChargeSessions(samplesAsc)
        if (sessions.isEmpty()) return emptyList()
        return sessions
            .groupBy { it.dayKey }
            .entries
            .sortedByDescending { it.key }
            .map { (dayKey, daySessions) ->
                DailySummary(
                    dayKey = dayKey,
                    sampleCount = daySessions.sumOf { it.sampleCount },
                    peakPowerW = daySessions.maxOf { it.peakPowerW },
                    peakTempC = daySessions.maxOf { it.peakTempC },
                    energyWh = daySessions.sumOf { it.energyWh.toDouble() }.toFloat(),
                    acEnergyWh = daySessions.sumOf { it.acEnergyWh.toDouble() }.toFloat(),
                    chargeAh = daySessions.sumOf { it.chargeAh.toDouble() }.toFloat(),
                    durationMin = daySessions.sumOf { it.durationMin },
                    faultCount = daySessions.sumOf { it.faultCount }
                )
            }
    }

    private fun isSortedByTime(list: List<HistorySample>): Boolean {
        for (i in 1 until list.size) {
            if (list[i].timestampMs < list[i - 1].timestampMs) return false
        }
        return true
    }
}
