package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TelemetrySampleEntity::class,
        SavedBatteryEntity::class,
        BatteryEventEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SakoDatabase : RoomDatabase() {
    abstract fun sakoDao(): SakoDao

    companion object {
        @Volatile
        private var instance: SakoDatabase? = null

        fun getInstance(context: Context): SakoDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SakoDatabase::class.java,
                    "sako_energy.db"
                ).build().also { instance = it }
            }
        }
    }
}
