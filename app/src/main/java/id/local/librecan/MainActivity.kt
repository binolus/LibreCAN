package id.local.librecan

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.core.content.ContextCompat
import id.local.librecan.ble.BleManager
import id.local.librecan.data.LocalHistoryCsv
import id.local.librecan.protocol.AppLang
import id.local.librecan.ui.HistorySettingsScreen
import id.local.librecan.ui.MonitorScreen
import id.local.librecan.ui.ScannerScreen
import id.local.librecan.ui.UpdateScreen
import id.local.librecan.ui.UpdateUiState
import id.local.librecan.ui.theme.LibreCanTheme
import id.local.librecan.ui.theme.LocalLibreCanColors
import id.local.librecan.update.GitHubUpdateChecker
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var bleManager: BleManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        bleManager = BleManager(this)

        setContent {
            val prefs = remember { getSharedPreferences("librecan_prefs", MODE_PRIVATE) }
            var darkTheme by rememberSaveable { mutableStateOf(prefs.getBoolean("dark", false)) }
            var lang by rememberSaveable {
                mutableStateOf(if (prefs.getString("lang", "ID") == "EN") AppLang.EN else AppLang.ID)
            }
            var currentTab by rememberSaveable { mutableIntStateOf(0) }
            val state by bleManager.state.collectAsState()
            val scope = rememberCoroutineScope()
            val updateChecker = remember { GitHubUpdateChecker(this) }
            val appVersion = remember {
                runCatching { packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.0" }
                    .getOrDefault("1.0.0")
            }
            var updateState by remember { mutableStateOf(UpdateUiState()) }

            fun checkForUpdates() {
                updateState = updateState.copy(
                    visible = true,
                    isChecking = true,
                    error = null,
                    installTriggered = false
                )
                scope.launch {
                    val result = updateChecker.fetchReleases(GitHubUpdateChecker.DEFAULT_REPO, appVersion)
                    result.onSuccess { (info, history) ->
                        updateState = updateState.copy(
                            isChecking = false,
                            updateInfo = info,
                            releaseHistory = history,
                            error = null
                        )
                    }.onFailure { err ->
                        updateState = updateState.copy(
                            isChecking = false,
                            error = err.message ?: "Could not reach GitHub Releases"
                        )
                    }
                }
            }

            fun downloadAndInstallUpdate() {
                val info = updateState.updateInfo ?: return
                val url = info.apkDownloadUrl ?: return
                updateState = updateState.copy(
                    isDownloading = true,
                    downloadedBytes = 0L,
                    totalBytes = info.apkSizeBytes,
                    error = null
                )
                scope.launch {
                    val result = updateChecker.downloadAndTriggerInstall(
                        apkUrl = url,
                        expectedBytes = info.apkSizeBytes
                    ) { downloaded, total ->
                        updateState = updateState.copy(
                            downloadedBytes = downloaded,
                            totalBytes = total
                        )
                    }
                    result.onSuccess {
                        updateState = updateState.copy(isDownloading = false, installTriggered = true)
                    }.onFailure { err ->
                        updateState = updateState.copy(
                            isDownloading = false,
                            error = err.message ?: "Download failed"
                        )
                    }
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                if (results.values.all { it }) {
                    bleManager.startScan()
                } else {
                    Toast.makeText(
                        this,
                        if (lang == AppLang.ID) "Izin Bluetooth diperlukan" else "Bluetooth permission required",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            val csvExportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("text/csv")
            ) { uri ->
                if (uri != null) {
                    val csv = LocalHistoryCsv.toCsv(state.history)
                    runCatching {
                        contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(csv.toByteArray(Charsets.UTF_8))
                        }
                    }.onSuccess {
                        Toast.makeText(
                            this,
                            if (lang == AppLang.ID) "CSV tersimpan" else "CSV saved",
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure {
                        Toast.makeText(this, it.message ?: "Export failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            fun requestScan() {
                val needed = requiredBlePermissions()
                val missing = needed.any {
                    ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
                }
                if (missing) {
                    permissionLauncher.launch(needed)
                } else {
                    bleManager.startScan()
                }
            }

            LibreCanTheme(darkTheme = darkTheme) {
                val c = LocalLibreCanColors.current
                val view = LocalView.current
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !darkTheme
                    controller.isAppearanceLightNavigationBars = !darkTheme
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(c.canvas)
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    // Compact top bar (DJI hairline header)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "LibreCAN",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = c.ink
                        )
                        Text(
                            text = if (lang == AppLang.ID) "Lokal" else "Offline",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary
                        )
                    }
                    HorizontalDivider(color = c.divider, thickness = 1.dp)

                    if (updateState.visible) {
                        UpdateScreen(
                            state = updateState,
                            appVersion = appVersion,
                            repoSlug = GitHubUpdateChecker.DEFAULT_REPO,
                            lang = lang,
                            onRetry = { checkForUpdates() },
                            onDownload = { downloadAndInstallUpdate() },
                            onBack = { updateState = updateState.copy(visible = false) },
                            modifier = Modifier
                                .weight(1f)
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        )
                    } else {
                        Box(modifier = Modifier.weight(1f)) {
                            when (currentTab) {
                                0 -> ScannerScreen(
                                    state = state,
                                    lang = lang,
                                    onScanClick = { requestScan() },
                                    onDeviceClick = {
                                        bleManager.connect(it)
                                        currentTab = 1
                                    },
                                    onDisconnect = { bleManager.disconnect() }
                                )

                                1 -> MonitorScreen(
                                    state = state,
                                    lang = lang,
                                    onSetReadOnly = { bleManager.setReadOnlyLock(it) },
                                    onSetOutput = { bleManager.setPowerOutput(it) },
                                    onSetPreset = { s, v, a -> bleManager.setPreset(s, v, a) },
                                    onSetPowerLimit = { bleManager.setPowerLimit(it) },
                                    onSetTwoStage = { en, v, a -> bleManager.setTwoStage(en, v, a) },
                                    onSetSoftStart = { bleManager.setSoftStart(it) },
                                    onSetDelayShutdown = { bleManager.setDelayShutdown(it) },
                                    onSetSilent = { bleManager.setSilentMode(it) },
                                    onSetSilentMaxFan = { bleManager.setSilentMaxFan(it) },
                                    onSetSilentMaxCurrent = { bleManager.setSilentMaxCurrent(it) },
                                    onSetFanInitial = { bleManager.setFanInitialSpeed(it) },
                                    onSetFanMax = { bleManager.setFanMaxSpeed(it) },
                                    onSetFanTempAccel = { bleManager.setFanTempAccel(it) },
                                    onSetFanCurrentAccel = { bleManager.setFanCurrentAccel(it) },
                                    onLoginPin = { bleManager.loginDevice(it) },
                                    onRefreshConfig = { bleManager.pollConfig() },
                                    onGoScanner = { currentTab = 0 }
                                )

                                2 -> HistorySettingsScreen(
                                    state = state,
                                    appVersion = appVersion,
                                    darkTheme = darkTheme,
                                    lang = lang,
                                    onToggleTheme = { enabled ->
                                        darkTheme = enabled
                                        prefs.edit().putBoolean("dark", enabled).apply()
                                    },
                                    onToggleLang = { chosen ->
                                        lang = chosen
                                        prefs.edit().putString("lang", chosen.name).apply()
                                    },
                                    onCheckUpdates = { checkForUpdates() },
                                    onExportCsv = {
                                        csvExportLauncher.launch("librecan_session_${System.currentTimeMillis()}.csv")
                                    },
                                    onClearHistory = { bleManager.clearHistory() }
                                )
                            }
                        }

                        // Bottom nav (3 tabs, 60dp height, icons + labels + haptic + fault dot)
                        HorizontalDivider(color = c.divider, thickness = 1.dp)
                        BottomTabBar(
                            currentTab = currentTab,
                            lang = lang,
                            hasHardFault = state.activeFaults.any { !it.isStatusOnly },
                            onSelect = { currentTab = it },
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        )
                    }
                }
            }
        }
    }

    private fun requiredBlePermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN
            )
        }

    override fun onDestroy() {
        bleManager.release()
        super.onDestroy()
    }
}

@Composable
private fun BottomTabBar(
    currentTab: Int,
    lang: AppLang,
    hasHardFault: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val haptic = LocalHapticFeedback.current
    val labels = if (lang == AppLang.ID) {
        listOf("Perangkat", "Monitor", "Riwayat")
    } else {
        listOf("Devices", "Monitor", "History")
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .background(c.canvas),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { idx, label ->
            val selected = idx == currentTab
            val tint = if (selected) c.accent else c.inkSecondary
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(60.dp)
                    .clickable {
                        if (!selected) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(idx)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(0.42f)
                            .height(2.dp)
                            .background(c.accent)
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box {
                        Canvas(modifier = Modifier.size(20.dp)) {
                            val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            val w = size.width
                            val h = size.height
                            when (idx) {
                                0 -> {
                                    // Minimal radar/BLE signal icon
                                    drawCircle(tint, radius = 2.2.dp.toPx(), center = Offset(w / 2f, h * 0.72f))
                                    val arc1 = Path().apply {
                                        moveTo(w * 0.28f, h * 0.50f)
                                        quadraticTo(w / 2f, h * 0.28f, w * 0.72f, h * 0.50f)
                                    }
                                    val arc2 = Path().apply {
                                        moveTo(w * 0.14f, h * 0.34f)
                                        quadraticTo(w / 2f, h * 0.04f, w * 0.86f, h * 0.34f)
                                    }
                                    drawPath(arc1, tint, style = stroke)
                                    drawPath(arc2, tint, style = stroke)
                                }
                                1 -> {
                                    // Minimal meter/gauge icon
                                    drawCircle(tint, radius = w * 0.42f, center = Offset(w / 2f, h / 2f), style = stroke)
                                    drawLine(
                                        tint,
                                        start = Offset(w / 2f, h / 2f),
                                        end = Offset(w * 0.72f, h * 0.30f),
                                        strokeWidth = 1.8.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                                else -> {
                                    // Minimal trend chart icon
                                    val line = Path().apply {
                                        moveTo(w * 0.12f, h * 0.75f)
                                        lineTo(w * 0.38f, h * 0.50f)
                                        lineTo(w * 0.60f, h * 0.62f)
                                        lineTo(w * 0.88f, h * 0.24f)
                                    }
                                    drawPath(line, tint, style = stroke)
                                    drawLine(tint, Offset(w * 0.12f, h * 0.84f), Offset(w * 0.88f, h * 0.84f), 1.4.dp.toPx(), StrokeCap.Round)
                                }
                            }
                        }
                        if (idx == 1 && hasHardFault) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(c.error)
                            )
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = tint
                    )
                }
            }
        }
    }
}
