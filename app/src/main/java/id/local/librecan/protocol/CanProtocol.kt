package id.local.librecan.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.roundToLong

object BleUuids {
    val SERVICE_FULL: UUID = UUID.fromString("0000FFF0-0000-1000-8000-00805F9B34FB")
    val SERVICE_SHORT: UUID = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb")
    val WRITE_CHAR: UUID = UUID.fromString("0000FFF2-0000-1000-8000-00805F9B34FB")
    val NOTIFY_CHAR: UUID = UUID.fromString("0000FFF1-0000-1000-8000-00805F9B34FB")

    val HWCDQ_SERVICE: UUID = UUID.fromString("0000FFE1-0000-1000-8000-00805F9B34FB")
    val HWCDQ_NOTIFY_CHAR: UUID = UUID.fromString("0000FFE2-0000-1000-8000-00805F9B34FB")
    val HWCDQ_WRITE_CHAR: UUID = UUID.fromString("0000FFE3-0000-1000-8000-00805F9B34FB")

    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")
    const val REQUESTED_MTU = 265
}

enum class ChargerProtocolType(val shortLabel: String, val displayLabel: String) {
    CAN_CONTROL("CAN", "CAN-Control"),
    HWCDQ("HWCDQ", "HW Smart Charger")
}

enum class AppLang { ID, EN }

enum class CanFamily(val code: Int, val label: String) {
    UNKNOWN(0, "CAN Generic"),
    HW48XX(1, "Huawei R48XX"),
    ZX48XX(2, "ZTE 4875"),
    EG1155(3, "EG1155"),
    EMERSON_GSB(5, "Emerson GSB"),
    UNIVERSAL(128, "Universal CAN");

    companion object {
        fun fromCode(code: Int): CanFamily = entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

data class PresetSlot(
    val index: Int,
    val voltage: Float,
    val current: Float
)

data class ChargerLimits(
    val minVoltage: Float = 72f,
    val maxVoltage: Float = 90f,
    val minCurrent: Float = 8f,
    val maxCurrent: Float = 30f,
    val maxPowerW: Float = 2700f
)

data class FaultEntry(
    val code: Int,
    val labelId: String,
    val labelEn: String,
    val isStatusOnly: Boolean = false
)

data class DeviceInfo(
    val deviceId: String = "",
    val canType: Int = 0,
    val fwVersion: Float = 0f,
    val fwText: String = "",
    val activationDate: String = "",
    val vin: String = "",
    val ssid: String = "",
    val isExtended: Boolean = false
) {
    val canFamily: CanFamily get() = CanFamily.fromCode(canType)
    val isActivated: Boolean get() = activationDate.startsWith("20")
    val displayFw: String get() = fwText.ifBlank { "%.2f".format(java.util.Locale.US, fwVersion) }
}

data class ChargerTelemetry(
    val timestampMs: Long = System.currentTimeMillis(),
    val outputVoltage: Float = 0f,
    val outputCurrent: Float = 0f,
    val outputPower: Float = 0f,
    val outputTemp: Float = 0f,
    val inputVoltage: Float = 0f,
    val inputCurrent: Float = 0f,
    val inputPower: Float = 0f,
    val inputFrequencyHz: Float = 0f,
    val inputTemp: Float = 0f,
    val sessionAh: Float = 0f,
    val sessionWh: Float = 0f,
    val totalAh: Float = 0f,
    val totalWh: Float = 0f,
    val sessionSec: Float = 0f,
    val totalSec: Float = 0f,
    val socPercent: Float = 0f,
    val battVoltage: Float = 0f,
    val mode: Int = 0,
    val outputOn: Boolean = false,
    val silentMode: Boolean = false,
    val fanLevel: Int = 0,
    val signal4g: Int = 0,
    val multiModule: Boolean = false,
    val moduleCount: Int = 1,
    val hasFaultFlag: Boolean = false,
    val faultBytes: ByteArray = ByteArray(8),
    val canQ: Int = 0,
    val canS: Int = 0,
    val canTec: Int = 0,
    val canRec: Int = 0
) {
    val efficiencyPercent: Float
        get() = if (inputPower > 1f && inputPower >= outputPower) {
            (outputPower / inputPower) * 100f
        } else 0f

    val lossWatts: Float
        get() = if (inputPower > outputPower) inputPower - outputPower else 0f

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ChargerTelemetry) return false
        return timestampMs == other.timestampMs &&
            outputVoltage == other.outputVoltage &&
            outputCurrent == other.outputCurrent &&
            outputPower == other.outputPower &&
            faultBytes.contentEquals(other.faultBytes)
    }

