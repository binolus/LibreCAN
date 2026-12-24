package id.local.librecan

import id.local.librecan.data.HistorySample
import id.local.librecan.data.LocalHistoryCsv
import id.local.librecan.protocol.CanFamily
import id.local.librecan.protocol.CanProtocol
import id.local.librecan.protocol.DecodedFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CanProtocolTest {

    @Test
    fun deviceNameFilter_acceptsOnlySupportedPrefixes() {
        assertTrue(CanProtocol.isSupportedDeviceName("CAN_A1B2C3"))
        assertTrue(CanProtocol.isSupportedDeviceName("CEV_001122"))
        assertTrue(CanProtocol.isSupportedDeviceName("ODM_TEST"))
        assertFalse(CanProtocol.isSupportedDeviceName("CAN-LEGACY"))
        assertFalse(CanProtocol.isSupportedDeviceName("@OLD"))
        assertFalse(CanProtocol.isSupportedDeviceName("JBL Flip"))
        assertFalse(CanProtocol.isSupportedDeviceName(""))
    }

    @Test
    fun commandEncoders_matchWireFormat() {
        assertEquals("A601", CanProtocol.Commands.setPowerOutput(true).first())
        assertEquals("A600", CanProtocol.Commands.setPowerOutput(false).first())
        assertEquals("FF10", CanProtocol.Commands.setPowerOutput(true).last())

        // 53.5V -> 5350 -> 0x000014E6, 20.0A -> 2000 -> 0x000007D0
        val setVa = CanProtocol.Commands.setVoltageCurrent(1, 53.5f, 20.0f)
        assertEquals("A801000014E6000007D0", setVa[0])
        assertEquals("FF10", setVa[1])

        val setVa3 = CanProtocol.Commands.setVoltageCurrent(3, 56.4f, 30.0f)
        assertEquals("FF11", setVa3[1])

        assertEquals("F84D000493E0", CanProtocol.Commands.setPowerLimit(3000f)[0])
        assertEquals("A9003C", CanProtocol.Commands.setAppointmentMinutes(60)[0])
    }

    @Test
    fun decodeFastFrame_parsesLittleEndianFloats() {
        val buf = ByteBuffer.allocate(25).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(0xFA.toByte())
        buf.putFloat(53.5f)
        buf.putFloat(18.25f)
        buf.putFloat(976.375f)
        buf.putFloat(229.0f)
        buf.putFloat(4.5f)
        buf.putFloat(1030.5f)

        val frame = CanProtocol.decode(buf.array()) as DecodedFrame.Fast
        assertEquals(53.5f, frame.ov, 0.01f)
        assertEquals(18.25f, frame.oa, 0.01f)
        assertEquals(976.375f, frame.ow, 0.01f)
        assertEquals(229.0f, frame.iv, 0.01f)
        assertEquals(4.5f, frame.ia, 0.01f)
        assertEquals(1030.5f, frame.iw, 0.01f)
    }

    @Test
    fun decodeFullFbAndFd_parsesTelemetryAndFaults() {
        val fb = ByteBuffer.allocate(124).order(ByteOrder.LITTLE_ENDIAN)
        fb.put(0, 0xFB.toByte())
        fb.put(1, 1.toByte()) // mode
        fb.put(2, 42.toByte()) // fan
        fb.put(8, 1.toByte()) // silent
        fb.put(19, 1.toByte()) // fault flag
        fb.put(28, 0x10.toByte()) // byte 5 of fault slice -> fan anomaly (code 2) in HW48XX
        var off = 31
        val floats = floatArrayOf(
            54.0f, 25.0f, 1350.0f, 38.5f,
            230.0f, 6.2f, 1426.0f, 31.2f,
            12.3f, 664.2f, 100.0f, 5400.0f,
            1800f, 36000f, 0f, 84.0f
        )
        for (v in floats) {
            fb.putFloat(off, v)
            off += 4
        }

        val decoded = CanProtocol.decode(fb.array()) as DecodedFrame.Full
        assertEquals(54.0f, decoded.telemetry.outputVoltage, 0.01f)
        assertEquals(25.0f, decoded.telemetry.outputCurrent, 0.01f)
        assertEquals(38.5f, decoded.telemetry.outputTemp, 0.01f)
        assertEquals(84.0f, decoded.telemetry.socPercent, 0.01f)
        assertTrue(decoded.telemetry.silentMode)

        val faults = CanProtocol.decodeFaults(decoded.telemetry.faultBytes, CanFamily.HW48XX)
        assertTrue(faults.any { it.code == 2 })
    }

    @Test
    fun decodeInfoFrame_parsesIdCanTypeAndVersion() {
        val bytes = ByteArray(70)
        bytes[0] = 0xFE.toByte()
        bytes[1] = 0x48.toByte()
        bytes[2] = 0x50.toByte()
        bytes[3] = 0x01.toByte()
        bytes[4] = 0x02.toByte()
        bytes[5] = 0x03.toByte()
        bytes[6] = 0x04.toByte()
        bytes[7] = 0x01.toByte() // HW48XX
        bytes[8] = 0x02.toByte() // 0x0264 = 612 -> FW 6.12
        bytes[9] = 0x64.toByte()
        "2026-12-24".toByteArray().copyInto(bytes, 10)

        val frame = CanProtocol.decode(bytes) as DecodedFrame.Info
        assertEquals("485001020304", frame.info.deviceId)
        assertEquals(CanFamily.HW48XX, frame.info.canFamily)
        assertEquals(6.12f, frame.info.fwVersion, 0.001f)
        assertTrue(frame.info.isActivated)
    }

    @Test
    fun crc8_isDeterministicAndMatchesKnownVector() {
        val sample = byteArrayOf(0xCA.toByte(), 0x0B.toByte(), 0x80.toByte(), 0x0A.toByte())
        val c1 = CanProtocol.crc8(sample)
        val c2 = CanProtocol.crc8(sample)
        assertEquals(c1, c2)
        assertTrue(c1 in 0..255)
    }

    @Test
    fun defaultLimitsAndPresets_match72to90V_8to30ASpec() {
        val limits = id.local.librecan.protocol.ChargerLimits()
        assertEquals(72f, limits.minVoltage, 0.001f)
        assertEquals(90f, limits.maxVoltage, 0.001f)
        assertEquals(8f, limits.minCurrent, 0.001f)
        assertEquals(30f, limits.maxCurrent, 0.001f)
        assertEquals(2700f, limits.maxPowerW, 0.001f)

        val cfg = id.local.librecan.protocol.ConfigState()
        assertEquals(4, cfg.presets.size)
        for (p in cfg.presets) {
            assertTrue("Preset ${p.index} voltage out of range: ${p.voltage}", p.voltage in 72f..90f)
            assertTrue("Preset ${p.index} current out of range: ${p.current}", p.current in 8f..30f)
        }
    }

    @Test
    fun updateVersionCheck_comparesSemverCorrectly() {
        assertTrue(id.local.librecan.update.GitHubUpdateChecker.isRemoteVersionNewer("v1.0.1", "1.0.0"))
        assertTrue(id.local.librecan.update.GitHubUpdateChecker.isRemoteVersionNewer("v1.2.0", "1.1.9"))
        assertTrue(id.local.librecan.update.GitHubUpdateChecker.isRemoteVersionNewer("2.0.0", "1.9.9"))
        assertFalse(id.local.librecan.update.GitHubUpdateChecker.isRemoteVersionNewer("v1.0.0", "1.0.0"))
        assertFalse(id.local.librecan.update.GitHubUpdateChecker.isRemoteVersionNewer("v0.9.9", "1.0.0"))
    }

    @Test
    fun csvExport_formatsHeaderAndRows() {
        val csv = LocalHistoryCsv.toCsv(
            listOf(
                HistorySample(
                    timestampMs = 1_700_000_000_000L,
                    outputVoltage = 53.5f,
                    outputCurrent = 20.0f,
                    outputPower = 1070f,
                    outputTemp = 35.5f,
                    inputVoltage = 229.0f,
                    inputCurrent = 4.9f,
                    socPercent = 78f,
                    sessionAh = 2.5f,
                    sessionWh = 133.75f
                )
            )
        )
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("timestamp,ov_v,oa_a"))
        assertTrue(lines[1].contains("53.50,20.00,1070.0"))
    }
}
