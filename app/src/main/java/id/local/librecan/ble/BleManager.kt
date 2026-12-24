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
import id.local.librecan.data.HistorySample
import id.local.librecan.data.LocalHistoryCsv
import id.local.librecan.protocol.BleUuids
import id.local.librecan.protocol.CanFamily
import id.local.librecan.protocol.CanProtocol
import id.local.librecan.protocol.ChargerLimits
import id.local.librecan.protocol.ChargerTelemetry
import id.local.librecan.protocol.ConfigState
import id.local.librecan.protocol.DecodedFrame
import id.local.librecan.protocol.DeviceInfo
import id.local.librecan.protocol.FaultEntry
import id.local.librecan.protocol.PresetSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.ArrayDeque
import kotlin.math.sin

data class ScannedDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val lastSeenMs: Long,
    val supported: Boolean
)

enum class ConnectionState { DISCONNECTED, CONNECTING, READY, SIMULATING }

data class AppUiState(
    val scanning: Boolean = false,
    val scanError: String? = null,
    val devices: List<ScannedDevice> = emptyList(),
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val connectedName: String = "",
    val connectionError: String? = null,
    val deviceInfo: DeviceInfo = DeviceInfo(),
    val telemetry: ChargerTelemetry = ChargerTelemetry(),
    val config: ConfigState = ConfigState(),
    val activeFaults: List<FaultEntry> = emptyList(),
    val readOnlyLock: Boolean = true,
    val silentEnabled: Boolean = false,
    val powerLimitW: Float = 2700f,
    val delayShutdownMin: Int = 0,
    val history: List<HistorySample> = emptyList(),
    val lastLog: String = ""
)

