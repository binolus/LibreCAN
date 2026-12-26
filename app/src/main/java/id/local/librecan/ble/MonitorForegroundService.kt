package id.local.librecan.ble

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import id.local.librecan.LibreCanApp
import id.local.librecan.MainActivity
import id.local.librecan.R
import id.local.librecan.data.EnergyMath
import id.local.librecan.protocol.AppLang
import id.local.librecan.protocol.FaultEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale

sealed interface MonitorAlertEvent {
    data class FaultDetected(val faults: List<FaultEntry>) : MonitorAlertEvent
    data class ChargingFinished(val sessionAh: Float, val sessionWh: Float) : MonitorAlertEvent
}

/**
 * Pure state machine to trigger completion and fault alerts without false positives.
 */
class ChargingAlertTracker(
    private val minActiveDurationMs: Long = 30_000L,
    private val activeCurrentThresholdA: Float = 2.0f,
    private val cutoffCurrentThresholdA: Float = 0.5f
) {
    private var activeSinceMs: Long = 0L
    private var armedForFinish: Boolean = false
    private var lastHardFaultCodes: Set<Int> = emptySet()

    fun reset() {
        activeSinceMs = 0L
        armedForFinish = false
        lastHardFaultCodes = emptySet()
    }

    fun evaluate(
        nowMs: Long,
        outputOn: Boolean,
        outputCurrent: Float,
        sessionAh: Float,
        sessionWh: Float,
        activeFaults: List<FaultEntry>
    ): List<MonitorAlertEvent> {
        val events = mutableListOf<MonitorAlertEvent>()

        // Hard fault transition check
        val hardFaults = activeFaults.filter { !it.isStatusOnly }
        val hardCodes = hardFaults.map { it.code }.toSet()
        val newFaults = hardFaults.filter { it.code !in lastHardFaultCodes }
        if (newFaults.isNotEmpty()) {
            events.add(MonitorAlertEvent.FaultDetected(newFaults))
        }
        lastHardFaultCodes = hardCodes

        // Charging cut-off / completion check
        if (outputOn && outputCurrent >= activeCurrentThresholdA) {
            if (activeSinceMs == 0L) {
                activeSinceMs = nowMs
            } else if (nowMs - activeSinceMs >= minActiveDurationMs) {
                armedForFinish = true
            }
        } else if (!outputOn || outputCurrent < cutoffCurrentThresholdA) {
            if (armedForFinish) {
                events.add(MonitorAlertEvent.ChargingFinished(sessionAh, sessionWh))
                armedForFinish = false
            }
            activeSinceMs = 0L
        }

        return events
    }
}

class MonitorForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val tracker = ChargingAlertTracker()
    private var lastOngoingUpdateMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val app = application as? LibreCanApp
        if (app == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val initialNotif = buildOngoingNotification(app.bleManager.state.value)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    ONGOING_NOTIF_ID,
                    initialNotif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(ONGOING_NOTIF_ID, initialNotif)
            }
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        tracker.reset()
        scope.launch {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            app.bleManager.state.collectLatest { st ->
                val prefs = getSharedPreferences("librecan_prefs", MODE_PRIVATE)
                val bgEnabled = prefs.getBoolean("bg_monitor", false)
                if (!bgEnabled || st.connectionState == ConnectionState.DISCONNECTED) {
                    stopSelf()
                    return@collectLatest
                }

                val now = System.currentTimeMillis()
                if (now - lastOngoingUpdateMs >= 2_000L) {
                    lastOngoingUpdateMs = now
                    runCatching { nm.notify(ONGOING_NOTIF_ID, buildOngoingNotification(st)) }
                }

                if (st.connectionState == ConnectionState.READY) {
                    val alerts = tracker.evaluate(
                        nowMs = now,
                        outputOn = st.telemetry.outputOn,
                        outputCurrent = st.telemetry.outputCurrent,
                        sessionAh = st.telemetry.sessionAh,
                        sessionWh = st.telemetry.sessionWh,
                        activeFaults = st.activeFaults
                    )
                    val isId = prefs.getString("lang", "ID") != "EN"
                    alerts.forEach { ev ->
                        when (ev) {
                            is MonitorAlertEvent.FaultDetected -> {
                                val text = ev.faults.joinToString(", ") {
                                    "E${it.code}: ${if (isId) it.labelId else it.labelEn}"
                                }
                                postAlert(
                                    nm = nm,
                                    id = FAULT_NOTIF_ID,
                                    title = if (isId) "Peringatan Charger (${st.displayName})" else "Charger Fault (${st.displayName})",
                                    body = text
                                )
                            }
                            is MonitorAlertEvent.ChargingFinished -> {
                                val dcKwh = EnergyMath.dcKwh(ev.sessionWh)
                                val acKwh = EnergyMath.acKwh(ev.sessionWh, st.telemetry.efficiencyPercent)
                                val body = if (isId) {
                                    "Pengisian selesai / cut-off. Sesi: DC %.2f kWh / AC %.2f kWh (%.2f Ah)".format(
                                        Locale.US, dcKwh, acKwh, ev.sessionAh
                                    )
                                } else {
                                    "Charging finished / cut-off. Session: DC %.2f kWh / AC %.2f kWh (%.2f Ah)".format(
                                        Locale.US, dcKwh, acKwh, ev.sessionAh
                                    )
                                }
                                postAlert(
                                    nm = nm,
                                    id = FINISH_NOTIF_ID,
                                    title = if (isId) "Pengisian Selesai (${st.displayName})" else "Charging Finished (${st.displayName})",
                                    body = body
                                )
                            }
                        }
                    }
                }
            }
        }

        return START_STICKY
    }

    private fun buildOngoingNotification(st: AppUiState): Notification {
        val prefs = getSharedPreferences("librecan_prefs", MODE_PRIVATE)
        val isId = prefs.getString("lang", "ID") != "EN"
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val t = st.telemetry
        val title = if (st.displayName.isNotBlank()) "LibreCAN - ${st.displayName}" else "LibreCAN"
        val body = if (st.connectionState == ConnectionState.READY) {
            val status = if (t.outputOn) "ON" else "STANDBY"
            "$status | %.2f V | %.2f A | %.0f W | %.0f °C".format(
                Locale.US, t.outputVoltage, t.outputCurrent, t.outputPower, t.outputTemp
            )
        } else {
            if (isId) "Menghubungkan ke charger..." else "Connecting to charger..."
        }
        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()
    }

    private fun postAlert(nm: NotificationManager, id: Int, title: String, body: String) {
        val openIntent = PendingIntent.getActivity(
            this,
            id,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm.notify(id, notif) }
    }

    private fun ensureChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ongoing = NotificationChannel(
            CHANNEL_ONGOING,
            "Live Charger Monitor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
            description = "Keeps local BLE telemetry and SQLite logging active in the background."
        }
        val alerts = NotificationChannel(
            CHANNEL_ALERTS,
            "Charging & Fault Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when charging completes or a charger fault occurs."
        }
        nm.createNotificationChannel(ongoing)
        nm.createNotificationChannel(alerts)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ONGOING = "librecan_monitor"
        const val CHANNEL_ALERTS = "librecan_alerts"
        const val ONGOING_NOTIF_ID = 1001
        const val FAULT_NOTIF_ID = 1002
        const val FINISH_NOTIF_ID = 1003
        const val ACTION_STOP = "id.local.librecan.STOP_MONITOR_SERVICE"

        fun start(context: Context) {
            val intent = Intent(context, MonitorForegroundService::class.java)
            runCatching {
                context.startForegroundService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, MonitorForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