    override fun hashCode(): Int {
        var r = timestampMs.hashCode()
        r = 31 * r + outputVoltage.hashCode()
        r = 31 * r + outputCurrent.hashCode()
        r = 31 * r + faultBytes.contentHashCode()
        return r
    }
}

data class ConfigState(
    val loggedIn: Boolean = false,
    val deviceLangEn: Boolean = false,
    val activeSlot: Int = 1,
    val presets: List<PresetSlot> = listOf(
        PresetSlot(1, 72.0f, 10.0f),
        PresetSlot(2, 78.0f, 15.0f),
        PresetSlot(3, 84.0f, 20.0f),
        PresetSlot(4, 88.0f, 30.0f)
    ),
    val limits: ChargerLimits = ChargerLimits(),
    val twoStageEnabled: Boolean = false,
    val twoStageVoltage: Float = 0f,
    val twoStageCurrent: Float = 0f,
    val softStartSec: Int = 0,
    val autoStopEnabled: Boolean = false,
    val delayShutdownMin: Int = 0,
    val shutdownCurrentA: Float = 0f,
    val fanInitialSpeed: Int = 0,
    val fanMaxSpeed: Int = 255,
    val fanTempAccel: Int = 0,
    val fanCurrentAccel: Float = 0f,
    val silentEnabled: Boolean = false,
    val silentMaxFan: Int = 100,
    val silentMaxCurrentEnabled: Boolean = false,
    val silentMaxCurrent: Int = 15
)

sealed class DecodedFrame {
    data class Fast(
        val ov: Float,
        val oa: Float,
        val ow: Float,
        val iv: Float,
        val ia: Float,
        val iw: Float
    ) : DecodedFrame()

    data class Full(val telemetry: ChargerTelemetry) : DecodedFrame()
    data class Info(val info: DeviceInfo) : DecodedFrame()
    data class Config(
        val loggedIn: Boolean,
        val deviceLangEn: Boolean,
        val activeSlot: Int,
        val presets: List<PresetSlot>,
        val limits: ChargerLimits?,
        val twoStageVoltage: Float,
        val twoStageCurrent: Float,
        val softStartSec: Int,
        val delayShutdownMin: Int,
        val shutdownCurrentA: Float,
        val fanInitialSpeed: Int,
        val fanMaxSpeed: Int,
        val fanTempAccel: Int,
        val fanCurrentAccel: Float,
        val silentEnabled: Boolean,
        val silentMaxFan: Int,
        val silentMaxCurrentEnabled: Boolean,
        val silentMaxCurrent: Int
    ) : DecodedFrame()
    data class Unknown(val header: Int, val length: Int) : DecodedFrame()
}

/**
 * Clean-room codec derived from static protocol documentation of COM.CXJDWX.CANCONTROL v2.2.6.
 * Contains zero cloud upload or GPS injection logic.
 */
object CanProtocol {

    private val SUPPORTED_PREFIX = Regex("^(CAN|CEV|ODM)_", RegexOption.IGNORE_CASE)
    private val UNSUPPORTED_PREFIX = Regex("^(CAN-|@)", RegexOption.IGNORE_CASE)

    fun isSupportedDeviceName(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        if (UNSUPPORTED_PREFIX.containsMatchIn(name)) return false
        return SUPPORTED_PREFIX.containsMatchIn(name)
    }

