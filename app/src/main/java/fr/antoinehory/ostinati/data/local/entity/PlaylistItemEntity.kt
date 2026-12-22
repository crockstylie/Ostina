package fr.antoinehory.ostinati.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Entité de liaison ordonnée entre une Setlist et une partition. */
@Entity(
    tableName = "playlist_items",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlist_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ScoreEntity::class,
            parentColumns = ["id"],
            childColumns = ["score_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["playlist_id", "position"]),
        Index(value = ["score_id"])
    ]
)
data class PlaylistItemEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "playlist_id")
    val playlistId: String,
    @ColumnInfo(name = "score_id")
    val scoreId: String,
    val position: Int
)
