package com.example.data

import com.example.data.local.BatteryEventEntity
import com.example.data.local.SakoDao
import com.example.data.local.SavedBatteryEntity
import com.example.data.local.TelemetrySampleEntity
import com.example.model.BatteryTelemetry
import com.example.model.BmsProtocol
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BatteryRepository(private val dao: SakoDao) {

    fun observeSamplesSince(sinceMs: Long): Flow<List<TelemetrySampleEntity>> =
        dao.observeSamplesSince(sinceMs)

    val savedBatteries: Flow<List<SavedBatteryEntity>> = dao.observeSavedBatteries()
    val events: Flow<List<BatteryEventEntity>> = dao.observeEvents()

    suspend fun recordSample(telemetry: BatteryTelemetry) {
        dao.insertSample(
            TelemetrySampleEntity(
                timestampMs = telemetry.lastUpdatedMs,
                socPercent = telemetry.socPercent,
                voltageV = telemetry.packVoltage,
                currentA = telemetry.currentAmps,
                powerW = telemetry.powerWatts,
                tempC = telemetry.maxTempCelsius,
                deltaMv = telemetry.deltaCellMv,
                isSimulated = telemetry.isSimulated
            )
        )
        // Retain up to 14 days (capped at 20,000 rows) so real battery history persists reliably
        val cutoff = System.currentTimeMillis() - 14L * 24L * 60L * 60L * 1000L
        dao.pruneSamplesOlderThan(cutoff)
        dao.keepLatestSamples(20_000)
    }

    suspend fun clearHistory() {
        dao.clearAllSamples()
    }

    suspend fun clearSimulatedSamples() {
        dao.clearSimulatedSamples()
    }

    suspend fun getLatestRealSample(): TelemetrySampleEntity? = dao.getLatestRealSample()

    suspend fun hasSavedBatteries(): Boolean = dao.getSavedBatteryCount() > 0

    suspend fun saveBattery(address: String, name: String, protocol: BmsProtocol) {
        dao.upsertSavedBattery(
            SavedBatteryEntity(
                address = address,
                name = name,
                protocolName = protocol.name,
                lastConnectedMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteBattery(address: String) {
        dao.deleteSavedBattery(address)
    }

    suspend fun logEvent(severity: String, title: String, detail: String) {
        dao.insertEvent(
            BatteryEventEntity(
                timestampMs = System.currentTimeMillis(),
                severity = severity,
                title = title,
                detail = detail
            )
        )
    }

    suspend fun clearEvents() {
        dao.clearEvents()
    }

    suspend fun exportCsv(): String {
        val samples = dao.getAllSamplesSnapshot()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("timestamp,soc_pct,voltage_v,current_a,power_w,temp_c,delta_mv,simulated")
        samples.forEach { s ->
            sb.appendLine(
                "${fmt.format(Date(s.timestampMs))}," +
                    "${"%.1f".format(Locale.US, s.socPercent)}," +
                    "${"%.2f".format(Locale.US, s.voltageV)}," +
                    "${"%.2f".format(Locale.US, s.currentA)}," +
                    "${"%.1f".format(Locale.US, s.powerW)}," +
                    "${"%.1f".format(Locale.US, s.tempC)}," +
                    "${s.deltaMv},${s.isSimulated}"
            )
        }
        return sb.toString()
    }
}