    // --- Encoders (matching wire spec) ---

    fun encodeU8(value: Int): String = (value and 0xFF).toString(16).padStart(2, '0').uppercase()

    fun encodeU16Be(value: Int): String = (value and 0xFFFF).toString(16).padStart(4, '0').uppercase()

    fun encodeFixed100(value: Double): String {
        val scaled = (value * 100.0).roundToLong().coerceAtLeast(0L)
        return (scaled and 0xFFFFFFFFL).toString(16).padStart(8, '0').uppercase()
    }

    fun encodeAsciiHex(text: String, padBytes: Int = 0): String {
        val bytes = text.toByteArray(Charsets.US_ASCII)
        val hex = bytes.joinToString("") { "%02X".format(it.toInt() and 0xFF) }
        return if (padBytes > 0) hex.padEnd(padBytes * 2, '0') else hex
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "").trim()
        require(clean.length % 2 == 0) { "Hex length must be even" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02X".format(it.toInt() and 0xFF) }

    // --- Outgoing Commands ---

    object Commands {
        const val HANDSHAKE_AUTH = "A0EE"
        const val QUERY_INFO = "EE"
        const val POLL_CONFIG = "FF"
        const val POLL_CONFIG_BASE = "FF00"
        const val POLL_PRESETS_1_2 = "FF10"
        const val POLL_PRESETS_3_4 = "FF11"
        const val POLL_TWO_STAGE = "FF12"
        const val POLL_FAN = "FF14"
        const val POLL_SOFT_START = "FF15"
        const val POLL_DELAY_SHUTDOWN = "FF16"

        fun loginPassword(password: String, useFF: Boolean = false): String =
            (if (useFF) "FF" else "A0") + encodeAsciiHex(password)

        fun setPowerOutput(enable: Boolean): List<String> =
            listOf("A6" + encodeU8(if (enable) 1 else 0), POLL_PRESETS_1_2)

        fun setVoltageCurrent(slot: Int, voltage: Float, current: Float): List<String> {
            val s = slot.coerceIn(1, 4)
            val cmd = "A80$s" + encodeFixed100(voltage.toDouble()) + encodeFixed100(current.toDouble())
            val refresh = if (s <= 2) POLL_PRESETS_1_2 else POLL_PRESETS_3_4
            return listOf(cmd, refresh)
        }

        fun setPowerLimit(watts: Float): List<String> =
            listOf("F84D" + encodeFixed100(watts.toDouble()), POLL_CONFIG)

        fun setSilentMode(enabled: Boolean): List<String> =
            listOf("F9E3" + encodeU8(if (enabled) 1 else 0), POLL_PRESETS_1_2)

        fun setSilentMaxFan(value: Int): List<String> =
            listOf("F9E4" + encodeU8(value.coerceIn(50, 200)), POLL_PRESETS_1_2)

        fun setSilentMaxCurrentEnabled(enabled: Boolean): List<String> =
            listOf("F9E5" + encodeU8(if (enabled) 1 else 0), POLL_PRESETS_1_2)

        fun setSilentMaxCurrent(amps: Int): List<String> =
            listOf("F9E6" + encodeU8(amps.coerceIn(5, 255)), POLL_PRESETS_1_2)

        fun setFanTempAccel(value: Int): List<String> =
            listOf("F963" + encodeU8(value.coerceIn(2, 20)), POLL_FAN)

        fun setFanCurrentAccel(value: Float): List<String> =
            listOf("F964" + encodeU8((value * 10f).roundToLong().toInt().coerceIn(1, 30)), POLL_FAN)

        fun setFanInitialSpeed(value: Int): List<String> =
            listOf("F965" + encodeU8(value.coerceIn(20, 200)), POLL_FAN)

        fun setFanMaxSpeed(value: Int): List<String> =
            listOf("F9C5" + encodeU8(value.coerceIn(200, 255)), POLL_FAN)

        fun setSoftStartSeconds(seconds: Int): List<String> {
            val clamped = if (seconds <= 0) 0 else seconds.coerceIn(5, 20)
            return listOf("F961" + encodeU8(clamped), POLL_SOFT_START)
        }

        fun setTwoStage(voltage: Float, current: Float): List<String> = listOf(
            "F858" + encodeFixed100(voltage.toDouble()),
            "F857" + encodeFixed100(current.toDouble()),
            POLL_TWO_STAGE
        )

        fun setDelayShutdownMinutes(minutes: Int): List<String> =
            listOf("F859" + encodeFixed100(minutes.coerceIn(0, 600).toDouble()), POLL_DELAY_SHUTDOWN)

        fun setShutdownCurrent(amps: Float): List<String> =
            listOf("F8F0" + encodeFixed100(amps.coerceIn(0f, 10f).toDouble()), POLL_CONFIG)

        fun setAppointmentMinutes(minutes: Int): List<String> =
            listOf("A9" + encodeU16Be(minutes.coerceIn(0, 1200)), POLL_CONFIG)

        fun setMultiModule(multi: Boolean, address: Int = 0): String =
            if (multi) "ACFF" else "AC" + encodeU8(address.coerceIn(0, 255))

        fun setDeviceLanguage(english: Boolean): List<String> =
            listOf("F970" + encodeU8(if (english) 1 else 0), POLL_PRESETS_3_4)

        fun queryFaultRecord(index: Int): String =
            "F4" + encodeU8(index.coerceIn(1, 255))
    }

    // --- Incoming Frame Decoder ---

    fun decode(bytes: ByteArray): DecodedFrame {
        if (bytes.isEmpty()) return DecodedFrame.Unknown(0, 0)
        val header = bytes[0].toInt() and 0xFF
        return when (header) {
            0xFA -> decodeFast(bytes)
            0xFB, 0xFD -> decodeFull(bytes, isFd = header == 0xFD)
            0xFE, 0xEE -> decodeInfo(bytes, isFe = header == 0xFE)
            0xFF, 0xFC -> decodeConfig(bytes, isFc = header == 0xFC)
            else -> DecodedFrame.Unknown(header, bytes.size)
        }
    }

    private fun decodeFast(bytes: ByteArray): DecodedFrame {
        if (bytes.size < 25) return DecodedFrame.Unknown(0xFA, bytes.size)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return DecodedFrame.Fast(
            ov = buf.getFloat(1).cleanFinite(),
            oa = buf.getFloat(5).cleanFinite(),
            ow = buf.getFloat(9).cleanFinite(),
            iv = buf.getFloat(13).cleanFinite(),
            ia = buf.getFloat(17).cleanFinite(),
            iw = buf.getFloat(21).cleanFinite()
        )
    }

    private fun decodeFull(bytes: ByteArray, isFd: Boolean): DecodedFrame {
        val base = if (isFd) 40 else 31
        if (bytes.size < base + 64) return DecodedFrame.Unknown(if (isFd) 0xFD else 0xFB, bytes.size)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val faultSlice = if (bytes.size >= 31) bytes.copyOfRange(23, 31) else ByteArray(8)
        val sig4g = if (isFd && bytes.size >= 40) bytes[39].toInt() and 0xFF else 0
        val multi = isFd && bytes.size >= 124 && (bytes[123].toInt() and 0xFF) != 0
        val battV = if (bytes.size >= 122) {
            ((bytes[120].toInt() and 0xFF) or ((bytes[121].toInt() and 0xFF) shl 8)) / 100f
        } else 0f

        var off = base
        fun nextFloat(): Float {
            val v = buf.getFloat(off).cleanFinite()
            off += 4
            return v
        }

        val mode = bytes[1].toInt() and 0xFF
        val outputFlag = if (bytes.size >= 123) (bytes[122].toInt() and 0xFF) == 0 else (mode != 0)

        return DecodedFrame.Full(
            ChargerTelemetry(
                timestampMs = System.currentTimeMillis(),
                mode = mode,
                fanLevel = bytes[2].toInt() and 0xFF,
                outputOn = outputFlag,
                silentMode = (bytes[8].toInt() and 0xFF) != 0,
                hasFaultFlag = (bytes[19].toInt() and 0xFF) != 0,
                faultBytes = faultSlice,
                signal4g = sig4g,
                outputVoltage = nextFloat(),
                outputCurrent = nextFloat(),
                outputPower = nextFloat(),
                outputTemp = nextFloat(),
                inputVoltage = nextFloat(),
                inputCurrent = nextFloat(),
                inputPower = nextFloat(),
                inputTemp = nextFloat(),
                sessionAh = nextFloat(),
                sessionWh = nextFloat(),
                totalAh = nextFloat(),
                totalWh = nextFloat(),
                sessionSec = nextFloat(),
                totalSec = nextFloat(),
                socPercent = run {
                    nextFloat() // NSD slot
                    nextFloat().coerceIn(0f, 100f)
                },
                battVoltage = battV,
                multiModule = multi,
                canQ = if (bytes.size >= 120) bytes[116].toInt() and 0xFF else 0,
                canS = if (bytes.size >= 120) bytes[117].toInt() and 0xFF else 0,
                canTec = if (bytes.size >= 120) bytes[118].toInt() and 0xFF else 0,
                canRec = if (bytes.size >= 120) bytes[119].toInt() and 0xFF else 0
            )
        )
    }

    private fun decodeInfo(bytes: ByteArray, isFe: Boolean): DecodedFrame {
        if (bytes.size < 10) return DecodedFrame.Unknown(if (isFe) 0xFE else 0xEE, bytes.size)
        val hex = bytesToHex(bytes)
        val deviceId = if (hex.length >= 14) hex.substring(2, 14) else ""
        val canType = if (hex.length >= 16) hex.substring(14, 16).toInt(16) else 0
        val fw = if (hex.length >= 20) hex.substring(16, 20).toInt(16) * 0.01f else 0f
        val actDate = decodeAsciiSlice(bytes, 10, 20)
        val vin = if (isFe && bytes.size >= 70) decodeAsciiSlice(bytes, 50, 70) else ""
        val ssid = if (isFe && bytes.size >= 90) decodeAsciiSlice(bytes, 70, 90) else ""
        return DecodedFrame.Info(
            DeviceInfo(
                deviceId = deviceId,
                canType = canType,
                fwVersion = fw,
                activationDate = actDate,
                vin = vin,
                ssid = ssid,
                isExtended = isFe
            )
        )
    }

    private fun decodeConfig(bytes: ByteArray, isFc: Boolean): DecodedFrame {
        if (bytes.size < 16) return DecodedFrame.Unknown(if (isFc) 0xFC else 0xFF, bytes.size)
        val loggedIn = (bytes[1].toInt() and 0xFF) != 0
        val langEn = (bytes[5].toInt() and 0xFF) != 0
        val fanTempAccel = bytes[12].toInt() and 0xFF
        val fanInitial = bytes[13].toInt() and 0xFF
        val fanCurrentAccel = (bytes[14].toInt() and 0xFF) / 10f
        val softStartSec = bytes[15].toInt() and 0xFF
        val fanMax = if (bytes.size > 24) bytes[24].toInt() and 0xFF else 255
        val activeSlot = if (bytes.size > 31) bytes[31].toInt() and 0xFF else 0
        val silentEnabled = bytes.size > 38 && (bytes[38].toInt() and 0xFF) != 0
        val silentMaxFan = if (bytes.size > 39) bytes[39].toInt() and 0xFF else 100
        val silentMaxCurEn = bytes.size > 40 && (bytes[40].toInt() and 0xFF) != 0
        val silentMaxCur = if (bytes.size > 41) bytes[41].toInt() and 0xFF else 15

        val base = if (isFc) 56 else 51
        val presets = mutableListOf<PresetSlot>()
        var limits: ChargerLimits? = null
        var twoStageV = 0f
        var twoStageA = 0f
        var delayMin = 0
        var shutdownCurrentA = 0f

        if (bytes.size >= base + 32) {
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until 4) {
                val off = base + i * 8
                presets.add(
                    PresetSlot(
                        index = i + 1,
                        voltage = buf.getFloat(off).cleanFinite(),
                        current = buf.getFloat(off + 4).cleanFinite()
                    )
                )
            }
            if (bytes.size >= base + 40) {
                twoStageV = buf.getFloat(base + 32).cleanFinite()
                twoStageA = buf.getFloat(base + 36).cleanFinite()
            }
            // Verified FF/FC offsets from NewUI.js:
            // +40 = maxPowerW (ve), +64 = minCurrent (Me), +68 = maxCurrent (ye),
            // +72 = minVoltage (Ge), +76 = maxVoltage (Ne), +104 = delayShutdownMin (ua)
            if (bytes.size >= base + 80) {
                val maxW = buf.getFloat(base + 40).cleanFinite()
                val minA = buf.getFloat(base + 64).cleanFinite()
                val maxA = buf.getFloat(base + 68).cleanFinite()
                val minV = buf.getFloat(base + 72).cleanFinite()
                val maxV = buf.getFloat(base + 76).cleanFinite()
                if (maxV > minV && maxA > 0f) {
                    limits = ChargerLimits(
                        minVoltage = minV.coerceAtLeast(0f),
                        maxVoltage = maxV,
                        minCurrent = minA.coerceAtLeast(0f),
                        maxCurrent = maxA,
                        maxPowerW = if (maxW > 100f) maxW else 2700f
                    )
                }
            }
            if (bytes.size >= base + 108) {
                delayMin = buf.getFloat(base + 104).cleanFinite().toInt().coerceAtLeast(0)
            }
            if (bytes.size >= base + 112) {
                shutdownCurrentA = buf.getFloat(base + 108).cleanFinite().coerceIn(0f, 10f)
            }
        }
        return DecodedFrame.Config(
            loggedIn = loggedIn,
            deviceLangEn = langEn,
            activeSlot = activeSlot,
            presets = presets,
            limits = limits,
            twoStageVoltage = twoStageV,
            twoStageCurrent = twoStageA,
            softStartSec = softStartSec,
            delayShutdownMin = delayMin,
            shutdownCurrentA = shutdownCurrentA,
            fanInitialSpeed = fanInitial,
            fanMaxSpeed = fanMax,
            fanTempAccel = fanTempAccel,
            fanCurrentAccel = fanCurrentAccel,
            silentEnabled = silentEnabled,
            silentMaxFan = silentMaxFan,
            silentMaxCurrentEnabled = silentMaxCurEn,
            silentMaxCurrent = silentMaxCur
        )
    }

