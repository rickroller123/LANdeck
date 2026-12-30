package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PcHostDao {
    @Query("SELECT * FROM pc_hosts ORDER BY lastConnectedEpochMs DESC, createdAtEpochMs DESC")
    fun observeAll(): Flow<List<PcHostEntity>>

    @Query("SELECT * FROM pc_hosts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PcHostEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(host: PcHostEntity): Long

    @Update
    suspend fun update(host: PcHostEntity)

    @Query("UPDATE pc_hosts SET lastConnectedEpochMs = :timestamp, lastLatencyMs = :latencyMs WHERE id = :id")
    suspend fun markConnected(id: Long, timestamp: Long, latencyMs: Int)

    @Query("DELETE FROM pc_hosts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MacroActionDao {
    @Query("SELECT * FROM macro_actions ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<MacroActionEntity>>

    @Query("SELECT COUNT(*) FROM macro_actions")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(macro: MacroActionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(macros: List<MacroActionEntity>)

    @Query("DELETE FROM macro_actions WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs ORDER BY timestampEpochMs DESC LIMIT 100")
    fun observeRecent(): Flow<List<AuditLogEntity>>

    @Insert
    suspend fun insert(log: AuditLogEntity)

    @Query("DELETE FROM audit_logs")
    suspend fun clearAll()
}
