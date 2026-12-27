package id.local.librecan.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import id.local.librecan.data.ChargeSessionSummary
import id.local.librecan.data.DailySummary
import id.local.librecan.data.HistorySample
import id.local.librecan.data.HourlySummary
import id.local.librecan.data.LocalHistoryCsv
import id.local.librecan.data.TelemetryDb
import id.local.librecan.protocol.BleUuids
import id.local.librecan.protocol.CanProtocol
import id.local.librecan.protocol.ChargerTelemetry
import id.local.librecan.protocol.ConfigState
import id.local.librecan.protocol.DecodedFrame
import id.local.librecan.protocol.DeviceInfo
import id.local.librecan.protocol.FaultEntry
import id.local.librecan.protocol.PresetSlot
import id.local.librecan.ui.FanCurveDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

data class RawFrameRecord(
    val timestampMs: Long,
    val length: Int,
    val hex: String
)

data class ScannedDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val lastSeenMs: Long,
    val supported: Boolean
)

enum class ConnectionState { DISCONNECTED, CONNECTING, READY }

data class AppUiState(
    val scanning: Boolean = false,
    val scanError: String? = null,
    val devices: List<ScannedDevice> = emptyList(),
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val connectedName: String = "",
    val connectedAddress: String = "",
    val deviceAlias: String = "",
    val presetLabels: Map<Int, String> = emptyMap(),
    val connectionError: String? = null,
    val deviceInfo: DeviceInfo = DeviceInfo(),
    val telemetry: ChargerTelemetry = ChargerTelemetry(),
    val hasFullTelemetry: Boolean = false,
    val config: ConfigState = ConfigState(),
    val activeFaults: List<FaultEntry> = emptyList(),
    val readOnlyLock: Boolean = true,
    val powerLimitW: Float = 2700f,
    val history: List<HistorySample> = emptyList(),
    val dailySummaries: List<DailySummary> = emptyList(),
    val chargeSessions: List<ChargeSessionSummary> = emptyList(),
    val rawFrameCount: Int = 0,
    val lastLog: String = ""
) {
    val displayName: String get() = deviceAlias.ifBlank { connectedName }
}

