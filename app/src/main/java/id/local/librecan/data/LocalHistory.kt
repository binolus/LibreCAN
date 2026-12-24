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
    val sessionWh: Float
)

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
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun toCsv(samples: List<HistorySample>): String {
        val sb = StringBuilder()
        sb.appendLine("timestamp,ov_v,oa_a,ow_w,ot_c,iv_v,ia_a,soc_pct,session_ah,session_wh")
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
                .append("%.2f".format(Locale.US, s.sessionWh))
                .appendLine()
        }
        return sb.toString()
    }

    fun fromTelemetry(t: ChargerTelemetry): HistorySample = HistorySample(
        timestampMs = t.timestampMs,
        outputVoltage = t.outputVoltage,
        outputCurrent = t.outputCurrent,
        outputPower = t.outputPower,
        outputTemp = t.outputTemp,
        inputVoltage = t.inputVoltage,
        inputCurrent = t.inputCurrent,
        socPercent = t.socPercent,
        sessionAh = t.sessionAh,
        sessionWh = t.sessionWh
    )
}
