package id.local.librecan.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale

data class HwcdqFrame(
    val cmd: Int,
    val payload: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HwcdqFrame) return false
        return cmd == other.cmd && payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int = 31 * cmd + payload.contentHashCode()
}

data class HwcdqValues(
    val inputVoltage: Float = 0f,
    val inputCurrent: Float = 0f,
    val inputFrequencyHz: Float = 0f,
    val tempMain: Float = 0f,
    val tempAux: Float = 0f,
    val outputVoltage: Float = 0f,
    val outputCurrent: Float = 0f,
    val currentPointPercent: Float = 0f,
    val efficiencyPercent: Float = 0f,
    val outputOn: Boolean = false,
    val sessionAh: Float = 0f,
    val sessionWh: Float = 0f,
    val moduleCount: Int = 1
) {
    val inputPower: Float get() = (inputVoltage * inputCurrent).coerceAtLeast(0f)
    val outputPower: Float get() = (outputVoltage * outputCurrent).coerceAtLeast(0f)
}

data class HwcdqConfig(
    val setVoltage: Float = 0f,
    val setCurrent: Float = 0f,
    val defaultVoltage: Float = 0f,
    val defaultCurrent: Float = 0f,
    val powerOnOutput: Boolean = false,
    val maxVoltage: Float = 0f,
    val maxCurrent: Float = 0f,
    val autoStopEnabled: Boolean = false,
    val stopCurrentA: Float = 0f,
    val protectTempC: Int = 0,
    val protectTempMaxC: Int = 0,
    val fanTempC: Int = 0,
    val fanTempMaxC: Int = 0,
    val bleName: String = "",
    val twoStageEnabled: Boolean = false,
    val twoStageVoltage: Float = 0f,
    val twoStageCurrent: Float = 0f,
    val offlineControl: Boolean = false,
    val softStartSec: Int = 0,
    val limitPowerW: Int = 0,
    val maxPowerW: Int = 0
)

data class ParsedManualConnect(
    val macAddress: String,
    val protocolHint: ChargerProtocolType? = null,
    val serialNumber: String = ""
)

/**
 * Clean-room codec for HW Smart Charger (hwcdq / HWCDQBLE_NIUB) BLE modules.
 * Local BLE only (Service 0xFFE1, Notify 0xFFE2, Write 0xFFE3) with zero cloud dependency.
 */
object HwcdqProtocol {

    const val MANUFACTURER_ID = 0x6666
    const val DEFAULT_EMPTY_PASSWORD_MD5 = "D41D8CD98F00B204E9800998ECF8427E"

    object Cmd {
        const val GET_FW_VER = 0x01
        const val CHECK_PASS = 0x02
        const val CHANGE_PASS = 0x03
        const val GET_SN = 0x04
        const val GET_CONFIG = 0x05
        const val GET_VALUES = 0x06

        const val SET_VOLTAGE = 7
        const val SET_CURRENT = 8
        const val SET_DEFAULT_VOLTAGE = 9
        const val SET_DEFAULT_CURRENT = 10
        const val SET_POWER_ON_OUTPUT = 11
        const val SET_OUTPUT_SWITCH = 12
        const val SET_MAX_VOLTAGE = 17
        const val SET_MAX_CURRENT = 18
        const val CLEAR_STATISTICS = 19
        const val SET_AUTO_STOP = 20
        const val SET_STOP_CURRENT = 21
        const val SET_TWO_STAGE_ENABLE = 32
        const val SET_TWO_STAGE_VOLTAGE = 33
        const val SET_TWO_STAGE_CURRENT = 34
        const val SET_REBOOT = 36
        const val SET_SOFT_START = 38
        const val SET_LIMIT_POWER = 39
    }

    private val MAC_REGEX = Regex("([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}")

    fun isSupportedDeviceName(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        return name.trim().startsWith("HWCDQBLE_NIUB", ignoreCase = true)
    }

    /**
     * Checks manufacturer specific payload (either already stripped of 0x6666 by Android's
     * ScanRecord.getManufacturerSpecificData(0x6666), or raw bytes prefixed by 0x66 0x66).
     */
    fun isHwcdqManufacturerPayload(payload: ByteArray?, includesCompanyId: Boolean = false): Boolean {
        if (payload == null) return false
        val start = if (includesCompanyId) {
            if (payload.size < 7) return false
            val id = (payload[0].toInt() and 0xFF) or ((payload[1].toInt() and 0xFF) shl 8)
            if (id != MANUFACTURER_ID) return false
            2
        } else {
            if (payload.size < 5) return false
            0
        }
        val tag = String(payload, start, 5, Charsets.US_ASCII)
        return tag.equals("hwcdq", ignoreCase = true)
    }