class BleManager(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val pinPrefs = context.getSharedPreferences("librecan_pins", Context.MODE_PRIVATE)
    private val appPrefs = context.getSharedPreferences("librecan_prefs", Context.MODE_PRIVATE)
    private val labelPrefs = context.getSharedPreferences("librecan_labels", Context.MODE_PRIVATE)
    private val telemetryDb = TelemetryDb(context)
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private var autoLoginSent = false
    private var lastInfoWasFe = true
    private var currentSessionId = System.currentTimeMillis()
    private var lastDbSaveMs = 0L
    private var lastSavedFaultCode = 0
    private var powerLimitSyncedThisSession = false
    private var userManuallyDisconnected = false
    private val rawFrames = ArrayDeque<RawFrameRecord>()

    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    init {
        val retentionDays = appPrefs.getInt("retention_days", 30)
        runCatching { telemetryDb.pruneOlderThanDays(retentionDays) }
        refreshDailySummaries()
    }

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private val txQueue = ArrayDeque<ByteArray>()
    private var txRunning = false
    private var lastSampleMs = 0L

    private val deviceMap = linkedMapOf<String, ScannedDevice>()

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = result.scanRecord?.deviceName ?: device.name ?: return
            if (name.isBlank()) return
            val supported = CanProtocol.isSupportedDeviceName(name)
            deviceMap[device.address] = ScannedDevice(
                name = name,
                address = device.address,
                rssi = result.rssi,
                lastSeenMs = System.currentTimeMillis(),
                supported = supported
            )
            publishDevices()
        }

        override fun onScanFailed(errorCode: Int) {
            _state.update { it.copy(scanning = false, scanError = "BLE scan error ($errorCode)") }
        }
    }

    private fun publishDevices() {
        val now = System.currentTimeMillis()
        deviceMap.entries.removeAll { now - it.value.lastSeenMs > 12_000L }
        val sorted = deviceMap.values.sortedWith(
            compareByDescending<ScannedDevice> { it.supported }.thenByDescending { it.rssi }
        )
        _state.update { it.copy(devices = sorted) }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                log("GATT connected, requesting MTU ${BleUuids.REQUESTED_MTU}")
                gatt.requestMtu(BleUuids.REQUESTED_MTU)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                log("GATT disconnected (status=$status)")
                cleanupGatt()
                _state.update {
                    it.copy(
                        connectionState = ConnectionState.DISCONNECTED,
                        hasFullTelemetry = false,
                        connectionError = if (status != BluetoothGatt.GATT_SUCCESS) {
                            "Disconnected (status $status)"
                        } else null
                    )
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            log("MTU=$mtu (status=$status), discovering services")
            gatt.discoverServices()
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _state.update {
                    it.copy(
                        connectionState = ConnectionState.DISCONNECTED,
                        connectionError = "Service discovery failed ($status)"
                    )
                }
                cleanupGatt()
                return
            }
            val service = gatt.getService(BleUuids.SERVICE_FULL)
                ?: gatt.getService(BleUuids.SERVICE_SHORT)
            if (service == null) {
                _state.update {
                    it.copy(
                        connectionState = ConnectionState.DISCONNECTED,
                        connectionError = "Service 0xFFF0 not found"
                    )
                }
                cleanupGatt()
                return
            }
            val wr = service.getCharacteristic(BleUuids.WRITE_CHAR)
            val rd = service.getCharacteristic(BleUuids.NOTIFY_CHAR)
            if (wr == null || rd == null) {
                _state.update {
                    it.copy(
                        connectionState = ConnectionState.DISCONNECTED,
                        connectionError = "Characteristics FFF1/FFF2 not found"
                    )
                }
                cleanupGatt()
                return
            }
            writeChar = wr
            gatt.setCharacteristicNotification(rd, true)
            val descriptor = rd.getDescriptor(BleUuids.CCCD)
            if (descriptor != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                } else {
                    @Suppress("DEPRECATION")
                    descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(descriptor)
                }
            } else {
                onReadyHandshake()
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            onReadyHandshake()
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleIncoming(value)
        }

        @Deprecated("Legacy API < 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: return
            handleIncoming(value)
        }
    }

    private fun onReadyHandshake() {
        autoLoginSent = false
        _state.update { it.copy(connectionState = ConnectionState.READY, connectionError = null) }
        log("BLE ready, sending A0EE + EE")
        enqueueHex(CanProtocol.Commands.HANDSHAKE_AUTH)
        enqueueHex(CanProtocol.Commands.QUERY_INFO)
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val bt = adapter
        if (bt == null || !bt.isEnabled) {
            _state.update { it.copy(scanning = false, scanError = "Bluetooth off") }
            return
        }
        stopScan()
        deviceMap.clear()
        _state.update { it.copy(scanning = true, scanError = null, devices = emptyList()) }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        try {
            bt.bluetoothLeScanner?.startScan(null, settings, scanCallback)
            mainHandler.postDelayed({
                if (_state.value.scanning) stopScan()
            }, 15_000L)
        } catch (e: Exception) {
            _state.update { it.copy(scanning = false, scanError = e.message ?: "Scan failed") }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        try {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {
        }
        _state.update { it.copy(scanning = false) }
    }

    @SuppressLint("MissingPermission")
    fun connect(device: ScannedDevice) {
        stopScan()
        cleanupGatt()
        val btDevice = adapter?.getRemoteDevice(device.address)
        if (btDevice == null) {
            _state.update { it.copy(connectionError = "Device not available") }
            return
        }
        val defaultLocked = appPrefs.getBoolean("default_readonly", true)
        userManuallyDisconnected = false
        powerLimitSyncedThisSession = false
        currentSessionId = System.currentTimeMillis()
        lastDbSaveMs = 0L
        lastSavedFaultCode = 0
        appPrefs.edit()
            .putString("last_device_mac", device.address)
            .putString("last_device_name", device.name)
            .apply()
        val alias = getDeviceAlias(device.address)
        val presetsMap = loadPresetLabels(device.address)
        _state.update {
            it.copy(
                connectionState = ConnectionState.CONNECTING,
                hasFullTelemetry = false,
                connectedName = device.name,
                connectedAddress = device.address,
                deviceAlias = alias,
                presetLabels = presetsMap,
                connectionError = null,
                history = emptyList(),
                activeFaults = emptyList(),
                readOnlyLock = defaultLocked
            )
        }
        gatt = btDevice.connectGatt(context, false, gattCallback, android.bluetooth.BluetoothDevice.TRANSPORT_LE)
        if (appPrefs.getBoolean("bg_monitor", false)) {
            MonitorForegroundService.start(context)
        }
    }

    @SuppressLint("MissingPermission")
    fun tryAutoReconnect(): Boolean {
        if (userManuallyDisconnected) return false
        if (!appPrefs.getBoolean("auto_reconnect", false)) return false
        if (_state.value.connectionState != ConnectionState.DISCONNECTED) return false
        val bt = adapter ?: return false
        if (!bt.isEnabled) return false
        val mac = appPrefs.getString("last_device_mac", null)?.takeIf { it.isNotBlank() } ?: return false
        val name = appPrefs.getString("last_device_name", mac) ?: mac
        connect(
            ScannedDevice(
                name = name,
                address = mac,
                rssi = 0,
                lastSeenMs = System.currentTimeMillis(),
                supported = true
            )
        )
        return true
    }

    fun syncBackgroundService(enabled: Boolean) {
        appPrefs.edit().putBoolean("bg_monitor", enabled).apply()
        if (enabled && _state.value.connectionState != ConnectionState.DISCONNECTED) {
            MonitorForegroundService.start(context)
        } else if (!enabled) {
            MonitorForegroundService.stop(context)
        }
    }

    fun getDeviceAlias(address: String): String {
        if (address.isBlank()) return ""
        return labelPrefs.getString("alias_${address.uppercase(Locale.US)}", "") ?: ""
    }

    fun setDeviceAlias(address: String, alias: String) {
        if (address.isBlank()) return
        val clean = alias.trim().take(32)
        val key = "alias_${address.uppercase(Locale.US)}"
        labelPrefs.edit().apply {
            if (clean.isEmpty()) remove(key) else putString(key, clean)
        }.apply()
        if (_state.value.connectedAddress.equals(address, ignoreCase = true)) {
            _state.update { it.copy(deviceAlias = clean) }
        }
    }

    private fun loadPresetLabels(address: String): Map<Int, String> {
        if (address.isBlank()) return emptyMap()
        val norm = address.uppercase(Locale.US)
        val map = mutableMapOf<Int, String>()
        for (slot in 1..4) {
            val v = labelPrefs.getString("preset_${norm}_$slot", "") ?: ""
            if (v.isNotBlank()) map[slot] = v
        }
        return map
    }

    fun setPresetLabel(slot: Int, label: String) {
        val addr = _state.value.connectedAddress
        if (addr.isBlank() || slot !in 1..4) return
        val clean = label.trim().take(24)
        val key = "preset_${addr.uppercase(Locale.US)}_$slot"
        labelPrefs.edit().apply {
            if (clean.isEmpty()) remove(key) else putString(key, clean)
        }.apply()
        _state.update { st ->
            val updated = st.presetLabels.toMutableMap()
            if (clean.isEmpty()) updated.remove(slot) else updated[slot] = clean
            st.copy(presetLabels = updated)
        }
    }

    fun buildDiagnosticReport(appVersion: String): String {
        val st = _state.value
        val limits = st.config.limits
        val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("LibreCAN Diagnostics (Offline, No PIN/GPS)")
        sb.appendLine("App: v$appVersion | Android API ${Build.VERSION.SDK_INT} (${Build.MANUFACTURER} ${Build.MODEL})")
        sb.appendLine("State: ${st.connectionState} | Device: ${st.connectedName.ifBlank { "-" }}")
        sb.appendLine("Family: ${st.deviceInfo.canFamily.label} (code=${st.deviceInfo.canType}) | FW: ${"%.2f".format(Locale.US, st.deviceInfo.fwVersion)}")
        sb.appendLine("Limits: ${"%.1f".format(Locale.US, limits.minVoltage)}-${"%.1f".format(Locale.US, limits.maxVoltage)}V | ${"%.1f".format(Locale.US, limits.minCurrent)}-${"%.1f".format(Locale.US, limits.maxCurrent)}A | ${limits.maxPowerW.toInt()}W")
        sb.appendLine("Recent RX Frames (${rawFrames.size}):")
        synchronized(rawFrames) {
            for (rec in rawFrames) {
                sb.appendLine("[${timeFmt.format(Date(rec.timestampMs))}] len=${rec.length} ${rec.hex}")
            }
        }
        return sb.toString().trim()
    }

    fun disconnect() {
        userManuallyDisconnected = true
        cleanupGatt()
        MonitorForegroundService.stop(context)
        _state.update {
            it.copy(
                connectionState = ConnectionState.DISCONNECTED,
                hasFullTelemetry = false,
                connectedName = "",
                connectedAddress = "",
                deviceAlias = "",
                presetLabels = emptyMap(),
                connectionError = null
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun cleanupGatt() {
        txQueue.clear()
        txRunning = false
        writeChar = null
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: Exception) {
        }
        gatt = null
    }

    fun setReadOnlyLock(locked: Boolean) {
        _state.update { it.copy(readOnlyLock = locked) }
    }

    fun clearHistory() {
        runCatching { telemetryDb.deleteAll() }
        _state.update { it.copy(history = emptyList(), dailySummaries = emptyList(), chargeSessions = emptyList()) }
    }

    fun deleteDayHistory(dayKey: String) {
        runCatching { telemetryDb.deleteDay(dayKey) }
        refreshDailySummaries()
    }

    fun deleteSessionHistory(startMs: Long, endMs: Long) {
        runCatching { telemetryDb.deleteRange(startMs, endMs) }
        refreshDailySummaries()
    }

    fun applyRetentionDays(days: Int) {
        appPrefs.edit().putInt("retention_days", days).apply()
        runCatching { telemetryDb.pruneOlderThanDays(days) }
        refreshDailySummaries()
    }

    fun refreshDailySummaries() {
        val all = runCatching { telemetryDb.getAllSamples(limit = 50_000) }.getOrDefault(emptyList())
        val sessions = id.local.librecan.data.HistoryAggregator.buildChargeSessions(all)
        val days = id.local.librecan.data.HistoryAggregator.buildDailySummaries(all)
        _state.update { it.copy(dailySummaries = days, chargeSessions = sessions) }
    }

    fun getHourlySummaries(dayKey: String): List<HourlySummary> =
        runCatching { telemetryDb.getHourlySummaries(dayKey) }.getOrDefault(emptyList())

    fun getSamplesForHour(dayKey: String, hour: Int): List<HistorySample> =
        runCatching { telemetryDb.getSamplesForHour(dayKey, hour) }.getOrDefault(emptyList())

    fun getSamplesInRange(startMs: Long, endMs: Long): List<HistorySample> =
        runCatching { telemetryDb.getSamplesInRange(startMs, endMs) }.getOrDefault(emptyList())

    fun getSamplesForDay(dayKey: String): List<HistorySample> =
        runCatching { telemetryDb.getSamplesForDay(dayKey) }.getOrDefault(emptyList())

    fun getAllStoredSamples(): List<HistorySample> =
        runCatching { telemetryDb.getAllSamples() }.getOrDefault(emptyList())

    fun applyFanCurve(draft: FanCurveDraft): Boolean {
        if (_state.value.readOnlyLock) return false
        val cur = _state.value.config
        if (draft.initialSpeed != cur.fanInitialSpeed) {
            enqueueAll(CanProtocol.Commands.setFanInitialSpeed(draft.initialSpeed))
        }
        if (draft.maxSpeed != cur.fanMaxSpeed) {
            enqueueAll(CanProtocol.Commands.setFanMaxSpeed(draft.maxSpeed))
        }
        if (draft.tempAccel != cur.fanTempAccel) {
            enqueueAll(CanProtocol.Commands.setFanTempAccel(draft.tempAccel))
        }
        if (kotlin.math.abs(draft.currentAccel - cur.fanCurrentAccel) >= 0.05f) {
            enqueueAll(CanProtocol.Commands.setFanCurrentAccel(draft.currentAccel))
        }
        if (draft.silentEnabled != cur.silentEnabled) {
            enqueueAll(CanProtocol.Commands.setSilentMode(draft.silentEnabled))
        }
        if (draft.silentEnabled) {
            if (draft.silentMaxFan != cur.silentMaxFan) {
                enqueueAll(CanProtocol.Commands.setSilentMaxFan(draft.silentMaxFan))
            }
            if (draft.silentMaxCurrent != cur.silentMaxCurrent) {
                enqueueAll(CanProtocol.Commands.setSilentMaxCurrent(draft.silentMaxCurrent))
            }
        }
        _state.update { st ->
            st.copy(
                config = st.config.copy(
                    fanInitialSpeed = draft.initialSpeed,
                    fanMaxSpeed = draft.maxSpeed,
                    fanTempAccel = draft.tempAccel,
                    fanCurrentAccel = draft.currentAccel,
                    silentEnabled = draft.silentEnabled,
                    silentMaxFan = draft.silentMaxFan,
                    silentMaxCurrent = draft.silentMaxCurrent
                )
            )
        }
        return true
    }

    // --- Outgoing control actions (blocked when Read-Only Lock is active) ---

    fun loginDevice(pin: String) {
        val clean = pin.trim()
        if (clean.isEmpty()) return
        val devId = _state.value.deviceInfo.deviceId.uppercase()
        if (devId.isNotEmpty()) {
            pinPrefs.edit().putString(devId, clean).apply()
        }
        val cmd = CanProtocol.Commands.loginPassword(clean, useFF = lastInfoWasFe)
        Log.d("LibreCAN", "Manual login (useFF=$lastInfoWasFe) -> ${cmd.take(2)}*** len=${cmd.length}")
        enqueueHex(cmd)
        enqueueHex(CanProtocol.Commands.POLL_PRESETS_1_2)
    }

    fun setPowerOutput(enable: Boolean): Boolean {
        if (_state.value.readOnlyLock) return false
        enqueueAll(CanProtocol.Commands.setPowerOutput(enable))
        return true
    }

    fun setPreset(slot: Int, voltage: Float, current: Float): Boolean {
        if (_state.value.readOnlyLock) return false
        val limits = _state.value.config.limits
        val v = voltage.coerceIn(limits.minVoltage, limits.maxVoltage)
        val a = current.coerceIn(limits.minCurrent, limits.maxCurrent)
        val s = slot.coerceIn(1, 4)
        enqueueAll(CanProtocol.Commands.setVoltageCurrent(s, v, a))
        // Immediately reflect active selection and re-poll config from charger
        _state.update { st ->
            val updated = st.config.presets.map {
                if (it.index == s) PresetSlot(s, v, a) else it
            }
            st.copy(
                config = st.config.copy(activeSlot = s, presets = updated),
                lastLog = "Sent A80$s ${"%.2f".format(v)}V / ${"%.2f".format(a)}A"
            )
        }
        return true
    }

    fun setPowerLimit(watts: Float): Boolean {
        if (_state.value.readOnlyLock) return false
        val clamped = watts.coerceIn(300f, _state.value.config.limits.maxPowerW)
        enqueueAll(CanProtocol.Commands.setPowerLimit(clamped))
        _state.update { it.copy(powerLimitW = clamped) }
        return true
    }

    fun setTwoStage(enabled: Boolean, voltage: Float, current: Float): Boolean {
        if (_state.value.readOnlyLock) return false
        val limits = _state.value.config.limits
        val v = if (enabled) voltage.coerceIn(limits.minVoltage, limits.maxVoltage) else 0f
        val a = if (enabled) current.coerceIn(limits.minCurrent, limits.maxCurrent) else 0f
        enqueueAll(CanProtocol.Commands.setTwoStage(v, a))
        _state.update {
            it.copy(config = it.config.copy(twoStageVoltage = v, twoStageCurrent = a))
        }
        return true
    }

    fun setSoftStart(seconds: Int): Boolean {
        if (_state.value.readOnlyLock) return false
        val clamped = if (seconds <= 0) 0 else seconds.coerceIn(5, 20)
        enqueueAll(CanProtocol.Commands.setSoftStartSeconds(clamped))
        _state.update { it.copy(config = it.config.copy(softStartSec = clamped)) }
        return true
    }

    fun setDelayShutdown(minutes: Int): Boolean {
        if (_state.value.readOnlyLock) return false
        val m = minutes.coerceIn(0, 600)
        enqueueAll(CanProtocol.Commands.setDelayShutdownMinutes(m))
        _state.update { it.copy(config = it.config.copy(delayShutdownMin = m)) }
        return true
    }

    fun setAutoShutdown(enabled: Boolean, delayMinutes: Int, shutdownCurrentA: Float): Boolean {
        if (_state.value.readOnlyLock) return false
        val m = if (enabled) delayMinutes.coerceIn(1, 600) else 0
        val a = shutdownCurrentA.coerceIn(0f, 10f)
        enqueueAll(CanProtocol.Commands.setDelayShutdownMinutes(m))
        if (enabled) {
            enqueueAll(CanProtocol.Commands.setShutdownCurrent(a))
        }
        _state.update {
            it.copy(
                config = it.config.copy(
                    delayShutdownMin = m,
                    shutdownCurrentA = if (enabled) a else it.config.shutdownCurrentA
                )
            )
        }
        return true
    }

    fun setSilentMode(enabled: Boolean): Boolean {
        if (_state.value.readOnlyLock) return false
        enqueueAll(CanProtocol.Commands.setSilentMode(enabled))
        _state.update { it.copy(config = it.config.copy(silentEnabled = enabled)) }
        return true
    }

    fun setSilentMaxFan(value: Int): Boolean {
        if (_state.value.readOnlyLock) return false
        val clamped = value.coerceIn(50, 200)
        enqueueAll(CanProtocol.Commands.setSilentMaxFan(clamped))
        _state.update { it.copy(config = it.config.copy(silentMaxFan = clamped)) }
        return true
    }

    fun setSilentMaxCurrent(amps: Int): Boolean {
        if (_state.value.readOnlyLock) return false
        val clamped = amps.coerceIn(5, 255)
        enqueueAll(CanProtocol.Commands.setSilentMaxCurrent(clamped))
        _state.update { it.copy(config = it.config.copy(silentMaxCurrent = clamped)) }
        return true
    }

    fun setFanInitialSpeed(value: Int): Boolean {
        if (_state.value.readOnlyLock) return false
        val clamped = value.coerceIn(20, 200)
        enqueueAll(CanProtocol.Commands.setFanInitialSpeed(clamped))
        _state.update { it.copy(config = it.config.copy(fanInitialSpeed = clamped)) }
        return true
    }

    fun setFanMaxSpeed(value: Int): Boolean {
        if (_state.value.readOnlyLock) return false
        val clamped = value.coerceIn(200, 255)
        enqueueAll(CanProtocol.Commands.setFanMaxSpeed(clamped))
        _state.update { it.copy(config = it.config.copy(fanMaxSpeed = clamped)) }
        return true
    }

    fun setFanTempAccel(value: Int): Boolean {
        if (_state.value.readOnlyLock) return false
        val clamped = value.coerceIn(2, 20)
        enqueueAll(CanProtocol.Commands.setFanTempAccel(clamped))
        _state.update { it.copy(config = it.config.copy(fanTempAccel = clamped)) }
        return true
    }

    fun setFanCurrentAccel(value: Float): Boolean {
        if (_state.value.readOnlyLock) return false
        val clamped = value.coerceIn(0.1f, 3.0f)
        enqueueAll(CanProtocol.Commands.setFanCurrentAccel(clamped))
        _state.update { it.copy(config = it.config.copy(fanCurrentAccel = clamped)) }
        return true
    }

    fun pollConfig() {
        if (_state.value.connectionState == ConnectionState.READY) {
            enqueueHex(CanProtocol.Commands.POLL_PRESETS_1_2)
            enqueueHex(CanProtocol.Commands.POLL_PRESETS_3_4)
            enqueueHex(CanProtocol.Commands.POLL_TWO_STAGE)
            enqueueHex(CanProtocol.Commands.POLL_FAN)
            enqueueHex(CanProtocol.Commands.POLL_SOFT_START)
        }
    }

    // --- 100ms spaced TX queue (matches hardware UART/BLE pacing) ---

    private fun enqueueAll(cmds: List<String>) {
        cmds.forEach { enqueueHex(it) }
    }

    private fun enqueueHex(hex: String) {
        val bytes = try {
            CanProtocol.hexToBytes(hex)
        } catch (_: Exception) {
            return
        }
        txQueue.addLast(bytes)
        if (!txRunning) {
            txRunning = true
            mainHandler.post(txPump)
        }
    }

    private val txPump = object : Runnable {
        @SuppressLint("MissingPermission")
        override fun run() {
            val next = txQueue.pollFirst()
            if (next == null) {
                txRunning = false
                return
            }
            val g = gatt
            val ch = writeChar
            if (g != null && ch != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    g.writeCharacteristic(ch, next, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                } else {
                    @Suppress("DEPRECATION")
                    ch.value = next
                    @Suppress("DEPRECATION")
                    g.writeCharacteristic(ch)
                }
            }
            mainHandler.postDelayed(this, 100L)
        }
    }

    private fun recordRawFrame(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val hex = buildString(bytes.size * 2) {
            for (b in bytes) {
                append("%02X".format(Locale.US, b.toInt() and 0xFF))
            }
        }
        val count = synchronized(rawFrames) {
            if (rawFrames.size >= 25) rawFrames.removeFirst()
            rawFrames.addLast(RawFrameRecord(System.currentTimeMillis(), bytes.size, hex))
            rawFrames.size
        }
        if (_state.value.rawFrameCount != count) {
            _state.update { it.copy(rawFrameCount = count) }
        }
    }

    private fun handleIncoming(bytes: ByteArray) {
        recordRawFrame(bytes)
        when (val decoded = CanProtocol.decode(bytes)) {
            is DecodedFrame.Fast -> {
                _state.update { st ->
                    val t = st.telemetry.copy(
                        timestampMs = System.currentTimeMillis(),
                        outputVoltage = decoded.ov,
                        outputCurrent = decoded.oa,
                        outputPower = decoded.ow,
                        inputVoltage = decoded.iv,
                        inputCurrent = decoded.ia,
                        inputPower = decoded.iw
                    )
                    st.copy(telemetry = t)
                }
            }

            is DecodedFrame.Full -> {
                val t = decoded.telemetry
                val family = _state.value.deviceInfo.canFamily
                val faults = CanProtocol.decodeFaults(t.faultBytes, family)
                val hardFaultCode = faults.firstOrNull { !it.isStatusOnly }?.code ?: 0
                appendHistoryIfDue(t, hardFaultCode)
                _state.update {
                    it.copy(
                        telemetry = t,
                        hasFullTelemetry = true,
                        config = it.config.copy(silentEnabled = t.silentMode),
                        activeFaults = faults
                    )
                }
            }

            is DecodedFrame.Info -> {
                lastInfoWasFe = decoded.info.isExtended
                Log.d(
                    "LibreCAN",
                    "RX Info: isFe=${decoded.info.isExtended} id=${decoded.info.deviceId} can=${decoded.info.canType} fw=${decoded.info.fwVersion}"
                )
                _state.update { it.copy(deviceInfo = decoded.info) }
                // Matches original NewUI.js ALogin: EE uses A0+<ascii>, FE uses FF+<ascii>
                if (!autoLoginSent) {
                    autoLoginSent = true
                    val devId = decoded.info.deviceId.uppercase()
                    val savedPin = if (devId.isNotEmpty()) {
                        pinPrefs.getString(devId, "0000") ?: "0000"
                    } else "0000"
                    val cmd = CanProtocol.Commands.loginPassword(savedPin, useFF = decoded.info.isExtended)
                    Log.d("LibreCAN", "Auto-login (useFF=${decoded.info.isExtended}) for $devId -> ${cmd.take(2)}***")
                    enqueueHex(cmd)
                    enqueueHex(CanProtocol.Commands.POLL_PRESETS_1_2)
                    enqueueHex(CanProtocol.Commands.POLL_PRESETS_3_4)
                }
            }

            is DecodedFrame.Config -> {
                Log.d(
                    "LibreCAN",
                    "RX Config: loggedIn=${decoded.loggedIn} slot=${decoded.activeSlot} presets=${decoded.presets.map { "${it.voltage}V/${it.current}A" }} limits=${decoded.limits}"
                )
                _state.update { st ->
                    val newLimits = decoded.limits ?: st.config.limits
                    val syncedPowerLimit = if (!powerLimitSyncedThisSession && decoded.limits != null && decoded.limits.maxPowerW > 0f) {
                        powerLimitSyncedThisSession = true
                        decoded.limits.maxPowerW
                    } else {
                        st.powerLimitW.coerceAtMost(newLimits.maxPowerW.coerceAtLeast(300f))
                    }
                    st.copy(
                        powerLimitW = syncedPowerLimit,
                        config = st.config.copy(
                            loggedIn = decoded.loggedIn,
                            deviceLangEn = decoded.deviceLangEn,
                            activeSlot = if (decoded.activeSlot in 1..4) decoded.activeSlot else st.config.activeSlot,
                            presets = if (decoded.presets.isNotEmpty()) decoded.presets else st.config.presets,
                            limits = newLimits,
                            twoStageVoltage = decoded.twoStageVoltage,
                            twoStageCurrent = decoded.twoStageCurrent,
                            softStartSec = decoded.softStartSec,
                            delayShutdownMin = decoded.delayShutdownMin,
                            shutdownCurrentA = decoded.shutdownCurrentA,
                            fanInitialSpeed = decoded.fanInitialSpeed,
                            fanMaxSpeed = decoded.fanMaxSpeed,
                            fanTempAccel = decoded.fanTempAccel,
                            fanCurrentAccel = decoded.fanCurrentAccel,
                            silentEnabled = decoded.silentEnabled,
                            silentMaxFan = decoded.silentMaxFan,
                            silentMaxCurrentEnabled = decoded.silentMaxCurrentEnabled,
                            silentMaxCurrent = decoded.silentMaxCurrent
                        )
                    )
                }
            }

            is DecodedFrame.Unknown -> Unit
        }
    }

    private fun appendHistoryIfDue(t: ChargerTelemetry, faultCode: Int) {
        val now = t.timestampMs
        val sample = LocalHistoryCsv.fromTelemetry(
            t = t,
            deviceId = _state.value.deviceInfo.deviceId,
            faultCode = faultCode
        )
        if (now - lastSampleMs >= 1000L) {
            lastSampleMs = now
            _state.update { st ->
                val updated = (st.history + sample).takeLast(360)
                st.copy(history = updated)
            }
        }
        // Adaptive SQLite persistence: 5s while actively charging, 30s in standby, immediate on fault change
        val intervalMs = if (t.outputOn && t.outputPower > 5f) 5_000L else 30_000L
        val faultChanged = faultCode != lastSavedFaultCode
        if (faultChanged || now - lastDbSaveMs >= intervalMs) {
            lastDbSaveMs = now
            lastSavedFaultCode = faultCode
            runCatching {
                telemetryDb.insertSample(sample, currentSessionId, t.inputTemp)
            }
            refreshDailySummaries()
        }
    }

    private fun log(msg: String) {
        _state.update { it.copy(lastLog = msg) }
    }

    fun release() {
        stopScan()
        cleanupGatt()
        runCatching { telemetryDb.close() }
    }
}
