package id.local.librecan.data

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
    val chargeAh: Float,
    val durationMin: Int,
    val faultCount: Int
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
