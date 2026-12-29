package id.local.librecan

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import id.local.librecan.ble.BleManager
import id.local.librecan.ble.ConnectionState
import id.local.librecan.data.LocalHistoryCsv
import id.local.librecan.data.MotorSocCalibration
import id.local.librecan.data.MotorSocCalibrationPolicy
import id.local.librecan.protocol.AppLang
import id.local.librecan.ui.AppTabs
import id.local.librecan.ui.BackAction
import id.local.librecan.ui.BackNavState
import id.local.librecan.ui.BackNavigation
import id.local.librecan.ui.HistoryScreen
import id.local.librecan.ui.MonitorScreen
import id.local.librecan.ui.ScannerScreen
import id.local.librecan.ui.SettingsScreen
import id.local.librecan.ui.UpdateScreen
import id.local.librecan.ui.UpdateUiState
import id.local.librecan.ui.theme.LibreCanTheme
import id.local.librecan.ui.theme.LocalLibreCanColors
import id.local.librecan.update.GitHubUpdateChecker
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : ComponentActivity() {

    private val bleManager: BleManager
        get() = (application as LibreCanApp).bleManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val prefs = remember { getSharedPreferences("librecan_prefs", MODE_PRIVATE) }
            var darkTheme by rememberSaveable { mutableStateOf(prefs.getBoolean("dark", false)) }
            var keepScreenOn by rememberSaveable { mutableStateOf(prefs.getBoolean("keep_screen_on", false)) }
            var showBatteryVisual by rememberSaveable { mutableStateOf(prefs.getBoolean("show_battery_visual", true)) }
            var showFanControl by rememberSaveable { mutableStateOf(prefs.getBoolean("show_fan_control", false)) }
            var autoCheckUpdates by rememberSaveable { mutableStateOf(prefs.getBoolean("auto_check_updates", true)) }
            var updateBannerDismissed by rememberSaveable { mutableStateOf(false) }
            var defaultReadOnly by rememberSaveable { mutableStateOf(prefs.getBoolean("default_readonly", true)) }
            var autoReconnect by rememberSaveable { mutableStateOf(prefs.getBoolean("auto_reconnect", false)) }
            var bgMonitor by rememberSaveable { mutableStateOf(prefs.getBoolean("bg_monitor", false)) }
            var tariffPerKwh by rememberSaveable { mutableIntStateOf(prefs.getInt("tariff_idr_kwh", 0)) }
            var batteryCapacityAh by rememberSaveable { mutableIntStateOf(prefs.getInt("battery_capacity_ah", 45)) }
            var targetSocPercent by rememberSaveable { mutableIntStateOf(prefs.getInt("target_soc_pct", 100)) }
            var motorCalibration by remember {
                val savedSoc = prefs.getInt("motor_cal_soc", -1)
                val savedAh = prefs.getFloat("motor_cal_ah", 0f)
                val savedMac = prefs.getString("motor_cal_mac", "") ?: ""
                val savedAt = prefs.getLong("motor_cal_time_ms", 0L)
                val loaded = if (savedSoc in 0..99 && savedAt > 0L) {
                    val candidate = MotorSocCalibration(
                        startSocPercent = savedSoc,
                        startSessionAh = savedAh.coerceAtLeast(0f),
                        deviceAddress = savedMac,
                        savedAtMs = savedAt
                    )
                    if (System.currentTimeMillis() - candidate.savedAtMs <= MotorSocCalibrationPolicy.MAX_AGE_MS) {
                        candidate
                    } else {
                        prefs.edit()
                            .remove("motor_cal_soc")
                            .remove("motor_cal_ah")
                            .remove("motor_cal_mac")
                            .remove("motor_cal_time_ms")
                            .apply()
                        null
                    }
                } else null
                mutableStateOf(loaded)
            }
            fun updateMotorCalibration(cal: MotorSocCalibration?) {
                motorCalibration = cal
                prefs.edit().apply {
                    if (cal == null) {
                        remove("motor_cal_soc")
                        remove("motor_cal_ah")
                        remove("motor_cal_mac")
                        remove("motor_cal_time_ms")
                    } else {
                        putInt("motor_cal_soc", cal.startSocPercent)
                        putFloat("motor_cal_ah", cal.startSessionAh)
                        putString("motor_cal_mac", cal.deviceAddress)
                        putLong("motor_cal_time_ms", cal.savedAtMs)
                    }
                }.apply()
            }
            var retentionDays by rememberSaveable { mutableIntStateOf(prefs.getInt("retention_days", 30)) }
            var lang by rememberSaveable {
                mutableStateOf(if (prefs.getString("lang", "ID") == "EN") AppLang.EN else AppLang.ID)
            }
            val navStateSaver = remember {
                listSaver<BackNavState, Int>(
                    save = { listOf(it.currentTab) + it.tabHistory },
                    restore = { saved ->
                        val tab = saved.firstOrNull()?.coerceIn(AppTabs.DEVICES, AppTabs.SETTINGS) ?: AppTabs.DEVICES
                        val history = if (saved.size > 1) saved.drop(1) else emptyList()
                        BackNavState(currentTab = tab, tabHistory = history, lastExitPromptMs = null)
                    }
                )
            }
            var navState by rememberSaveable(stateSaver = navStateSaver) {
                mutableStateOf(BackNavState(currentTab = AppTabs.DEVICES))
            }
            val currentTab = navState.currentTab
            var activeExitToast by remember { mutableStateOf<Toast?>(null) }
            var pendingExportDay by remember { mutableStateOf<String?>(null) }
            var pendingExportRange by remember { mutableStateOf<Pair<Long, Long>?>(null) }

            DisposableEffect(Unit) {
                onDispose {
                    activeExitToast?.cancel()
                    activeExitToast = null
                }
            }

            fun cancelExitToast() {
                activeExitToast?.cancel()
                activeExitToast = null
            }

            val state by bleManager.state.collectAsState()
            val scope = rememberCoroutineScope()
            val updateChecker = remember { GitHubUpdateChecker(this) }
            val appVersion = remember {
                runCatching { packageManager.getPackageInfo(packageName, 0).versionName ?: "2.3" }
                    .getOrDefault("2.3")
            }

            // Persist motor SOC calibration across BLE disconnects / app restarts.
            // Auto-reset only on new physical session (sessionAh drop after full telemetry), different charger MAC, or >12h expiry.
            LaunchedEffect(state.connectedAddress, state.hasFullTelemetry, state.telemetry.sessionAh) {
                val cal = motorCalibration ?: return@LaunchedEffect
                if (MotorSocCalibrationPolicy.shouldInvalidate(
                        cal = cal,
                        connectedAddress = state.connectedAddress,
                        hasFullTelemetry = state.hasFullTelemetry,
                        currentSessionAh = state.telemetry.sessionAh,
                        nowMs = System.currentTimeMillis()
                    )
                ) {
                    updateMotorCalibration(null)
                }
            }
            var updateState by remember { mutableStateOf(UpdateUiState()) }

            fun navigateToTab(target: Int, recordHistory: Boolean = true, clearHistory: Boolean = false) {
                cancelExitToast()
                navState = BackNavigation.navigateToTab(
                    state = navState,
                    targetTab = target,
                    recordHistory = recordHistory,
                    clearHistory = clearHistory
                )
            }

            BackHandler(enabled = true) {
                val action = BackNavigation.onBackPressed(
                    state = navState,
                    updateScreenVisible = updateState.visible,
                    updateDownloading = updateState.isDownloading,
                    isConnected = state.connectionState == ConnectionState.READY,
                    nowMs = SystemClock.elapsedRealtime()
                )
                when (action) {
                    is BackAction.CloseUpdateScreen -> {
                        updateState = updateState.copy(visible = false)
                        navState = action.newState
                    }
                    BackAction.BlockDuringDownload -> {
                        activeExitToast?.cancel()
                        activeExitToast = Toast.makeText(
                            this@MainActivity,
                            if (lang == AppLang.ID) "Sedang mengunduh pembaruan..." else "Update download in progress...",
                            Toast.LENGTH_SHORT
                        ).also { it.show() }
                    }
                    is BackAction.NavigateToTab -> {
                        cancelExitToast()
                        navState = action.newState
                    }
                    is BackAction.ShowExitPrompt -> {
                        navState = action.newState
                        activeExitToast?.cancel()
                        activeExitToast = Toast.makeText(
                            this@MainActivity,
                            if (lang == AppLang.ID) "Tekan kembali sekali lagi untuk keluar" else "Press back again to exit",
                            Toast.LENGTH_SHORT
                        ).also { it.show() }
                    }
                    BackAction.ExitApp -> {
                        activeExitToast?.cancel()
                        activeExitToast = null
                        finish()
                    }
                }
            }

            fun openGitHubRepo() {
                val url = "https://github.com/${GitHubUpdateChecker.DEFAULT_REPO}"
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            }

            fun copyDiagnostics() {
                val report = bleManager.buildDiagnosticReport(appVersion)
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("LibreCAN Diagnostics", report))
                Toast.makeText(
                    this,
                    if (lang == AppLang.ID) "Log diagnostik BLE disalin ke clipboard" else "BLE diagnostic log copied to clipboard",
                    Toast.LENGTH_SHORT
                ).show()
            }

            val notifPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                bgMonitor = granted
                bleManager.syncBackgroundService(granted)
                if (!granted) {
                    Toast.makeText(
                        this,
                        if (lang == AppLang.ID) "Izin notifikasi diperlukan untuk pantauan latar" else "Notification permission required for background monitor",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            fun toggleBackgroundMonitor(enable: Boolean) {
                if (!enable) {
                    bgMonitor = false
                    bleManager.syncBackgroundService(false)
                    return
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    bgMonitor = true
                    bleManager.syncBackgroundService(true)
                }
            }

            LaunchedEffect(Unit) {
                if (autoReconnect) {
                    val hasPerms = requiredBlePermissions().all {
                        ContextCompat.checkSelfPermission(this@MainActivity, it) == PackageManager.PERMISSION_GRANTED
                    }
                    if (hasPerms && bleManager.tryAutoReconnect()) {
                        navigateToTab(AppTabs.MONITOR, recordHistory = false, clearHistory = true)
                    }
                }
            }

            fun postUpdateNotification(versionTag: String) {
                if (prefs.getString("last_notified_update_tag", "") == versionTag) return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    return
                }
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val channel = NotificationChannel(
                    UPDATE_CHANNEL_ID,
                    if (lang == AppLang.ID) "Pembaruan Aplikasi" else "App Updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                nm.createNotificationChannel(channel)
                val openIntent = PendingIntent.getActivity(
                    this@MainActivity,
                    UPDATE_NOTIF_ID,
                    Intent(this@MainActivity, MainActivity::class.java).apply {
                        putExtra(EXTRA_OPEN_UPDATE, true)
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notif = NotificationCompat.Builder(this@MainActivity, UPDATE_CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(if (lang == AppLang.ID) "Pembaruan LibreCAN $versionTag tersedia" else "LibreCAN $versionTag available")
                    .setContentText(if (lang == AppLang.ID) "Ketuk untuk melihat changelog dan unduh APK terbaru." else "Tap to view changelog and download the latest APK.")
                    .setContentIntent(openIntent)
                    .setAutoCancel(true)
                    .build()
                runCatching {
                    nm.notify(UPDATE_NOTIF_ID, notif)
                    prefs.edit().putString("last_notified_update_tag", versionTag).apply()
                }
            }

            fun checkForUpdates(silent: Boolean = false) {
                if (!silent) {
                    cancelExitToast()
                    navState = navState.copy(lastExitPromptMs = null)
                    updateState = updateState.copy(
                        visible = true,
                        isChecking = true,
                        error = null,
                        installTriggered = false
                    )
                }
                scope.launch {
                    val result = updateChecker.fetchReleases(GitHubUpdateChecker.DEFAULT_REPO, appVersion)
                    result.onSuccess { (info, history) ->
                        prefs.edit().putLong("last_auto_update_check_ms", System.currentTimeMillis()).apply()
                        updateState = updateState.copy(
                            isChecking = false,
                            updateInfo = info,
                            releaseHistory = history,
                            error = null
                        )
                        if (silent && info?.isNewer == true) {
                            postUpdateNotification(info.versionTag)
                        }
                    }.onFailure { err ->
                        if (!silent) {
                            updateState = updateState.copy(
                                isChecking = false,
                                error = err.message ?: "Could not reach GitHub Releases"
                            )
                        }
                    }
                }
            }

            LaunchedEffect(autoCheckUpdates) {
                if (intent?.getBooleanExtra(EXTRA_OPEN_UPDATE, false) == true) {
                    intent?.removeExtra(EXTRA_OPEN_UPDATE)
                    checkForUpdates(silent = false)
                } else if (autoCheckUpdates) {
                    val lastCheck = prefs.getLong("last_auto_update_check_ms", 0L)
                    if (System.currentTimeMillis() - lastCheck >= AUTO_UPDATE_COOLDOWN_MS) {
                        checkForUpdates(silent = true)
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
                    val range = pendingExportRange
                    val day = pendingExportDay
                    val samples = when {
                        range != null -> bleManager.getSamplesInRange(range.first, range.second)
                        day != null -> bleManager.getSamplesForDay(day)
                        else -> bleManager.getAllStoredSamples()
                    }
                    val csv = LocalHistoryCsv.toCsv(samples)
                    runCatching {
                        contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(csv.toByteArray(Charsets.UTF_8))
                        }
                    }.onSuccess {
                        Toast.makeText(
                            this,
                            if (lang == AppLang.ID) "CSV tersimpan (${samples.size} baris)" else "CSV saved (${samples.size} rows)",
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
                    if (keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(c.canvas)
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                color = c.inkSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(c.panel)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        val connected = state.connectionState == ConnectionState.READY
                        val pillBg = when {
                            connected && state.telemetry.outputOn -> c.okTint
                            state.scanning || state.connectionState == ConnectionState.CONNECTING -> c.accentTint
                            else -> c.panel
                        }
                        val pillFg = when {
                            connected && state.telemetry.outputOn -> c.ok
                            state.scanning || state.connectionState == ConnectionState.CONNECTING -> c.accent
                            else -> c.inkSecondary
                        }
                        val pillText = when {
                            connected && state.telemetry.outputOn -> "ON"
                            connected -> "OFF"
                            state.connectionState == ConnectionState.CONNECTING -> if (lang == AppLang.ID) "KONEK" else "LINK"
                            state.scanning -> "SCAN"
                            else -> if (lang == AppLang.ID) "SIAGA" else "IDLE"
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(pillBg)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(pillFg)
                            )
                            Text(
                                text = pillText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = pillFg
                            )
                        }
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
                            onOpenRepo = { openGitHubRepo() },
                            onBack = {
                                updateState = updateState.copy(visible = false)
                                navState = navState.copy(lastExitPromptMs = null)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        )
                    } else {
                        val pendingUpdate = updateState.updateInfo?.takeIf { it.isNewer }
                        if (pendingUpdate != null && !updateBannerDismissed) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(c.accentTint)
                                    .clickable {
                                        if (updateState.releaseHistory.isNotEmpty()) {
                                            updateState = updateState.copy(visible = true, error = null)
                                        } else {
                                            checkForUpdates(silent = false)
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(c.accent)
                                )
                                Text(
                                    text = if (lang == AppLang.ID) {
                                        "Pembaruan ${pendingUpdate.versionTag} tersedia"
                                    } else {
                                        "Update ${pendingUpdate.versionTag} available"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.ink,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (lang == AppLang.ID) "Unduh" else "Update",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.onAccent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(100.dp))
                                        .background(c.accent)
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                                Text(
                                    text = "×",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = c.inkSecondary,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { updateBannerDismissed = true }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            HorizontalDivider(color = c.divider, thickness = 1.dp)
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            Crossfade(
                                targetState = currentTab,
                                animationSpec = tween(durationMillis = 160),
                                label = "tabCrossfade"
                            ) { activeTab ->
                            when (activeTab) {
                                0 -> ScannerScreen(
                                    state = state,
                                    lang = lang,
                                    resolveAlias = { mac -> bleManager.getDeviceAlias(mac) },
                                    onScanClick = { requestScan() },
                                    onDeviceClick = {
                                        bleManager.connect(it)
                                        navigateToTab(AppTabs.MONITOR)
                                    },
                                    onManualConnect = { rawInput ->
                                        val needed = requiredBlePermissions()
                                        val missing = needed.any {
                                            ContextCompat.checkSelfPermission(this@MainActivity, it) != PackageManager.PERMISSION_GRANTED
                                        }
                                        if (missing) {
                                            permissionLauncher.launch(needed)
                                            false
                                        } else {
                                            val ok = bleManager.connectManual(rawInput)
                                            if (ok) navigateToTab(AppTabs.MONITOR)
                                            ok
                                        }
                                    },
                                    onDisconnect = {
                                        bleManager.disconnect()
                                        navigateToTab(AppTabs.DEVICES, recordHistory = false, clearHistory = true)
                                    }
                                )

                                1 -> MonitorScreen(
                                    state = state,
                                    lang = lang,
                                    tariffPerKwh = tariffPerKwh,
                                    batteryCapacityAh = batteryCapacityAh,
                                    targetSocPercent = targetSocPercent,
                                    motorStartSoc = motorCalibration?.startSocPercent,
                                    motorStartSessionAh = motorCalibration?.startSessionAh ?: 0f,
                                    showBatteryVisual = showBatteryVisual,
                                    showFanControl = showFanControl,
                                    onChangeBatteryCapacityAh = { ah ->
                                        batteryCapacityAh = ah
                                        prefs.edit().putInt("battery_capacity_ah", ah).apply()
                                    },
                                    onChangeTargetSocPercent = { pct ->
                                        targetSocPercent = pct
                                        prefs.edit().putInt("target_soc_pct", pct).apply()
                                    },
                                    onSetMotorStartSoc = { soc ->
                                        if (soc == null) {
                                            updateMotorCalibration(null)
                                        } else {
                                            updateMotorCalibration(
                                                MotorSocCalibration(
                                                    startSocPercent = soc.coerceIn(0, 99),
                                                    startSessionAh = state.telemetry.sessionAh.coerceAtLeast(0f),
                                                    deviceAddress = state.connectedAddress,
                                                    savedAtMs = System.currentTimeMillis()
                                                )
                                            )
                                        }
                                    },
                                    onSetReadOnly = { bleManager.setReadOnlyLock(it) },
                                    onSetOutput = { bleManager.setPowerOutput(it) },
                                    onSetPreset = { s, v, a, lbl ->
                                        bleManager.setPresetLabel(s, lbl)
                                        bleManager.setPreset(s, v, a)
                                    },
                                    onRenameDevice = { alias ->
                                        bleManager.setDeviceAlias(state.connectedAddress, alias)
                                    },
                                    onSetPowerLimit = { bleManager.setPowerLimit(it) },
                                    onSetTwoStage = { en, v, a -> bleManager.setTwoStage(en, v, a) },
                                    onSetSoftStart = { bleManager.setSoftStart(it) },
                                    onSetAutoShutdown = { en, min, amps -> bleManager.setAutoShutdown(en, min, amps) },
                                    onApplyFanCurve = { bleManager.applyFanCurve(it) },
                                    onLoginPin = { bleManager.loginDevice(it) },
                                    onResetSessionStats = { bleManager.resetSessionStats() },
                                    onRefreshConfig = { bleManager.pollConfig() },
                                    onGoScanner = {
                                        navigateToTab(AppTabs.DEVICES, recordHistory = false, clearHistory = true)
                                    }
                                )

                                2 -> HistoryScreen(
                                    state = state,
                                    lang = lang,
                                    tariffPerKwh = tariffPerKwh,
                                    onLoadHourly = { day -> bleManager.getHourlySummaries(day) },
                                    onLoadHourSamples = { day, hr -> bleManager.getSamplesForHour(day, hr) },
                                    onLoadSessionSamples = { s, e -> bleManager.getSamplesInRange(s, e) },
                                    onExportDayCsv = { day ->
                                        pendingExportRange = null
                                        pendingExportDay = day
                                        csvExportLauncher.launch("librecan_$day.csv")
                                    },
                                    onExportSessionCsv = { sess ->
                                        pendingExportDay = null
                                        pendingExportRange = sess.startMs to sess.endMs
                                        csvExportLauncher.launch("librecan_session_${sess.dayKey}.csv")
                                    },
                                    onExportAllCsv = {
                                        pendingExportDay = null
                                        pendingExportRange = null
                                        csvExportLauncher.launch("librecan_all_${System.currentTimeMillis()}.csv")
                                    },
                                    onDeleteDay = { day -> bleManager.deleteDayHistory(day) },
                                    onDeleteSession = { sess -> bleManager.deleteSessionHistory(sess.startMs, sess.endMs) }
                                )

                                else -> SettingsScreen(
                                    appVersion = appVersion,
                                    darkTheme = darkTheme,
                                    keepScreenOn = keepScreenOn,
                                    showBatteryVisual = showBatteryVisual,
                                    showFanControl = showFanControl,
                                    autoCheckUpdates = autoCheckUpdates,
                                    pendingUpdateTag = updateState.updateInfo?.takeIf { it.isNewer }?.versionTag,
                                    lang = lang,
                                    defaultReadOnly = defaultReadOnly,
                                    autoReconnect = autoReconnect,
                                    bgMonitor = bgMonitor,
                                    tariffPerKwh = tariffPerKwh,
                                    batteryCapacityAh = batteryCapacityAh,
                                    retentionDays = retentionDays,
                                    storedDayCount = state.dailySummaries.size,
                                    rawFrameCount = state.rawFrameCount,
                                    onToggleTheme = { enabled ->
                                        darkTheme = enabled
                                        prefs.edit().putBoolean("dark", enabled).apply()
                                    },
                                    onToggleKeepScreenOn = { enabled ->
                                        keepScreenOn = enabled
                                        prefs.edit().putBoolean("keep_screen_on", enabled).apply()
                                    },
                                    onToggleBatteryVisual = { enabled ->
                                        showBatteryVisual = enabled
                                        prefs.edit().putBoolean("show_battery_visual", enabled).apply()
                                    },
                                    onToggleFanControl = { enabled ->
                                        showFanControl = enabled
                                        prefs.edit().putBoolean("show_fan_control", enabled).apply()
                                    },
                                    onToggleAutoCheckUpdates = { enabled ->
                                        autoCheckUpdates = enabled
                                        prefs.edit().putBoolean("auto_check_updates", enabled).apply()
                                    },
                                    onToggleLang = { chosen ->
                                        lang = chosen
                                        prefs.edit().putString("lang", chosen.name).apply()
                                    },
                                    onToggleDefaultReadOnly = { locked ->
                                        defaultReadOnly = locked
                                        prefs.edit().putBoolean("default_readonly", locked).apply()
                                    },
                                    onToggleAutoReconnect = { enabled ->
                                        autoReconnect = enabled
                                        prefs.edit().putBoolean("auto_reconnect", enabled).apply()
                                    },
                                    onToggleBgMonitor = { enabled ->
                                        toggleBackgroundMonitor(enabled)
                                    },
                                    onChangeTariffPerKwh = { rate ->
                                        tariffPerKwh = rate
                                        prefs.edit().putInt("tariff_idr_kwh", rate).apply()
                                    },
                                    onChangeBatteryCapacityAh = { ah ->
                                        batteryCapacityAh = ah
                                        prefs.edit().putInt("battery_capacity_ah", ah).apply()
                                    },
                                    onChangeRetentionDays = { daysVal ->
                                        retentionDays = daysVal
                                        bleManager.applyRetentionDays(daysVal)
                                    },
                                    onCheckUpdates = { checkForUpdates() },
                                    onOpenRepo = { openGitHubRepo() },
                                    onCopyDiagnostics = { copyDiagnostics() },
                                    onClearAllHistory = { bleManager.clearHistory() }
                                )
                            }
                            }
                        }

                        // 4-tab bottom navigation (Devices, Monitor, History, Settings)
                        HorizontalDivider(color = c.divider, thickness = 1.dp)
                        BottomTabBar(
                            currentTab = currentTab,
                            lang = lang,
                            hasHardFault = state.activeFaults.any { !it.isStatusOnly },
                            hasUpdateAvailable = updateState.updateInfo?.isNewer == true,
                            onSelect = { navigateToTab(it) },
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
        val bgEnabled = getSharedPreferences("librecan_prefs", MODE_PRIVATE).getBoolean("bg_monitor", false)
        if (!bgEnabled && isFinishing) {
            bleManager.stopScan()
            bleManager.disconnect()
        }
        super.onDestroy()
    }

    companion object {
        private const val UPDATE_CHANNEL_ID = "librecan_updates"
        private const val UPDATE_NOTIF_ID = 1004
        private const val EXTRA_OPEN_UPDATE = "open_update_screen"
        private const val AUTO_UPDATE_COOLDOWN_MS = 6 * 60 * 60_000L
    }
}

@Composable
private fun BottomTabBar(
    currentTab: Int,
    lang: AppLang,
    hasHardFault: Boolean,
    hasUpdateAvailable: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val haptic = LocalHapticFeedback.current
    val labels = if (lang == AppLang.ID) {
        listOf("Perangkat", "Monitor", "Riwayat", "Setelan")
    } else {
        listOf("Devices", "Monitor", "History", "Settings")
    }
    val safeTab = currentTab.coerceIn(0, labels.lastIndex)

    // Spring-sliding pill indicator adapted from Open UI 1975833472 (Family Bottom Navigation)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(c.surfaceSoft)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            val slotWidth = maxWidth / labels.size
            val pillOffset by animateDpAsState(
                targetValue = slotWidth * safeTab,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "bottomNavPill"
            )

            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.accentTint)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                labels.forEachIndexed { idx, label ->
                    val selected = idx == safeTab
                    val tint = if (selected) c.accent else c.inkTertiary
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (!selected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(idx)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Box {
                                Canvas(modifier = Modifier.size(19.dp)) {
                                    val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    val w = size.width
                                    val h = size.height
                                    when (idx) {
                                        0 -> {
                                            drawCircle(tint, radius = 2.1.dp.toPx(), center = Offset(w / 2f, h * 0.72f))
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
                                            drawCircle(tint, radius = w * 0.42f, center = Offset(w / 2f, h / 2f), style = stroke)
                                            drawLine(
                                                tint,
                                                start = Offset(w / 2f, h / 2f),
                                                end = Offset(w * 0.72f, h * 0.30f),
                                                strokeWidth = 1.8.dp.toPx(),
                                                cap = StrokeCap.Round
                                            )
                                        }
                                        2 -> {
                                            val line = Path().apply {
                                                moveTo(w * 0.12f, h * 0.75f)
                                                lineTo(w * 0.38f, h * 0.50f)
                                                lineTo(w * 0.60f, h * 0.62f)
                                                lineTo(w * 0.88f, h * 0.24f)
                                            }
                                            drawPath(line, tint, style = stroke)
                                            drawLine(tint, Offset(w * 0.12f, h * 0.84f), Offset(w * 0.88f, h * 0.84f), 1.4.dp.toPx(), StrokeCap.Round)
                                        }
                                        else -> {
                                            val cx = w / 2f
                                            val cy = h / 2f
                                            drawCircle(tint, radius = w * 0.20f, center = Offset(cx, cy), style = stroke)
                                            drawCircle(tint, radius = w * 0.36f, center = Offset(cx, cy), style = stroke)
                                            for (k in 0 until 6) {
                                                val rad = Math.toRadians(k * 60.0)
                                                val x1 = cx + (w * 0.36f * cos(rad)).toFloat()
                                                val y1 = cy + (h * 0.36f * sin(rad)).toFloat()
                                                val x2 = cx + (w * 0.48f * cos(rad)).toFloat()
                                                val y2 = cy + (h * 0.48f * sin(rad)).toFloat()
                                                drawLine(tint, Offset(x1, y1), Offset(x2, y2), 1.8.dp.toPx(), StrokeCap.Round)
                                            }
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
                                if (idx == 3 && hasUpdateAvailable) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(c.accent)
                                    )
                                }
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = tint,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