    private fun decodeAsciiSlice(bytes: ByteArray, from: Int, to: Int): String {
        val end = to.coerceAtMost(bytes.size)
        if (from >= end) return ""
        val sb = StringBuilder()
        for (i in from until end) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) break
            if (b in 32..126) sb.append(b.toChar())
        }
        return sb.toString().trim()
    }

    private fun Float.cleanFinite(): Float = if (isFinite()) this else 0f

    // --- Fault Bitmask Decoder (HW48XX / ZX48XX / EG1155 / EmersonGSB) ---

    data class BitRule(val byteIndex: Int, val mask: Int, val code: Int)

    private val HW48XX_RULES = listOf(
        BitRule(0, 128, 48), BitRule(0, 64, 49), BitRule(0, 32, 50), BitRule(0, 16, 51),
        BitRule(0, 8, 52), BitRule(0, 4, 53), BitRule(0, 2, 54), BitRule(0, 1, 51),
        BitRule(1, 128, 55), BitRule(1, 64, 56), BitRule(1, 32, 57), BitRule(1, 16, 22),
        BitRule(1, 8, 58), BitRule(1, 4, 9), BitRule(1, 2, 59), BitRule(1, 1, 60),
        BitRule(2, 128, 61), BitRule(2, 64, 62), BitRule(2, 32, 5), BitRule(2, 16, 129),
        BitRule(2, 8, 10), BitRule(2, 4, 22), BitRule(2, 2, 63), BitRule(2, 1, 16),
        BitRule(3, 128, 39), BitRule(3, 64, 4), BitRule(3, 32, 21), BitRule(3, 16, 64),
        BitRule(3, 8, 15), BitRule(3, 4, 65), BitRule(3, 2, 3), BitRule(3, 1, 66),
        BitRule(4, 128, 67), BitRule(4, 64, 68), BitRule(4, 32, 69), BitRule(4, 16, 6),
        BitRule(4, 8, 30), BitRule(4, 4, 128), BitRule(4, 2, 11), BitRule(4, 1, 19),
        BitRule(5, 128, 8), BitRule(5, 64, 7), BitRule(5, 32, 20), BitRule(5, 16, 2),
        BitRule(5, 8, 12), BitRule(5, 4, 13), BitRule(5, 2, 1), BitRule(5, 1, 14)
    )

    private val ZX48XX_RULES = listOf(
        BitRule(0, 128, 74), BitRule(0, 64, 6), BitRule(0, 32, 7), BitRule(0, 16, 70),
        BitRule(0, 8, 71), BitRule(0, 4, 2), BitRule(0, 2, 73),
        BitRule(1, 128, 75), BitRule(1, 64, 76), BitRule(1, 32, 22), BitRule(1, 16, 141),
        BitRule(1, 8, 78), BitRule(1, 4, 79), BitRule(1, 1, 16),
        BitRule(2, 32, 18), BitRule(2, 16, 39), BitRule(2, 8, 8), BitRule(2, 4, 80),
        BitRule(2, 2, 81), BitRule(2, 1, 23),
        BitRule(3, 128, 82), BitRule(3, 64, 83), BitRule(3, 32, 84), BitRule(3, 16, 85),
        BitRule(3, 8, 86), BitRule(3, 4, 87), BitRule(3, 2, 88),
        BitRule(4, 128, 5), BitRule(4, 64, 3), BitRule(4, 32, 4), BitRule(4, 16, 89),
        BitRule(4, 8, 90), BitRule(4, 4, 91), BitRule(4, 2, 92), BitRule(4, 1, 93),
        BitRule(5, 64, 11), BitRule(5, 32, 94), BitRule(5, 8, 95), BitRule(5, 4, 96),
        BitRule(5, 2, 129), BitRule(5, 1, 97),
        BitRule(6, 128, 1), BitRule(6, 64, 128), BitRule(6, 32, 42), BitRule(6, 16, 17),
        BitRule(6, 8, 6), BitRule(6, 4, 7), BitRule(6, 2, 8), BitRule(6, 1, 9)
    )

    private val ERROR_CODES = mapOf(
        1 to ("Proteksi suhu tinggi" to "Over-temperature protection"),
        2 to ("Gangguan kipas" to "Fan anomaly"),
        3 to ("Tegangan input kurang" to "Input under-voltage"),
        4 to ("Tegangan input lebih" to "Input over-voltage"),
        5 to ("Input AC padam" to "AC input lost"),
        6 to ("Suhu internal berlebih" to "Internal over-temperature"),
        7 to ("Arus output berlebih" to "Output over-current"),
        8 to ("Tegangan output kurang" to "Output under-voltage"),
        9 to ("Tegangan output lebih" to "Output over-voltage"),
        10 to ("Hubung singkat output" to "Output short circuit"),
        11 to ("Modul mati" to "Module shutdown"),
        12 to ("Proteksi modul" to "Module protection"),
        13 to ("Kerusakan modul" to "Module fault"),
        14 to ("Kunci over-voltage" to "Over-voltage latch"),
        15 to ("Kehilangan fasa AC" to "AC phase loss"),
        16 to ("Gangguan load-sharing" to "Current sharing fault"),
        17 to ("Polaritas input terbalik" to "Input reverse polarity"),
        18 to ("Beban output berlebih" to "Output overload"),
        19 to ("Proteksi suhu rendah" to "Low-temperature protection"),
        20 to ("Error chip memori" to "Memory chip error"),
        21 to ("ID modul ganda" to "Duplicate module ID"),
        22 to ("Gangguan komunikasi" to "Communication anomaly"),
        23 to ("Gangguan startup" to "Startup anomaly"),
        30 to ("Gangguan baterai" to "Battery anomaly"),
        39 to ("Kerusakan PFC" to "PFC fault"),
        42 to ("Socket overheat" to "Socket over-temperature"),
        48 to ("Mode uji aktif" to "Test mode"),
        49 to ("Osilasi beban" to "Load oscillation"),
        50 to ("Relay output" to "Output relay fault"),
        53 to ("Kunci hubung singkat" to "Short-circuit latch"),
        56 to ("Konflik alamat" to "Address conflict"),
        61 to ("Tegangan bus abnormal" to "Bus voltage fault"),
        63 to ("Komunikasi internal" to "Internal comms fault"),
        74 to ("Hardware over-current" to "Hardware over-current"),
        75 to ("Software over-current" to "Software over-current"),
        76 to ("Timeout proteksi" to "Protection timeout"),
        82 to ("PFC over-current" to "PFC over-current"),
        84 to ("PFC under-voltage" to "PFC under-voltage"),
        85 to ("PFC over-voltage" to "PFC over-voltage"),
        90 to ("Modul sleep" to "Module sleep"),
        128 to ("Kipas kecepatan rendah" to "Fan low speed"),
        129 to ("Mode arus konstan (CC)" to "Constant current (CC)"),
        130 to ("Mode tegangan konstan (CV)" to "Constant voltage (CV)"),
        133 to ("Batas arus aktif" to "Current limiting active"),
        141 to ("Sekring output putus" to "Output fuse blown")
    )

    private val WARNING_EVENT_CODES = setOf(5, 11)
    private val STATUS_ONLY_CODES = setOf(5, 11, 48, 90, 128, 129, 130, 133)

    fun isHardFaultCode(code: Int): Boolean = code > 0 && code !in STATUS_ONLY_CODES

    fun isWarningEventCode(code: Int): Boolean = code in WARNING_EVENT_CODES

    fun faultLabel(code: Int, isIndonesian: Boolean): String {
        val pair = ERROR_CODES[code] ?: ("Kode #$code" to "Code #$code")
        return "E$code: ${if (isIndonesian) pair.first else pair.second}"
    }

    fun decodeFaults(faultBytes: ByteArray, family: CanFamily): List<FaultEntry> {
        val rules = when (family) {
            CanFamily.ZX48XX -> ZX48XX_RULES
            else -> HW48XX_RULES
        }
        val seen = linkedSetOf<Int>()
        for (rule in rules) {
            if (rule.byteIndex < faultBytes.size) {
                val b = faultBytes[rule.byteIndex].toInt() and 0xFF
                if ((b and rule.mask) != 0) {
                    seen.add(rule.code)
                }
            }
        }
        return seen.map { code ->
            val pair = ERROR_CODES[code] ?: ("Kode #$code" to "Code #$code")
            FaultEntry(
                code = code,
                labelId = pair.first,
                labelEn = pair.second,
                isStatusOnly = code in STATUS_ONLY_CODES
            )
        }
    }

    /**
     * CRC-8 (poly 0x07) used by custom 0xCA 0x0B CAN protocol bundles.
     */
    fun crc8(data: ByteArray, length: Int = data.size): Int {
        var crc = 0
        for (i in 0 until length.coerceAtMost(data.size)) {
            crc = crc xor (data[i].toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 0x80) != 0) {
                    ((crc shl 1) xor 0x07) and 0xFF
                } else {
                    (crc shl 1) and 0xFF
                }
            }
        }
        return crc
    }
}
