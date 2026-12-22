package fr.antoinehory.ostinati.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Carnet local d'amis de confiance pour les salons Nearby Connections (préparé pour le Lot 5).
 */
@Entity(tableName = "trusted_peers")
data class TrustedPeerEntity(
    @PrimaryKey
    @ColumnInfo(name = "peer_id")
    val peerId: String,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "instrument_label")
    val instrumentLabel: String,
    @ColumnInfo(name = "trusted_since")
    val trustedSince: Long,
    @ColumnInfo(name = "last_seen_at")
    val lastSeenAt: Long
)
