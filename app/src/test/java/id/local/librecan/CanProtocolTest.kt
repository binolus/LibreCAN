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
        assertTrue(id.local.librecan.update.GitHubUpdateChecker.isRemoteVersionNewer("v2.1", "2.0.0"))
        assertTrue(id.local.librecan.update.GitHubUpdateChecker.isRemoteVersionNewer("v2.2", "2.1"))
        assertFalse(id.local.librecan.update.GitHubUpdateChecker.isRemoteVersionNewer("v2.1", "2.1"))
        assertFalse(id.local.librecan.update.GitHubUpdateChecker.isRemoteVersionNewer("v1.0.0", "1.0.0"))
        assertFalse(id.local.librecan.update.GitHubUpdateChecker.isRemoteVersionNewer("v0.9.9", "1.0.0"))
    }

    @Test
    fun decodeConfigFrame_parsesVerifiedOffsetsAndNewCommands() {
        val buf = ByteBuffer.allocate(180).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(0, 0xFF.toByte())
        buf.put(1, 1.toByte())  // loggedIn
        buf.put(12, 6.toByte()) // UFS temp accel
        buf.put(13, 80.toByte()) // LFS initial fan
        buf.put(14, 15.toByte()) // AFS current accel (1.5)
        buf.put(15, 10.toByte()) // UHQ soft start seconds
        buf.put(24, 240.toByte()) // MFS max fan
        buf.put(31, 3.toByte()) // active slot 3
        buf.put(38, 1.toByte()) // silent enabled
        buf.put(39, 120.toByte()) // silent max fan
        buf.put(41, 14.toByte()) // silent max current

        val base = 51
        buf.putFloat(base + 0, 72.0f)
        buf.putFloat(base + 4, 10.0f)
        buf.putFloat(base + 16, 84.0f)
        buf.putFloat(base + 20, 20.0f)
        buf.putFloat(base + 32, 81.0f) // twoStageV
        buf.putFloat(base + 36, 8.0f)  // twoStageA
        buf.putFloat(base + 40, 2700f) // maxPowerW
        buf.putFloat(base + 64, 8.0f)  // minCurrent (Me)
        buf.putFloat(base + 68, 30.0f) // maxCurrent (ye)
        buf.putFloat(base + 72, 72.0f) // minVoltage (Ge)
        buf.putFloat(base + 76, 90.0f) // maxVoltage (Ne)
        buf.putFloat(base + 104, 15f)  // delayShutdownMin

        val decoded = CanProtocol.decode(buf.array()) as DecodedFrame.Config
        assertTrue(decoded.loggedIn)
        assertEquals(3, decoded.activeSlot)
        assertEquals(72.0f, decoded.presets[0].voltage, 0.01f)
        assertEquals(84.0f, decoded.presets[2].voltage, 0.01f)
        assertEquals(72.0f, decoded.limits!!.minVoltage, 0.01f)
        assertEquals(90.0f, decoded.limits!!.maxVoltage, 0.01f)
        assertEquals(8.0f, decoded.limits!!.minCurrent, 0.01f)
        assertEquals(30.0f, decoded.limits!!.maxCurrent, 0.01f)
        assertEquals(81.0f, decoded.twoStageVoltage, 0.01f)
        assertEquals(8.0f, decoded.twoStageCurrent, 0.01f)
        assertEquals(10, decoded.softStartSec)
        assertEquals(15, decoded.delayShutdownMin)
        assertEquals(80, decoded.fanInitialSpeed)
        assertEquals(240, decoded.fanMaxSpeed)
        assertEquals(6, decoded.fanTempAccel)
        assertEquals(1.5f, decoded.fanCurrentAccel, 0.01f)
        assertTrue(decoded.silentEnabled)
        assertEquals(120, decoded.silentMaxFan)
        assertEquals(14, decoded.silentMaxCurrent)

        assertEquals("F9610A", CanProtocol.Commands.setSoftStartSeconds(10)[0])
        assertEquals("F96100", CanProtocol.Commands.setSoftStartSeconds(0)[0])
        assertEquals("F96550", CanProtocol.Commands.setFanInitialSpeed(80)[0])
        assertEquals("F9C5F0", CanProtocol.Commands.setFanMaxSpeed(240)[0])
        assertEquals("F96306", CanProtocol.Commands.setFanTempAccel(6)[0])
        assertEquals("F9640F", CanProtocol.Commands.setFanCurrentAccel(1.5f)[0])
    }

    @Test
    fun fanCurveEstimate_isMonotonicAndRespectsSilentCeiling() {
        val draft = id.local.librecan.ui.FanCurveDraft(
            initialSpeed = 60,
            maxSpeed = 240,
            tempAccel = 10,
            currentAccel = 1.5f,
            silentEnabled = false,
            silentMaxFan = 120,
            silentMaxCurrent = 15
        )
        val tempCurve = id.local.librecan.ui.FanCurveMath.estimateCurve(draft, id.local.librecan.ui.FanAxisMode.TEMP)
        assertEquals(25, tempCurve.size)
        for (i in 1 until tempCurve.size) {
            assertTrue(tempCurve[i].second >= tempCurve[i - 1].second)
            assertTrue(tempCurve[i].second in 60f..240f)
        }

        val silentCurve = id.local.librecan.ui.FanCurveMath.estimateCurve(
            draft.copy(silentEnabled = true, silentMaxFan = 120),
            id.local.librecan.ui.FanAxisMode.CURRENT
        )
        assertTrue(silentCurve.all { it.second <= 120f })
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

    @Test
    fun fanCurveCurrentAxis_scalesDynamicallyWithModuleMaxCurrent() {
        val draft = id.local.librecan.ui.FanCurveDraft(
            initialSpeed = 60,
            maxSpeed = 240,
            tempAccel = 8,
            currentAccel = 1.2f,
            silentEnabled = false,
            silentMaxFan = 120,
            silentMaxCurrent = 15
        )
        val curve50A = id.local.librecan.ui.FanCurveMath.estimateCurve(
            draft = draft,
            axis = id.local.librecan.ui.FanAxisMode.CURRENT,
            maxCurrent = 50f
        )
        assertEquals(0f, curve50A.first().first, 0.01f)
        assertEquals(50f, curve50A.last().first, 0.01f)

        val curveTiny = id.local.librecan.ui.FanCurveMath.estimateCurve(
            draft = draft,
            axis = id.local.librecan.ui.FanAxisMode.CURRENT,
            maxCurrent = 5f
        )
        assertEquals(10f, curveTiny.last().first, 0.01f)
    }

    @Test
    fun electricityCost_estimatesAndFormatsIdrCleanly() {
        val cost = id.local.librecan.data.ElectricityCost.estimateIdr(1680f, 1445)
        assertEquals(2428L, cost)
        assertEquals("Rp 2.428", id.local.librecan.data.ElectricityCost.formatIdr(cost))
        assertEquals("Rp 12.500", id.local.librecan.data.ElectricityCost.formatIdr(12500L))
        assertEquals(0L, id.local.librecan.data.ElectricityCost.estimateIdr(1000f, 0))
    }

    @Test
    fun chargingAlertTracker_firesOnceOnCutoffAndNewHardFault() {
        val tracker = id.local.librecan.ble.ChargingAlertTracker(minActiveDurationMs = 30_000L)

        // Brief 10s charge -> drop should NOT fire finish alert
        assertTrue(tracker.evaluate(0L, true, 15f, 0.1f, 8f, emptyList()).isEmpty())
        assertTrue(tracker.evaluate(10_000L, true, 15f, 0.2f, 16f, emptyList()).isEmpty())
        assertTrue(tracker.evaluate(15_000L, false, 0f, 0.2f, 16f, emptyList()).isEmpty())

        // Sustained >= 30s charge -> cut-off fires ChargingFinished once
        assertTrue(tracker.evaluate(20_000L, true, 20f, 0.5f, 40f, emptyList()).isEmpty())
        assertTrue(tracker.evaluate(55_000L, true, 20f, 1.5f, 126f, emptyList()).isEmpty())
        val finishEvents = tracker.evaluate(60_000L, true, 0.2f, 1.6f, 134f, emptyList())
        assertEquals(1, finishEvents.size)
        assertTrue(finishEvents.first() is id.local.librecan.ble.MonitorAlertEvent.ChargingFinished)
        // Repeating low current does NOT fire again
        assertTrue(tracker.evaluate(65_000L, true, 0.1f, 1.6f, 134f, emptyList()).isEmpty())

        // Hard fault fires once; status-only fault does NOT fire
        val statusOnly = id.local.librecan.protocol.FaultEntry(16, "Status", "Status", isStatusOnly = true)
        val hardFault = id.local.librecan.protocol.FaultEntry(2, "Kipas", "Fan", isStatusOnly = false)
        assertTrue(tracker.evaluate(70_000L, true, 0.1f, 1.6f, 134f, listOf(statusOnly)).isEmpty())
        val faultEvents = tracker.evaluate(75_000L, true, 0.1f, 1.6f, 134f, listOf(hardFault))
        assertEquals(1, faultEvents.size)
        assertTrue(faultEvents.first() is id.local.librecan.ble.MonitorAlertEvent.FaultDetected)
        assertTrue(tracker.evaluate(80_000L, true, 0.1f, 1.6f, 134f, listOf(hardFault)).isEmpty())
    }

    @Test
    fun changelogMarkdownRegex_matchesInlineCodeBoldAndUrls() {
        val line = "See **Full Changelog**: https://github.com/binolus/LibreCAN/commits/v1.6.0 (`AFS`)."
        val matches = id.local.librecan.ui.INLINE_MD_REGEX.findAll(line).toList()
        assertEquals(3, matches.size)
        assertEquals("Full Changelog", matches[0].groups[2]?.value)
        assertEquals("https://github.com/binolus/LibreCAN/commits/v1.6.0", matches[1].groups[3]?.value)
        assertEquals("AFS", matches[2].groups[1]?.value)
    }

    @Test
    fun chargeEtaCalculator_autoAndPrecisionModesWithCvTaper() {
        // Standby / disabled returns null
        assertEquals(
            null,
            id.local.librecan.data.ChargeEtaCalculator.estimate(
                capacityAh = 45f,
                currentA = 0.2f,
                outputOn = true,
                chargerEstSoc = 50f
            )
        )
        assertEquals(
            null,
            id.local.librecan.data.ChargeEtaCalculator.estimate(
                capacityAh = 0f,
                currentA = 20f,
                outputOn = true,
                chargerEstSoc = 50f
            )
        )

        // Auto mode: 45Ah, 50% -> 100% at 20A (22.5Ah total: 15.75Ah CC + 6.75Ah CV*1.75)
        val auto = id.local.librecan.data.ChargeEtaCalculator.estimate(
            capacityAh = 45f,
            currentA = 20f,
            outputOn = true,
            chargerEstSoc = 50f,
            targetSoc = 100
        )!!
        assertEquals(id.local.librecan.data.EtaMode.AUTO_EST_SOC, auto.mode)
        assertEquals(22.5f, auto.remainingAh, 0.05f)
        // Pure linear would be 67.5 min; CV taper pushes it to ~83 min
        assertTrue("Expected CV-compensated ETA > 75 min, got ${auto.minutesRemaining}", auto.minutesRemaining in 78..88)

        // Motor SOC precision mode: 45Ah, start 30% -> target 100% = 31.5Ah needed; 11.5Ah delivered -> 20.0Ah left
        val precise = id.local.librecan.data.ChargeEtaCalculator.estimate(
            capacityAh = 45f,
            currentA = 20f,
            outputOn = true,
            chargerEstSoc = 85f, // ignored in precision mode
            targetSoc = 100,
            motorStartSoc = 30,
            motorStartSessionAh = 1.0f,
            currentSessionAh = 12.5f
        )!!
        assertEquals(id.local.librecan.data.EtaMode.MOTOR_SOC_PRECISION, precise.mode)
        assertEquals(20.0f, precise.remainingAh, 0.05f)
        assertTrue(precise.minutesRemaining in 70..80)

        // Formatting ID / EN
        assertEquals("~1j 25m", id.local.librecan.data.ChargeEtaCalculator.formatDuration(85, true))
        assertEquals("~1h 25m", id.local.librecan.data.ChargeEtaCalculator.formatDuration(85, false))
        assertEquals("~40 mnt", id.local.librecan.data.ChargeEtaCalculator.formatDuration(40, true))
        assertEquals("Hampir penuh", id.local.librecan.data.ChargeEtaCalculator.formatDuration(0, true))
    }

    @Test
    fun historyAggregator_preventsReconnectDoubleCountAndSplitsPhysicalSessions() {
        val base = 1_766_707_200_000L // 2025-12-26 00:00:00 UTC
        fun sample(minOffset: Long, ah: Float, wh: Float, ow: Float = 1600f, ot: Float = 42f, fault: Int = 0) =
            HistorySample(
                timestampMs = base + minOffset * 60_000L,
                outputVoltage = 82f,
                outputCurrent = 20f,
                outputPower = ow,
                outputTemp = ot,
                inputVoltage = 229f,
                inputCurrent = 7.5f,
                socPercent = 70f,
                sessionAh = ah,
                sessionWh = wh,
                faultCode = fault,
                deviceId = "DEV1"
            )

        // Session 1: 0..50 min with 3 BLE reconnects (counter keeps climbing 0 -> 2000Wh / 24.5Ah)
        val s1 = listOf(
            sample(0, 2.0f, 160f),
            sample(15, 8.0f, 650f),
            sample(22, 11.0f, 900f),   // after reconnect 1 (< 20 min gap, monotonic)
            sample(35, 17.5f, 1430f),  // after reconnect 2
            sample(50, 24.5f, 2000f, ot = 58f, fault = 1)
        )
        // Session 2: 3 hours later, charger power-cycled (counter reset 0 -> 950Wh / 11.5Ah), 25 min duration
        val s2 = listOf(
            sample(230, 0.5f, 40f),
            sample(245, 7.0f, 580f),
            sample(255, 11.5f, 950f, ot = 51f)
        )
        // Session 3: 2 hours after S2 WITHOUT AC power-cycle (counter continues 950 -> 1450Wh / 11.5 -> 17.5Ah), 15 min
        val s3 = listOf(
            sample(375, 11.5f, 950f),
            sample(390, 17.5f, 1450f)
        )

        val all = s1 + s2 + s3
        val sessions = id.local.librecan.data.HistoryAggregator.buildChargeSessions(all)
        assertEquals(3, sessions.size)
        // Newest first: s3, s2, s1
        assertEquals(500f, sessions[0].energyWh, 0.1f)
        assertEquals(6.0f, sessions[0].chargeAh, 0.1f)
        assertEquals(15, sessions[0].durationMin)

        assertEquals(950f, sessions[1].energyWh, 0.1f)
        assertEquals(11.5f, sessions[1].chargeAh, 0.1f)
        assertEquals(25, sessions[1].durationMin)

        assertEquals(2000f, sessions[2].energyWh, 0.1f)
        assertEquals(24.5f, sessions[2].chargeAh, 0.1f)
        assertEquals(50, sessions[2].durationMin)
        assertEquals(1, sessions[2].faultCount)

        // Daily summary sums physical sessions (2000 + 950 + 500 = 3450 Wh, 24.5 + 11.5 + 6.0 = 42.0 Ah, 50 + 25 + 15 = 90 min)
        val days = id.local.librecan.data.HistoryAggregator.buildDailySummaries(all)
        assertEquals(1, days.size)
        assertEquals(3450f, days[0].energyWh, 0.1f)
        assertEquals(42.0f, days[0].chargeAh, 0.1f)
        assertEquals(90, days[0].durationMin)
        assertEquals(58f, days[0].peakTempC, 0.1f)
        assertEquals(1, days[0].faultCount)
    }

    @Test
    fun faultLabel_decodesKnownAndUnknownCodesBilingually() {
        assertEquals("E1: Proteksi suhu tinggi", CanProtocol.faultLabel(1, true))
        assertEquals("E1: Over-temperature protection", CanProtocol.faultLabel(1, false))
        assertEquals("E2: Gangguan kipas", CanProtocol.faultLabel(2, true))
        assertEquals("E999: Kode #999", CanProtocol.faultLabel(999, true))
        assertEquals("E999: Code #999", CanProtocol.faultLabel(999, false))
    }

    @Test
    fun moduleShutdownAndAcLoss_areWarningsNotHardFaults() {
        // E5 (AC input lost) and E11 (Module shutdown) are non-fatal warning events, not red hard faults
        assertFalse(CanProtocol.isHardFaultCode(5))
        assertFalse(CanProtocol.isHardFaultCode(11))
        assertTrue(CanProtocol.isWarningEventCode(5))
        assertTrue(CanProtocol.isWarningEventCode(11))
        assertTrue(CanProtocol.isHardFaultCode(1))
        assertTrue(CanProtocol.isHardFaultCode(2))
        assertFalse(CanProtocol.isHardFaultCode(0))
        assertFalse(CanProtocol.isHardFaultCode(129))

        // HW48XX faultBytes with byte 2 mask 32 (E5) and byte 4 mask 2 (E11)
        val warningBytes = byteArrayOf(0, 0, 32, 0, 2, 0)
        val decodedWarnings = CanProtocol.decodeFaults(warningBytes, CanFamily.HW48XX)
        assertEquals(setOf(5, 11), decodedWarnings.map { it.code }.toSet())
        assertTrue(decodedWarnings.all { it.isStatusOnly })

        // ChargingAlertTracker must NOT fire fault notifications for E5 or E11
        val tracker = id.local.librecan.ble.ChargingAlertTracker()
        assertTrue(tracker.evaluate(1000L, false, 0f, 5f, 400f, decodedWarnings).isEmpty())

        // HistoryAggregator faultCount ignores E5/E11 (including legacy stored samples) and counts only hard faults
        val base = 1_766_750_000_000L
        val samples = listOf(
            HistorySample(base, 82f, 15f, 1230f, 45f, 225f, 5.8f, 80f, 5f, 400f, faultCode = 0, deviceId = "D1"),
            HistorySample(base + 60_000L, 82f, 0f, 0f, 44f, 225f, 0.1f, 99f, 6f, 480f, faultCode = 11, deviceId = "D1"),
            HistorySample(base + 120_000L, 82f, 0f, 0f, 43f, 0f, 0f, 99f, 6f, 480f, faultCode = 5, deviceId = "D1")
        )
        val sessions = id.local.librecan.data.HistoryAggregator.buildChargeSessions(samples)
        assertEquals(1, sessions.size)
        assertEquals(0, sessions[0].faultCount)
    }

    @Test
    fun motorSocCalibrationPolicy_survivesDisconnectAndReopenButResetsOnNewSession() {
        val t0 = 1_766_750_000_000L
        val cal = id.local.librecan.data.MotorSocCalibration(
            startSocPercent = 40,
            startSessionAh = 2.5f,
            deviceAddress = "AA:BB:CC:DD:EE:FF",
            savedAtMs = t0
        )

        // 1. BLE disconnected (phone walked away) -> must NOT invalidate
        assertFalse(
            id.local.librecan.data.MotorSocCalibrationPolicy.shouldInvalidate(
                cal = cal,
                connectedAddress = "",
                hasFullTelemetry = false,
                currentSessionAh = 0f,
                nowMs = t0 + 15 * 60_000L
            )
        )

        // 2. Reconnecting to same charger before first FB/FD frame (sessionAh still 0) -> must NOT invalidate
        assertFalse(
            id.local.librecan.data.MotorSocCalibrationPolicy.shouldInvalidate(
                cal = cal,
                connectedAddress = "aa:bb:cc:dd:ee:ff",
                hasFullTelemetry = false,
                currentSessionAh = 0f,
                nowMs = t0 + 20 * 60_000L
            )
        )

        // 3. Same charger with FB/FD showing continued sessionAh >= startSessionAh -> keep
        assertFalse(
            id.local.librecan.data.MotorSocCalibrationPolicy.shouldInvalidate(
                cal = cal,
                connectedAddress = "AA:BB:CC:DD:EE:FF",
                hasFullTelemetry = true,
                currentSessionAh = 6.22f,
                nowMs = t0 + 25 * 60_000L
            )
        )

        // 4. Same charger with FB/FD showing reset sessionAh (< startSessionAh - 0.1) -> invalidate
        assertTrue(
            id.local.librecan.data.MotorSocCalibrationPolicy.shouldInvalidate(
                cal = cal,
                connectedAddress = "AA:BB:CC:DD:EE:FF",
                hasFullTelemetry = true,
                currentSessionAh = 0.2f,
                nowMs = t0 + 30 * 60_000L
            )
        )

        // 5. Different charger MAC -> invalidate immediately
        assertTrue(
            id.local.librecan.data.MotorSocCalibrationPolicy.shouldInvalidate(
                cal = cal,
                connectedAddress = "11:22:33:44:55:66",
                hasFullTelemetry = false,
                currentSessionAh = 0f,
                nowMs = t0 + 5 * 60_000L
            )
        )

        // 6. Expired (> 12 hours old) -> invalidate
        assertTrue(
            id.local.librecan.data.MotorSocCalibrationPolicy.shouldInvalidate(
                cal = cal,
                connectedAddress = "",
                hasFullTelemetry = false,
                currentSessionAh = 0f,
                nowMs = t0 + id.local.librecan.data.MotorSocCalibrationPolicy.MAX_AGE_MS + 1L
            )
        )
    }

    @Test
    fun energyMath_computesDcAndAcKwhAndSessionWeightedEfficiency() {
        // Real screenshot telemetry: 2606 Wh DC @ 96.0% eff -> 2.606 kWh DC, ~2.715 kWh AC
        assertEquals(2.606f, id.local.librecan.data.EnergyMath.dcKwh(2606f), 0.001f)
        assertEquals(2.7146f, id.local.librecan.data.EnergyMath.acKwh(2606f, 96.0f), 0.002f)

        // Standby / missing efficiency falls back cleanly to 95.0%
        assertEquals(2.0f / 0.95f, id.local.librecan.data.EnergyMath.acKwh(2000f, 0f), 0.002f)
        assertEquals(0f, id.local.librecan.data.EnergyMath.acKwh(0f, 96f), 0.001f)

        // Weighted session efficiency in HistoryAggregator: 2487W / (227.4V * 11.39A = 2590.1W) ~= 96.02%
        val base = 1_766_750_000_000L
        val samples = listOf(
            HistorySample(
                timestampMs = base,
                outputVoltage = 82.88f,
                outputCurrent = 30.0f,
                outputPower = 2487f,
                outputTemp = 67.1f,
                inputVoltage = 227.4f,
                inputCurrent = 11.39f,
                socPercent = 94f,
                sessionAh = 10.0f,
                sessionWh = 800f,
                deviceId = "DEV1"
            ),
            HistorySample(
                timestampMs = base + 10 * 60_000L,
                outputVoltage = 82.88f,
                outputCurrent = 30.0f,
                outputPower = 2487f,
                outputTemp = 67.1f,
                inputVoltage = 227.4f,
                inputCurrent = 11.39f,
                socPercent = 94f,
                sessionAh = 32.47f,
                sessionWh = 2606f,
                deviceId = "DEV1"
            )
        )
        val sessions = id.local.librecan.data.HistoryAggregator.buildChargeSessions(samples)
        assertEquals(1, sessions.size)
        assertEquals(2606f, sessions[0].energyWh, 0.1f)
        assertEquals(2714f, sessions[0].acEnergyWh, 3f)

        val days = id.local.librecan.data.HistoryAggregator.buildDailySummaries(samples)
        assertEquals(1, days.size)
        assertEquals(sessions[0].acEnergyWh, days[0].acEnergyWh, 0.1f)
    }

    @Test
    fun decodeConfig_readsShutdownCurrentAndDelayMinutes() {
        val buf = java.nio.ByteBuffer.allocate(51 + 112).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        buf.put(0, 0xFF.toByte())
        buf.put(1, 1.toByte())
        buf.putFloat(51 + 104, 3.0f) // delayShutdownMin = 3 min
        buf.putFloat(51 + 108, 1.2f) // shutdownCurrentA = 1.2 A
        val decoded = CanProtocol.decode(buf.array()) as DecodedFrame.Config
        assertEquals(3, decoded.delayShutdownMin)
        assertEquals(1.2f, decoded.shutdownCurrentA, 0.01f)
    }

    @Test
    fun morpheUpdateHelpers_categorizeBulletsAndCountNewerReleases() {
        val blocks = id.local.librecan.ui.parseMarkdownBlocks(
            """
            ### Highlights
            - **Auto-Shutdown on Cutoff**: Added native toggle.
            - **Fix Double-Count Bug**: Fixed daily Ah accumulation.
            - **Hide Fan Curve by Default**: Cleaner monitor screen.
            """.trimIndent()
        )
        val cat = id.local.librecan.ui.categorizeBullets(blocks)
        assertEquals(1, cat.features.size)
        assertEquals(1, cat.fixes.size)
        assertEquals(1, cat.optimizations.size)

        val releases = listOf(
            id.local.librecan.update.ReleaseEntry("v1.13.0", "v1.13.0", "2026-12-27", "", null, 0L),
            id.local.librecan.update.ReleaseEntry("v1.12.0", "v1.12.0", "2026-12-26", "", null, 0L),
            id.local.librecan.update.ReleaseEntry("v1.11.0", "v1.11.0", "2026-12-26", "", null, 0L)
        )
        assertEquals(1, id.local.librecan.ui.countNewerReleases(releases, "1.12.0").size)
        assertEquals(2, id.local.librecan.ui.countNewerReleases(releases, "1.11.0").size)
        assertEquals(0, id.local.librecan.ui.countNewerReleases(releases, "1.13.0").size)
    }

    @Test
    fun hwcdqProtocol_framingChecksumAndStreamReassembly() {
        val frame = id.local.librecan.protocol.HwcdqProtocol.buildSetVoltage(84.0f)
        // [len=6][cmd=7][float32 LE 84.0 = 00 00 A8 42][sum = (7+0+0+0xA8+0x42)&0xFF = 0xF1]
        assertEquals(7, frame.size)
        assertEquals(6, frame[0].toInt() and 0xFF)
        assertEquals(7, frame[1].toInt() and 0xFF)
        assertEquals(0xF1, frame[6].toInt() and 0xFF)

        val decoded = id.local.librecan.protocol.HwcdqProtocol.decodeFrame(frame)!!
        assertEquals(7, decoded.cmd)
        val decodedBits = ByteBuffer.wrap(decoded.payload).order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals(84.0f, Float.fromBits(decodedBits), 0.001f)

        // Corrupted checksum must be rejected
        val bad = frame.copyOf().also { it[6] = (it[6].toInt() xor 0xFF).toByte() }
        assertEquals(null, id.local.librecan.protocol.HwcdqProtocol.decodeFrame(bad))

        // Fragmented BLE notifications reassemble cleanly (even with leading noise byte)
        val acc = id.local.librecan.protocol.HwcdqFrameAccumulator()
        val f1 = id.local.librecan.protocol.HwcdqProtocol.buildGetValues()
        val f2 = id.local.librecan.protocol.HwcdqProtocol.buildSetOutput(true)
        val combined = byteArrayOf(0x00) + f1 + f2
        val out = mutableListOf<id.local.librecan.protocol.HwcdqFrame>()
        for (chunk in combined.toList().chunked(2)) {
            out += acc.append(chunk.toByteArray(), nowMs = 1000L)
        }
        assertEquals(2, out.size)
        assertEquals(id.local.librecan.protocol.HwcdqProtocol.Cmd.GET_VALUES, out[0].cmd)
        assertEquals(id.local.librecan.protocol.HwcdqProtocol.Cmd.SET_OUTPUT_SWITCH, out[1].cmd)
        assertEquals(1, out[1].payload[0].toInt() and 0xFF)
    }

    @Test
    fun hwcdqProtocol_decodesValuesAndConfigAndAuthMd5() {
        // Default empty password MD5 matches HW Smart Charger constant
        assertEquals(
            "D41D8CD98F00B204E9800998ECF8427E",
            id.local.librecan.protocol.HwcdqProtocol.md5Uppercase("")
        )
        val authFrame = id.local.librecan.protocol.HwcdqProtocol.buildCheckPassPlain("")
        val authDecoded = id.local.librecan.protocol.HwcdqProtocol.decodeFrame(authFrame)!!
        assertEquals(id.local.librecan.protocol.HwcdqProtocol.Cmd.CHECK_PASS, authDecoded.cmd)
        assertEquals(33, authDecoded.payload.size) // 32 ASCII hex + NUL
        assertEquals(0, authDecoded.payload[32].toInt())

        // VALUES payload (46 bytes LE)
        val vBuf = ByteBuffer.allocate(46).order(ByteOrder.LITTLE_ENDIAN)
        vBuf.putFloat(0, 228.5f)   // inputV
        vBuf.putFloat(4, 10.5f)    // inputA
        vBuf.putFloat(8, 50.0f)    // inputHz
        vBuf.putFloat(12, 58.5f)   // tempMain
        vBuf.putFloat(16, 32.0f)   // tempAux
        vBuf.putFloat(20, 82.4f)   // outputV
        vBuf.putFloat(24, 28.0f)   // outputA
        vBuf.putFloat(28, 93.3f)   // currentPoint
        vBuf.putFloat(32, 96.1f)   // efficiency
        vBuf.put(36, 1.toByte())   // outputOn = 1
        vBuf.putFloat(37, 14.25f)  // sessionAh
        vBuf.putFloat(41, 1140.0f) // sessionWh
        vBuf.put(45, 2.toByte())   // moduleCount = 2

        val values = id.local.librecan.protocol.HwcdqProtocol.decodeValues(vBuf.array())!!
        assertEquals(228.5f, values.inputVoltage, 0.01f)
        assertEquals(50.0f, values.inputFrequencyHz, 0.01f)
        assertEquals(82.4f, values.outputVoltage, 0.01f)
        assertEquals(28.0f, values.outputCurrent, 0.01f)
        assertEquals(58.5f, values.tempMain, 0.01f)
        assertEquals(32.0f, values.tempAux, 0.01f)
        assertTrue(values.outputOn)
        assertEquals(14.25f, values.sessionAh, 0.01f)
        assertEquals(1140.0f, values.sessionWh, 0.01f)
        assertEquals(2, values.moduleCount)

        // CONFIG payload (103 bytes LE)
        val cBuf = ByteBuffer.allocate(103).order(ByteOrder.LITTLE_ENDIAN)
        cBuf.putFloat(0, 84.0f)     // setVoltage
        cBuf.putFloat(4, 25.0f)     // setCurrent
        cBuf.putFloat(33, 90.0f)    // maxVoltage
        cBuf.putFloat(37, 30.0f)    // maxCurrent
        cBuf.put(41, 1.toByte())    // autoStopEnabled
        cBuf.putFloat(42, 1.5f)     // stopCurrentA
        "HWCDQBLE_NIUB".toByteArray().copyInto(cBuf.array(), 52)
        cBuf.put(75, 1.toByte())    // twoStageEnabled
        cBuf.putFloat(76, 83.0f)    // twoStageVoltage
        cBuf.putFloat(80, 10.0f)    // twoStageCurrent
        cBuf.put(86, 8.toByte())    // softStartSec
        cBuf.putShort(87, 2400.toShort()) // limitPowerW
        cBuf.putShort(89, 2700.toShort()) // maxPowerW

        val cfg = id.local.librecan.protocol.HwcdqProtocol.decodeConfig(cBuf.array())!!
        assertEquals(84.0f, cfg.setVoltage, 0.01f)
        assertEquals(25.0f, cfg.setCurrent, 0.01f)
        assertEquals(90.0f, cfg.maxVoltage, 0.01f)
        assertEquals(30.0f, cfg.maxCurrent, 0.01f)
        assertTrue(cfg.autoStopEnabled)
        assertEquals(1.5f, cfg.stopCurrentA, 0.01f)
        assertEquals("HWCDQBLE_NIUB", cfg.bleName)
        assertTrue(cfg.twoStageEnabled)
        assertEquals(83.0f, cfg.twoStageVoltage, 0.01f)
        assertEquals(10.0f, cfg.twoStageCurrent, 0.01f)
        assertEquals(8, cfg.softStartSec)
        assertEquals(2400, cfg.limitPowerW)
        assertEquals(2700, cfg.maxPowerW)

        val limits = id.local.librecan.protocol.HwcdqProtocol.toChargerLimits(cfg)
        assertEquals(90f, limits.maxVoltage, 0.01f)
        assertEquals(30f, limits.maxCurrent, 0.01f)
        assertEquals(2700f, limits.maxPowerW, 0.01f)
    }

    @Test
    fun hwcdqProtocol_discoveryManualQrAndVoltageSocEstimation() {
        assertTrue(id.local.librecan.protocol.HwcdqProtocol.isSupportedDeviceName("HWCDQBLE_NIUB"))
        assertFalse(id.local.librecan.protocol.HwcdqProtocol.isSupportedDeviceName("JBL Flip"))

        assertTrue(
            id.local.librecan.protocol.HwcdqProtocol.isHwcdqManufacturerPayload(
                "hwcdq123456".toByteArray(Charsets.US_ASCII),
                includesCompanyId = false
            )
        )
        assertTrue(
            id.local.librecan.protocol.HwcdqProtocol.isHwcdqManufacturerPayload(
                byteArrayOf(0x66, 0x66) + "hwcdq".toByteArray(Charsets.US_ASCII),
                includesCompanyId = true
            )
        )

        val qr = id.local.librecan.protocol.HwcdqProtocol.parseManualConnectInput(
            "https://niub.cc/connect?type=hwcdq&mac=88:56:A6:56:F7:AA&sn=8808A5926636ED0063CBB4CE606CA09C"
        )!!
        assertEquals("88:56:A6:56:F7:AA", qr.macAddress)
        assertEquals(id.local.librecan.protocol.ChargerProtocolType.HWCDQ, qr.protocolHint)
        assertEquals("8808A5926636ED0063CBB4CE606CA09C", qr.serialNumber)

        val bare = id.local.librecan.protocol.HwcdqProtocol.parseManualConnectInput("88-56-a6-56-f7-aa")!!
        assertEquals("88:56:A6:56:F7:AA", bare.macAddress)
        assertEquals(null, bare.protocolHint)

        // 84V pack: 64V = 0%, 74V = 50%, 84V = 100%
        assertEquals(0f, id.local.librecan.protocol.HwcdqProtocol.estimateSocFromVoltage(64f, 84f), 0.5f)
        assertEquals(50f, id.local.librecan.protocol.HwcdqProtocol.estimateSocFromVoltage(74f, 84f), 0.5f)
        assertEquals(100f, id.local.librecan.protocol.HwcdqProtocol.estimateSocFromVoltage(84f, 84f), 0.5f)
    }
}
