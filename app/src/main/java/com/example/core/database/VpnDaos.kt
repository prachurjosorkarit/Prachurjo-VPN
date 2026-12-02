package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VpnServerDao {
    @Query(
        "SELECT * FROM vpn_servers ORDER BY " +
            "CASE WHEN status = 'ONLINE' THEN 0 WHEN status = 'MAINTENANCE' THEN 1 ELSE 2 END, " +
            "isFavorite DESC, countryName ASC"
    )
    fun observeAllServers(): Flow<List<VpnServerEntity>>

    @Query("SELECT * FROM vpn_servers")
    suspend fun getAllServersOnce(): List<VpnServerEntity>

    @Query("SELECT * FROM vpn_servers WHERE id = :id LIMIT 1")
    suspend fun getServerById(id: String): VpnServerEntity?

    @Query("SELECT * FROM vpn_servers WHERE id = :id LIMIT 1")
    fun observeServerById(id: String): Flow<VpnServerEntity?>

    @Query("SELECT COUNT(*) FROM vpn_servers")
    suspend fun countServers(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(servers: List<VpnServerEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(server: VpnServerEntity)

    @Query("UPDATE vpn_servers SET pingMs = :pingMs, lastVerifiedAt = :verifiedAt WHERE id = :serverId")
    suspend fun updateMeasuredPing(serverId: String, pingMs: Int?, verifiedAt: Long)

    @Query("UPDATE vpn_servers SET isFavorite = :favorite WHERE id = :serverId")
    suspend fun setFavorite(serverId: String, favorite: Boolean)

    @Query("UPDATE vpn_servers SET latitude = :lat, longitude = :lon WHERE id = :serverId")
    suspend fun updateCoordinates(serverId: String, lat: Double, lon: Double)

    @Query("DELETE FROM vpn_servers WHERE id = :serverId")
    suspend fun deleteById(serverId: String)
}

@Dao
interface VpnSessionDao {
    @Query("SELECT * FROM vpn_sessions ORDER BY startedAtMillis DESC LIMIT 100")
    fun observeRecentSessions(): Flow<List<VpnSessionEntity>>

    @Query("SELECT COALESCE(SUM(bytesUploaded), 0) FROM vpn_sessions")
    fun observeTotalUploaded(): Flow<Long>

    @Query("SELECT COALESCE(SUM(bytesDownloaded), 0) FROM vpn_sessions")
    fun observeTotalDownloaded(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: VpnSessionEntity): Long

    @Query("DELETE FROM vpn_sessions")
    suspend fun clearAllSessions()
}
