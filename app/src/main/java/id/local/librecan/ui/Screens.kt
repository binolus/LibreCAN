package id.local.librecan.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.local.librecan.ble.AppUiState
import id.local.librecan.ble.ConnectionState
import id.local.librecan.ble.ScannedDevice
import id.local.librecan.data.ChartMetric
import id.local.librecan.protocol.AppLang
import id.local.librecan.ui.theme.LocalLibreCanColors
import java.util.Locale

@Composable
fun ScannerScreen(
    state: AppUiState,
    lang: AppLang,
    onScanClick: () -> Unit,
    onDeviceClick: (ScannedDevice) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val isId = lang == AppLang.ID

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
                        "Cari modul CAN_, CEV_, atau ODM_ di sekitar. Semua koneksi berjalan lokal tanpa server."
                    } else {
                        "Scan for nearby CAN_, CEV_, or ODM_ modules. Connections stay local with no server."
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
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.accentTint)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isId) "Terhubung" else "Connected",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accent,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = state.connectedName,
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onDisconnect,
                        shape = RoundedCornerShape(100.dp),
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text(
                            text = if (isId) "Putuskan" else "Disconnect",
                            color = c.accent,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = onScanClick,
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.accent,
                    contentColor = c.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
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
        }

        if (state.scanError != null || state.connectionError != null) {
            item {
                val msg = state.connectionError ?: state.scanError ?: ""
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.errorBg)
                        .padding(14.dp)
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

        item {
            HorizontalDivider(color = c.divider, thickness = 1.dp, modifier = Modifier.padding(top = 4.dp))
        }

        if (state.devices.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (state.scanning) {
                            if (isId) "Mencari sinyal BLE di sekitar..." else "Looking for BLE signals nearby..."
                        } else {
                            if (isId) "Belum ada perangkat ditemukan" else "No devices found yet"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink
                    )
                    Text(
                        text = if (isId) {
                            "Pastikan charger menyala lalu tekan Pindai Perangkat."
                        } else {
                            "Make sure the charger is powered on and tap Scan Devices."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary
                    )
                }
            }
        } else {
            items(state.devices, key = { it.address }) { dev ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, if (dev.supported) c.cardBorder else c.divider, RoundedCornerShape(8.dp))
                        .background(if (dev.supported) c.canvas else c.surfaceSoft)
                        .clickable(enabled = dev.supported) { onDeviceClick(dev) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dev.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (dev.supported) c.ink else c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${dev.address}  |  ${dev.rssi} dBm",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkTertiary
                        )
                    }
                    if (dev.supported) {
                        Text(
                            text = if (isId) "Hubungkan" else "Connect",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.accent,
                            fontWeight = FontWeight.SemiBold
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
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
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
}

@Composable
fun MonitorScreen(
    state: AppUiState,
    lang: AppLang,
    onSetReadOnly: (Boolean) -> Unit,
    onSetOutput: (Boolean) -> Unit,
    onSetPreset: (Int, Float, Float) -> Unit,
    onSetPowerLimit: (Float) -> Unit,
    onSetTwoStage: (Boolean, Float, Float) -> Unit,
    onSetSoftStart: (Int) -> Unit,
    onSetDelayShutdown: (Int) -> Unit,
    onSetSilent: (Boolean) -> Unit,
    onSetSilentMaxFan: (Int) -> Unit,
    onSetSilentMaxCurrent: (Int) -> Unit,
    onSetFanInitial: (Int) -> Unit,
    onSetFanMax: (Int) -> Unit,
    onSetFanTempAccel: (Int) -> Unit,
    onSetFanCurrentAccel: (Float) -> Unit,
    onLoginPin: (String) -> Unit,
    onRefreshConfig: () -> Unit,
    onGoScanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val isId = lang == AppLang.ID
    val t = state.telemetry
    val cfg = state.config
    val isConnected = state.connectionState == ConnectionState.READY

    var confirmOutputTarget by remember { mutableStateOf<Boolean?>(null) }
    var editSlot by remember { mutableStateOf<Int?>(null) }
    var showPowerDialog by remember { mutableStateOf(false) }
    var showTwoStageDialog by remember { mutableStateOf(false) }
    var showSoftStartDialog by remember { mutableStateOf(false) }
    var showDelayDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var fanDialog by remember { mutableStateOf<FanDialogType?>(null) }

    if (!isConnected) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(c.canvas)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isId) "Belum terhubung ke charger" else "No charger connected",
                style = MaterialTheme.typography.headlineSmall,
                color = c.ink
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (isId) {
                    "Pilih perangkat CAN_ dari tab Perangkat untuk mulai memantau dan mengatur charger."
                } else {
                    "Pick a CAN_ device in the Devices tab to monitor and configure your charger."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkSecondary
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onGoScanner,
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.height(48.dp)
            ) {
                Text(if (isId) "Buka Daftar Perangkat" else "Open Device List")
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(c.canvas),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header status row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.connectedName,
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${state.deviceInfo.canFamily.label}  |  FW ${"%.2f".format(Locale.US, state.deviceInfo.fwVersion)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeColor = if (t.outputOn) c.ok else c.inkTertiary
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(c.panel)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(activeColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (t.outputOn) "OUTPUT ON" else "STANDBY",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(
                        onClick = onRefreshConfig,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text(
                            text = if (isId) "Segarkan" else "Sync",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // PIN lock reminder when charger has not confirmed login yet
        if (!cfg.loggedIn) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.panel)
                        .border(1.dp, c.warn, RoundedCornerShape(8.dp))
                        .clickable { showPinDialog = true }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isId) "Perangkat belum terbuka (PIN)" else "Device locked (PIN needed)",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.warn,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isId) {
                                "Masukkan PIN agar perubahan preset & pengaturan diterima charger."
                            } else {
                                "Enter the device PIN so the charger accepts preset and config writes."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary
                        )
                    }
                    Text(
                        text = if (isId) "Buka" else "Unlock",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Active fault banner (text + color, never color-only)
        if (state.activeFaults.isNotEmpty()) {
            item {
                val hasHardFault = state.activeFaults.any { !it.isStatusOnly }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (hasHardFault) c.errorBg else c.panel)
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

        // Focal readout block (DJI crisp showroom numeral scale)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.surfaceSoft)
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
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
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "V",
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = c.divider, thickness = 1.dp)
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricItem(
                        label = if (isId) "Arus" else "Current",
                        value = "%.2f A".format(Locale.US, t.outputCurrent)
                    )
                    MetricItem(
                        label = if (isId) "Daya" else "Power",
                        value = "%.0f W".format(Locale.US, t.outputPower)
                    )
                    MetricItem(
                        label = if (isId) "Efisiensi" else "Efficiency",
                        value = if (t.efficiencyPercent > 0f) "%.1f%%".format(Locale.US, t.efficiencyPercent) else "--"
                    )
                }
            }
        }

        // Secondary readings
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                InfoRow(
                    leftLabel = if (isId) "Input AC" else "AC Input",
                    leftValue = "%.1f V  /  %.2f A".format(Locale.US, t.inputVoltage, t.inputCurrent),
                    rightLabel = if (isId) "Daya AC" else "AC Power",
                    rightValue = "%.0f W".format(Locale.US, t.inputPower)
                )
                HorizontalDivider(color = c.divider)
                InfoRow(
                    leftLabel = if (isId) "Suhu Out / In" else "Temp Out / In",
                    leftValue = "%.1f / %.1f °C".format(Locale.US, t.outputTemp, t.inputTemp),
                    rightLabel = "SOC",
                    rightValue = "%.0f%%".format(Locale.US, t.socPercent)
                )
                HorizontalDivider(color = c.divider)
                InfoRow(
                    leftLabel = if (isId) "Sesi Ini" else "Session",
                    leftValue = "%.2f Ah  /  %.0f Wh".format(Locale.US, t.sessionAh, t.sessionWh),
                    rightLabel = if (isId) "Total" else "Total",
                    rightValue = "%.2f kWh".format(Locale.US, t.totalWh / 1000f)
                )
            }
        }

        // Safety Read-Only Lock
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, if (state.readOnlyLock) c.cardBorder else c.warn, RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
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
        }

        // Primary output control button
        item {
            val targetOn = !t.outputOn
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
                    .height(48.dp)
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

        // 4 preset slots (2x2 clean grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isId) "Preset Tegangan & Arus" else "Voltage & Current Presets",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink
                )
                cfg.presets.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { slot ->
                            val selected = slot.index == cfg.activeSlot
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) c.accentTint else c.surfaceSoft)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) c.accent else c.divider,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable(enabled = !state.readOnlyLock) { editSlot = slot.index }
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "Preset ${slot.index}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) c.accent else c.inkSecondary
                                )
                                Text(
                                    text = "%.1f V".format(Locale.US, slot.voltage),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = c.ink
                                )
                                Text(
                                    text = "%.1f A".format(Locale.US, slot.current),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Charging protections & modes (Power limit, Two-Stage, Soft Start, Delay Shutdown)
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isId) "Mode Pengisian" else "Charging Modes",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                ActionRow(
                    title = if (isId) "Batas Daya" else "Power Limit",
                    value = "${state.powerLimitW.toInt()} W",
                    enabled = !state.readOnlyLock,
                    onClick = { showPowerDialog = true }
                )
                HorizontalDivider(color = c.divider)
                val twoStageOn = cfg.twoStageCurrent > 0f || cfg.twoStageVoltage > 0f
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
                    title = if (isId) "Soft Start" else "Soft Start",
                    value = if (cfg.softStartSec > 0) "${cfg.softStartSec} s" else (if (isId) "Mati" else "Off"),
                    enabled = !state.readOnlyLock,
                    onClick = { showSoftStartDialog = true }
                )
                HorizontalDivider(color = c.divider)
                ActionRow(
                    title = if (isId) "Tunda Mati" else "Delay Shutdown",
                    value = if (cfg.delayShutdownMin > 0) "${cfg.delayShutdownMin} min" else (if (isId) "Nonaktif" else "Off"),
                    enabled = !state.readOnlyLock,
                    onClick = { showDelayDialog = true }
                )
                HorizontalDivider(color = c.divider)
                ActionRow(
                    title = if (isId) "PIN Perangkat" else "Device PIN",
                    value = if (cfg.loggedIn) (if (isId) "Terbuka" else "Unlocked") else (if (isId) "Masukkan" else "Enter"),
                    enabled = true,
                    onClick = { showPinDialog = true }
                )
            }
        }

        // Fan curve & silent mode
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isId) "Kurva Kipas & Mode Hening" else "Fan Curve & Silent Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                ActionRow(
                    title = if (isId) "Mode Hening" else "Silent Mode",
                    value = if (cfg.silentEnabled) (if (isId) "Aktif" else "On") else (if (isId) "Mati" else "Off"),
                    enabled = !state.readOnlyLock,
                    onClick = { onSetSilent(!cfg.silentEnabled) }
                )
                HorizontalDivider(color = c.divider)
                ActionRow(
                    title = if (isId) "Maks Kipas Mode Hening" else "Silent Max Fan",
                    value = "${cfg.silentMaxFan} (50..200)",
                    enabled = !state.readOnlyLock,
                    onClick = { fanDialog = FanDialogType.SILENT_MAX_FAN }
                )
                HorizontalDivider(color = c.divider)
                ActionRow(
                    title = if (isId) "Maks Arus Mode Hening" else "Silent Max Current",
                    value = "${cfg.silentMaxCurrent} A",
                    enabled = !state.readOnlyLock,
                    onClick = { fanDialog = FanDialogType.SILENT_MAX_CURRENT }
                )
                HorizontalDivider(color = c.divider)
                ActionRow(
                    title = if (isId) "Kipas Awal (LFS)" else "Initial Fan (LFS)",
                    value = "${cfg.fanInitialSpeed} (20..200)",
                    enabled = !state.readOnlyLock,
                    onClick = { fanDialog = FanDialogType.INITIAL_SPEED }
                )
                HorizontalDivider(color = c.divider)
                ActionRow(
                    title = if (isId) "Kipas Maksimum (MFS)" else "Max Fan (MFS)",
                    value = "${cfg.fanMaxSpeed} (200..255)",
                    enabled = !state.readOnlyLock,
                    onClick = { fanDialog = FanDialogType.MAX_SPEED }
                )
                HorizontalDivider(color = c.divider)
                ActionRow(
                    title = if (isId) "Akselerasi Suhu (UFS)" else "Temp Accel (UFS)",
                    value = "${cfg.fanTempAccel} (2..20)",
                    enabled = !state.readOnlyLock,
                    onClick = { fanDialog = FanDialogType.TEMP_ACCEL }
                )
                HorizontalDivider(color = c.divider)
                ActionRow(
                    title = if (isId) "Akselerasi Arus (AFS)" else "Current Accel (AFS)",
                    value = "%.1f (0.1..3.0)".format(Locale.US, cfg.fanCurrentAccel),
                    enabled = !state.readOnlyLock,
                    onClick = { fanDialog = FanDialogType.CURRENT_ACCEL }
                )
            }
        }
    }

    // --- Dialogs ---

    confirmOutputTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmOutputTarget = null },
            title = {
                Text(
                    if (target) (if (isId) "Nyalakan output?" else "Turn output ON?")
                    else (if (isId) "Matikan output?" else "Turn output OFF?")
                )
            },
            text = {
                Text(
                    if (isId) "Pastikan kabel dan beban baterai sudah terpasang aman."
                    else "Make sure battery leads and load connections are secure."
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSetOutput(target)
                    confirmOutputTarget = null
                }) { Text(if (isId) "Konfirmasi" else "Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { confirmOutputTarget = null }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }

    editSlot?.let { slotIdx ->
        val slot = cfg.presets.firstOrNull { it.index == slotIdx }
        val limits = cfg.limits
        var vText by remember(slotIdx) { mutableStateOf("%.1f".format(Locale.US, slot?.voltage ?: limits.minVoltage)) }
        var aText by remember(slotIdx) { mutableStateOf("%.1f".format(Locale.US, slot?.current ?: limits.minCurrent)) }
        AlertDialog(
            onDismissRequest = { editSlot = null },
            title = { Text("Preset $slotIdx") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = vText,
                        onValueChange = { vText = it },
                        label = { Text("${if (isId) "Tegangan" else "Voltage"} (${limits.minVoltage}..${limits.maxVoltage} V)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = aText,
                        onValueChange = { aText = it },
                        label = { Text("${if (isId) "Arus" else "Current"} (${limits.minCurrent}..${limits.maxCurrent} A)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = vText.toFloatOrNull() ?: slot?.voltage ?: limits.minVoltage
                    val a = aText.toFloatOrNull() ?: slot?.current ?: limits.minCurrent
                    onSetPreset(slotIdx, v, a)
                    editSlot = null
                }) { Text(if (isId) "Terapkan" else "Apply") }
            },
            dismissButton = {
                TextButton(onClick = { editSlot = null }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }

    if (showPowerDialog) {
        var text by remember { mutableStateOf(state.powerLimitW.toInt().toString()) }
        AlertDialog(
            onDismissRequest = { showPowerDialog = false },
            title = { Text(if (isId) "Batas Daya (W)" else "Power Limit (W)") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("300..${cfg.limits.maxPowerW.toInt()} W") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    text.toFloatOrNull()?.let { onSetPowerLimit(it) }
                    showPowerDialog = false
                }) { Text(if (isId) "Simpan" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showPowerDialog = false }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }

    if (showTwoStageDialog) {
        val limits = cfg.limits
        val active = cfg.twoStageCurrent > 0f || cfg.twoStageVoltage > 0f
        var enabled by remember { mutableStateOf(active) }
        var vText by remember {
            mutableStateOf("%.1f".format(Locale.US, if (cfg.twoStageVoltage > 0f) cfg.twoStageVoltage else (limits.maxVoltage - 3f)))
        }
        var aText by remember {
            mutableStateOf("%.1f".format(Locale.US, if (cfg.twoStageCurrent > 0f) cfg.twoStageCurrent else 10f))
        }
        AlertDialog(
            onDismissRequest = { showTwoStageDialog = false },
            title = { Text(if (isId) "Two-Stage Charging" else "Two-Stage Charging") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isId) {
                            "Tahap 1 memakai preset aktif. Setelah tahap 1 selesai, charger otomatis turun ke tegangan & arus tahap 2 (float/top-off)."
                        } else {
                            "Stage 1 uses the active preset. Once finished, the charger automatically switches to stage 2 voltage and current (float/top-off)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (isId) "Aktifkan Two-Stage" else "Enable Two-Stage", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                    OutlinedTextField(
                        value = vText,
                        onValueChange = { vText = it },
                        enabled = enabled,
                        label = { Text("${if (isId) "Tegangan Tahap 2" else "Stage 2 Voltage"} (${limits.minVoltage}..${limits.maxVoltage} V)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = aText,
                        onValueChange = { aText = it },
                        enabled = enabled,
                        label = { Text("${if (isId) "Arus Tahap 2" else "Stage 2 Current"} (${limits.minCurrent}..${limits.maxCurrent} A)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = vText.toFloatOrNull() ?: limits.minVoltage
                    val a = aText.toFloatOrNull() ?: limits.minCurrent
                    onSetTwoStage(enabled, v, a)
                    showTwoStageDialog = false
                }) { Text(if (isId) "Simpan" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showTwoStageDialog = false }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }

    if (showSoftStartDialog) {
        var enabled by remember { mutableStateOf(cfg.softStartSec > 0) }
        var secText by remember { mutableStateOf((if (cfg.softStartSec > 0) cfg.softStartSec else 5).toString()) }
        AlertDialog(
            onDismissRequest = { showSoftStartDialog = false },
            title = { Text("Soft Start") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isId) {
                            "Menaikkan tegangan/arus secara bertahap saat output menyala untuk mengurangi lonjakan inrush."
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
                        Text(if (isId) "Aktifkan Soft Start" else "Enable Soft Start", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                    OutlinedTextField(
                        value = secText,
                        onValueChange = { secText = it },
                        enabled = enabled,
                        label = { Text(if (isId) "Durasi (5..20 detik)" else "Duration (5..20 sec)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val s = if (enabled) (secText.toIntOrNull() ?: 5) else 0
                    onSetSoftStart(s)
                    showSoftStartDialog = false
                }) { Text(if (isId) "Simpan" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSoftStartDialog = false }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }

    if (showDelayDialog) {
        var text by remember { mutableStateOf(cfg.delayShutdownMin.toString()) }
        AlertDialog(
            onDismissRequest = { showDelayDialog = false },
            title = { Text(if (isId) "Tunda Mati (menit)" else "Delay Shutdown (min)") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("0..600 min") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    text.toIntOrNull()?.let { onSetDelayShutdown(it) }
                    showDelayDialog = false
                }) { Text(if (isId) "Simpan" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showDelayDialog = false }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }

    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(if (isId) "PIN Perangkat" else "Device PIN") },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text(if (isId) "PIN lokal (default: 0000)" else "Local PIN (default: 0000)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (pin.isNotBlank()) onLoginPin(pin.trim())
                    showPinDialog = false
                }) { Text(if (isId) "Kirim" else "Send") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }

    fanDialog?.let { kind ->
        val (title, hint, initial, isDecimal) = when (kind) {
            FanDialogType.INITIAL_SPEED -> FanDialogSpec(
                if (isId) "Kipas Awal (LFS)" else "Initial Fan Speed (LFS)",
                "20..200", cfg.fanInitialSpeed.toString(), false
            )
            FanDialogType.MAX_SPEED -> FanDialogSpec(
                if (isId) "Kipas Maksimum (MFS)" else "Max Fan Speed (MFS)",
                "200..255", cfg.fanMaxSpeed.toString(), false
            )
            FanDialogType.TEMP_ACCEL -> FanDialogSpec(
                if (isId) "Akselerasi Suhu (UFS)" else "Temp Acceleration (UFS)",
                "2..20", cfg.fanTempAccel.toString(), false
            )
            FanDialogType.CURRENT_ACCEL -> FanDialogSpec(
                if (isId) "Akselerasi Arus (AFS)" else "Current Acceleration (AFS)",
                "0.1..3.0", "%.1f".format(Locale.US, cfg.fanCurrentAccel.coerceAtLeast(0.1f)), true
            )
            FanDialogType.SILENT_MAX_FAN -> FanDialogSpec(
                if (isId) "Maks Kipas Mode Hening" else "Silent Max Fan",
                "50..200", cfg.silentMaxFan.toString(), false
            )
            FanDialogType.SILENT_MAX_CURRENT -> FanDialogSpec(
                if (isId) "Maks Arus Mode Hening" else "Silent Max Current",
                "5..255 A", cfg.silentMaxCurrent.toString(), false
            )
        }
        var valueText by remember(kind) { mutableStateOf(initial) }
        AlertDialog(
            onDismissRequest = { fanDialog = null },
            title = { Text(title) },
            text = {
                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = it },
                    label = { Text(hint) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (isDecimal) KeyboardType.Decimal else KeyboardType.Number
                    ),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    when (kind) {
                        FanDialogType.INITIAL_SPEED -> valueText.toIntOrNull()?.let(onSetFanInitial)
                        FanDialogType.MAX_SPEED -> valueText.toIntOrNull()?.let(onSetFanMax)
                        FanDialogType.TEMP_ACCEL -> valueText.toIntOrNull()?.let(onSetFanTempAccel)
                        FanDialogType.CURRENT_ACCEL -> valueText.toFloatOrNull()?.let(onSetFanCurrentAccel)
                        FanDialogType.SILENT_MAX_FAN -> valueText.toIntOrNull()?.let(onSetSilentMaxFan)
                        FanDialogType.SILENT_MAX_CURRENT -> valueText.toIntOrNull()?.let(onSetSilentMaxCurrent)
                    }
                    fanDialog = null
                }) { Text(if (isId) "Simpan" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { fanDialog = null }) { Text(if (isId) "Batal" else "Cancel") }
            }
        )
    }
}

private enum class FanDialogType {
    INITIAL_SPEED, MAX_SPEED, TEMP_ACCEL, CURRENT_ACCEL, SILENT_MAX_FAN, SILENT_MAX_CURRENT
}

private data class FanDialogSpec(
    val title: String,
    val hint: String,
    val initial: String,
    val isDecimal: Boolean
)

@Composable
fun HistorySettingsScreen(
    state: AppUiState,
    appVersion: String,
    darkTheme: Boolean,
    lang: AppLang,
    onToggleTheme: (Boolean) -> Unit,
    onToggleLang: (AppLang) -> Unit,
    onCheckUpdates: () -> Unit,
    onExportCsv: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val isId = lang == AppLang.ID
    var selectedMetric by remember { mutableStateOf(ChartMetric.OV) }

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
                    text = if (isId) "Riwayat Lokal" else "Local History",
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.ink
                )
                Text(
                    text = if (isId) {
                        "${state.history.size} sampel tersimpan di perangkat (maks 360)."
                    } else {
                        "${state.history.size} samples stored on device (max 360)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
            }
        }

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
                            .height(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) c.accentTint else c.surfaceSoft)
                            .border(1.dp, if (active) c.accent else c.divider, RoundedCornerShape(8.dp))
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

        item {
            TelemetryLineChart(
                samples = state.history,
                metric = selectedMetric,
                lineColor = c.accent,
                emptyText = if (isId) {
                    "Belum cukup data untuk grafik. Hubungkan charger terlebih dahulu."
                } else {
                    "Not enough samples yet. Connect a charger first."
                }
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onExportCsv,
                    enabled = state.history.isNotEmpty(),
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(if (isId) "Ekspor CSV" else "Export CSV")
                }
                OutlinedButton(
                    onClick = onClearHistory,
                    enabled = state.history.isNotEmpty(),
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(1.dp, c.cardBorder),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(if (isId) "Hapus" else "Clear", color = c.ink)
                }
            }
        }

        item { HorizontalDivider(color = c.divider) }

        item {
            Text(
                text = if (isId) "Pengaturan" else "Settings",
                style = MaterialTheme.typography.titleMedium,
                color = c.ink
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isId) "Tema Gelap" else "Dark Theme",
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
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isId) "Bahasa" else "Language",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.ink
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLang.entries.forEach { option ->
                        val active = option == lang
                        Box(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) c.accentTint else c.surfaceSoft)
                                .border(1.dp, if (active) c.accent else c.divider, RoundedCornerShape(8.dp))
                                .clickable { onToggleLang(option) }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (option == AppLang.ID) "ID" else "EN",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) c.accent else c.inkSecondary
                            )
                        }
                    }
                }
            }
        }

        item { HorizontalDivider(color = c.divider) }

        item {
            ActionRow(
                title = if (isId) "Pembaruan & Changelog" else "Updates & Changelog",
                value = "v$appVersion",
                enabled = true,
                onClick = onCheckUpdates
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.panel)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "LibreCAN v$appVersion",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.ink,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (isId) {
                        "Implementasi clean-room lokal. Tanpa WebSocket cloud, tanpa GPS, tanpa analitik. Koneksi jaringan hanya saat kamu membuka Pembaruan GitHub."
                    } else {
                        "Local clean-room implementation. No cloud WebSocket, no GPS, no analytics. Network is only used when you open GitHub Updates."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
            }
        }
    }
}

@Composable
private fun MetricItem(label: String, value: String) {
    val c = LocalLibreCanColors.current
    Column {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = c.inkSecondary)
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = c.ink)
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
