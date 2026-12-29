package id.local.librecan.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import id.local.librecan.ble.AppUiState
import id.local.librecan.ble.ConnectionState
import id.local.librecan.ble.ScannedDevice
import id.local.librecan.data.ChargeEtaCalculator
import id.local.librecan.data.ChargeSessionSummary
import id.local.librecan.data.ChartMetric
import id.local.librecan.data.ElectricityCost
import id.local.librecan.data.EnergyMath
import id.local.librecan.data.EtaMode
import id.local.librecan.data.HistorySample
import id.local.librecan.data.HourlySummary
import id.local.librecan.protocol.AppLang
import id.local.librecan.protocol.CanProtocol
import id.local.librecan.protocol.ChargerProtocolType
import id.local.librecan.protocol.HwcdqProtocol
import id.local.librecan.ui.theme.LocalLibreCanColors
import id.local.librecan.update.GitHubUpdateChecker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ScannerScreen(
    state: AppUiState,
    lang: AppLang,
    resolveAlias: (String) -> String,
    onScanClick: () -> Unit,
    onDeviceClick: (ScannedDevice) -> Unit,
    onManualConnect: (String) -> Boolean,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val isId = lang == AppLang.ID
    var showManualDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(c.canvas),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isId) "Perangkat Bluetooth" else "Bluetooth Devices",
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.ink
                )
                Text(
                    text = if (isId) {
                        "Mendukung modul CAN_ / CEV_ / ODM_ dan HW Smart Charger (HWCDQBLE_NIUB). Semua koneksi lokal tanpa server atau scan QR berulang."
                    } else {
                        "Supports CAN_ / CEV_ / ODM_ and HW Smart Charger (HWCDQBLE_NIUB) modules. Connections stay local with no server or repeated QR scans."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkSecondary
                )
            }
        }

        if (state.connectionState == ConnectionState.READY) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surfaceSoft)
                        .border(1.dp, c.ok.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(c.ok)
                            )
                            Text(
                                text = if (isId) "Terhubung" else "Connected",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.ok,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = state.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onDisconnect,
                        shape = RoundedCornerShape(100.dp),
                        border = BorderStroke(1.dp, c.cardBorder),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text(
                            text = if (isId) "Putuskan" else "Disconnect",
                            color = c.ink,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onScanClick,
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    if (state.scanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = c.onAccent
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (isId) "Memindai..." else "Scanning...")
                    } else {
                        Text(if (isId) "Pindai Perangkat" else "Scan Devices")
                    }
                }
                OutlinedButton(
                    onClick = { showManualDialog = true },
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(1.dp, c.cardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = c.surfaceSoft),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = if (isId) "Hubungkan via MAC / Teks QR" else "Connect via MAC / QR Text",
                        color = c.ink,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        if (state.scanError != null || state.connectionError != null) {
            item {
                val msg = state.connectionError ?: state.scanError ?: ""
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.errorBg)
                        .border(1.dp, c.error.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isId) "Koneksi bermasalah" else "Connection issue",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.error,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.ink
                    )
                }
            }
        }

        if (state.devices.isEmpty()) {
            item {
                if (state.scanning) {
                    BleRadarCard(
                        title = if (isId) "Memindai modul BLE di sekitar..." else "Scanning nearby BLE modules...",
                        subtitle = if (isId) {
                            "Pastikan charger menyala dan berada dalam jangkauan Bluetooth."
                        } else {
                            "Make sure the charger is powered on and within Bluetooth range."
                        }
                    )
                } else {
                    CalmEmptyStateCard(
                        title = if (isId) "Belum ada perangkat ditemukan" else "No devices found yet",
                        subtitle = if (isId) {
                            "Pastikan charger menyala lalu tekan Pindai Perangkat di atas."
                        } else {
                            "Make sure the charger is powered on, then tap Scan Devices above."
                        },
                        iconType = 0
                    )
                }
            }
        } else {
            item {
                Text(
                    text = if (isId) "PERANGKAT DITEMUKAN (${state.devices.size})" else "NEARBY DEVICES (${state.devices.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkTertiary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }
            items(state.devices, key = { it.address }) { dev ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surfaceSoft)
                        .border(
                            width = 1.dp,
                            color = if (dev.supported) c.cardBorder else c.divider,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable(enabled = dev.supported) { onDeviceClick(dev) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        val savedAlias = resolveAlias(dev.address)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (savedAlias.isNotBlank()) "$savedAlias (${dev.name})" else dev.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (dev.supported) c.ink else c.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (dev.protocolType != null) {
                                Text(
                                    text = dev.protocolType.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.accent,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(100.dp))
                                        .background(c.accentTint)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${dev.address}  ·  ${dev.rssi} dBm",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkTertiary
                        )
                    }
                    if (dev.supported) {
                        Text(
                            text = if (isId) "Hubungkan" else "Connect",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(c.accentTint)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    } else {
                        Text(
                            text = if (isId) "Lainnya" else "Other",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkTertiary
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.panel)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(c.ok)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (isId) {
                        "BLE lokal tanpa cloud telemetry, tanpa GPS (Android 12+), kamera, atau kontak. Internet hanya dipakai saat cek update GitHub."
                    } else {
                        "Local BLE with no cloud telemetry, GPS (Android 12+), camera, or contacts. Internet is only used when checking GitHub updates."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
            }
        }
    }

    if (showManualDialog) {
        var rawInput by remember { mutableStateOf("") }
        var invalidInput by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text(if (isId) "Hubungkan via MAC / QR" else "Connect via MAC / QR") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isId) {
                            "Tempel alamat MAC Bluetooth (mis. 88:56:A6:56:F7:AA) atau tautan QR HW Smart Charger. Setelah terhubung, perangkat tersimpan otomatis untuk Auto-Reconnect."
                        } else {
                            "Paste a Bluetooth MAC address (e.g. 88:56:A6:56:F7:AA) or HW Smart Charger QR URL. Once connected, it is remembered for Auto-Reconnect."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary
                    )
                    OutlinedTextField(
                        value = rawInput,
                        onValueChange = {
                            rawInput = it
                            invalidInput = false
                        },
                        label = { Text(if (isId) "MAC atau URL QR" else "MAC or QR URL") },
                        placeholder = { Text("88:56:A6:56:F7:AA") },
                        singleLine = true,
                        isError = invalidInput,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (invalidInput) {
                        Text(
                            text = if (isId) "Format MAC tidak ditemukan." else "No valid MAC address found.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (HwcdqProtocol.parseManualConnectInput(rawInput) != null && onManualConnect(rawInput)) {
                        showManualDialog = false
                    } else {
                        invalidInput = true
                    }
                }) { Text(if (isId) "Hubungkan" else "Connect") }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }
}

@Composable
fun MonitorScreen(
    state: AppUiState,
    lang: AppLang,
    tariffPerKwh: Int,
    batteryCapacityAh: Int,
    targetSocPercent: Int,
    motorStartSoc: Int?,
    motorStartSessionAh: Float,
    showBatteryVisual: Boolean,
    showFanControl: Boolean,
    onChangeBatteryCapacityAh: (Int) -> Unit,
    onChangeTargetSocPercent: (Int) -> Unit,
    onSetMotorStartSoc: (Int?) -> Unit,
    onSetReadOnly: (Boolean) -> Unit,
    onSetOutput: (Boolean) -> Unit,
    onSetPreset: (Int, Float, Float, String) -> Unit,
    onRenameDevice: (String) -> Unit,
    onSetPowerLimit: (Float) -> Unit,
    onSetTwoStage: (Boolean, Float, Float) -> Unit,
    onSetSoftStart: (Int) -> Unit,
    onSetAutoShutdown: (Boolean, Int, Float) -> Unit,
    onApplyFanCurve: (FanCurveDraft) -> Unit,
    onLoginPin: (String) -> Unit,
    onResetSessionStats: () -> Unit,
    onRefreshConfig: () -> Unit,
    onGoScanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val isId = lang == AppLang.ID
    val t = state.telemetry
    val cfg = state.config
    val isConnected = state.connectionState == ConnectionState.READY
    val isHwcdq = state.protocolType == ChargerProtocolType.HWCDQ

    var confirmOutputTarget by remember { mutableStateOf<Boolean?>(null) }
    var editSlot by remember { mutableStateOf<Int?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showEtaDialog by remember { mutableStateOf(false) }
    var showPowerDialog by remember { mutableStateOf(false) }
    var showTwoStageDialog by remember { mutableStateOf(false) }
    var showSoftStartDialog by remember { mutableStateOf(false) }
    var showDelayDialog by remember { mutableStateOf(false) }
    var showFanCurveDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }

    if (!isConnected) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(c.canvas)
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            CalmEmptyStateCard(
                title = if (isId) "Belum terhubung ke charger" else "No charger connected",
                subtitle = if (isId) {
                    "Pilih modul CAN_ atau HWCDQBLE_NIUB di tab Perangkat untuk memantau telemetri dan mengatur charger."
                } else {
                    "Pick a CAN_ or HWCDQBLE_NIUB module in the Devices tab to monitor telemetry and configure your charger."
                },
                iconType = 1,
                actionContent = {
                    Button(
                        onClick = onGoScanner,
                        shape = RoundedCornerShape(100.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(if (isId) "Buka Daftar Perangkat" else "Open Device List")
                    }
                }
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(c.canvas),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header status block (2-row layout prevents alias clipping and limits wrapping)
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp)
                            .clickable { showRenameDialog = true }
                    ) {
                        Text(
                            text = state.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = if (isId) "Ubah" else "Edit",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(c.accentTint)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = onRefreshConfig,
                        shape = RoundedCornerShape(100.dp),
                        border = BorderStroke(1.dp, c.cardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = c.surfaceSoft),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(
                            text = if (isId) "Segarkan" else "Sync",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                val familyText = if (isHwcdq) {
                    val modPart = if (t.moduleCount > 1) " (${t.moduleCount}x)" else ""
                    "${ChargerProtocolType.HWCDQ.displayLabel}$modPart"
                } else {
                    state.deviceInfo.canFamily.label
                }
                Text(
                    text = "$familyText · FW ${state.deviceInfo.displayFw} · ${"%.0f".format(Locale.US, cfg.limits.minVoltage)}-${"%.0f".format(Locale.US, cfg.limits.maxVoltage)}V · ${"%.0f".format(Locale.US, cfg.limits.minCurrent)}-${"%.0f".format(Locale.US, cfg.limits.maxCurrent)}A · ${cfg.limits.maxPowerW.toInt()}W",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // PIN unlock notice
        if (!cfg.loggedIn) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.warnTint)
                        .border(1.dp, c.warn.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                        .clickable { showPinDialog = true }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isHwcdq) {
                                if (isId) "Perangkat terkunci (Kata Sandi)" else "Device locked (Password needed)"
                            } else {
                                if (isId) "Perangkat belum terbuka (PIN)" else "Device locked (PIN needed)"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = c.warn,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isHwcdq) {
                                if (state.hwcdqPasswordError) {
                                    if (isId) "Kata sandi salah. Ketuk untuk memasukkan ulang kata sandi charger."
                                    else "Incorrect password. Tap to re-enter the charger password."
                                } else {
                                    if (isId) "Masukkan kata sandi charger untuk membaca data & mengubah pengaturan."
                                    else "Enter the charger password to read telemetry and change settings."
                                }
                            } else {
                                if (isId) {
                                    "Masukkan PIN agar perubahan preset & pengaturan diterima charger."
                                } else {
                                    "Enter the device PIN so the charger accepts preset and config writes."
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.ink
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (isId) "Buka" else "Unlock",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.onAccent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .background(c.warn)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Active fault banner
        if (state.activeFaults.isNotEmpty()) {
            item {
                val hasHardFault = state.activeFaults.any { !it.isStatusOnly }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (hasHardFault) c.errorBg else c.warnTint)
                        .border(
                            1.dp,
                            if (hasHardFault) c.error.copy(alpha = 0.45f) else c.warn.copy(alpha = 0.45f),
                            RoundedCornerShape(16.dp)
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (hasHardFault) {
                            if (isId) "Peringatan Gangguan" else "Active Faults"
                        } else {
                            if (isId) "Status Modul" else "Module Status"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (hasHardFault) c.error else c.warn,
                        fontWeight = FontWeight.SemiBold
                    )
                    state.activeFaults.forEach { f ->
                        Text(
                            text = "E${f.code}: ${if (isId) f.labelId else f.labelEn}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.ink
                        )
                    }
                }
            }
        }

        // Optional large animated Battery SOC Visual Card (toggleable in Settings)
        if (showBatteryVisual) {
            item {
                val cardEta = ChargeEtaCalculator.estimate(
                    capacityAh = batteryCapacityAh.toFloat(),
                    currentA = t.outputCurrent,
                    outputOn = t.outputOn,
                    chargerEstSoc = t.socPercent,
                    targetSoc = targetSocPercent,
                    motorStartSoc = motorStartSoc,
                    motorStartSessionAh = motorStartSessionAh,
                    currentSessionAh = t.sessionAh
                )?.let { ChargeEtaCalculator.formatDuration(it.minutesRemaining, isId) }

                BatterySocCard(
                    socPercent = t.socPercent,
                    isCharging = t.outputOn && t.outputCurrent >= 0.5f,
                    outputPowerW = t.outputPower,
                    etaText = cardEta,
                    lang = lang
                )
            }
        }

        // Unified Precision EV Instrument Telemetry Card (Focal readout + 3 metric wells + AC/Energy/ETA)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceSoft)
                    .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Text(
                            text = if (isId) "Tegangan Output" else "Output Voltage",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "%.2f".format(Locale.US, t.outputVoltage),
                                fontSize = 44.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-1.4).sp,
                                color = c.ink
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "V",
                                style = MaterialTheme.typography.headlineSmall,
                                color = c.inkSecondary,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val activeColor = if (t.outputOn) c.ok else c.inkTertiary
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(if (t.outputOn) c.okTint else c.panel)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(activeColor)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (t.outputOn) "ON" else "OFF",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (t.outputOn) c.ok else c.inkSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (t.efficiencyPercent > 0f) {
                            Text(
                                text = "${if (isId) "Efis." else "Eff."} ${"%.1f%%".format(Locale.US, t.efficiencyPercent)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary
                            )
                        }
                    }
                }

                // 3 Recessed Metric Wells
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricWell(
                        label = if (isId) "Arus DC" else "DC Current",
                        value = "%.2f A".format(Locale.US, t.outputCurrent),
                        modifier = Modifier.weight(1f)
                    )
                    MetricWell(
                        label = if (isId) "Daya DC" else "DC Power",
                        value = "%.0f W".format(Locale.US, t.outputPower),
                        modifier = Modifier.weight(1f)
                    )
                    MetricWell(
                        label = if (isId) "Suhu Out/In" else "Temp Out/In",
                        value = "%.0f / %.0f°C".format(Locale.US, t.outputTemp, t.inputTemp),
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = c.divider, thickness = 1.dp)

                Column(modifier = Modifier.fillMaxWidth()) {
                    val acDetail = if (isHwcdq && t.inputFrequencyHz > 1f) {
                        "%.1f V · %.2f A · %.0f Hz".format(Locale.US, t.inputVoltage, t.inputCurrent, t.inputFrequencyHz)
                    } else {
                        "%.1f V · %.2f A".format(Locale.US, t.inputVoltage, t.inputCurrent)
                    }
                    InfoRow(
                        leftLabel = if (isId) "Input AC" else "AC Input",
                        leftValue = acDetail,
                        rightLabel = if (isId) "Daya AC" else "AC Power",
                        rightValue = "%.0f W".format(Locale.US, t.inputPower)
                    )
                    HorizontalDivider(color = c.divider)
                    val dcSessionKwh = EnergyMath.dcKwh(t.sessionWh)
                    val acSessionWh = EnergyMath.estimateAcWh(t.sessionWh, t.efficiencyPercent)
                    val acSessionKwh = acSessionWh / 1000f
                    val dcTotalKwh = EnergyMath.dcKwh(t.totalWh)
                    val acTotalKwh = EnergyMath.acKwh(t.totalWh, t.efficiencyPercent)
                    InfoRow(
                        leftLabel = if (isId) "Sesi Ini (DC / AC)" else "Session (DC / AC)",
                        leftValue = "%.2f / %.2f kWh".format(Locale.US, dcSessionKwh, acSessionKwh),
                        rightLabel = if (isId) "Muatan / SOC" else "Charge / SOC",
                        rightValue = "%.2f Ah · %.0f%%".format(Locale.US, t.sessionAh, t.socPercent)
                    )
                    HorizontalDivider(color = c.divider)
                    val hasCost = tariffPerKwh > 0 && acSessionWh > 0f
                    InfoRow(
                        leftLabel = if (isId) "Total (DC / AC)" else "Total (DC / AC)",
                        leftValue = "%.2f / %.2f kWh".format(Locale.US, dcTotalKwh, acTotalKwh),
                        rightLabel = if (hasCost) {
                            if (isId) "Biaya Sesi (AC)" else "Session Cost (AC)"
                        } else {
                            if (isId) "Rugi Daya" else "Power Loss"
                        },
                        rightValue = if (hasCost) {
                            ElectricityCost.formatIdr(ElectricityCost.estimateIdr(acSessionWh, tariffPerKwh))
                        } else if (t.lossWatts > 0.5f) {
                            "%.0f W".format(Locale.US, t.lossWatts)
                        } else "--"
                    )
                    HorizontalDivider(color = c.divider)
                    val eta = ChargeEtaCalculator.estimate(
                        capacityAh = batteryCapacityAh.toFloat(),
                        currentA = t.outputCurrent,
                        outputOn = t.outputOn,
                        chargerEstSoc = t.socPercent,
                        targetSoc = targetSocPercent,
                        motorStartSoc = motorStartSoc,
                        motorStartSessionAh = motorStartSessionAh,
                        currentSessionAh = t.sessionAh
                    )
                    val etaTitle = when {
                        batteryCapacityAh <= 0 -> if (isId) "Nonaktif" else "Off"
                        eta == null -> if (isId) "Siaga ($batteryCapacityAh Ah)" else "Standby ($batteryCapacityAh Ah)"
                        else -> "${ChargeEtaCalculator.formatDuration(eta.minutesRemaining, isId)} (${"%.1f".format(Locale.US, eta.remainingAh)} Ah)"
                    }
                    val etaSubtitle = when {
                        batteryCapacityAh <= 0 -> if (isId) "Ketuk untuk atur kapasitas baterai (Ah)" else "Tap to set battery capacity (Ah)"
                        motorStartSoc != null -> if (isId) {
                            "Presisi: SOC motor $motorStartSoc% -> $targetSocPercent% ($batteryCapacityAh Ah)"
                        } else {
                            "Precision: Motor SOC $motorStartSoc% -> $targetSocPercent% ($batteryCapacityAh Ah)"
                        }
                        else -> if (isId) {
                            "Otomatis: Est. SOC -> $targetSocPercent% ($batteryCapacityAh Ah)"
                        } else {
                            "Auto: Est. SOC -> $targetSocPercent% ($batteryCapacityAh Ah)"
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showEtaDialog = true }
                            .padding(top = 12.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isId) "Est. Selesai" else "Est. Charge Time",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary
                            )
                            Text(
                                text = etaTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = c.ink
                            )
                            Text(
                                text = etaSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkTertiary
                            )
                        }
                        Text(
                            text = if (isId) "Atur" else "Tune",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(c.accentTint)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Grouped Safety Lock + Output ON/OFF Card
        item {
            val targetOn = !t.outputOn
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceSoft)
                    .border(
                        width = 1.dp,
                        color = if (state.readOnlyLock) c.divider else c.warn,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isId) "Kunci Baca-Saja" else "Read-Only Safety Lock",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink
                        )
                        Text(
                            text = if (state.readOnlyLock) {
                                if (isId) "Kontrol dikunci agar tidak salah pencet" else "Writes blocked to prevent accidental edits"
                            } else {
                                if (isId) "Mode kontrol aktif" else "Write commands enabled"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.readOnlyLock) c.inkSecondary else c.warn
                        )
                    }
                    Switch(
                        checked = state.readOnlyLock,
                        onCheckedChange = onSetReadOnly,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = c.onAccent,
                            checkedTrackColor = c.accent
                        )
                    )
                }
                Button(
                    onClick = { confirmOutputTarget = targetOn },
                    enabled = !state.readOnlyLock,
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (targetOn) c.accent else c.error,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = if (targetOn) {
                            if (isId) "Nyalakan Output" else "Turn Output ON"
                        } else {
                            if (isId) "Matikan Output" else "Turn Output OFF"
                        }
                    )
                }
            }
        }

        // 4 preset slots (tap opens tactile Bottom Sheet, apply on OK)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isId) "PRESET TEGANGAN & ARUS" else "VOLTAGE & CURRENT PRESETS",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkTertiary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp)
                )
                cfg.presets.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { slot ->
                            val selected = slot.index == cfg.activeSlot
                            val watts = (slot.voltage * slot.current).roundToInt()
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) c.accentTint else c.surfaceSoft)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) c.accent else c.divider,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable(enabled = !state.readOnlyLock) { editSlot = slot.index }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                val customLabel = state.presetLabels[slot.index].orEmpty()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (customLabel.isNotBlank()) customLabel else "Preset ${slot.index}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) c.accent else c.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selected) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(c.accent)
                                        )
                                    }
                                }
                                Text(
                                    text = "%.1f V".format(Locale.US, slot.voltage),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = c.ink
                                )
                                Text(
                                    text = "%.1f A · %d W".format(Locale.US, slot.current, watts),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Grouped Charging Modes Card
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isId) "MODE PENGISIAN" else "CHARGING MODES",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkTertiary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surfaceSoft)
                        .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    ActionRow(
                        title = if (isId) "Batas Daya" else "Power Limit",
                        value = "${state.powerLimitW.toInt()} W",
                        enabled = !state.readOnlyLock,
                        onClick = { showPowerDialog = true }
                    )
                    HorizontalDivider(color = c.divider)
                    val twoStageOn = cfg.twoStageEnabled || (!isHwcdq && (cfg.twoStageCurrent > 0f || cfg.twoStageVoltage > 0f))
                    ActionRow(
                        title = if (isId) "Two-Stage (2 Tahap)" else "Two-Stage Charge",
                        value = if (twoStageOn) {
                            "%.1f V / %.1f A".format(Locale.US, cfg.twoStageVoltage, cfg.twoStageCurrent)
                        } else (if (isId) "Mati" else "Off"),
                        enabled = !state.readOnlyLock,
                        onClick = { showTwoStageDialog = true }
                    )
                    HorizontalDivider(color = c.divider)
                    ActionRow(
                        title = "Soft Start",
                        value = if (cfg.softStartSec > 0) "${cfg.softStartSec} s" else (if (isId) "Mati" else "Off"),
                        enabled = !state.readOnlyLock,
                        onClick = { showSoftStartDialog = true }
                    )
                    HorizontalDivider(color = c.divider)
                    ActionRow(
                        title = if (isId) "Mati Otomatis Saat Cutoff" else "Auto-Shutdown on Cutoff",
                        value = if (isHwcdq) {
                            if (cfg.autoStopEnabled) {
                                "< %.1f A".format(Locale.US, cfg.shutdownCurrentA)
                            } else (if (isId) "Nonaktif" else "Off")
                        } else if (cfg.delayShutdownMin > 0) {
                            val unit = if (isId) "mnt" else "min"
                            "< %.1f A · %d %s".format(Locale.US, cfg.shutdownCurrentA, cfg.delayShutdownMin, unit)
                        } else (if (isId) "Nonaktif" else "Off"),
                        enabled = !state.readOnlyLock,
                        onClick = { showDelayDialog = true }
                    )
                    if (isHwcdq) {
                        HorizontalDivider(color = c.divider)
                        ActionRow(
                            title = if (isId) "Reset Statistik Sesi (Ah/Wh)" else "Reset Session Stats (Ah/Wh)",
                            value = if (isId) "Reset" else "Clear",
                            enabled = !state.readOnlyLock,
                            onClick = { onResetSessionStats() }
                        )
                    }
                    HorizontalDivider(color = c.divider)
                    ActionRow(
                        title = if (isHwcdq) {
                            if (isId) "Kata Sandi Perangkat" else "Device Password"
                        } else {
                            if (isId) "PIN Perangkat" else "Device PIN"
                        },
                        value = if (cfg.loggedIn) (if (isId) "Terbuka" else "Unlocked") else (if (isId) "Masukkan" else "Enter"),
                        enabled = true,
                        onClick = { showPinDialog = true }
                    )
                }
            }
        }

        // Interactive Fan Curve card (CAN-Control only, hidden by default; optional for modded PWM fan boards)
        if (showFanControl && !isHwcdq) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surfaceSoft)
                        .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isId) "Kurva Kipas & Mode Hening" else "Fan Curve & Silent Mode",
                                style = MaterialTheme.typography.titleMedium,
                                color = c.ink
                            )
                            Text(
                                text = "LFS ${cfg.fanInitialSpeed} · MFS ${cfg.fanMaxSpeed} · UFS ${cfg.fanTempAccel} · AFS ${"%.1f".format(Locale.US, cfg.fanCurrentAccel)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary
                            )
                            if (cfg.silentEnabled) {
                                Text(
                                    text = if (isId) {
                                        "Mode Hening aktif (MUF ${cfg.silentMaxFan}, MUA ${cfg.silentMaxCurrent} A)"
                                    } else {
                                        "Silent Mode active (MUF ${cfg.silentMaxFan}, MUA ${cfg.silentMaxCurrent} A)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.accent
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { showFanCurveDialog = true },
                        enabled = !state.readOnlyLock,
                        shape = RoundedCornerShape(100.dp),
                        border = BorderStroke(1.dp, if (!state.readOnlyLock) c.accent else c.divider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Text(
                            text = if (isId) "Atur Kurva Kipas" else "Edit Fan Curve",
                            color = if (!state.readOnlyLock) c.accent else c.inkTertiary
                        )
                    }
                }
            }
        }
    }

    // --- Tactile Bottom Sheets (Open UI 1902100962; apply strictly on confirm, all ranges use '-') ---

    confirmOutputTarget?.let { target ->
        ParameterSheet(
            title = if (target) {
                if (isId) "Nyalakan output?" else "Turn output ON?"
            } else {
                if (isId) "Matikan output?" else "Turn output OFF?"
            },
            badgeText = if (target) "ON" else "OFF",
            badgeIsDestructive = !target,
            confirmText = if (isId) "Konfirmasi" else "Confirm",
            cancelText = if (isId) "Batal" else "Cancel",
            confirmIsDestructive = !target,
            onDismiss = { confirmOutputTarget = null },
            onConfirm = {
                onSetOutput(target)
                confirmOutputTarget = null
            }
        ) {
            Text(
                text = if (isId) {
                    "Pastikan kabel dan beban baterai sudah terpasang aman sebelum mengubah status output."
                } else {
                    "Make sure battery leads and load connections are secure before changing output state."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkSecondary
            )
        }
    }

    editSlot?.let { slotIdx ->
        val slot = cfg.presets.firstOrNull { it.index == slotIdx }
        val limits = cfg.limits
        var vVal by remember(slotIdx) {
            mutableFloatStateOf((slot?.voltage ?: limits.minVoltage).coerceIn(limits.minVoltage, limits.maxVoltage))
        }
        var aVal by remember(slotIdx) {
            mutableFloatStateOf((slot?.current ?: limits.minCurrent).coerceIn(limits.minCurrent, limits.maxCurrent))
        }
        var labelText by remember(slotIdx) {
            mutableStateOf(state.presetLabels[slotIdx].orEmpty())
        }
        val estWatts = vVal * aVal
        val overLimit = estWatts > state.powerLimitW

        ParameterSheet(
            title = "Preset $slotIdx",
            badgeText = "%.1f V · %.1f A · %d W".format(Locale.US, vVal, aVal, estWatts.roundToInt()),
            badgeIsDestructive = overLimit,
            confirmText = if (isId) "OK / Terapkan" else "Apply",
            cancelText = if (isId) "Batal" else "Cancel",
            onDismiss = { editSlot = null },
            onConfirm = {
                onSetPreset(slotIdx, vVal, aVal, labelText)
                editSlot = null
            }
        ) {
            OutlinedTextField(
                value = labelText,
                onValueChange = { labelText = it.take(24) },
                label = { Text(if (isId) "Label preset (opsional)" else "Preset label (optional)") },
                placeholder = { Text(if (isId) "cth: Santai 10A" else "e.g. Daily 20A") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            StepSlider(
                label = if (isId) "Tegangan" else "Voltage",
                valueText = "%.1f V".format(Locale.US, vVal),
                rangeText = "${"%.1f".format(Locale.US, limits.minVoltage)}-${"%.1f".format(Locale.US, limits.maxVoltage)} V",
                value = vVal,
                min = limits.minVoltage,
                max = limits.maxVoltage,
                step = 0.1f,
                onValueChange = { vVal = (it * 10f).roundToInt() / 10f }
            )
            StepSlider(
                label = if (isId) "Arus" else "Current",
                valueText = "%.1f A".format(Locale.US, aVal),
                rangeText = "${"%.1f".format(Locale.US, limits.minCurrent)}-${"%.1f".format(Locale.US, limits.maxCurrent)} A",
                value = aVal,
                min = limits.minCurrent,
                max = limits.maxCurrent,
                step = 0.5f,
                onValueChange = { aVal = (it * 10f).roundToInt() / 10f }
            )
            if (overLimit) {
                Text(
                    text = if (isId) {
                        "Estimasi daya (${estWatts.roundToInt()} W) melebihi batas aktif (${state.powerLimitW.toInt()} W)."
                    } else {
                        "Estimated power (${estWatts.roundToInt()} W) exceeds active limit (${state.powerLimitW.toInt()} W)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = c.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.errorBg)
                        .padding(12.dp)
                )
            }
        }
    }

    if (showRenameDialog) {
        var aliasDraft by remember { mutableStateOf(state.deviceAlias) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(if (isId) "Nama Perangkat" else "Device Alias") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isId) {
                            "Simpan nama khusus untuk ${state.connectedName} di ponsel ini. Kosongkan untuk memakai nama bawaan."
                        } else {
                            "Save a local alias for ${state.connectedName} on this phone. Leave blank to use the BLE name."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary
                    )
                    OutlinedTextField(
                        value = aliasDraft,
                        onValueChange = { aliasDraft = it.take(32) },
                        label = { Text(if (isId) "Nama alias" else "Alias name") },
                        placeholder = { Text(if (isId) "cth: Charger Garasi 84V" else "e.g. Garage 84V Charger") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRenameDevice(aliasDraft)
                    showRenameDialog = false
                }) { Text(if (isId) "Simpan" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }

    if (showPowerDialog) {
        val maxW = cfg.limits.maxPowerW.coerceAtLeast(300f)
        var watts by remember { mutableFloatStateOf(state.powerLimitW.coerceIn(300f, maxW)) }
        ParameterSheet(
            title = if (isId) "Batas Daya" else "Power Limit",
            badgeText = "${watts.roundToInt()} W",
            confirmText = if (isId) "Simpan" else "Save",
            cancelText = if (isId) "Batal" else "Cancel",
            onDismiss = { showPowerDialog = false },
            onConfirm = {
                onSetPowerLimit(watts)
                showPowerDialog = false
            }
        ) {
            StepSlider(
                label = if (isId) "Maksimum Daya" else "Max Power",
                valueText = "${watts.roundToInt()} W",
                rangeText = "300-${maxW.roundToInt()} W",
                value = watts,
                min = 300f,
                max = maxW,
                step = 50f,
                onValueChange = { watts = it }
            )
        }
    }

    if (showTwoStageDialog) {
        val limits = cfg.limits
        val active = cfg.twoStageEnabled || (!isHwcdq && (cfg.twoStageCurrent > 0f || cfg.twoStageVoltage > 0f))
        var enabled by remember { mutableStateOf(active) }
        var vVal by remember {
            mutableFloatStateOf(
                (if (cfg.twoStageVoltage > 0f) cfg.twoStageVoltage else (limits.maxVoltage - 3f))
                    .coerceIn(limits.minVoltage, limits.maxVoltage)
            )
        }
        var aVal by remember {
            mutableFloatStateOf(
                (if (cfg.twoStageCurrent > 0f) cfg.twoStageCurrent else 10f)
                    .coerceIn(limits.minCurrent, limits.maxCurrent)
            )
        }
        ParameterSheet(
            title = "Two-Stage Charging",
            badgeText = if (enabled) "%.1f V / %.1f A".format(Locale.US, vVal, aVal) else (if (isId) "Mati" else "Off"),
            confirmText = if (isId) "Simpan" else "Save",
            cancelText = if (isId) "Batal" else "Cancel",
            onDismiss = { showTwoStageDialog = false },
            onConfirm = {
                onSetTwoStage(enabled, vVal, aVal)
                showTwoStageDialog = false
            }
        ) {
            Text(
                text = if (isId) {
                    "Tahap 1 memakai preset aktif. Setelah selesai, charger turun otomatis ke tegangan & arus tahap 2."
                } else {
                    "Stage 1 uses the active preset. Once finished, the charger switches to stage 2 voltage and current."
                },
                style = MaterialTheme.typography.bodySmall,
                color = c.inkSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (isId) "Aktifkan Two-Stage" else "Enable Two-Stage", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            StepSlider(
                label = if (isId) "Tegangan Tahap 2" else "Stage 2 Voltage",
                valueText = "%.1f V".format(Locale.US, vVal),
                rangeText = "${"%.1f".format(Locale.US, limits.minVoltage)}-${"%.1f".format(Locale.US, limits.maxVoltage)} V",
                value = vVal,
                min = limits.minVoltage,
                max = limits.maxVoltage,
                step = 0.1f,
                enabled = enabled,
                onValueChange = { vVal = (it * 10f).roundToInt() / 10f }
            )
            StepSlider(
                label = if (isId) "Arus Tahap 2" else "Stage 2 Current",
                valueText = "%.1f A".format(Locale.US, aVal),
                rangeText = "${"%.1f".format(Locale.US, limits.minCurrent)}-${"%.1f".format(Locale.US, limits.maxCurrent)} A",
                value = aVal,
                min = limits.minCurrent,
                max = limits.maxCurrent,
                step = 0.5f,
                enabled = enabled,
                onValueChange = { aVal = (it * 10f).roundToInt() / 10f }
            )
        }
    }

    if (showSoftStartDialog) {
        val minSec = if (isHwcdq) 1f else 5f
        val maxSec = if (isHwcdq) 60f else 20f
        var enabled by remember { mutableStateOf(cfg.softStartSec > 0) }
        var secVal by remember { mutableFloatStateOf((if (cfg.softStartSec > 0) cfg.softStartSec else 5).toFloat().coerceIn(minSec, maxSec)) }
        ParameterSheet(
            title = "Soft Start",
            badgeText = if (enabled) "${secVal.roundToInt()} s" else (if (isId) "Mati" else "Off"),
            confirmText = if (isId) "Simpan" else "Save",
            cancelText = if (isId) "Batal" else "Cancel",
            onDismiss = { showSoftStartDialog = false },
            onConfirm = {
                onSetSoftStart(if (enabled) secVal.roundToInt() else 0)
                showSoftStartDialog = false
            }
        ) {
            Text(
                text = if (isId) {
                    "Menaikkan output secara bertahap saat menyala untuk mengurangi lonjakan inrush."
                } else {
                    "Ramps output gradually at turn-on to reduce inrush stress."
                },
                style = MaterialTheme.typography.bodySmall,
                color = c.inkSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (isId) "Aktifkan Soft Start" else "Enable Soft Start", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            StepSlider(
                label = if (isId) "Durasi" else "Duration",
                valueText = "${secVal.roundToInt()} s",
                rangeText = if (isId) "${minSec.roundToInt()}-${maxSec.roundToInt()} detik" else "${minSec.roundToInt()}-${maxSec.roundToInt()} sec",
                value = secVal,
                min = minSec,
                max = maxSec,
                step = 1f,
                enabled = enabled,
                onValueChange = { secVal = it }
            )
        }
    }

    if (showDelayDialog) {
        var enabled by remember { mutableStateOf(if (isHwcdq) cfg.autoStopEnabled else cfg.delayShutdownMin > 0) }
        var minVal by remember {
            mutableFloatStateOf((if (cfg.delayShutdownMin > 0) cfg.delayShutdownMin else 1).toFloat().coerceIn(1f, 600f))
        }
        var cutoffA by remember {
            mutableFloatStateOf((if (cfg.shutdownCurrentA > 0f) cfg.shutdownCurrentA else 1.0f).coerceIn(0f, 10f))
        }
        ParameterSheet(
            title = if (isId) "Mati Otomatis Saat Cutoff" else "Auto-Shutdown on Cutoff",
            badgeText = if (enabled) "< %.1f A".format(Locale.US, cutoffA) else (if (isId) "Nonaktif" else "Off"),
            confirmText = if (isId) "Simpan" else "Save",
            cancelText = if (isId) "Batal" else "Cancel",
            onDismiss = { showDelayDialog = false },
            onConfirm = {
                onSetAutoShutdown(enabled, minVal.roundToInt(), cutoffA)
                showDelayDialog = false
            }
        ) {
            Text(
                text = if (isHwcdq) {
                    if (isId) {
                        "Jalan mandiri di modul HW Smart Charger (tanpa Bluetooth HP). Output otomatis mati saat arus turun di bawah Arus Cutoff."
                    } else {
                        "Runs natively on the HW Smart Charger module (no phone BLE needed). Output turns off when current drops below Cutoff Current."
                    }
                } else {
                    if (isId) {
                        "Jalan mandiri di modul charger (tidak butuh Bluetooth HP). Output otomatis mati jika arus turun di bawah Arus Cutoff selama Waktu Tunda."
                    } else {
                        "Runs natively on the charger module (no phone BLE needed). Output shuts down when current stays below Cutoff Current for the Delay Time."
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = c.inkSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isId) "Aktifkan Mati Otomatis" else "Enable Auto-Shutdown",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.ink
                )
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            StepSlider(
                label = if (isId) "Arus Cutoff" else "Cutoff Current",
                valueText = "%.1f A".format(Locale.US, cutoffA),
                rangeText = "0.0-10.0 A",
                value = cutoffA,
                min = 0f,
                max = 10f,
                step = 0.1f,
                enabled = enabled,
                onValueChange = { cutoffA = it }
            )
            if (!isHwcdq) {
                StepSlider(
                    label = if (isId) "Waktu Tunda" else "Delay Time",
                    valueText = if (isId) "${minVal.roundToInt()} mnt" else "${minVal.roundToInt()} min",
                    rangeText = if (isId) "1-600 mnt" else "1-600 min",
                    value = minVal,
                    min = 1f,
                    max = 600f,
                    step = 1f,
                    enabled = enabled,
                    onValueChange = { minVal = it }
                )
            }
        }
    }

    if (showFanCurveDialog) {
        FanCurveDialog(
            config = cfg,
            lang = lang,
            onDismiss = { showFanCurveDialog = false },
            onApply = { draft ->
                onApplyFanCurve(draft)
                showFanCurveDialog = false
            }
        )
    }

    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = {
                Text(
                    if (isHwcdq) (if (isId) "Kata Sandi Perangkat" else "Device Password")
                    else (if (isId) "PIN Perangkat" else "Device PIN")
                )
            },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = {
                        Text(
                            if (isHwcdq) {
                                if (isId) "Kata sandi (kosong = bawaan pabrik)" else "Password (blank = factory default)"
                            } else {
                                if (isId) "PIN lokal (default: 0000)" else "Local PIN (default: 0000)"
                            }
                        )
                    },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (isHwcdq || pin.isNotBlank()) onLoginPin(pin.trim())
                    showPinDialog = false
                }) { Text(if (isId) "Kirim" else "Send") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }

    if (showEtaDialog) {
        var capInput by remember { mutableStateOf(if (batteryCapacityAh > 0) batteryCapacityAh.toString() else "45") }
        var targetDraft by remember { mutableIntStateOf(targetSocPercent) }
        var useMotorSoc by remember { mutableStateOf(motorStartSoc != null) }
        var motorSocDraft by remember {
            mutableFloatStateOf((motorStartSoc ?: t.socPercent.roundToInt()).toFloat().coerceIn(5f, 95f))
        }
        var motorSocTouched by remember { mutableStateOf(false) }
        ParameterSheet(
            title = if (isId) "Estimasi Waktu Cas" else "Charge Time Estimate",
            badgeText = "${capInput.ifBlank { "0" }} Ah -> $targetDraft%",
            confirmText = if (isId) "Simpan" else "Save",
            cancelText = if (isId) "Batal" else "Cancel",
            onDismiss = { showEtaDialog = false },
            onConfirm = {
                val parsedCap = capInput.toIntOrNull()?.coerceIn(0, 500) ?: 45
                onChangeBatteryCapacityAh(parsedCap)
                onChangeTargetSocPercent(targetDraft)
                if (!useMotorSoc) {
                    onSetMotorStartSoc(null)
                } else if (motorStartSoc == null || motorSocTouched) {
                    onSetMotorStartSoc(motorSocDraft.roundToInt())
                }
                showEtaDialog = false
            }
        ) {
            Text(
                text = if (isId) {
                    "Mode Otomatis memakai Est. SOC modul. Aktifkan SOC Motor untuk hasil presisi memakai Ah riil charger."
                } else {
                    "Auto mode uses module Est. SOC. Enable Motor SOC for precise estimates using real delivered Ah."
                },
                style = MaterialTheme.typography.bodySmall,
                color = c.inkSecondary
            )
            OutlinedTextField(
                value = capInput,
                onValueChange = { s -> capInput = s.filter { it.isDigit() }.take(4) },
                label = { Text(if (isId) "Kapasitas baterai (Ah, 0 = mati)" else "Battery capacity (Ah, 0 = off)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(30, 45, 50, 52).forEach { ah ->
                    val active = capInput.toIntOrNull() == ah
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(100.dp))
                            .background(if (active) c.accentTint else c.panel)
                            .border(1.dp, if (active) c.accent else c.divider, RoundedCornerShape(100.dp))
                            .clickable { capInput = ah.toString() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$ah Ah",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (active) c.accent else c.inkSecondary,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Target",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
                listOf(80, 90, 100).forEach { pct ->
                    val active = targetDraft == pct
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(100.dp))
                            .background(if (active) c.accentTint else c.panel)
                            .border(1.dp, if (active) c.accent else c.divider, RoundedCornerShape(100.dp))
                            .clickable { targetDraft = pct },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (active) c.accent else c.inkSecondary,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
            HorizontalDivider(color = c.divider)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isId) "Kalibrasi SOC Motor (Presisi)" else "Motor SOC Calibration (Precise)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.ink
                    )
                    Text(
                        text = if (isId) "Isi angka % di speedometer motor saat ini" else "Enter current % from your bike dashboard",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary
                    )
                }
                Switch(
                    checked = useMotorSoc,
                    onCheckedChange = { checked ->
                        useMotorSoc = checked
                        motorSocTouched = true
                    }
                )
            }
            if (useMotorSoc) {
                StepSlider(
                    label = if (isId) "SOC Motor Saat Ini" else "Current Motor SOC",
                    valueText = "${motorSocDraft.roundToInt()}%",
                    rangeText = "0-95%",
                    value = motorSocDraft,
                    min = 0f,
                    max = 95f,
                    step = 1f,
                    onValueChange = {
                        motorSocDraft = it
                        motorSocTouched = true
                    }
                )
            }
        }
    }
}

private enum class HistoryViewMode { SESSIONS, DAILY }

@Composable
fun HistoryScreen(
    state: AppUiState,
    lang: AppLang,
    tariffPerKwh: Int,
    onLoadHourly: (String) -> List<HourlySummary>,
    onLoadHourSamples: (String, Int) -> List<HistorySample>,
    onLoadSessionSamples: (Long, Long) -> List<HistorySample>,
    onExportDayCsv: (String) -> Unit,
    onExportSessionCsv: (ChargeSessionSummary) -> Unit,
    onExportAllCsv: () -> Unit,
    onDeleteDay: (String) -> Unit,
    onDeleteSession: (ChargeSessionSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val isId = lang == AppLang.ID
    val days = state.dailySummaries
    val sessions = state.chargeSessions
    val hmFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }

    var viewMode by remember { mutableStateOf(HistoryViewMode.SESSIONS) }
    var selectedMetric by remember { mutableStateOf(ChartMetric.OV) }
    var selectedDay by remember { mutableStateOf<String?>(null) }
    var selectedHour by remember { mutableStateOf<Int?>(null) }
    var selectedSessionKey by remember { mutableStateOf<String?>(null) }
    var confirmDeleteDay by remember { mutableStateOf<String?>(null) }
    var confirmDeleteSession by remember { mutableStateOf<ChargeSessionSummary?>(null) }

    LaunchedEffect(days) {
        if (days.isEmpty()) {
            selectedDay = null
            selectedHour = null
        } else if (selectedDay == null || days.none { it.dayKey == selectedDay }) {
            selectedDay = days.first().dayKey
            selectedHour = null
        }
    }

    LaunchedEffect(sessions) {
        if (sessions.isEmpty()) {
            selectedSessionKey = null
        } else if (selectedSessionKey == null || sessions.none { it.sessionKey == selectedSessionKey }) {
            selectedSessionKey = sessions.first().sessionKey
        }
    }

    val selectedSession = remember(selectedSessionKey, sessions) {
        sessions.firstOrNull { it.sessionKey == selectedSessionKey }
    }
    val sessionSamples = remember(selectedSession, sessions) {
        selectedSession?.let { onLoadSessionSamples(it.startMs, it.endMs) } ?: emptyList()
    }

    val hourlyList = remember(selectedDay, days) {
        selectedDay?.let { onLoadHourly(it) } ?: emptyList()
    }
    LaunchedEffect(hourlyList) {
        if (hourlyList.isEmpty()) {
            selectedHour = null
        } else if (selectedHour == null || hourlyList.none { it.hour == selectedHour }) {
            selectedHour = hourlyList.last().hour
        }
    }
    val hourSamples = remember(selectedDay, selectedHour, days) {
        val d = selectedDay
        val h = selectedHour
        if (d != null && h != null) onLoadHourSamples(d, h) else emptyList()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(c.canvas),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isId) "Riwayat Lokal" else "Local History",
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.ink
                    )
                    Text(
                        text = if (isId) {
                            "${sessions.size} sesi  |  ${days.size} hari di SQLite lokal."
                        } else {
                            "${sessions.size} sessions  |  ${days.size} days in local SQLite."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary
                    )
                }
                if (days.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onExportAllCsv,
                        shape = RoundedCornerShape(100.dp),
                        border = BorderStroke(1.dp, c.accent),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Text(
                            text = if (isId) "Ekspor Semua" else "Export All",
                            color = c.accent,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (days.isEmpty()) {
            item {
                CalmEmptyStateCard(
                    title = if (isId) "Belum ada log tersimpan" else "No logs recorded yet",
                    subtitle = if (isId) {
                        "Hubungkan charger di tab Perangkat. Sampel otomatis direkam tiap 5 detik saat mengisi dan tersimpan di SQLite lokal."
                    } else {
                        "Connect a charger in Devices. Samples are recorded automatically every 5s while charging and stored locally in SQLite."
                    },
                    iconType = 2
                )
            }
        } else {
            // Spring-sliding pill switcher: Per Sesi vs Harian (Open UI 1147233961)
            item {
                SlidingSegmentedControl(
                    options = listOf(
                        if (isId) "Per Sesi (${sessions.size})" else "Sessions (${sessions.size})",
                        if (isId) "Harian (${days.size})" else "Daily (${days.size})"
                    ),
                    selectedIndex = if (viewMode == HistoryViewMode.SESSIONS) 0 else 1,
                    onSelect = { idx ->
                        viewMode = if (idx == 0) HistoryViewMode.SESSIONS else HistoryViewMode.DAILY
                    }
                )
            }

            if (viewMode == HistoryViewMode.SESSIONS) {
                // Per-charge session picker strip
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isId) "SESI PENGISIAN" else "CHARGE SESSIONS",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.inkTertiary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            sessions.forEach { sess ->
                                val active = sess.sessionKey == selectedSessionKey
                                val timeSpan = "${hmFmt.format(Date(sess.startMs))}-${hmFmt.format(Date(sess.endMs))}"
                                Column(
                                    modifier = Modifier
                                        .width(204.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (active) c.accentTint else c.surfaceSoft)
                                        .border(
                                            width = if (active) 1.5.dp else 1.dp,
                                            color = if (active) c.accent else c.divider,
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .clickable { selectedSessionKey = sess.sessionKey }
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "${sess.dayKey} · $timeSpan",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (active) c.accent else c.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "DC %.2f · AC %.2f kWh".format(Locale.US, sess.energyWh / 1000f, sess.acEnergyWh / 1000f),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "%.1f Ah · %d min · %.0f °C".format(Locale.US, sess.chargeAh, sess.durationMin, sess.peakTempC),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkTertiary,
                                        maxLines = 1
                                    )
                                    if (tariffPerKwh > 0 && sess.acEnergyWh > 0f) {
                                        Text(
                                            text = "${ElectricityCost.formatIdr(ElectricityCost.estimateIdr(sess.acEnergyWh, tariffPerKwh))} (AC)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.ok,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (sess.faultCount > 0) {
                                        Text(
                                            text = if (isId) "${sess.faultCount} fault" else "${sess.faultCount} faults",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.error,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Session actions row
                selectedSession?.let { sess ->
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { onExportSessionCsv(sess) },
                                shape = RoundedCornerShape(100.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp)
                            ) {
                                Text(
                                    text = if (isId) "Ekspor CSV Sesi" else "Export Session CSV",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { confirmDeleteSession = sess },
                                shape = RoundedCornerShape(100.dp),
                                border = BorderStroke(1.dp, c.error),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                modifier = Modifier.heightIn(min = 46.dp)
                            ) {
                                Text(
                                    text = if (isId) "Hapus" else "Delete",
                                    color = c.error,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Metric filter row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ChartMetric.entries.forEach { metric ->
                            val active = metric == selectedMetric
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(if (active) c.accentTint else c.surfaceSoft)
                                    .border(1.dp, if (active) c.accent else c.divider, RoundedCornerShape(100.dp))
                                    .clickable { selectedMetric = metric },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = metric.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) c.accent else c.inkSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Full-session line chart
                item {
                    val sessLabel = selectedSession?.let {
                        "${it.dayKey} ${hmFmt.format(Date(it.startMs))}-${hmFmt.format(Date(it.endMs))}"
                    } ?: ""
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (sessLabel.isNotEmpty()) {
                            Text(
                                text = if (isId) "Grafik Sesi $sessLabel" else "Session $sessLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }
                        TelemetryLineChart(
                            samples = sessionSamples,
                            metric = selectedMetric,
                            lineColor = c.accent,
                            lang = lang,
                            emptyText = if (isId) {
                                "Butuh minimal 2 titik pada sesi ini untuk menggambar grafik."
                            } else {
                                "Need at least 2 points in this session to draw a chart."
                            }
                        )
                    }
                }

                // Decoded fault explanations for this session
                val sessionFaults = sessionSamples.filter { it.faultCode > 0 }
                if (sessionFaults.isNotEmpty()) {
                    item {
                        RecordedFaultsCard(
                            faultSamples = sessionFaults,
                            isId = isId
                        )
                    }
                }
            } else {
                // Daily picker strip
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isId) "RINGKASAN HARIAN" else "DAILY SUMMARY",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.inkTertiary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            days.forEach { day ->
                                val active = day.dayKey == selectedDay
                                Column(
                                    modifier = Modifier
                                        .width(196.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (active) c.accentTint else c.surfaceSoft)
                                        .border(
                                            width = if (active) 1.5.dp else 1.dp,
                                            color = if (active) c.accent else c.divider,
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .clickable {
                                            selectedDay = day.dayKey
                                            selectedHour = null
                                        }
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = day.dayKey,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (active) c.accent else c.ink
                                    )
                                    Text(
                                        text = "DC %.2f · AC %.2f kWh".format(Locale.US, day.energyWh / 1000f, day.acEnergyWh / 1000f),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkSecondary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "%.1f Ah · %d min · %.0f °C".format(Locale.US, day.chargeAh, day.durationMin, day.peakTempC),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.inkTertiary,
                                        maxLines = 1
                                    )
                                    if (tariffPerKwh > 0 && day.acEnergyWh > 0f) {
                                        Text(
                                            text = "${ElectricityCost.formatIdr(ElectricityCost.estimateIdr(day.acEnergyWh, tariffPerKwh))} (AC)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.ok,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (day.faultCount > 0) {
                                        Text(
                                            text = if (isId) "${day.faultCount} fault" else "${day.faultCount} faults",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.error,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Day actions row
                selectedDay?.let { dayKey ->
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { onExportDayCsv(dayKey) },
                                shape = RoundedCornerShape(100.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp)
                            ) {
                                Text(
                                    text = if (isId) "Ekspor CSV" else "Export CSV",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { confirmDeleteDay = dayKey },
                                shape = RoundedCornerShape(100.dp),
                                border = BorderStroke(1.dp, c.error),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                modifier = Modifier.heightIn(min = 46.dp)
                            ) {
                                Text(
                                    text = if (isId) "Hapus" else "Delete",
                                    color = c.error,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Metric filter row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ChartMetric.entries.forEach { metric ->
                            val active = metric == selectedMetric
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(if (active) c.accentTint else c.surfaceSoft)
                                    .border(1.dp, if (active) c.accent else c.divider, RoundedCornerShape(100.dp))
                                    .clickable { selectedMetric = metric },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = metric.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) c.accent else c.inkSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Hourly breakdown bar/chips (00:00-23:59)
                if (hourlyList.isNotEmpty()) {
                    item {
                        val maxVal = hourlyList.maxOfOrNull { it.metricValue(selectedMetric) }?.coerceAtLeast(1f) ?: 1f
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(c.surfaceSoft)
                                .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (isId) "Detail Per Jam (00:00-23:59)" else "Hourly Breakdown (00:00-23:59)",
                                style = MaterialTheme.typography.titleMedium,
                                color = c.ink
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                hourlyList.forEach { bucket ->
                                    val active = bucket.hour == selectedHour
                                    val v = bucket.metricValue(selectedMetric)
                                    val barH = (20 + (v / maxVal) * 56).dp
                                    Column(
                                        modifier = Modifier
                                            .width(58.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (active) c.accentTint else c.panel)
                                            .border(1.dp, if (active) c.accent else c.divider, RoundedCornerShape(12.dp))
                                            .clickable { selectedHour = bucket.hour }
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "%.0f".format(Locale.US, v),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (active) c.accent else c.inkSecondary
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(18.dp)
                                                .height(barH)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (bucket.faultCount > 0) c.error else c.accent)
                                        )
                                        Text(
                                            text = "%02d:00".format(Locale.US, bucket.hour),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                            color = c.ink
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Hour line chart
                item {
                    val hLabel = selectedHour?.let { "%02d:00-%02d:59".format(Locale.US, it, it) } ?: ""
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (hLabel.isNotEmpty()) {
                            Text(
                                text = if (isId) "Grafik Jam $hLabel" else "Hour $hLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }
                        TelemetryLineChart(
                            samples = hourSamples,
                            metric = selectedMetric,
                            lineColor = c.accent,
                            lang = lang,
                            emptyText = if (isId) {
                                "Butuh minimal 2 titik pada jam ini untuk menggambar grafik."
                            } else {
                                "Need at least 2 points in this hour to draw a chart."
                            }
                        )
                    }
                }

                // Decoded fault explanations for this hour
                val hourFaults = hourSamples.filter { it.faultCode > 0 }
                if (hourFaults.isNotEmpty()) {
                    item {
                        RecordedFaultsCard(
                            faultSamples = hourFaults,
                            isId = isId
                        )
                    }
                }
            }
        }
    }

    confirmDeleteSession?.let { sess ->
        val span = "${sess.dayKey} ${hmFmt.format(Date(sess.startMs))}-${hmFmt.format(Date(sess.endMs))}"
        AlertDialog(
            onDismissRequest = { confirmDeleteSession = null },
            title = { Text(if (isId) "Hapus sesi ini?" else "Delete this session?") },
            text = {
                Text(
                    if (isId) "Semua sampel lokal pada sesi $span akan dihapus permanen."
                    else "All local samples in session $span will be permanently deleted."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSession(sess)
                        confirmDeleteSession = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onAccent)
                ) { Text(if (isId) "Hapus" else "Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSession = null }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }

    confirmDeleteDay?.let { dayKey ->
        AlertDialog(
            onDismissRequest = { confirmDeleteDay = null },
            title = { Text(if (isId) "Hapus riwayat $dayKey?" else "Delete history for $dayKey?") },
            text = {
                Text(
                    if (isId) "Semua sampel lokal pada tanggal ini akan dihapus permanen."
                    else "All local samples for this date will be permanently deleted."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteDay(dayKey)
                        confirmDeleteDay = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onAccent)
                ) { Text(if (isId) "Hapus" else "Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteDay = null }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }
}

@Composable
fun SettingsScreen(
    appVersion: String,
    darkTheme: Boolean,
    keepScreenOn: Boolean,
    showBatteryVisual: Boolean,
    showFanControl: Boolean,
    autoCheckUpdates: Boolean,
    pendingUpdateTag: String?,
    lang: AppLang,
    defaultReadOnly: Boolean,
    autoReconnect: Boolean,
    bgMonitor: Boolean,
    tariffPerKwh: Int,
    batteryCapacityAh: Int,
    retentionDays: Int,
    storedDayCount: Int,
    rawFrameCount: Int,
    onToggleTheme: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleBatteryVisual: (Boolean) -> Unit,
    onToggleFanControl: (Boolean) -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onToggleLang: (AppLang) -> Unit,
    onToggleDefaultReadOnly: (Boolean) -> Unit,
    onToggleAutoReconnect: (Boolean) -> Unit,
    onToggleBgMonitor: (Boolean) -> Unit,
    onChangeTariffPerKwh: (Int) -> Unit,
    onChangeBatteryCapacityAh: (Int) -> Unit,
    onChangeRetentionDays: (Int) -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenRepo: () -> Unit,
    onCopyDiagnostics: () -> Unit,
    onClearAllHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val isId = lang == AppLang.ID
    var confirmClearAll by remember { mutableStateOf(false) }
    var showTariffDialog by remember { mutableStateOf(false) }
    var showCapacityDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(c.canvas),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isId) "Pengaturan" else "Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.ink
                )
                Text(
                    text = if (isId) "Tampilan, koneksi, notifikasi, tarif listrik, penyimpanan lokal, dan pembaruan."
                    else "Display, connection, alerts, tariff, local storage, and updates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
            }
        }

        // Display & Language (grouped card)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isId) "TAMPILAN & BAHASA" else "DISPLAY & LANGUAGE",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkTertiary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surfaceSoft)
                        .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isId) "Mode Gelap" else "Dark Theme",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink
                            )
                            Text(
                                text = if (isId) "Nyaman untuk garasi redup" else "Comfortable in dim workshops",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary
                            )
                        }
                        Switch(
                            checked = darkTheme,
                            onCheckedChange = onToggleTheme,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.onAccent,
                                checkedTrackColor = c.accent
                            )
                        )
                    }
                    HorizontalDivider(color = c.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isId) "Layar Tetap Menyala" else "Keep Screen On",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink
                            )
                            Text(
                                text = if (isId) "Cegah layar tidur saat memantau charging" else "Prevents screen timeout while monitoring",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary
                            )
                        }
                        Switch(
                            checked = keepScreenOn,
                            onCheckedChange = onToggleKeepScreenOn,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.onAccent,
                                checkedTrackColor = c.accent
                            )
                        )
                    }
                    HorizontalDivider(color = c.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isId) "Tampilan Baterai SOC" else "Battery Visual Card",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink
                            )
                            Text(
                                text = if (isId) "Grafis baterai besar + animasi ngecas di Monitor" else "Large battery gauge with charging animation in Monitor",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary
                            )
                        }
                        Switch(
                            checked = showBatteryVisual,
                            onCheckedChange = onToggleBatteryVisual,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.onAccent,
                                checkedTrackColor = c.accent
                            )
                        )
                    }
                    HorizontalDivider(color = c.divider)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isId) "Bahasa" else "Language",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.ink
                        )
                        SlidingSegmentedControl(
                            options = listOf("Indonesia", "English"),
                            selectedIndex = if (lang == AppLang.ID) 0 else 1,
                            onSelect = { idx ->
                                onToggleLang(if (idx == 0) AppLang.ID else AppLang.EN)
                            }
                        )
                    }
                }
            }
        }

        // Connection, Safety & Background Alerts (grouped card)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isId) "KONEKSI & KESELAMATAN" else "CONNECTION & SAFETY",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkTertiary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surfaceSoft)
                        .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isId) "Sambung Otomatis" else "Auto-Reconnect",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink
                            )
                            Text(
                                text = if (isId) "Hubungkan ulang ke charger terakhir saat app dibuka" else "Reconnect to last charger on app launch",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary
                            )
                        }
                        Switch(
                            checked = autoReconnect,
                            onCheckedChange = onToggleAutoReconnect,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.onAccent,
                                checkedTrackColor = c.accent
                            )
                        )
                    }
                    HorizontalDivider(color = c.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isId) "Kunci Baca-Saja saat konek" else "Read-Only Lock on connect",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink
                            )
                            Text(
                                text = if (isId) "Mencegah perintah terkirim tidak sengaja" else "Prevents accidental writes on connect",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary
                            )
                        }
                        Switch(
                            checked = defaultReadOnly,
                            onCheckedChange = onToggleDefaultReadOnly,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.onAccent,
                                checkedTrackColor = c.accent
                            )
                        )
                    }
                    HorizontalDivider(color = c.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isId) "Pantau di Latar & Notifikasi" else "Background Monitor & Alerts",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink
                            )
                            Text(
                                text = if (isId) "Tetap rekam log SQLite saat layar mati + notif selesai/fault" else "Keep SQLite logging with screen off + finish/fault alerts",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary
                            )
                        }
                        Switch(
                            checked = bgMonitor,
                            onCheckedChange = onToggleBgMonitor,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.onAccent,
                                checkedTrackColor = c.accent
                            )
                        )
                    }
                    HorizontalDivider(color = c.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isId) "Kontrol Kipas PWM Eksternal" else "External PWM Fan Control",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink
                            )
                            Text(
                                text = if (isId) {
                                    "Tampilkan kurva kipas & mode hening di Monitor (khusus modul dengan board kipas PWM)"
                                } else {
                                    "Show fan curve & silent mode in Monitor (only for modded PWM fan boards)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary
                            )
                        }
                        Switch(
                            checked = showFanControl,
                            onCheckedChange = onToggleFanControl,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.onAccent,
                                checkedTrackColor = c.accent
                            )
                        )
                    }
                }
            }
        }

        // Electricity Tariff & Local Storage (grouped card)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isId) "BIAYA & PENYIMPANAN LOKAL" else "COST & LOCAL STORAGE",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkTertiary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surfaceSoft)
                        .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isId) "Tarif Listrik (Rp/kWh)" else "Electricity Tariff (Rp/kWh)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink
                            )
                            Text(
                                text = if (tariffPerKwh > 0) "${ElectricityCost.formatIdr(tariffPerKwh.toLong())}/kWh" else (if (isId) "Nonaktif" else "Off"),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (tariffPerKwh > 0) c.accent else c.inkSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        val presets = listOf(0 to (if (isId) "Mati" else "Off"), 1445 to "1.445", 1700 to "1.700")
                        val isCustom = tariffPerKwh > 0 && presets.none { it.first == tariffPerKwh }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            presets.forEach { (rate, label) ->
                                val active = tariffPerKwh == rate
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(100.dp))
                                        .background(if (active) c.accentTint else c.panel)
                                        .border(1.dp, if (active) c.accent else c.divider, RoundedCornerShape(100.dp))
                                        .clickable { onChangeTariffPerKwh(rate) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) c.accent else c.inkSecondary
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(if (isCustom) c.accentTint else c.panel)
                                    .border(1.dp, if (isCustom) c.accent else c.divider, RoundedCornerShape(100.dp))
                                    .clickable { showTariffDialog = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isId) "Kustom" else "Custom",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isCustom) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isCustom) c.accent else c.inkSecondary
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = c.divider)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isId) "Kapasitas Baterai (ETA)" else "Battery Capacity (ETA)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink
                            )
                            Text(
                                text = if (batteryCapacityAh > 0) "$batteryCapacityAh Ah" else (if (isId) "Nonaktif" else "Off"),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (batteryCapacityAh > 0) c.accent else c.inkSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        val capPresets = listOf(0 to (if (isId) "Mati" else "Off"), 30 to "30 Ah", 45 to "45 Ah", 50 to "50 Ah")
                        val isCapCustom = batteryCapacityAh > 0 && capPresets.none { it.first == batteryCapacityAh }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            capPresets.forEach { (ah, label) ->
                                val active = batteryCapacityAh == ah
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(100.dp))
                                        .background(if (active) c.accentTint else c.panel)
                                        .border(1.dp, if (active) c.accent else c.divider, RoundedCornerShape(100.dp))
                                        .clickable { onChangeBatteryCapacityAh(ah) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) c.accent else c.inkSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(if (isCapCustom) c.accentTint else c.panel)
                                    .border(1.dp, if (isCapCustom) c.accent else c.divider, RoundedCornerShape(100.dp))
                                    .clickable { showCapacityDialog = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isId) "Kustom" else "Custom",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isCapCustom) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isCapCustom) c.accent else c.inkSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = c.divider)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isId) "Retensi Log SQLite Lokal" else "Local SQLite Retention",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.ink
                        )
                        val retValues = listOf(30, 90, 0)
                        val retLabels = listOf(
                            if (isId) "30 Hari" else "30 Days",
                            if (isId) "90 Hari" else "90 Days",
                            if (isId) "Semua" else "Keep All"
                        )
                        val retIdx = retValues.indexOf(retentionDays).coerceAtLeast(0)
                        SlidingSegmentedControl(
                            options = retLabels,
                            selectedIndex = retIdx,
                            onSelect = { idx -> onChangeRetentionDays(retValues[idx]) }
                        )
                    }
                }
            }
        }

        // Dedicated App Update Card + Auto-Check Toggle + GitHub Repo Link
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceSoft)
                    .border(1.dp, if (pendingUpdateTag != null) c.accent else c.divider, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isId) "Pembaruan Aplikasi" else "App Updates",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink
                        )
                        Text(
                            text = "${GitHubUpdateChecker.DEFAULT_REPO} · v$appVersion",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary
                        )
                    }
                    if (pendingUpdateTag != null) {
                        Text(
                            text = pendingUpdateTag,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = c.onAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(c.accent)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = if (pendingUpdateTag != null) {
                        if (isId) "Versi baru $pendingUpdateTag siap diunduh dari GitHub."
                        else "New release $pendingUpdateTag is ready to download from GitHub."
                    } else if (isId) {
                        "Periksa rilis terbaru, baca timeline changelog, dan pasang APK bertanda tangan langsung dari GitHub."
                    } else {
                        "Check for signed releases, inspect the changelog timeline, and install directly from GitHub."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isId) "Notifikasi Pembaruan Otomatis" else "Automatic Update Alerts",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.ink
                        )
                        Text(
                            text = if (isId) "Cek rilis baru saat app dibuka (maks. tiap 6 jam)" else "Check GitHub on launch (at most every 6 hours)",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary
                        )
                    }
                    Switch(
                        checked = autoCheckUpdates,
                        onCheckedChange = onToggleAutoCheckUpdates,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = c.onAccent,
                            checkedTrackColor = c.accent
                        )
                    )
                }
                Button(
                    onClick = onCheckUpdates,
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        if (pendingUpdateTag != null) {
                            if (isId) "Lihat & Unduh $pendingUpdateTag" else "View & Download $pendingUpdateTag"
                        } else {
                            if (isId) "Cek Pembaruan & Changelog" else "Check Updates & Changelog"
                        }
                    )
                }
                OutlinedButton(
                    onClick = onOpenRepo,
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(1.dp, c.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = if (isId) "Buka Repositori GitHub" else "Open GitHub Repository",
                        color = c.accent
                    )
                }
            }
        }

        // Offline BLE Diagnostics Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceSoft)
                    .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isId) "Diagnostik BLE (Offline)" else "BLE Diagnostics (Offline)",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink
                    )
                    Text(
                        text = "$rawFrameCount ${if (isId) "frame" else "frames"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary
                    )
                }
                Text(
                    text = if (isId) {
                        "Salin ringkasan modul dan 25 frame hex RX terakhir (tanpa PIN/GPS) untuk laporan bug di GitHub Issues."
                    } else {
                        "Copy module summary and the last 25 raw RX hex frames (no PIN/GPS) for GitHub Issue debugging."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
                OutlinedButton(
                    onClick = onCopyDiagnostics,
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(1.dp, c.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = if (isId) "Salin Log Frame Mentah" else "Copy Raw Hex Log",
                        color = c.ink
                    )
                }
            }
        }

        // Destructive action grouped near bottom (Checklist Design: mobile-settings)
        if (storedDayCount > 0) {
            item {
                OutlinedButton(
                    onClick = { confirmClearAll = true },
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(1.dp, c.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = if (isId) "Hapus Semua Riwayat Lokal ($storedDayCount hari)" else "Clear All Local History ($storedDayCount days)",
                        color = c.error
                    )
                }
            }
        }

        // About & Privacy
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.panel)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "LibreCAN v$appVersion · GPL-3.0",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.ink,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (isId) {
                        "Clean-room BLE lokal. Tanpa WebSocket cloud, tanpa GPS, tanpa analitik. Internet hanya aktif saat kamu menekan Cek Pembaruan."
                    } else {
                        "Clean-room local BLE controller. No cloud WebSocket, no GPS, no analytics. Network is only used when you tap Check Updates."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
            }
        }
    }

    if (showTariffDialog) {
        var input by remember { mutableStateOf(if (tariffPerKwh > 0) tariffPerKwh.toString() else "1445") }
        AlertDialog(
            onDismissRequest = { showTariffDialog = false },
            title = { Text(if (isId) "Tarif Listrik (Rp/kWh)" else "Electricity Tariff (Rp/kWh)") },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { s -> input = s.filter { it.isDigit() }.take(6) },
                    label = { Text("Rp / kWh") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = input.toIntOrNull()?.coerceIn(0, 100_000) ?: 0
                    onChangeTariffPerKwh(parsed)
                    showTariffDialog = false
                }) { Text(if (isId) "Simpan" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showTariffDialog = false }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }

    if (showCapacityDialog) {
        var input by remember { mutableStateOf(if (batteryCapacityAh > 0) batteryCapacityAh.toString() else "45") }
        AlertDialog(
            onDismissRequest = { showCapacityDialog = false },
            title = { Text(if (isId) "Kapasitas Baterai (Ah)" else "Battery Capacity (Ah)") },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { s -> input = s.filter { it.isDigit() }.take(4) },
                    label = { Text("Ah (0 = ${if (isId) "nonaktif" else "off"})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = input.toIntOrNull()?.coerceIn(0, 500) ?: 45
                    onChangeBatteryCapacityAh(parsed)
                    showCapacityDialog = false
                }) { Text(if (isId) "Simpan" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCapacityDialog = false }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text(if (isId) "Hapus semua riwayat?" else "Delete all history?") },
            text = {
                Text(
                    if (isId) "Seluruh database riwayat lokal akan dikosongkan permanen."
                    else "The entire local history database will be permanently cleared."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllHistory()
                        confirmClearAll = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onAccent)
                ) { Text(if (isId) "Hapus Semua" else "Delete All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }
}

@Composable
private fun RecordedFaultsCard(
    faultSamples: List<HistorySample>,
    isId: Boolean
) {
    val c = LocalLibreCanColors.current
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val hasHardFault = remember(faultSamples) {
        faultSamples.any { CanProtocol.isHardFaultCode(it.faultCode) }
    }
    val grouped = remember(faultSamples) {
        faultSamples.groupBy { it.faultCode }.entries.map { (code, items) ->
            Triple(code, items.first().timestampMs, items.size)
        }
    }
    val accentColor = if (hasHardFault) c.error else c.warn
    val containerColor = if (hasHardFault) c.errorBg else c.warnTint

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor)
            .border(1.dp, accentColor.copy(alpha = 0.40f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = if (hasHardFault) {
                if (isId) "Penjelasan Fault Tercatat" else "Recorded Fault Details"
            } else {
                if (isId) "Catatan Status & Peringatan" else "Status & Warning Notes"
            },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = accentColor
        )
        grouped.forEach { (code, firstTs, count) ->
            val countSuffix = if (count > 1) " (${count}x)" else ""
            val rowIsHard = CanProtocol.isHardFaultCode(code)
            Text(
                text = "${timeFmt.format(Date(firstTs))}  ·  ${CanProtocol.faultLabel(code, isId)}$countSuffix",
                style = MaterialTheme.typography.bodySmall,
                color = if (hasHardFault && !rowIsHard) c.inkSecondary else c.ink
            )
        }
    }
}

@Composable
private fun MetricWell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(c.panel)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = c.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ParameterSheet(
    title: String,
    badgeText: String? = null,
    badgeIsDestructive: Boolean = false,
    confirmText: String,
    cancelText: String,
    confirmIsDestructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit
) {
    val c = LocalLibreCanColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceSoft,
        contentColor = c.ink,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = c.cardBorder)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.ink,
                    modifier = Modifier.weight(1f)
                )
                if (!badgeText.isNullOrBlank()) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (badgeIsDestructive) c.error else c.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .background(if (badgeIsDestructive) c.errorBg else c.accentTint)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                content()
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(1.dp, c.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(cancelText, color = c.ink)
                }
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (confirmIsDestructive) c.error else c.accent,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(confirmText)
                }
            }
        }
    }
}

@Composable
private fun InfoRow(
    leftLabel: String,
    leftValue: String,
    rightLabel: String,
    rightValue: String
) {
    val c = LocalLibreCanColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = leftLabel, style = MaterialTheme.typography.bodySmall, color = c.inkSecondary)
            Text(text = leftValue, style = MaterialTheme.typography.bodyMedium, color = c.ink)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(text = rightLabel, style = MaterialTheme.typography.bodySmall, color = c.inkSecondary)
            Text(text = rightValue, style = MaterialTheme.typography.bodyMedium, color = c.ink)
        }
    }
}

@Composable
private fun ActionRow(
    title: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val c = LocalLibreCanColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) c.ink else c.inkTertiary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) c.accent else c.inkTertiary
        )
    }
}