class BleManager(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private val txQueue = ArrayDeque<ByteArray>()
    private var txRunning = false
    private var simTick = 0
    private var simTargetV = 84.0f
    private var simTargetA = 20.0f
    private var simOutputOn = true
    private var simInjectFault = false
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
            _state.update {
                it.copy(
                    scanning = false,
                    scanError = "BLE scan error ($errorCode)"
                )
            }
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
                if (_state.value.scanning) {
                    stopScan()
                }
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
        stopSimulator()
        stopScan()
        cleanupGatt()
        val btDevice = adapter?.getRemoteDevice(device.address)
        if (btDevice == null) {
            _state.update { it.copy(connectionError = "Device not available") }
            return
        }
        _state.update {
            it.copy(
                connectionState = ConnectionState.CONNECTING,
                connectedName = device.name,
                connectionError = null,
                history = emptyList(),
                activeFaults = emptyList(),
                readOnlyLock = true
            )
        }
        gatt = btDevice.connectGatt(context, false, gattCallback, android.bluetooth.BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect() {
        stopSimulator()
        cleanupGatt()
        _state.update {
            it.copy(
                connectionState = ConnectionState.DISCONNECTED,
                connectedName = "",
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
        _state.update { it.copy(history = emptyList()) }
    }

    // --- Outgoing control actions (blocked when Read-Only Lock is active) ---

    fun loginDevice(pin: String) {
        if (_state.value.connectionState == ConnectionState.SIMULATING) {
            _state.update { it.copy(config = it.config.copy(loggedIn = true), lastLog = "Demo login OK") }
            return
        }
        enqueueHex(CanProtocol.Commands.loginPassword(pin))
    }

    fun setPowerOutput(enable: Boolean): Boolean {
        if (_state.value.readOnlyLock) return false
        if (_state.value.connectionState == ConnectionState.SIMULATING) {
            simOutputOn = enable
            _state.update { it.copy(lastLog = "Demo output -> ${if (enable) "ON" else "OFF"}") }
            return true
        }
        enqueueAll(CanProtocol.Commands.setPowerOutput(enable))
        return true
    }

    fun setPreset(slot: Int, voltage: Float, current: Float): Boolean {
        if (_state.value.readOnlyLock) return false
        val limits = _state.value.config.limits
        val v = voltage.coerceIn(limits.minVoltage, limits.maxVoltage)
        val a = current.coerceIn(limits.minCurrent, limits.maxCurrent)
        if (_state.value.connectionState == ConnectionState.SIMULATING) {
            simTargetV = v
            simTargetA = a
            _state.update { st ->
                // Never overwrite saved presets during demo simulation
                st.copy(lastLog = "Demo setpoint -> ${"%.1f".format(v)}V / ${"%.1f".format(a)}A (preset asli tidak diubah)")
            }
            return true
        }
        enqueueAll(CanProtocol.Commands.setVoltageCurrent(slot, v, a))
        return true
    }

    fun setPowerLimit(watts: Float): Boolean {
        if (_state.value.readOnlyLock) return false
        val clamped = watts.coerceIn(300f, _state.value.config.limits.maxPowerW)
        if (_state.value.connectionState == ConnectionState.SIMULATING) {
            _state.update { it.copy(powerLimitW = clamped, lastLog = "Demo power limit -> ${clamped.toInt()}W") }
            return true
        }
        enqueueAll(CanProtocol.Commands.setPowerLimit(clamped))
        _state.update { it.copy(powerLimitW = clamped) }
        return true
    }

    fun setSilentMode(enabled: Boolean): Boolean {
        if (_state.value.readOnlyLock) return false
        if (_state.value.connectionState == ConnectionState.SIMULATING) {
            _state.update { it.copy(silentEnabled = enabled, lastLog = "Demo silent -> $enabled") }
            return true
        }
        enqueueAll(CanProtocol.Commands.setSilentMode(enabled))
        _state.update { it.copy(silentEnabled = enabled) }
        return true
    }

    fun setDelayShutdown(minutes: Int): Boolean {
        if (_state.value.readOnlyLock) return false
        val m = minutes.coerceIn(0, 600)
        if (_state.value.connectionState == ConnectionState.SIMULATING) {
            _state.update { it.copy(delayShutdownMin = m, lastLog = "Demo delay shutdown -> ${m}m") }
            return true
        }
        enqueueAll(CanProtocol.Commands.setDelayShutdownMinutes(m))
        _state.update { it.copy(delayShutdownMin = m) }
        return true
    }

    fun pollConfig() {
        if (_state.value.connectionState == ConnectionState.READY) {
            enqueueHex(CanProtocol.Commands.POLL_PRESETS_1_2)
            enqueueHex(CanProtocol.Commands.POLL_PRESETS_3_4)
        }
    }

    fun toggleDemoFault() {
        simInjectFault = !simInjectFault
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

    private fun handleIncoming(bytes: ByteArray) {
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
                appendHistoryIfDue(t)
                _state.update {
                    it.copy(
                        telemetry = t,
                        silentEnabled = t.silentMode,
                        activeFaults = faults
                    )
                }
            }

            is DecodedFrame.Info -> {
                _state.update { it.copy(deviceInfo = decoded.info) }
            }

            is DecodedFrame.Config -> {
                _state.update { st ->
                    st.copy(
                        config = st.config.copy(
                            loggedIn = decoded.loggedIn,
                            deviceLangEn = decoded.deviceLangEn,
                            presets = if (decoded.presets.isNotEmpty()) decoded.presets else st.config.presets,
                            limits = decoded.limits ?: st.config.limits
                        )
                    )
                }
            }

            is DecodedFrame.Unknown -> Unit
        }
    }

    private fun appendHistoryIfDue(t: ChargerTelemetry) {
        val now = t.timestampMs
        if (now - lastSampleMs < 1000L) return
        lastSampleMs = now
        _state.update { st ->
            val updated = (st.history + LocalHistoryCsv.fromTelemetry(t)).takeLast(360)
            st.copy(history = updated)
        }
    }

    // --- Built-in offline Demo Simulator (preserves existing presets and limits) ---

    fun startSimulator() {
        stopScan()
        cleanupGatt()
        simTick = 0
        val currentConfig = _state.value.config
        val limits = currentConfig.limits
        val activePreset = currentConfig.presets.firstOrNull { it.index == currentConfig.activeSlot }
            ?: currentConfig.presets.firstOrNull()
        simTargetV = (activePreset?.voltage ?: limits.minVoltage).coerceIn(limits.minVoltage, limits.maxVoltage)
        simTargetA = (activePreset?.current ?: limits.minCurrent).coerceIn(limits.minCurrent, limits.maxCurrent)
        simOutputOn = true
        simInjectFault = false
        lastSampleMs = 0L
        _state.update {
            it.copy(
                connectionState = ConnectionState.SIMULATING,
                connectedName = "CAN_DEMO_72_90V",
                connectionError = null,
                deviceInfo = DeviceInfo(
                    deviceId = "8400D30001A2",
                    canType = CanFamily.HW48XX.code,
                    fwVersion = 6.12f,
                    activationDate = "2026-12-24",
                    isExtended = true
                ),
                // Keep existing config.presets and config.limits completely untouched
                config = it.config.copy(loggedIn = true),
                history = emptyList(),
                activeFaults = emptyList(),
                lastLog = "Simulator started (presets preserved)"
            )
        }
        mainHandler.removeCallbacks(simRunnable)
        mainHandler.post(simRunnable)
    }

    private fun stopSimulator() {
        mainHandler.removeCallbacks(simRunnable)
    }

    private val simRunnable = object : Runnable {
        override fun run() {
            if (_state.value.connectionState != ConnectionState.SIMULATING) return
            simTick++
            val wave = sin(simTick * 0.25).toFloat()
            val vOut = if (simOutputOn) (simTargetV + wave * 0.12f) else 0.0f
            val limitCapA = if (vOut > 1f) (_state.value.powerLimitW / vOut) else 0f
            val silentCapA = if (_state.value.silentEnabled) 12f else 999f
            val aOut = if (simOutputOn) {
                minOf(simTargetA, limitCapA, silentCapA) + wave * 0.35f
            } else 0.0f
            val pOut = (vOut * aOut).coerceAtLeast(0f)
            val vIn = 228.5f + wave * 1.8f
            val pIn = if (pOut > 1f) pOut / 0.945f else 4.2f
            val aIn = pIn / vIn
            val ot = 33.0f + (pOut / 2700f) * 16f + wave * 0.4f
            val itTemp = 29.0f + (pOut / 2700f) * 10f
            val soc = (62f + simTick * 0.25f).coerceAtMost(100f)
            val faultBytes = ByteArray(8)
            if (simInjectFault) {
                faultBytes[5] = 0x10 // Fan anomaly (code 2)
                faultBytes[2] = 0x10 // CC mode status (code 129)
            }

            val t = ChargerTelemetry(
                timestampMs = System.currentTimeMillis(),
                outputVoltage = vOut,
                outputCurrent = aOut.coerceAtLeast(0f),
                outputPower = pOut,
                outputTemp = ot,
                inputVoltage = vIn,
                inputCurrent = aIn,
                inputPower = pIn,
                inputTemp = itTemp,
                sessionAh = simTick * 0.08f,
                sessionWh = simTick * 4.2f,
                totalAh = 128.4f + simTick * 0.08f,
                totalWh = 6840f + simTick * 4.2f,
                sessionSec = simTick.toFloat(),
                totalSec = 51200f + simTick,
                socPercent = soc,
                battVoltage = vOut,
                mode = if (simOutputOn) 1 else 0,
                outputOn = simOutputOn,
                silentMode = _state.value.silentEnabled,
                fanLevel = if (_state.value.silentEnabled) 25 else 58,
                hasFaultFlag = simInjectFault,
                faultBytes = faultBytes
            )
            appendHistoryIfDue(t)
            val faults = CanProtocol.decodeFaults(faultBytes, CanFamily.HW48XX)
            _state.update { it.copy(telemetry = t, activeFaults = faults) }
            mainHandler.postDelayed(this, 1000L)
        }
    }

    private fun log(msg: String) {
        _state.update { it.copy(lastLog = msg) }
    }

    fun release() {
        stopScan()
        stopSimulator()
        cleanupGatt()
    }
}
