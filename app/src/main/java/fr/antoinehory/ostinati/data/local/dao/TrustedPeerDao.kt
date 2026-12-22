package fr.antoinehory.ostinati.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import fr.antoinehory.ostinati.data.local.entity.TrustedPeerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrustedPeerDao {

    @Query("SELECT * FROM trusted_peers ORDER BY last_seen_at DESC")
    fun observeAll(): Flow<List<TrustedPeerEntity>>

    @Query("SELECT * FROM trusted_peers WHERE peer_id = :peerId LIMIT 1")
    suspend fun getById(peerId: String): TrustedPeerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(peer: TrustedPeerEntity)

    @Query("DELETE FROM trusted_peers WHERE peer_id = :peerId")
    suspend fun deleteById(peerId: String)
}