    /**
     * Parses a manually pasted MAC address or HW Smart Charger QR URL
     * (e.g. https://niub.cc/connect?type=hwcdq&mac=88:56:A6:56:F7:AA&sn=...).
     */
    fun parseManualConnectInput(raw: String): ParsedManualConnect? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val macMatch = MAC_REGEX.find(text) ?: return null
        val normalizedMac = macMatch.value.replace('-', ':').uppercase(Locale.US)
        val lower = text.lowercase(Locale.US)
        val hint = when {
            "type=hwcdq" in lower || "niub.cc" in lower -> ChargerProtocolType.HWCDQ
            else -> null
        }
        val snMatch = Regex("[?&]sn=([0-9A-Za-z]+)", RegexOption.IGNORE_CASE).find(text)
        val sn = snMatch?.groupValues?.getOrNull(1)?.uppercase(Locale.US).orEmpty()
        return ParsedManualConnect(
            macAddress = normalizedMac,
            protocolHint = hint,
            serialNumber = sn
        )
    }

    fun md5Uppercase(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return buildString(32) {
            for (b in digest) {
                append("%02X".format(Locale.US, b.toInt() and 0xFF))
            }
        }
    }

    /**
     * Wire frame: [len: u8] [cmd: u8] [payload...] [sum: u8]
     * where len = payload.size + 2 and sum = (cmd + sum(payload)) & 0xFF.
     */
    fun buildFrame(cmd: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val len = payload.size + 2
        require(len <= 255) { "HWCDQ frame length overflow: $len" }
        val out = ByteArray(len + 1)
        out[0] = (len and 0xFF).toByte()
        out[1] = (cmd and 0xFF).toByte()
        var sum = cmd and 0xFF
        for (i in payload.indices) {
            val b = payload[i]
            out[2 + i] = b
            sum = (sum + (b.toInt() and 0xFF)) and 0xFF
        }
        out[out.size - 1] = sum.toByte()
        return out
    }

    fun buildGetFirmwareVersion(): ByteArray = buildFrame(Cmd.GET_FW_VER)

    fun buildGetSn(): ByteArray = buildFrame(Cmd.GET_SN)

    fun buildGetConfig(): ByteArray = buildFrame(Cmd.GET_CONFIG)

    fun buildGetValues(): ByteArray = buildFrame(Cmd.GET_VALUES)

    /**
     * Authenticates using an uppercase 32-char MD5 hex string (null-terminated UTF-8).
     * Empty charger password corresponds to DEFAULT_EMPTY_PASSWORD_MD5.
     */
    fun buildCheckPassMd5(md5Upper: String): ByteArray {
        val clean = md5Upper.trim().ifEmpty { DEFAULT_EMPTY_PASSWORD_MD5 }
        val bytes = clean.toByteArray(Charsets.UTF_8)
        val payload = ByteArray(bytes.size + 1)
        bytes.copyInto(payload, 0)
        payload[bytes.size] = 0
        return buildFrame(Cmd.CHECK_PASS, payload)
    }

    fun buildCheckPassPlain(plainPassword: String): ByteArray =
        buildCheckPassMd5(md5Uppercase(plainPassword))

    fun buildSaveInt(cmdId: Int, value: Int): ByteArray {
        val payload = byteArrayOf(
            (value and 0xFF).toByte(),
            ((value ushr 8) and 0xFF).toByte(),
            ((value ushr 16) and 0xFF).toByte(),
            ((value ushr 24) and 0xFF).toByte()
        )
        return buildFrame(cmdId, payload)
    }

    fun buildSaveFloat(cmdId: Int, value: Float): ByteArray =
        buildSaveInt(cmdId, value.toRawBits())

    fun buildSaveBool(cmdId: Int, enabled: Boolean): ByteArray =
        buildSaveInt(cmdId, if (enabled) 1 else 0)

    fun buildSetVoltage(volts: Float): ByteArray = buildSaveFloat(Cmd.SET_VOLTAGE, volts)

    fun buildSetCurrent(amps: Float): ByteArray = buildSaveFloat(Cmd.SET_CURRENT, amps)

    fun buildSetOutput(enable: Boolean): ByteArray = buildSaveBool(Cmd.SET_OUTPUT_SWITCH, enable)

    fun buildSetPowerLimit(watts: Int): ByteArray = buildSaveInt(Cmd.SET_LIMIT_POWER, watts.coerceAtLeast(100))

    fun buildSetTwoStageEnable(enabled: Boolean): ByteArray = buildSaveBool(Cmd.SET_TWO_STAGE_ENABLE, enabled)

    fun buildSetTwoStageVoltage(volts: Float): ByteArray = buildSaveFloat(Cmd.SET_TWO_STAGE_VOLTAGE, volts)

    fun buildSetTwoStageCurrent(amps: Float): ByteArray = buildSaveFloat(Cmd.SET_TWO_STAGE_CURRENT, amps)

    fun buildSetAutoStop(enabled: Boolean): ByteArray = buildSaveBool(Cmd.SET_AUTO_STOP, enabled)

    fun buildSetStopCurrent(amps: Float): ByteArray = buildSaveFloat(Cmd.SET_STOP_CURRENT, amps)

    fun buildSetSoftStart(seconds: Int): ByteArray = buildSaveInt(Cmd.SET_SOFT_START, seconds.coerceIn(0, 60))

    fun buildClearStatistics(): ByteArray = buildSaveInt(Cmd.CLEAR_STATISTICS, 0)

    /**
     * Parses a single complete wire frame `[len][cmd][payload...][sum]`.
     * Returns null if malformed or checksum fails.
     */
    fun decodeFrame(bytes: ByteArray): HwcdqFrame? {
        if (bytes.size < 3) return null
        val len = bytes[0].toInt() and 0xFF
        if (len < 2 || bytes.size < len + 1) return null
        var sum = 0
        for (i in 1 until len) {
            sum = (sum + (bytes[i].toInt() and 0xFF)) and 0xFF
        }
        val expectedSum = bytes[len].toInt() and 0xFF
        if (sum != expectedSum) return null
        val cmd = bytes[1].toInt() and 0xFF
        val payload = if (len > 2) bytes.copyOfRange(2, len) else ByteArray(0)
        return HwcdqFrame(cmd = cmd, payload = payload)
    }

    fun decodeBoolResponse(payload: ByteArray): Boolean =
        payload.isNotEmpty() && (payload[0].toInt() and 0xFF) == 1

    fun decodeFirmwareVersion(payload: ByteArray): String =
        decodeCString(payload, 0, payload.size)

    fun decodeSnHex(payload: ByteArray): String =
        CanProtocol.bytesToHex(payload)

    fun decodeValues(payload: ByteArray): HwcdqValues? {
        if (payload.size < 37) return null
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        fun f32(off: Int): Float =
            if (off + 4 <= payload.size) buf.getFloat(off).cleanFinite() else 0f
        fun u8(off: Int): Int =
            if (off < payload.size) payload[off].toInt() and 0xFF else 0

        return HwcdqValues(
            inputVoltage = f32(0),
            inputCurrent = f32(4),
            inputFrequencyHz = f32(8),
            tempMain = f32(12),
            tempAux = f32(16),
            outputVoltage = f32(20),
            outputCurrent = f32(24),
            currentPointPercent = f32(28),
            efficiencyPercent = f32(32),
            outputOn = u8(36) == 1,
            sessionAh = f32(37),
            sessionWh = f32(41),
            moduleCount = u8(45).coerceAtLeast(1)
        )
    }

    fun decodeConfig(payload: ByteArray): HwcdqConfig? {
        if (payload.size < 41) return null
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        fun f32(off: Int): Float =
            if (off + 4 <= payload.size) buf.getFloat(off).cleanFinite() else 0f
        fun u8(off: Int): Int =
            if (off < payload.size) payload[off].toInt() and 0xFF else 0
        fun u16(off: Int): Int =
            if (off + 2 <= payload.size) (buf.getShort(off).toInt() and 0xFFFF) else 0

        return HwcdqConfig(
            setVoltage = f32(0),
            setCurrent = f32(4),
            defaultVoltage = f32(8),
            defaultCurrent = f32(12),
            powerOnOutput = u8(16) == 1,
            maxVoltage = f32(33),
            maxCurrent = f32(37),
            autoStopEnabled = u8(41) == 1,
            stopCurrentA = f32(42),
            protectTempC = u8(47),
            protectTempMaxC = u8(49),
            fanTempC = u8(50),
            fanTempMaxC = u8(51),
            bleName = decodeCString(payload, 52, 23),
            twoStageEnabled = u8(75) == 1,
            twoStageVoltage = f32(76),
            twoStageCurrent = f32(80),
            offlineControl = u8(84) == 1,
            softStartSec = u8(86),
            limitPowerW = u16(87),
            maxPowerW = u16(89)
        )
    }

    /**
     * Derives safe ChargerLimits from HWCDQ CONFIG (falls back gracefully when max fields are 0).
     */
    fun toChargerLimits(cfg: HwcdqConfig): ChargerLimits {
        val maxV = when {
            cfg.maxVoltage >= 20f -> cfg.maxVoltage
            cfg.setVoltage >= 20f -> (cfg.setVoltage * 1.1f).coerceAtLeast(90f)
            else -> 90f
        }
        val minV = when {
            maxV <= 65f -> 36f
            maxV <= 105f -> 42f
            else -> 48f
        }.coerceAtMost((maxV - 5f).coerceAtLeast(12f))
        val maxA = when {
            cfg.maxCurrent >= 2f -> cfg.maxCurrent
            cfg.setCurrent >= 2f -> cfg.setCurrent.coerceAtLeast(30f)
            else -> 30f
        }
        val minA = 1f.coerceAtMost(maxA)
        val maxW = when {
            cfg.maxPowerW >= 200 -> cfg.maxPowerW.toFloat()
            cfg.limitPowerW >= 200 -> cfg.limitPowerW.toFloat()
            else -> (maxV * maxA).coerceIn(500f, 6000f)
        }
        return ChargerLimits(
            minVoltage = minV,
            maxVoltage = maxV,
            minCurrent = minA,
            maxCurrent = maxA,
            maxPowerW = maxW
        )
    }

    /**
     * Estimates battery SOC (%) from output voltage when a charger protocol does not report SOC.
     * Uses a standard Li-ion 3.2V..4.2V/cell span scaled to the configured full-charge voltage.
     */
    fun estimateSocFromVoltage(outputVoltage: Float, targetFullVoltage: Float): Float {
        if (outputVoltage < 10f || targetFullVoltage < 20f) return 0f
        val emptyV = targetFullVoltage * (3.2f / 4.2f)
        val span = (targetFullVoltage - emptyV).coerceAtLeast(1f)
        return (((outputVoltage - emptyV) / span) * 100f).coerceIn(0f, 100f)
    }

    private fun decodeCString(bytes: ByteArray, offset: Int, maxLen: Int): String {
        if (offset >= bytes.size) return ""
        val end = (offset + maxLen).coerceAtMost(bytes.size)
        var actualEnd = offset
        while (actualEnd < end && bytes[actualEnd].toInt() != 0) {
            actualEnd++
        }
        return String(bytes, offset, actualEnd - offset, Charsets.UTF_8).trim()
    }

    private fun Float.cleanFinite(): Float = if (isFinite()) this else 0f
}

