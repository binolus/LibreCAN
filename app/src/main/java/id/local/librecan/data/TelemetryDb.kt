package id.local.librecan.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Lightweight built-in Android SQLite persistence (0 KB added APK overhead).
 * Stores local charger telemetry grouped cleanly by local calendar day and hour.
 */
class TelemetryDb(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp_ms INTEGER NOT NULL,
                device_id TEXT NOT NULL,
                session_id INTEGER NOT NULL,
                ov REAL NOT NULL,
                oa REAL NOT NULL,
                ow REAL NOT NULL,
                ot REAL NOT NULL,
                iv REAL NOT NULL,
                ia REAL NOT NULL,
                it_c REAL NOT NULL,
                soc REAL NOT NULL,
                ah REAL NOT NULL,
                wh REAL NOT NULL,
                fault_code INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_ts ON $TABLE(timestamp_ms)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1 initial schema
    }

    fun insertSample(sample: HistorySample, sessionId: Long, inputTemp: Float = 0f) {
        val cv = ContentValues().apply {
            put("timestamp_ms", sample.timestampMs)
            put("device_id", sample.deviceId)
            put("session_id", sessionId)
            put("ov", sample.outputVoltage)
            put("oa", sample.outputCurrent)
            put("ow", sample.outputPower)
            put("ot", sample.outputTemp)
            put("iv", sample.inputVoltage)
            put("ia", sample.inputCurrent)
            put("it_c", inputTemp)
            put("soc", sample.socPercent)
            put("ah", sample.sessionAh)
            put("wh", sample.sessionWh)
            put("fault_code", sample.faultCode)
        }
        writableDatabase.insert(TABLE, null, cv)
    }

    fun getDailySummaries(): List<DailySummary> {
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        data class Acc(
            var count: Int = 0,
            var peakW: Float = 0f,
            var peakT: Float = 0f,
            val sessionMaxWh: HashMap<Long, Float> = hashMapOf(),
            val sessionMaxAh: HashMap<Long, Float> = hashMapOf(),
            var firstMs: Long = Long.MAX_VALUE,
            var lastMs: Long = 0L,
            var faults: Int = 0
        )

        val buckets = linkedMapOf<String, Acc>()
        readableDatabase.rawQuery(
            "SELECT timestamp_ms, session_id, ow, ot, ah, wh, fault_code FROM $TABLE ORDER BY timestamp_ms DESC",
            null
        ).use { cur ->
            while (cur.moveToNext()) {
                val ts = cur.getLong(0)
                val sid = cur.getLong(1)
                val key = dayFmt.format(Date(ts))
                val acc = buckets.getOrPut(key) { Acc() }
                acc.count++
                val ow = cur.getFloat(2)
                val ot = cur.getFloat(3)
                val ah = cur.getFloat(4)
                val wh = cur.getFloat(5)
                val fault = cur.getInt(6)
                if (ow > acc.peakW) acc.peakW = ow
                if (ot > acc.peakT) acc.peakT = ot
                val prevAh = acc.sessionMaxAh[sid] ?: 0f
                if (ah > prevAh) acc.sessionMaxAh[sid] = ah
                val prevWh = acc.sessionMaxWh[sid] ?: 0f
                if (wh > prevWh) acc.sessionMaxWh[sid] = wh
                if (ts < acc.firstMs) acc.firstMs = ts
                if (ts > acc.lastMs) acc.lastMs = ts
                if (fault > 0) acc.faults++
            }
        }
        return buckets.entries.map { (day, acc) ->
            val durMin = if (acc.lastMs > acc.firstMs) {
                ((acc.lastMs - acc.firstMs) / 60_000L).toInt().coerceAtLeast(1)
            } else 0
            DailySummary(
                dayKey = day,
                sampleCount = acc.count,
                peakPowerW = acc.peakW,
                peakTempC = acc.peakT,
                energyWh = acc.sessionMaxWh.values.sum(),
                chargeAh = acc.sessionMaxAh.values.sum(),
                durationMin = durMin,
                faultCount = acc.faults
            )
        }
    }

    fun getHourlySummaries(dayKey: String): List<HourlySummary> {
        val (startMs, endMs) = dayRangeMs(dayKey) ?: return emptyList()
        val samples = queryRange(startMs, endMs)
        if (samples.isEmpty()) return emptyList()

        val cal = Calendar.getInstance()
        val byHour = samples.groupBy { s ->
            cal.timeInMillis = s.timestampMs
            cal.get(Calendar.HOUR_OF_DAY)
        }

        return byHour.entries.sortedBy { it.key }.map { (hour, list) ->
            HourlySummary(
                hour = hour,
                sampleCount = list.size,
                avgVoltage = list.map { it.outputVoltage }.average().toFloat(),
                avgCurrent = list.map { it.outputCurrent }.average().toFloat(),
                avgPower = list.map { it.outputPower }.average().toFloat(),
                avgTemp = list.map { it.outputTemp }.average().toFloat(),
                avgSoc = list.map { it.socPercent }.average().toFloat(),
                faultCount = list.count { it.faultCode > 0 }
            )
        }
    }

    fun getSamplesForDay(dayKey: String): List<HistorySample> {
        val (startMs, endMs) = dayRangeMs(dayKey) ?: return emptyList()
        return queryRange(startMs, endMs)
    }

    fun getSamplesForHour(dayKey: String, hour: Int): List<HistorySample> {
        val (dayStart, _) = dayRangeMs(dayKey) ?: return emptyList()
        val h = hour.coerceIn(0, 23)
        val cal = Calendar.getInstance().apply {
            timeInMillis = dayStart
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = cal.timeInMillis
        cal.add(Calendar.HOUR_OF_DAY, 1)
        val endMs = cal.timeInMillis - 1L
        return queryRange(startMs, endMs)
    }

    fun getAllSamples(limit: Int = 5000): List<HistorySample> {
        val list = mutableListOf<HistorySample>()
        readableDatabase.rawQuery(
            """
            SELECT timestamp_ms, ov, oa, ow, ot, iv, ia, soc, ah, wh, fault_code, device_id
            FROM $TABLE ORDER BY timestamp_ms ASC LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString())
        ).use { cur ->
            while (cur.moveToNext()) {
                list.add(readRow(cur))
            }
        }
        return list
    }

    fun deleteDay(dayKey: String): Int {
        val (startMs, endMs) = dayRangeMs(dayKey) ?: return 0
        return writableDatabase.delete(
            TABLE,
            "timestamp_ms >= ? AND timestamp_ms <= ?",
            arrayOf(startMs.toString(), endMs.toString())
        )
    }

    fun deleteAll(): Int = writableDatabase.delete(TABLE, null, null)

    fun pruneOlderThanDays(days: Int): Int {
        if (days <= 0) return 0
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        return writableDatabase.delete(TABLE, "timestamp_ms < ?", arrayOf(cutoff.toString()))
    }

    private fun queryRange(startMs: Long, endMs: Long): List<HistorySample> {
        val list = mutableListOf<HistorySample>()
        readableDatabase.rawQuery(
            """
            SELECT timestamp_ms, ov, oa, ow, ot, iv, ia, soc, ah, wh, fault_code, device_id
            FROM $TABLE WHERE timestamp_ms >= ? AND timestamp_ms <= ?
            ORDER BY timestamp_ms ASC
            """.trimIndent(),
            arrayOf(startMs.toString(), endMs.toString())
        ).use { cur ->
            while (cur.moveToNext()) {
                list.add(readRow(cur))
            }
        }
        return list
    }

    private fun readRow(cur: android.database.Cursor): HistorySample = HistorySample(
        timestampMs = cur.getLong(0),
        outputVoltage = cur.getFloat(1),
        outputCurrent = cur.getFloat(2),
        outputPower = cur.getFloat(3),
        outputTemp = cur.getFloat(4),
        inputVoltage = cur.getFloat(5),
        inputCurrent = cur.getFloat(6),
        socPercent = cur.getFloat(7),
        sessionAh = cur.getFloat(8),
        sessionWh = cur.getFloat(9),
        faultCode = cur.getInt(10),
        deviceId = cur.getString(11)
    )

    private fun dayRangeMs(dayKey: String): Pair<Long, Long>? {
        val parsed = runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dayKey)
        }.getOrNull() ?: return null
        val cal = Calendar.getInstance().apply {
            time = parsed
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_MONTH, 1)
        val end = cal.timeInMillis - 1L
        return start to end
    }

    companion object {
        private const val DB_NAME = "librecan_history.db"
        private const val DB_VERSION = 1
        private const val TABLE = "telemetry_samples"
    }
}
