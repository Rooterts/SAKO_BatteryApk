package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SakoDao {
    @Query("SELECT * FROM telemetry_samples WHERE timestampMs >= :sinceMs ORDER BY timestampMs ASC")
    fun observeSamplesSince(sinceMs: Long): Flow<List<TelemetrySampleEntity>>

    @Query("SELECT * FROM telemetry_samples ORDER BY timestampMs ASC")
    suspend fun getAllSamplesSnapshot(): List<TelemetrySampleEntity>

    @Insert
    suspend fun insertSample(sample: TelemetrySampleEntity)

    @Query("DELETE FROM telemetry_samples WHERE timestampMs < :olderThanMs")
    suspend fun pruneSamplesOlderThan(olderThanMs: Long)

    @Query("DELETE FROM telemetry_samples")
    suspend fun clearAllSamples()

    @Query("DELETE FROM telemetry_samples WHERE isSimulated = 1")
    suspend fun clearSimulatedSamples()

    @Query("SELECT * FROM telemetry_samples WHERE isSimulated = 0 ORDER BY timestampMs DESC LIMIT 1")
    suspend fun getLatestRealSample(): TelemetrySampleEntity?

    @Query(
        "DELETE FROM telemetry_samples WHERE id NOT IN " +
            "(SELECT id FROM telemetry_samples ORDER BY timestampMs DESC LIMIT :maxRows)"
    )
    suspend fun keepLatestSamples(maxRows: Int)

    @Query("SELECT * FROM saved_batteries ORDER BY lastConnectedMs DESC")
    fun observeSavedBatteries(): Flow<List<SavedBatteryEntity>>

    @Query("SELECT COUNT(*) FROM saved_batteries")
    suspend fun getSavedBatteryCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedBattery(battery: SavedBatteryEntity)

    @Query("DELETE FROM saved_batteries WHERE address = :address")
    suspend fun deleteSavedBattery(address: String)

    @Query("SELECT * FROM battery_events ORDER BY timestampMs DESC LIMIT 60")
    fun observeEvents(): Flow<List<BatteryEventEntity>>

    @Insert
    suspend fun insertEvent(event: BatteryEventEntity)

    @Query("DELETE FROM battery_events")
    suspend fun clearEvents()
}
