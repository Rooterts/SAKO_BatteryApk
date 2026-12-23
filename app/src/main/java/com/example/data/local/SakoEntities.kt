package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "telemetry_samples")
data class TelemetrySampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val socPercent: Float,
    val voltageV: Float,
    val currentA: Float,
    val powerW: Float,
    val tempC: Float,
    val deltaMv: Int,
    val isSimulated: Boolean
)

@Entity(tableName = "saved_batteries")
data class SavedBatteryEntity(
    @PrimaryKey val address: String,
    val name: String,
    val protocolName: String,
    val lastConnectedMs: Long
)

@Entity(tableName = "battery_events")
data class BatteryEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val severity: String, // "INFO", "WARNING", "CRITICAL"
    val title: String,
    val detail: String
)
