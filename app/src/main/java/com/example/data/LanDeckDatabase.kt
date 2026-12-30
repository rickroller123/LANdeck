package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PcHostEntity::class,
        MacroActionEntity::class,
        AuditLogEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class LanDeckDatabase : RoomDatabase() {
    abstract fun pcHostDao(): PcHostDao
    abstract fun macroActionDao(): MacroActionDao
    abstract fun auditLogDao(): AuditLogDao

    companion object {
        @Volatile
        private var instance: LanDeckDatabase? = null

        fun getInstance(context: Context): LanDeckDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LanDeckDatabase::class.java,
                    "landeck_local.db",
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