/**
 * Reassembles fragmented BLE notifications into complete HWCDQ `[len][cmd][payload][sum]` frames.
 */
class HwcdqFrameAccumulator(
    private val staleTimeoutMs: Long = 1500L
) {
    private val buffer = ArrayList<Byte>(128)
    private var lastAppendMs = 0L

    fun clear() {
        buffer.clear()
        lastAppendMs = 0L
    }

    fun append(chunk: ByteArray, nowMs: Long = System.currentTimeMillis()): List<HwcdqFrame> {
        if (chunk.isEmpty()) return emptyList()
        if (buffer.isNotEmpty() && lastAppendMs > 0L && nowMs - lastAppendMs > staleTimeoutMs) {
            buffer.clear()
        }
        lastAppendMs = nowMs
        for (b in chunk) {
            buffer.add(b)
        }
        val frames = mutableListOf<HwcdqFrame>()
        while (buffer.size >= 3) {
            val len = buffer[0].toInt() and 0xFF
            if (len < 2) {
                buffer.removeAt(0)
                continue
            }
            val total = len + 1
            if (buffer.size < total) break
            val candidate = ByteArray(total) { buffer[it] }
            val decoded = HwcdqProtocol.decodeFrame(candidate)
            if (decoded != null) {
                frames.add(decoded)
                repeat(total) { buffer.removeAt(0) }
            } else {
                // Resynchronize one byte forward on checksum error
                buffer.removeAt(0)
            }
        }
        if (buffer.size > 512) {
            buffer.clear()
        }
        return frames
    }
}
